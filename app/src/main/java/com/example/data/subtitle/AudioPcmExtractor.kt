package com.example.data.subtitle

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.ensureActive
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext

object AudioPcmExtractor {
  private const val TARGET_SAMPLE_RATE = 16_000
  private const val TIMEOUT_US = 10_000L
  private const val CHUNK_BYTES = 4096

  suspend fun streamAs16kMonoPcm(
    context: Context,
    videoUri: Uri,
    onPcmChunk: suspend (chunk: ByteArray, length: Int, progress: Float) -> Unit
  ) {
    val extractor = MediaExtractor()
    var decoder: MediaCodec? = null
    try {
      extractor.setDataSource(context, videoUri, null)
      val audioTrackIndex = findAudioTrackIndex(extractor)
      if (audioTrackIndex == -1) {
        throw IOException("This video doesn't contain an audio track to transcribe.")
      }
      extractor.selectTrack(audioTrackIndex)
      val format = extractor.getTrackFormat(audioTrackIndex)
      val mime = format.getString(MediaFormat.KEY_MIME)
        ?: throw IOException("Unsupported audio format.")
      val totalDurationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
        format.getLong(MediaFormat.KEY_DURATION)
      } else {
        0L
      }

      var inputSampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
        format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
      } else {
        44_100
      }
      var channelCount = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
        format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
      } else {
        2
      }
      var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
      if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N &&
        format.containsKey(MediaFormat.KEY_PCM_ENCODING)
      ) {
        pcmEncoding = format.getInteger(MediaFormat.KEY_PCM_ENCODING)
      }

      decoder = MediaCodec.createDecoderByType(mime)
      decoder.configure(format, null, null, 0)
      decoder.start()

      val bufferInfo = MediaCodec.BufferInfo()
      val outChunk = ByteArray(CHUNK_BYTES)
      var outChunkPos = 0

      // Linear resampler state
      var srcPosFrac = 0.0
      var prevMonoSample = 0.0
      var hasPrevSample = false

      suspend fun pushResampledSample(sample: Short, progress: Float) {
        val clamped = sample.toInt()
        outChunk[outChunkPos++] = (clamped and 0xFF).toByte()
        outChunk[outChunkPos++] = ((clamped shr 8) and 0xFF).toByte()
        if (outChunkPos >= CHUNK_BYTES) {
          onPcmChunk(outChunk, outChunkPos, progress)
          outChunkPos = 0
        }
      }

      var sawInputEos = false
      var sawOutputEos = false

      while (!sawOutputEos) {
        coroutineContext.ensureActive()

        if (!sawInputEos) {
          val inputIndex = decoder.dequeueInputBuffer(TIMEOUT_US)
          if (inputIndex >= 0) {
            val inputBuffer = decoder.getInputBuffer(inputIndex)
            if (inputBuffer != null) {
              val sampleSize = extractor.readSampleData(inputBuffer, 0)
              if (sampleSize < 0) {
                decoder.queueInputBuffer(
                  inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                )
                sawInputEos = true
              } else {
                val ptsUs = extractor.sampleTime.coerceAtLeast(0L)
                decoder.queueInputBuffer(inputIndex, 0, sampleSize, ptsUs, 0)
                extractor.advance()
              }
            }
          }
        }

        val outputIndex = decoder.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
        when {
          outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
            val outFormat = decoder.outputFormat
            if (outFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
              inputSampleRate = outFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
            }
            if (outFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
              channelCount = outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N &&
              outFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)
            ) {
              pcmEncoding = outFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
            }
          }

          outputIndex >= 0 -> {
            val outBuffer = decoder.getOutputBuffer(outputIndex)
            val progress = if (totalDurationUs > 0L) {
              (bufferInfo.presentationTimeUs.toFloat() / totalDurationUs.toFloat()).coerceIn(0f, 0.99f)
            } else {
              0f
            }
            if (outBuffer != null && bufferInfo.size > 0) {
              outBuffer.position(bufferInfo.offset)
              outBuffer.limit(bufferInfo.offset + bufferInfo.size)
              val monoSamples = decodeMonoFloats(outBuffer, channelCount, pcmEncoding)
              val ratio = inputSampleRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()

              if (ratio == 1.0) {
                for (sample in monoSamples) {
                  val s = (sample * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
                  pushResampledSample(s, progress)
                }
              } else if (monoSamples.isNotEmpty()) {
                var idx = srcPosFrac
                while (idx < monoSamples.size) {
                  val floorIdx = idx.toInt()
                  val frac = idx - floorIdx
                  val s0 = if (floorIdx == 0 && !hasPrevSample) {
                    monoSamples[0]
                  } else if (floorIdx == 0 && hasPrevSample) {
                    prevMonoSample
                  } else {
                    monoSamples[(floorIdx - 1).coerceIn(0, monoSamples.lastIndex)]
                  }
                  val s1 = monoSamples[floorIdx.coerceIn(0, monoSamples.lastIndex)]
                  val interpolated = s0 + (s1 - s0) * frac
                  val outShort = (interpolated * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
                  pushResampledSample(outShort, progress)
                  idx += ratio
                }
                srcPosFrac = idx - monoSamples.size
                prevMonoSample = monoSamples.last()
                hasPrevSample = true
              }
            }

            decoder.releaseOutputBuffer(outputIndex, false)
            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
              sawOutputEos = true
            }
          }
        }
      }

      if (outChunkPos > 0) {
        onPcmChunk(outChunk, outChunkPos, 1f)
      }
    } finally {
      runCatching { decoder?.stop() }
      runCatching { decoder?.release() }
      runCatching { extractor.release() }
    }
  }

  private fun findAudioTrackIndex(extractor: MediaExtractor): Int {
    for (i in 0 until extractor.trackCount) {
      val format = extractor.getTrackFormat(i)
      val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
      if (mime.startsWith("audio/")) return i
    }
    return -1
  }

  private fun decodeMonoFloats(
    buffer: ByteBuffer,
    channelCount: Int,
    pcmEncoding: Int
  ): DoubleArray {
    val channels = channelCount.coerceAtLeast(1)
    val ordered = buffer.slice().order(ByteOrder.LITTLE_ENDIAN)
    return if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
      val floatCount = ordered.remaining() / 4
      val frameCount = floatCount / channels
      val out = DoubleArray(frameCount)
      for (f in 0 until frameCount) {
        var sum = 0.0
        for (c in 0 until channels) {
          sum += ordered.float.toDouble()
        }
        out[f] = (sum / channels).coerceIn(-1.0, 1.0)
      }
      out
    } else {
      val shortCount = ordered.remaining() / 2
      val frameCount = shortCount / channels
      val out = DoubleArray(frameCount)
      for (f in 0 until frameCount) {
        var sum = 0.0
        for (c in 0 until channels) {
          sum += ordered.short.toDouble() / 32768.0
        }
        out[f] = (sum / channels).coerceIn(-1.0, 1.0)
      }
      out
    }
  }
}

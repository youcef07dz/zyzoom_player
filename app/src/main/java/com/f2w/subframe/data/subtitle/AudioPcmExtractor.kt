package com.f2w.subframe.data.subtitle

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
  const val DEFAULT_CHUNK_BYTES = 4096
  const val FAST_CHUNK_BYTES = 16_384

  suspend fun streamAs16kMonoPcm(
    context: Context,
    videoUri: Uri,
    chunkBytes: Int = DEFAULT_CHUNK_BYTES,
    enhanceAudio: Boolean = false,
    removeMusic: Boolean = false,
    onPcmChunk: suspend (chunk: ByteArray, length: Int, progress: Float, endTimeSec: Double) -> Unit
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
      val safeChunkBytes = chunkBytes.coerceAtLeast(2048) and 1.inv()
      val outChunk = ByteArray(safeChunkBytes)
      var outChunkPos = 0
      var totalOutSamples = 0L

      // Linear resampler state
      var srcPosFrac = 0.0
      var prevMonoSample = 0.0
      var hasPrevSample = false

      // Speech conditioning state (high-pass rumble filter + gentle adaptive gain)
      var hpPrevIn = 0.0
      var hpPrevOut = 0.0
      var currentGain = 1.0
      var envPeak = 0.15

      // Vocal isolation / music reduction state
      val vocalIso = if (removeMusic) VocalIsolationState() else null
      val speechHpf = if (removeMusic) BiquadFilter.highPass(TARGET_SAMPLE_RATE.toDouble(), 130.0) else null
      val speechLpf = if (removeMusic) BiquadFilter.lowPass(TARGET_SAMPLE_RATE.toDouble(), 4800.0) else null
      var musicGateEnv = 0.0
      var noiseFloorEnv = 0.02
      var musicGateGain = 1.0

      fun conditionSample(raw: Double): Double {
        var signal = raw
        if (removeMusic && speechHpf != null && speechLpf != null) {
          // Attenuate bass/kick drums (<130 Hz) and bright cymbals/synths (>4.8 kHz)
          signal = speechLpf.process(speechHpf.process(signal))

          // Gentle noise/music bed expander to quiet steady background score between phrases
          val mag = kotlin.math.abs(signal)
          musicGateEnv = if (mag > musicGateEnv) {
            musicGateEnv * 0.990 + mag * 0.010
          } else {
            musicGateEnv * 0.9994 + mag * 0.0006
          }
          // Slowly track the lower background energy floor
          if (musicGateEnv < noiseFloorEnv) {
            noiseFloorEnv = noiseFloorEnv * 0.998 + musicGateEnv * 0.002
          } else {
            noiseFloorEnv = noiseFloorEnv * 0.99998 + musicGateEnv * 0.00002
          }
          val gateThreshold = (noiseFloorEnv * 2.1).coerceIn(0.008, 0.09)
          val targetGate = if (musicGateEnv >= gateThreshold) {
            1.0
          } else {
            (musicGateEnv / gateThreshold).coerceIn(0.22, 1.0)
          }
          musicGateGain = if (targetGate > musicGateGain) {
            musicGateGain * 0.985 + targetGate * 0.015
          } else {
            musicGateGain * 0.999 + targetGate * 0.001
          }
          signal *= musicGateGain
        } else if (enhanceAudio) {
          // High-pass filter (~15 Hz–80 Hz rumble/hum removal at 16 kHz)
          val filtered = signal - hpPrevIn + 0.985 * hpPrevOut
          hpPrevIn = signal
          hpPrevOut = filtered
          signal = filtered
        } else {
          return signal
        }

        // Smooth envelope follower for quiet-dialogue lift without blowing up silence
        val mag = kotlin.math.abs(signal)
        envPeak = if (mag > envPeak) {
          envPeak * 0.992 + mag * 0.008
        } else {
          envPeak * 0.99992 + mag * 0.00008
        }
        val desiredGain = if (envPeak > 0.015) {
          (0.65 / envPeak).coerceIn(1.0, 3.5)
        } else {
          1.0
        }
        currentGain = currentGain * 0.998 + desiredGain * 0.002
        return (signal * currentGain).coerceIn(-0.99, 0.99)
      }

      suspend fun pushResampledSample(sample: Double, progress: Float) {
        val processed = conditionSample(sample)
        val clamped = (processed * 32767.0).toInt().coerceIn(-32768, 32767)
        outChunk[outChunkPos++] = (clamped and 0xFF).toByte()
        outChunk[outChunkPos++] = ((clamped shr 8) and 0xFF).toByte()
        totalOutSamples++
        if (outChunkPos >= safeChunkBytes) {
          onPcmChunk(outChunk, outChunkPos, progress, totalOutSamples.toDouble() / TARGET_SAMPLE_RATE.toDouble())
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
              val monoSamples = decodeMonoFloats(
                buffer = outBuffer,
                channelCount = channelCount,
                pcmEncoding = pcmEncoding,
                sampleRate = inputSampleRate,
                vocalIso = vocalIso
              )
              val ratio = inputSampleRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()

              if (ratio == 1.0) {
                for (sample in monoSamples) {
                  pushResampledSample(sample, progress)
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
                  pushResampledSample(interpolated, progress)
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
        onPcmChunk(outChunk, outChunkPos, 1f, totalOutSamples.toDouble() / TARGET_SAMPLE_RATE.toDouble())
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
    pcmEncoding: Int,
    sampleRate: Int,
    vocalIso: VocalIsolationState?
  ): DoubleArray {
    val channels = channelCount.coerceAtLeast(1)
    val ordered = buffer.slice().order(ByteOrder.LITTLE_ENDIAN)
    val isFloat = pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT
    val sampleCount = if (isFloat) ordered.remaining() / 4 else ordered.remaining() / 2
    val frameCount = sampleCount / channels
    val out = DoubleArray(frameCount)
    val useCenterIsolation = vocalIso != null && channels >= 2

    val attackAlpha = kotlin.math.exp(-1.0 / (sampleRate.coerceAtLeast(8000) * 0.008))
    val releaseAlpha = kotlin.math.exp(-1.0 / (sampleRate.coerceAtLeast(8000) * 0.090))

    for (f in 0 until frameCount) {
      if (!useCenterIsolation) {
        var sum = 0.0
        for (c in 0 until channels) {
          sum += if (isFloat) ordered.float.toDouble() else ordered.short.toDouble() / 32768.0
        }
        out[f] = (sum / channels).coerceIn(-1.0, 1.0)
      } else {
        // Stereo/surround Mid-Side vocal isolation: speech is predominantly centered
        // (mid / C channel) while stereo music & ambient beds live heavily in sides.
        val ch0 = if (isFloat) ordered.float.toDouble() else ordered.short.toDouble() / 32768.0
        val ch1 = if (isFloat) ordered.float.toDouble() else ordered.short.toDouble() / 32768.0
        var center = 0.5 * (ch0 + ch1)
        var sideEnergy = kotlin.math.abs(0.5 * (ch0 - ch1))
        if (channels >= 6) {
          // Standard 5.1 layout: FL(0), FR(1), C(2), LFE(3), SL(4), SR(5)
          val cSample = if (isFloat) ordered.float.toDouble() else ordered.short.toDouble() / 32768.0
          // Skip LFE(3) to strip bass rumble
          if (isFloat) ordered.float else ordered.short
          val sl = if (isFloat) ordered.float.toDouble() else ordered.short.toDouble() / 32768.0
          val sr = if (isFloat) ordered.float.toDouble() else ordered.short.toDouble() / 32768.0
          for (extra in 6 until channels) {
            if (isFloat) ordered.float else ordered.short
          }
          // Heavily favor dedicated center dialogue channel while folding surround into side energy
          center = cSample * 0.8 + center * 0.2
          sideEnergy += 0.5 * (kotlin.math.abs(sl) + kotlin.math.abs(sr))
        } else if (channels > 2) {
          for (extra in 2 until channels) {
            val s = if (isFloat) ordered.float.toDouble() else ordered.short.toDouble() / 32768.0
            sideEnergy += kotlin.math.abs(s) / (channels - 2)
          }
        }
        val midMag = kotlin.math.abs(center)
        vocalIso!!.envMid = if (midMag > vocalIso.envMid) {
          vocalIso.envMid * attackAlpha + midMag * (1.0 - attackAlpha)
        } else {
          vocalIso.envMid * releaseAlpha + midMag * (1.0 - releaseAlpha)
        }
        vocalIso.envSide = if (sideEnergy > vocalIso.envSide) {
          vocalIso.envSide * attackAlpha + sideEnergy * (1.0 - attackAlpha)
        } else {
          vocalIso.envSide * releaseAlpha + sideEnergy * (1.0 - releaseAlpha)
        }
        val ratio = vocalIso.envSide / (vocalIso.envMid + vocalIso.envSide + 1e-5)
        val mask = (1.0 - 0.86 * ratio * ratio).coerceIn(0.16, 1.0)
        vocalIso.gain = vocalIso.gain * 0.96 + mask * 0.04
        out[f] = (center * vocalIso.gain).coerceIn(-1.0, 1.0)
      }
    }
    return out
  }

  private class VocalIsolationState {
    var envMid: Double = 0.0
    var envSide: Double = 0.0
    var gain: Double = 1.0
  }

  private class BiquadFilter(
    private val b0: Double,
    private val b1: Double,
    private val b2: Double,
    private val a1: Double,
    private val a2: Double
  ) {
    private var z1 = 0.0
    private var z2 = 0.0

    fun process(x: Double): Double {
      val y = b0 * x + z1
      z1 = b1 * x - a1 * y + z2
      z2 = b2 * x - a2 * y
      return y
    }

    companion object {
      private const val BUTTERWORTH_Q = 0.70710678

      fun highPass(sampleRate: Double, cutoffHz: Double): BiquadFilter {
        val omega = 2.0 * Math.PI * cutoffHz / sampleRate
        val sinW = kotlin.math.sin(omega)
        val cosW = kotlin.math.cos(omega)
        val alpha = sinW / (2.0 * BUTTERWORTH_Q)
        val a0 = 1.0 + alpha
        val b0 = (1.0 + cosW) * 0.5 / a0
        val b1 = -(1.0 + cosW) / a0
        val a1 = -2.0 * cosW / a0
        val a2 = (1.0 - alpha) / a0
        return BiquadFilter(b0, b1, b0, a1, a2)
      }

      fun lowPass(sampleRate: Double, cutoffHz: Double): BiquadFilter {
        val omega = 2.0 * Math.PI * cutoffHz / sampleRate
        val sinW = kotlin.math.sin(omega)
        val cosW = kotlin.math.cos(omega)
        val alpha = sinW / (2.0 * BUTTERWORTH_Q)
        val a0 = 1.0 + alpha
        val b0 = (1.0 - cosW) * 0.5 / a0
        val b1 = (1.0 - cosW) / a0
        val a1 = -2.0 * cosW / a0
        val a2 = (1.0 - alpha) / a0
        return BiquadFilter(b0, b1, b0, a1, a2)
      }
    }
  }
}

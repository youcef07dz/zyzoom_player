package com.f2w.subframe.ui.player

import android.content.Context
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import com.f2w.subframe.data.model.VideoDecoderMode

@OptIn(UnstableApi::class)
fun buildDecoderRenderersFactory(
  context: Context,
  mode: VideoDecoderMode
): DefaultRenderersFactory {
  val codecSelector = MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
    val defaultCodecs = MediaCodecSelector.DEFAULT.getDecoderInfos(
      mimeType,
      requiresSecureDecoder,
      requiresTunnelingDecoder
    )
    if (!MimeTypes.isVideo(mimeType) || defaultCodecs.isEmpty()) {
      return@MediaCodecSelector defaultCodecs
    }

    val hardwareCodecs = defaultCodecs.filter { !isSoftwareVideoCodec(it) }
    val softwareCodecs = defaultCodecs.filter { isSoftwareVideoCodec(it) }

    when (mode) {
      VideoDecoderMode.AUTO -> hardwareCodecs + softwareCodecs
      VideoDecoderMode.HW -> hardwareCodecs
      VideoDecoderMode.SW -> softwareCodecs.ifEmpty { defaultCodecs }
    }
  }

  return DefaultRenderersFactory(context).apply {
    setExtensionRendererMode(
      if (mode == VideoDecoderMode.HW) {
        DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
      } else {
        DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
      }
    )
    setEnableDecoderFallback(mode != VideoDecoderMode.HW)
    setMediaCodecSelector(codecSelector)
  }
}

@OptIn(UnstableApi::class)
fun isSoftwareVideoCodecName(codecName: String): Boolean {
  val name = codecName.lowercase()
  return name.startsWith("omx.google.") ||
    name.startsWith("c2.android.") ||
    name.startsWith("omx.ffmpeg.") ||
    name.startsWith("c2.ffmpeg.") ||
    name.contains(".sw.") ||
    name.contains("software")
}

@OptIn(UnstableApi::class)
fun isSoftwareVideoCodec(info: MediaCodecInfo): Boolean {
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
    if (info.softwareOnly) return true
    if (info.hardwareAccelerated) return false
  }
  return isSoftwareVideoCodecName(info.name)
}

@OptIn(UnstableApi::class)
fun shortCodecLabel(codecName: String?): String {
  if (codecName.isNullOrBlank()) return ""
  return if (isSoftwareVideoCodecName(codecName)) "SW" else "HW"
}

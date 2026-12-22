package com.f2w.subframe.util

import java.util.Locale

object Formatters {
  fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSeconds = ms / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
      String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
      String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
  }

  fun formatDelta(deltaMs: Long): String {
    val sign = if (deltaMs >= 0) "+" else "-"
    val absMs = kotlin.math.abs(deltaMs)
    return "$sign${formatDuration(absMs)}"
  }

  fun formatSyncOffset(offsetMs: Long): String {
    return when {
      offsetMs == 0L -> "0 ms"
      offsetMs > 0L -> "+$offsetMs ms"
      else -> "$offsetMs ms"
    }
  }

  fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
      gb >= 1.0 -> String.format(Locale.US, "%.1f GB", gb)
      mb >= 1.0 -> String.format(Locale.US, "%.0f MB", mb)
      kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
      else -> "$bytes B"
    }
  }

  fun formatSpeed(speed: Float): String {
    return if (speed % 1f == 0f) {
      "${speed.toInt()}.0×"
    } else {
      String.format(Locale.US, "%.2f×", speed).replace("0×", "×")
    }
  }

  fun sanitizeSrtFileName(videoTitle: String, languageCode: String = "en"): String {
    val base = videoTitle
      .substringBeforeLast('.')
      .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
      .trim()
      .ifEmpty { "subtitles" }
    return "$base.$languageCode.srt"
  }
}

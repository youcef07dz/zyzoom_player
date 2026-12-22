package com.f2w.subframe.data.subtitle

import com.f2w.subframe.data.model.TimedCue
import java.util.Locale

object SrtCodec {
  private val TIME_RANGE_REGEX = Regex(
    """(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})"""
  )
  private val HTML_TAG_REGEX = Regex("<[^>]+>")

  fun formatSrt(cues: List<TimedCue>, offsetMs: Long = 0L): String {
    if (cues.isEmpty()) return ""
    val sb = StringBuilder(cues.size * 80)
    cues.forEachIndexed { idx, cue ->
      val start = (cue.startMs + offsetMs).coerceAtLeast(0L)
      val end = (cue.endMs + offsetMs).coerceAtLeast(start + 200L)
      sb.append(idx + 1).append('\n')
      sb.append(formatTimestamp(start))
        .append(" --> ")
        .append(formatTimestamp(end))
        .append('\n')
      sb.append(cue.text.trim()).append("\n\n")
    }
    return sb.toString()
  }

  fun formatTimestamp(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val hours = safe / 3_600_000L
    val minutes = (safe % 3_600_000L) / 60_000L
    val seconds = (safe % 60_000L) / 1_000L
    val millis = safe % 1_000L
    return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
  }

  fun parseSrt(rawContent: String): List<TimedCue> {
    val normalized = rawContent
      .removePrefix("\uFEFF")
      .replace("\r\n", "\n")
      .replace('\r', '\n')
    val blocks = normalized.split(Regex("\n{2,}"))
    val result = mutableListOf<TimedCue>()
    var nextIndex = 0
    for (block in blocks) {
      val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
      if (lines.isEmpty()) continue
      val timeLineIdx = lines.indexOfFirst { TIME_RANGE_REGEX.containsMatchIn(it) }
      if (timeLineIdx == -1) continue
      val match = TIME_RANGE_REGEX.find(lines[timeLineIdx]) ?: continue
      val startMs = parseTime(
        match.groupValues[1], match.groupValues[2], match.groupValues[3], match.groupValues[4]
      )
      val endMs = parseTime(
        match.groupValues[5], match.groupValues[6], match.groupValues[7], match.groupValues[8]
      )
      val textLines = lines.drop(timeLineIdx + 1)
        .map { it.replace(HTML_TAG_REGEX, "").trim() }
        .filter { it.isNotEmpty() }
      if (textLines.isEmpty()) continue
      val safeEnd = if (endMs > startMs) endMs else startMs + 1_200L
      result.add(
        TimedCue(
          index = nextIndex++,
          startMs = startMs,
          endMs = safeEnd,
          text = textLines.joinToString("\n")
        )
      )
    }
    return result
  }

  private fun parseTime(h: String, m: String, s: String, ms: String): Long {
    val hours = h.toLongOrNull() ?: 0L
    val minutes = m.toLongOrNull() ?: 0L
    val seconds = s.toLongOrNull() ?: 0L
    val millisStr = ms.padEnd(3, '0').take(3)
    val millis = millisStr.toLongOrNull() ?: 0L
    return hours * 3_600_000L + minutes * 60_000L + seconds * 1_000L + millis
  }
}

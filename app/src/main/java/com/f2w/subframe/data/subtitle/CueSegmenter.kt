package com.f2w.subframe.data.subtitle

import com.f2w.subframe.data.model.TimedCue
import com.f2w.subframe.data.model.WordToken
import org.json.JSONObject

object CueSegmenter {
  private const val MAX_LINE_CHARS = 42
  private const val MAX_CUE_CHARS = 80
  private const val MAX_CUE_DURATION_SEC = 4.4
  private const val PAUSE_BREAK_SEC = 0.55
  private const val MIN_CUE_DURATION_MS = 850L

  fun parseVoskWords(jsonString: String): List<WordToken> {
    if (jsonString.isBlank()) return emptyList()
    return runCatching {
      val root = JSONObject(jsonString)
      val arr = root.optJSONArray("result") ?: return emptyList()
      buildList(arr.length()) {
        for (i in 0 until arr.length()) {
          val item = arr.optJSONObject(i) ?: continue
          val word = item.optString("word").trim()
          if (word.isEmpty()) continue
          val start = item.optDouble("start", -1.0)
          val end = item.optDouble("end", -1.0)
          val conf = item.optDouble("conf", 1.0)
          if (start >= 0.0 && end >= start) {
            add(WordToken(word = word, startSec = start, endSec = end, confidence = conf))
          }
        }
      }
    }.getOrDefault(emptyList())
  }

  fun parseSegmentText(jsonString: String): String {
    if (jsonString.isBlank()) return ""
    return runCatching {
      JSONObject(jsonString).optString("text", "").trim()
    }.getOrDefault("")
  }

  fun parsePartialText(jsonString: String): String {
    if (jsonString.isBlank()) return ""
    return runCatching {
      JSONObject(jsonString).optString("partial", "").trim()
    }.getOrDefault("")
  }

  fun segmentTextChunksIntoCues(segments: List<Triple<Long, Long, String>>): List<TimedCue> {
    if (segments.isEmpty()) return emptyList()
    val cues = mutableListOf<TimedCue>()
    for ((rawStartMs, rawEndMs, rawText) in segments) {
      val words = rawText.split(Regex("\\s+")).filter { it.isNotBlank() }.map { formatWord(it) }
      if (words.isEmpty()) continue
      val safeStart = rawStartMs.coerceAtLeast(0L)
      val safeEnd = rawEndMs.coerceAtLeast(safeStart + MIN_CUE_DURATION_MS)
      val totalDur = (safeEnd - safeStart).coerceAtLeast(MIN_CUE_DURATION_MS)
      val chunks = mutableListOf<List<String>>()
      val bucket = mutableListOf<String>()
      var bucketChars = 0
      for (w in words) {
        val next = bucketChars + (if (bucket.isEmpty()) 0 else 1) + w.length
        if (bucket.isNotEmpty() && next > MAX_CUE_CHARS) {
          chunks.add(bucket.toList())
          bucket.clear()
          bucketChars = 0
        }
        bucket.add(w)
        bucketChars += (if (bucket.size == 1) 0 else 1) + w.length
      }
      if (bucket.isNotEmpty()) chunks.add(bucket.toList())

      val totalWords = words.size.coerceAtLeast(1)
      var cursorMs = safeStart
      chunks.forEachIndexed { idx, chunkWords ->
        val shareMs = if (idx == chunks.lastIndex) {
          safeEnd - cursorMs
        } else {
          ((chunkWords.size.toDouble() / totalWords) * totalDur).toLong().coerceAtLeast(650L)
        }
        val cueEnd = (cursorMs + shareMs).coerceAtMost(safeEnd).coerceAtLeast(cursorMs + 250L)
        val wrapped = wrapTwoLines(chunkWords)
        val capitalized = wrapped.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        cues.add(
          TimedCue(
            index = cues.size,
            startMs = cursorMs,
            endMs = cueEnd,
            text = capitalized
          )
        )
        cursorMs = cueEnd
      }
    }
    return clampCueOverlaps(cues)
  }

  fun segmentWordsIntoCues(words: List<WordToken>): List<TimedCue> {
    if (words.isEmpty()) return emptyList()
    val cues = mutableListOf<TimedCue>()
    val current = mutableListOf<WordToken>()
    var currentChars = 0

    fun flush() {
      if (current.isEmpty()) return
      val startMs = (current.first().startSec * 1000.0).toLong().coerceAtLeast(0L)
      val rawEndMs = (current.last().endSec * 1000.0).toLong()
      val endMs = rawEndMs.coerceAtLeast(startMs + MIN_CUE_DURATION_MS)
      val wrapped = wrapTwoLines(current.map { formatWord(it.word) })
      val capitalized = wrapped.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
      cues.add(
        TimedCue(
          index = cues.size,
          startMs = startMs,
          endMs = endMs,
          text = capitalized
        )
      )
      current.clear()
      currentChars = 0
    }

    for (word in words) {
      if (current.isNotEmpty()) {
        val gapSec = word.startSec - current.last().endSec
        val durationSec = word.endSec - current.first().startSec
        val nextChars = currentChars + 1 + word.word.length
        if (gapSec >= PAUSE_BREAK_SEC || durationSec >= MAX_CUE_DURATION_SEC || nextChars > MAX_CUE_CHARS) {
          flush()
        }
      }
      current.add(word)
      currentChars += (if (current.size == 1) 0 else 1) + word.word.length
    }
    flush()

    return clampCueOverlaps(cues)
  }

  private fun clampCueOverlaps(cues: List<TimedCue>): List<TimedCue> {
    return cues.mapIndexed { idx, cue ->
      if (idx + 1 < cues.size && cue.endMs > cues[idx + 1].startMs) {
        val clampedEnd = (cues[idx + 1].startMs - 40L).coerceAtLeast(cue.startMs + 250L)
        cue.copy(endMs = clampedEnd)
      } else {
        cue
      }
    }
  }

  private fun formatWord(raw: String): String {
    return when (raw) {
      "i" -> "I"
      "i'm" -> "I'm"
      "i've" -> "I've"
      "i'll" -> "I'll"
      "i'd" -> "I'd"
      else -> raw
    }
  }

  private fun wrapTwoLines(words: List<String>): String {
    val full = words.joinToString(" ")
    if (full.length <= MAX_LINE_CHARS || words.size <= 2) return full

    val targetMid = full.length / 2
    var bestSplit = 1
    var bestDiff = Int.MAX_VALUE
    var runningLen = 0
    for (i in 0 until words.size - 1) {
      runningLen += words[i].length + (if (i > 0) 1 else 0)
      val diff = kotlin.math.abs(runningLen - targetMid)
      if (diff < bestDiff) {
        bestDiff = diff
        bestSplit = i + 1
      }
    }
    val line1 = words.take(bestSplit).joinToString(" ")
    val line2 = words.drop(bestSplit).joinToString(" ")
    return "$line1\n$line2"
  }
}

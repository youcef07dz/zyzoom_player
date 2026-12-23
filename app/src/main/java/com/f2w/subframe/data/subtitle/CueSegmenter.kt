package com.f2w.subframe.data.subtitle

import com.f2w.subframe.data.model.TimedCue
import com.f2w.subframe.data.model.WordToken
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

object CueSegmenter {
  private const val MAX_LINE_CHARS = 42
  private const val MAX_CUE_DURATION_SEC = 7.0
  private const val MIN_CUE_DURATION_SEC = 1.0
  private const val MAX_CPS = 20.0
  private const val LONG_PAUSE_SEC = 1.0
  private const val TARGET_CUE_CHARS = 55.0
  private const val TARGET_CHAR_SPREAD = 20.0
  private const val DP_LOOKBACK_WORDS = 30
  private const val INTERNAL_PAUSE_THRESHOLD_SEC = 0.3
  private const val MIN_CUE_FALLBACK_MS = 250L
  private const val OVERLAP_GUARD_MS = 40L

  private val LINE_BREAK_PUNCTUATION = setOf('.', ',', '?', '!', ';', ':')
  private val SENTENCE_END_PUNCTUATION = setOf('.', '?', '!')
  private val CLAUSE_PUNCTUATION = setOf(',', ';', ':')
  private val BREAK_BEFORE_WORDS = setOf("and", "but", "or", "because", "so")
  private val WHITESPACE_REGEX = Regex("\\s+")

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

  /**
   * Segments Fast-mode text chunks by distributing word timings proportionally by character
   * length inside each chunk and running the same optimal DP subtitle segmenter & wrapper.
   */
  fun segmentTextChunksIntoCues(segments: List<Triple<Long, Long, String>>): List<TimedCue> {
    if (segments.isEmpty()) return emptyList()
    val cues = mutableListOf<TimedCue>()
    for ((rawStartMs, rawEndMs, rawText) in segments) {
      val rawWords = rawText.trim().split(WHITESPACE_REGEX).filter { it.isNotBlank() }
      if (rawWords.isEmpty()) continue
      val safeStartSec = rawStartMs.coerceAtLeast(0L) / 1000.0
      val safeEndSec = max(rawEndMs / 1000.0, safeStartSec + MIN_CUE_DURATION_SEC)
      val totalDurSec = safeEndSec - safeStartSec
      val totalWeight = rawWords.sumOf { it.length.coerceAtLeast(1) }.toDouble().coerceAtLeast(1.0)

      var cursorSec = safeStartSec
      val syntheticWords = ArrayList<WordToken>(rawWords.size)
      for (i in rawWords.indices) {
        val w = formatWord(rawWords[i])
        val shareSec = if (i == rawWords.lastIndex) {
          (safeEndSec - cursorSec).coerceAtLeast(0.05)
        } else {
          totalDurSec * (w.length.coerceAtLeast(1) / totalWeight)
        }
        val endSec = (cursorSec + shareSec).coerceAtMost(safeEndSec).coerceAtLeast(cursorSec)
        syntheticWords.add(WordToken(word = w, startSec = cursorSec, endSec = endSec, confidence = 1.0))
        cursorSec = endSec
      }

      val blocks = splitBlock(syntheticWords)
      cues.addAll(buildCuesFromSegments(blocks, startIndex = cues.size))
    }
    return clampCueOverlaps(cues)
  }

  /**
   * Optimal subtitle segmentation using dynamic programming over Vosk word timings:
   * splits hard at pauses > 1.0s, balances line lengths up to 42 chars (2 lines max),
   * favors ~55-char cues, rewards pause/punctuation boundaries, limits CPS to <= 20,
   * and extends short cues up to 1.0s without overlapping the next cue.
   */
  fun segmentWordsIntoCues(words: List<WordToken>): List<TimedCue> {
    if (words.isEmpty()) return emptyList()
    val formatted = words.map { it.copy(word = formatWord(it.word)) }
    val allSegments = mutableListOf<List<WordToken>>()

    var blockStart = 0
    for (i in 1..formatted.size) {
      val atEnd = i == formatted.size
      val hasLongPause = !atEnd && (formatted[i].startSec - formatted[i - 1].endSec > LONG_PAUSE_SEC)
      if (atEnd || hasLongPause) {
        allSegments.addAll(splitBlock(formatted.subList(blockStart, i)))
        blockStart = i
      }
    }

    val cues = buildCuesFromSegments(allSegments, startIndex = 0)
    return clampCueOverlaps(cues)
  }

  /**
   * Wraps any subtitle text (generated, imported, or translated) into at most two
   * balanced lines of up to 42 characters, preferring breaks after punctuation or
   * before common conjunctions.
   */
  fun wrapSubtitleText(text: String): String {
    val normalized = text.trim().split(WHITESPACE_REGEX).filter { it.isNotBlank() }.joinToString(" ")
    if (normalized.isEmpty()) return ""
    return wrapTwoLinesOrNull(normalized) ?: balancedFallbackWrap(normalized)
  }

  private fun buildCuesFromSegments(
    segments: List<List<WordToken>>,
    startIndex: Int
  ): List<TimedCue> {
    if (segments.isEmpty()) return emptyList()
    val out = ArrayList<TimedCue>(segments.size)
    for (i in segments.indices) {
      val seg = segments[i]
      if (seg.isEmpty()) continue
      val startSec = seg.first().startSec.coerceAtLeast(0.0)
      val endSec = seg.last().endSec.coerceAtLeast(startSec)

      var endMinSec = max(endSec, startSec + MIN_CUE_DURATION_SEC)
      if (i + 1 < segments.size && segments[i + 1].isNotEmpty()) {
        val nextStartSec = segments[i + 1].first().startSec.coerceAtLeast(0.0)
        endMinSec = min(endMinSec, max(endSec, nextStartSec))
      }

      val startMs = (startSec * 1000.0).roundToLong().coerceAtLeast(0L)
      val endMs = (endMinSec * 1000.0).roundToLong().coerceAtLeast(startMs + MIN_CUE_FALLBACK_MS)
      val joined = seg.joinToString(" ") { it.word }
      val wrapped = wrapTwoLinesOrNull(joined) ?: balancedFallbackWrap(joined)
      val polished = polishCapitalization(wrapped)

      out.add(
        TimedCue(
          index = startIndex + out.size,
          startMs = startMs,
          endMs = endMs,
          text = polished
        )
      )
    }
    return out
  }

  private fun splitBlock(words: List<WordToken>): List<List<WordToken>> {
    val n = words.size
    if (n == 0) return emptyList()
    if (n == 1) return listOf(words)

    val bestCost = DoubleArray(n + 1) { Double.POSITIVE_INFINITY }
    val bestPrev = IntArray(n + 1)
    bestCost[0] = 0.0

    for (i in 1..n) {
      val nextWord = if (i < n) words[i] else null
      val minJ = max(0, i - DP_LOOKBACK_WORDS)
      for (j in (i - 1) downTo minJ) {
        val prevCost = bestCost[j]
        if (!prevCost.isFinite()) continue
        val segCost = segmentCost(words, j, i, nextWord)
        if (!segCost.isFinite()) continue
        val total = prevCost + segCost
        if (total < bestCost[i]) {
          bestCost[i] = total
          bestPrev[i] = j
        }
      }
      // Guarantee forward progress even if an unexpected timestamp anomaly occurs
      if (!bestCost[i].isFinite()) {
        bestCost[i] = bestCost[i - 1]
        bestPrev[i] = i - 1
      }
    }

    val segments = mutableListOf<List<WordToken>>()
    var cursor = n
    while (cursor > 0) {
      val prev = bestPrev[cursor].coerceIn(0, cursor - 1)
      segments.add(words.subList(prev, cursor))
      cursor = prev
    }
    segments.reverse()
    return segments
  }

  private fun segmentCost(
    words: List<WordToken>,
    fromIdx: Int,
    toIdx: Int,
    nextWord: WordToken?
  ): Double {
    val segSize = toIdx - fromIdx
    val startSec = words[fromIdx].startSec
    val endSec = words[toIdx - 1].endSec
    val durSec = (endSec - startSec).coerceAtLeast(0.0)

    var textLen = segSize - 1
    for (k in fromIdx until toIdx) {
      textLen += words[k].word.length
    }

    if (segSize > 1) {
      if (durSec > MAX_CUE_DURATION_SEC) return Double.POSITIVE_INFINITY
      if (textLen > MAX_LINE_CHARS * 2 + 1) return Double.POSITIVE_INFINITY
      val joined = buildString(textLen) {
        for (k in fromIdx until toIdx) {
          if (k > fromIdx) append(' ')
          append(words[k].word)
        }
      }
      if (wrapTwoLinesOrNull(joined) == null) return Double.POSITIVE_INFINITY
    }

    var cost = ((textLen - TARGET_CUE_CHARS) / TARGET_CHAR_SPREAD).pow(2)
    if (segSize < 3) {
      cost += 5.0
    }

    var shownSec = max(durSec, MIN_CUE_DURATION_SEC)
    if (nextWord != null) {
      val gapSec = max(0.0, nextWord.startSec - endSec)
      shownSec = max(durSec, min(MIN_CUE_DURATION_SEC, durSec + gapSec))
      cost -= min(gapSec, 1.0) * 6.0

      val lastChar = words[toIdx - 1].word.lastOrNull()
      if (lastChar != null && lastChar in SENTENCE_END_PUNCTUATION) {
        cost -= 3.0
        if (gapSec >= INTERNAL_PAUSE_THRESHOLD_SEC) {
          cost -= 3.0
        }
      } else if (lastChar != null && lastChar in CLAUSE_PUNCTUATION) {
        cost -= 1.0
      }
    }

    val cps = textLen / max(shownSec, 0.1)
    if (cps > MAX_CPS) {
      cost += (cps - MAX_CPS) * 0.5
    }

    for (k in fromIdx until toIdx - 1) {
      val a = words[k]
      val b = words[k + 1]
      val internalGap = b.startSec - a.endSec
      if (internalGap > INTERNAL_PAUSE_THRESHOLD_SEC) {
        cost += (internalGap - INTERNAL_PAUSE_THRESHOLD_SEC) * 8.0
      }
      val lastChar = a.word.lastOrNull()
      if (lastChar != null && lastChar in SENTENCE_END_PUNCTUATION) {
        cost += 2.0
      }
    }

    return cost
  }

  /**
   * Returns a 1-line or balanced 2-line string where each line is <= 42 characters,
   * or null if no valid 2-line fit exists.
   */
  private fun wrapTwoLinesOrNull(text: String): String? {
    if (text.length <= MAX_LINE_CHARS) return text
    val parts = text.split(' ').filter { it.isNotEmpty() }
    if (parts.size < 2) return null

    // Prefix lengths avoid O(n^2) string joining inside the DP loop
    val wordLengths = IntArray(parts.size) { parts[it].length }
    var prefixLen = 0
    val totalLen = text.length

    var bestSplit = -1
    var bestScore = Int.MAX_VALUE

    for (i in 1 until parts.size) {
      prefixLen += wordLengths[i - 1] + (if (i > 1) 1 else 0)
      val suffixLen = totalLen - prefixLen - 1
      if (prefixLen <= MAX_LINE_CHARS && suffixLen <= MAX_LINE_CHARS) {
        var score = abs(prefixLen - suffixLen)
        val prevLastChar = parts[i - 1].lastOrNull()
        if (prevLastChar != null && prevLastChar in LINE_BREAK_PUNCTUATION) {
          score -= 10
        }
        if (parts[i].lowercase() in BREAK_BEFORE_WORDS) {
          score -= 6
        }
        if (score < bestScore) {
          bestScore = score
          bestSplit = i
        }
      }
    }

    if (bestSplit == -1) return null
    val line1 = parts.subList(0, bestSplit).joinToString(" ")
    val line2 = parts.subList(bestSplit, parts.size).joinToString(" ")
    return "$line1\n$line2"
  }

  private fun balancedFallbackWrap(text: String): String {
    if (text.length <= MAX_LINE_CHARS) return text
    val parts = text.split(' ').filter { it.isNotEmpty() }
    if (parts.size < 2) return text
    val targetMid = text.length / 2
    var bestSplit = 1
    var bestDiff = Int.MAX_VALUE
    var runningLen = 0
    for (i in 0 until parts.size - 1) {
      runningLen += parts[i].length + (if (i > 0) 1 else 0)
      val diff = abs(runningLen - targetMid)
      if (diff < bestDiff) {
        bestDiff = diff
        bestSplit = i + 1
      }
    }
    return parts.subList(0, bestSplit).joinToString(" ") + "\n" +
      parts.subList(bestSplit, parts.size).joinToString(" ")
  }

  private fun clampCueOverlaps(cues: List<TimedCue>): List<TimedCue> {
    if (cues.size <= 1) return cues
    return cues.mapIndexed { idx, cue ->
      if (idx + 1 < cues.size && cue.endMs > cues[idx + 1].startMs) {
        val clampedEnd = (cues[idx + 1].startMs - OVERLAP_GUARD_MS).coerceAtLeast(cue.startMs + MIN_CUE_FALLBACK_MS)
        cue.copy(endMs = clampedEnd)
      } else {
        cue
      }
    }
  }

  private fun formatWord(raw: String): String {
    return when (raw.lowercase()) {
      "i" -> "I"
      "i'm" -> "I'm"
      "i've" -> "I've"
      "i'll" -> "I'll"
      "i'd" -> "I'd"
      else -> raw
    }
  }

  private fun polishCapitalization(text: String): String {
    if (text.isEmpty()) return text
    val sb = StringBuilder(text.length)
    var capitalizeNext = true
    for (ch in text) {
      if (capitalizeNext && ch.isLetter()) {
        sb.append(if (ch.isLowerCase()) ch.titlecase() else ch)
        capitalizeNext = false
      } else {
        sb.append(ch)
        if (ch in SENTENCE_END_PUNCTUATION) {
          capitalizeNext = true
        }
      }
    }
    return sb.toString()
  }
}

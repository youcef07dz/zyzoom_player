package com.f2w.subframe.data.repository

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.f2w.subframe.data.db.SubtitleCueEntity
import com.f2w.subframe.data.db.SubtitleDao
import com.f2w.subframe.data.db.SubtitleTrackEntity
import com.f2w.subframe.data.db.VideoMetaDao
import com.f2w.subframe.data.db.VideoTrackCountRow
import com.f2w.subframe.data.model.SubtitleTrackOverview
import com.f2w.subframe.data.model.TimedCue
import com.f2w.subframe.data.subtitle.SrtCodec
import com.f2w.subframe.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

class SubtitleRepository(
  private val context: Context,
  private val subtitleDao: SubtitleDao,
  private val videoMetaDao: VideoMetaDao
) {
  val allTrackOverviews: Flow<List<SubtitleTrackOverview>> = combine(
    subtitleDao.observeAllTracks(),
    videoMetaDao.observeAll()
  ) { tracks, videos ->
    val videoMap = videos.associateBy { it.uri }
    tracks.map { track ->
      val video = videoMap[track.videoUri]
      SubtitleTrackOverview(
        trackId = track.id,
        videoUri = track.videoUri,
        videoTitle = video?.title ?: track.videoUri.substringAfterLast('/'),
        videoDurationMs = video?.durationMs ?: 0L,
        label = track.label,
        languageCode = track.languageCode,
        source = track.source,
        cueCount = track.cueCount,
        createdAtMs = track.createdAtMs,
        sampleText = track.sampleText
      )
    }
  }

  val trackCountsByVideo: Flow<Map<String, Int>> = subtitleDao.observeTrackCountsByVideo()
    .map { rows: List<VideoTrackCountRow> -> rows.associate { it.videoUri to it.count } }

  fun observeTracksForVideo(videoUri: String): Flow<List<SubtitleTrackEntity>> =
    subtitleDao.observeTracksForVideo(videoUri)

  fun observeCues(trackId: Long): Flow<List<TimedCue>> =
    subtitleDao.observeCues(trackId).map { list ->
      list.map { TimedCue(index = it.cueIndex, startMs = it.startMs, endMs = it.endMs, text = it.text) }
    }

  suspend fun saveGeneratedTrack(
    videoUri: String,
    label: String,
    languageCode: String,
    source: String,
    cues: List<SubtitleCueEntity>,
    sampleText: String,
    replaceSameSource: Boolean
  ): Long = withContext(Dispatchers.IO) {
    subtitleDao.replaceGeneratedTrack(
      videoUri = videoUri,
      label = label,
      languageCode = languageCode,
      source = source,
      cues = cues,
      sampleText = sampleText,
      replaceSameSource = replaceSameSource
    )
  }

  suspend fun importSrtFromUri(
    videoUri: String,
    srtUri: Uri,
    displayLabel: String,
    languageCodeOverride: String? = null
  ): Result<Long> =
    withContext(Dispatchers.IO) {
      runCatching {
        val rawText = context.contentResolver.openInputStream(srtUri)?.use { stream ->
          stream.bufferedReader(Charsets.UTF_8).readText()
        } ?: error("Unable to read selected subtitle file.")
        val cues = SrtCodec.parseSrt(rawText)
        if (cues.isEmpty()) error("No valid subtitle cues found in this file.")
        val entities = cues.map {
          SubtitleCueEntity(
            trackId = 0L,
            cueIndex = it.index,
            startMs = it.startMs,
            endMs = it.endMs,
            text = it.text
          )
        }
        val sampleText = cues.take(2).joinToString(" ") { it.text.replace('\n', ' ') }.take(120)
        val langCode = languageCodeOverride ?: detectLanguageFromFileName(displayLabel)
        val trackId = subtitleDao.replaceGeneratedTrack(
          videoUri = videoUri,
          label = displayLabel.removeSuffix(".srt").ifBlank { "Imported SRT" },
          languageCode = langCode,
          source = SubtitleTrackEntity.SOURCE_IMPORTED_SRT,
          cues = entities,
          sampleText = sampleText,
          replaceSameSource = false
        )
        videoMetaDao.setActiveSubtitleTrack(videoUri, trackId)
        trackId
      }
    }

  /**
   * Scans the video's parent directory for matching `<videoName>.srt` or `<videoName>.<lang>.srt`
   * files and imports the best match automatically if it hasn't been imported yet.
   */
  suspend fun autoLoadMatchingSrt(videoUri: String, videoTitle: String): Result<String?> =
    withContext(Dispatchers.IO) {
      runCatching {
        val baseName = videoTitle.substringBeforeLast('.').trim()
        if (baseName.isBlank()) return@runCatching null

        val existingLabels = subtitleDao.getTracksForVideoOnce(videoUri)
          .map { it.label.lowercase() }
          .toSet()

        val candidate = findMatchingSiblingSrt(Uri.parse(videoUri), baseName)
          ?: return@runCatching null

        val labelLower = candidate.second.removeSuffix(".srt").lowercase()
        if (existingLabels.contains(labelLower)) {
          return@runCatching null
        }

        val langCode = detectLanguageFromFileName(candidate.second)
        importSrtFromUri(videoUri, candidate.first, candidate.second, langCode).getOrThrow()
        candidate.second
      }
    }

  private fun findMatchingSiblingSrt(videoUri: Uri, baseName: String): Pair<Uri, String>? {
    val baseLower = baseName.lowercase()

    if (videoUri.scheme == "file") {
      val videoFile = videoUri.path?.let { File(it) } ?: return null
      val dir = videoFile.parentFile ?: return null
      val files = dir.listFiles()?.filter { it.isFile && it.name.lowercase().endsWith(".srt") }
        ?: return null
      val exact = files.firstOrNull { it.name.lowercase() == "$baseLower.srt" }
        ?: files.firstOrNull {
          val lower = it.name.lowercase()
          lower.startsWith("$baseLower.") && lower.endsWith(".srt")
        }
      return exact?.let { Uri.fromFile(it) to it.name }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
      videoUri.scheme == "content" &&
      videoUri.authority == "media"
    ) {
      val relPath = runCatching {
        context.contentResolver.query(
          videoUri,
          arrayOf(MediaStore.MediaColumns.RELATIVE_PATH),
          null,
          null,
          null
        )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
      }.getOrNull() ?: return null

      val filesUri = MediaStore.Files.getContentUri("external")
      val projection = arrayOf(
        MediaStore.MediaColumns._ID,
        MediaStore.MediaColumns.DISPLAY_NAME
      )
      val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"
      val args = arrayOf(relPath, "$baseName%.srt")

      val matches = mutableListOf<Pair<Uri, String>>()
      runCatching {
        context.contentResolver.query(filesUri, projection, selection, args, null)?.use { cursor ->
          val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
          val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
          while (cursor.moveToNext()) {
            val name = cursor.getString(nameCol) ?: continue
            val lower = name.lowercase()
            if (lower == "$baseLower.srt" || (lower.startsWith("$baseLower.") && lower.endsWith(".srt"))) {
              val uri = ContentUris.withAppendedId(filesUri, cursor.getLong(idCol))
              matches.add(uri to name)
            }
          }
        }
      }
      return matches.firstOrNull { it.second.lowercase() == "$baseLower.srt" } ?: matches.firstOrNull()
    }

    return null
  }

  private fun detectLanguageFromFileName(fileName: String): String {
    val withoutExt = fileName.removeSuffix(".srt").removeSuffix(".SRT")
    val suffix = withoutExt.substringAfterLast('.', "").lowercase()
    return when (suffix) {
      "ar", "ara", "arabic" -> "ar"
      "en", "eng", "english" -> "en"
      "fr", "fra", "fre", "french" -> "fr"
      "es", "spa", "spanish" -> "es"
      "de", "deu", "ger", "german" -> "de"
      "it", "ita", "italian" -> "it"
      "pt", "por", "portuguese" -> "pt"
      "ru", "rus", "russian" -> "ru"
      "tr", "tur", "turkish" -> "tr"
      "hi", "hin", "hindi" -> "hi"
      "zh", "chi", "zho", "chinese" -> "zh"
      "ja", "jpn", "japanese" -> "ja"
      "ko", "kor", "korean" -> "ko"
      "fa", "per", "fas", "persian" -> "fa"
      "nl", "nld", "dut", "dutch" -> "nl"
      "uk", "ukr", "ukrainian" -> "uk"
      else -> "en"
    }
  }

  suspend fun deleteTrack(trackId: Long, videoUri: String) = withContext(Dispatchers.IO) {
    val meta = videoMetaDao.getByUri(videoUri)
    subtitleDao.deleteTrackById(trackId)
    if (meta?.activeSubtitleTrackId == trackId) {
      videoMetaDao.setActiveSubtitleTrack(videoUri, null)
    }
  }

  suspend fun buildSrtString(trackId: Long, offsetMs: Long): Pair<String, String> =
    withContext(Dispatchers.IO) {
      val track = subtitleDao.getTrackById(trackId) ?: error("Subtitle track not found.")
      val video = videoMetaDao.getByUri(track.videoUri)
      val cues = subtitleDao.getCues(trackId).map {
        TimedCue(index = it.cueIndex, startMs = it.startMs, endMs = it.endMs, text = it.text)
      }
      val srtText = SrtCodec.formatSrt(cues, offsetMs)
      val fileName = Formatters.sanitizeSrtFileName(video?.title ?: track.label, track.languageCode)
      fileName to srtText
    }

  suspend fun writeSrtToUri(trackId: Long, targetUri: Uri, offsetMs: Long): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val (fileName, content) = buildSrtString(trackId, offsetMs)
        context.contentResolver.openOutputStream(targetUri, "wt")?.use { out ->
          out.write(content.toByteArray(Charsets.UTF_8))
          out.flush()
        } ?: error("Could not open destination file for writing.")
        fileName
      }
    }

  suspend fun createShareIntent(trackId: Long, offsetMs: Long): Result<Intent> =
    withContext(Dispatchers.IO) {
      runCatching {
        val (fileName, content) = buildSrtString(trackId, offsetMs)
        val dir = File(context.cacheDir, "subtitles").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeText(content, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        Intent(Intent.ACTION_SEND).apply {
          type = "application/x-subrip"
          putExtra(Intent.EXTRA_STREAM, uri)
          putExtra(Intent.EXTRA_SUBJECT, fileName)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
      }
    }
}

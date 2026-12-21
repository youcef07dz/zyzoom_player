package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.db.SubtitleCueEntity
import com.example.data.db.SubtitleDao
import com.example.data.db.SubtitleTrackEntity
import com.example.data.db.VideoMetaDao
import com.example.data.db.VideoTrackCountRow
import com.example.data.model.SubtitleTrackOverview
import com.example.data.model.TimedCue
import com.example.data.subtitle.SrtCodec
import com.example.util.Formatters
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

  suspend fun importSrtFromUri(videoUri: String, srtUri: Uri, displayLabel: String): Result<Long> =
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
        val trackId = subtitleDao.replaceGeneratedTrack(
          videoUri = videoUri,
          label = displayLabel.removeSuffix(".srt").ifBlank { "Imported SRT" },
          languageCode = "en",
          source = SubtitleTrackEntity.SOURCE_IMPORTED_SRT,
          cues = entities,
          sampleText = sampleText,
          replaceSameSource = false
        )
        videoMetaDao.setActiveSubtitleTrack(videoUri, trackId)
        trackId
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

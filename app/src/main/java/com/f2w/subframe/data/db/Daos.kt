package com.f2w.subframe.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface LinkedFolderDao {
  @Query("SELECT * FROM linked_folders ORDER BY displayName COLLATE NOCASE ASC")
  fun observeAll(): Flow<List<LinkedFolderEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(folder: LinkedFolderEntity)

  @Query("DELETE FROM linked_folders WHERE treeUri = :treeUri")
  suspend fun delete(treeUri: String)
}

@Dao
interface VideoMetaDao {
  @Query("SELECT * FROM video_meta WHERE lastPlayedMs > 0 ORDER BY lastPlayedMs DESC LIMIT 40")
  fun observeRecent(): Flow<List<VideoMetaEntity>>

  @Query("SELECT * FROM video_meta")
  fun observeAll(): Flow<List<VideoMetaEntity>>

  @Query("SELECT * FROM video_meta WHERE parentFolderUri LIKE :prefix")
  fun observeByParentPrefix(prefix: String): Flow<List<VideoMetaEntity>>

  @Query("SELECT * FROM video_meta WHERE parentFolderUri LIKE :prefix")
  suspend fun getByParentPrefix(prefix: String): List<VideoMetaEntity>

  @Query("SELECT * FROM video_meta WHERE uri = :uri LIMIT 1")
  suspend fun getByUri(uri: String): VideoMetaEntity?

  @Query("SELECT * FROM video_meta WHERE uri = :uri LIMIT 1")
  fun observeByUri(uri: String): Flow<VideoMetaEntity?>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(video: VideoMetaEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(videos: List<VideoMetaEntity>)

  @Query("DELETE FROM video_meta WHERE uri IN (:uris)")
  suspend fun deleteByUris(uris: List<String>)

  @Transaction
  suspend fun syncDeviceVideos(toUpsert: List<VideoMetaEntity>, staleUris: List<String>) {
    if (toUpsert.isNotEmpty()) {
      toUpsert.chunked(250).forEach { chunk ->
        upsertAll(chunk)
      }
    }
    if (staleUris.isNotEmpty()) {
      staleUris.chunked(500).forEach { chunk ->
        deleteByUris(chunk)
      }
    }
  }

  @Query(
    """
    UPDATE video_meta 
    SET lastPositionMs = :positionMs, lastPlayedMs = :playedAtMs, durationMs = CASE WHEN :durationMs > 0 THEN :durationMs ELSE durationMs END
    WHERE uri = :uri
    """
  )
  suspend fun updatePlaybackProgress(uri: String, positionMs: Long, playedAtMs: Long, durationMs: Long)

  @Query("UPDATE video_meta SET lastPositionMs = 0 WHERE uri = :uri")
  suspend fun resetProgress(uri: String)

  @Query("UPDATE video_meta SET activeSubtitleTrackId = :trackId WHERE uri = :uri")
  suspend fun setActiveSubtitleTrack(uri: String, trackId: Long?)

  @Query("DELETE FROM video_meta WHERE rootTreeUri = :treeUri")
  suspend fun deleteByRootTree(treeUri: String)
}

data class VideoTrackCountRow(
  val videoUri: String,
  val count: Int
)

@Dao
interface SubtitleDao {
  @Query("SELECT * FROM subtitle_tracks ORDER BY createdAtMs DESC")
  fun observeAllTracks(): Flow<List<SubtitleTrackEntity>>

  @Query("SELECT * FROM subtitle_tracks WHERE videoUri = :videoUri ORDER BY createdAtMs DESC")
  fun observeTracksForVideo(videoUri: String): Flow<List<SubtitleTrackEntity>>

  @Query("SELECT * FROM subtitle_tracks WHERE videoUri = :videoUri ORDER BY createdAtMs DESC")
  suspend fun getTracksForVideoOnce(videoUri: String): List<SubtitleTrackEntity>

  @Query("SELECT * FROM subtitle_tracks WHERE id = :trackId LIMIT 1")
  suspend fun getTrackById(trackId: Long): SubtitleTrackEntity?

  @Query("SELECT videoUri, COUNT(*) AS count FROM subtitle_tracks GROUP BY videoUri")
  fun observeTrackCountsByVideo(): Flow<List<VideoTrackCountRow>>

  @Query("SELECT * FROM subtitle_cues WHERE trackId = :trackId ORDER BY cueIndex ASC")
  fun observeCues(trackId: Long): Flow<List<SubtitleCueEntity>>

  @Query("SELECT * FROM subtitle_cues WHERE trackId = :trackId ORDER BY cueIndex ASC")
  suspend fun getCues(trackId: Long): List<SubtitleCueEntity>

  @Insert
  suspend fun insertTrack(track: SubtitleTrackEntity): Long

  @Insert
  suspend fun insertCues(cues: List<SubtitleCueEntity>)

  @Query("DELETE FROM subtitle_tracks WHERE id = :trackId")
  suspend fun deleteTrackById(trackId: Long)

  @Query("DELETE FROM subtitle_tracks WHERE videoUri = :videoUri AND source = :source")
  suspend fun deleteTracksBySource(videoUri: String, source: String)

  @Transaction
  suspend fun replaceGeneratedTrack(
    videoUri: String,
    label: String,
    languageCode: String,
    source: String,
    cues: List<SubtitleCueEntity>,
    sampleText: String,
    replaceSameSource: Boolean
  ): Long {
    if (replaceSameSource) {
      deleteTracksBySource(videoUri, source)
    }
    val trackId = insertTrack(
      SubtitleTrackEntity(
        videoUri = videoUri,
        label = label,
        languageCode = languageCode,
        source = source,
        cueCount = cues.size,
        sampleText = sampleText,
        createdAtMs = System.currentTimeMillis()
      )
    )
    if (cues.isNotEmpty()) {
      insertCues(cues.map { it.copy(trackId = trackId) })
    }
    return trackId
  }
}

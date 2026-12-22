package com.f2w.subframe.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "linked_folders")
data class LinkedFolderEntity(
  @PrimaryKey val treeUri: String,
  val displayName: String,
  val videoCount: Int = 0,
  val subfolderCount: Int = 0,
  val totalSizeBytes: Long = 0L,
  val previewVideoUri: String? = null,
  val lastScannedMs: Long = System.currentTimeMillis()
)

@Entity(
  tableName = "video_meta",
  indices = [Index(value = ["parentFolderUri"]), Index(value = ["lastPlayedMs"])]
)
data class VideoMetaEntity(
  @PrimaryKey val uri: String,
  val parentFolderUri: String,
  val rootTreeUri: String?,
  val title: String,
  val extension: String,
  val displayPath: String = "",
  val folderName: String = "",
  val durationMs: Long = 0L,
  val sizeBytes: Long = 0L,
  val width: Int = 0,
  val height: Int = 0,
  val lastPositionMs: Long = 0L,
  val lastPlayedMs: Long = 0L,
  val lastModifiedMs: Long = 0L,
  val activeSubtitleTrackId: Long? = null
)

@Entity(
  tableName = "subtitle_tracks",
  indices = [Index(value = ["videoUri"])]
)
data class SubtitleTrackEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val videoUri: String,
  val label: String,
  val languageCode: String,
  val source: String,
  val cueCount: Int,
  val sampleText: String = "",
  val createdAtMs: Long = System.currentTimeMillis()
) {
  companion object {
    const val SOURCE_VOSK_EN = "GENERATED_VOSK_EN"
    const val SOURCE_IMPORTED_SRT = "IMPORTED_SRT"
    const val SOURCE_TRANSLATED_AR = "TRANSLATED_AR"

    fun voskSourceFor(languageCode: String): String {
      return if (languageCode == "en") SOURCE_VOSK_EN
      else "GENERATED_VOSK_${languageCode.uppercase().replace('-', '_')}"
    }

    fun translatedSourceFor(languageCode: String): String {
      val norm = languageCode.uppercase().replace('-', '_')
      return if (norm == "AR") SOURCE_TRANSLATED_AR else "TRANSLATED_$norm"
    }
  }
}

@Entity(
  tableName = "subtitle_cues",
  foreignKeys = [
    ForeignKey(
      entity = SubtitleTrackEntity::class,
      parentColumns = ["id"],
      childColumns = ["trackId"],
      onDelete = ForeignKey.CASCADE
    )
  ],
  indices = [Index(value = ["trackId", "cueIndex"])]
)
data class SubtitleCueEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val trackId: Long,
  val cueIndex: Int,
  val startMs: Long,
  val endMs: Long,
  val text: String
)

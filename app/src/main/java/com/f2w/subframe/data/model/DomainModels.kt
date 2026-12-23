package com.f2w.subframe.data.model

import androidx.compose.runtime.Immutable

enum class AspectRatioMode(val label: String) {
  FIT("Fit"),
  CROP("Crop"),
  FILL("Fill"),
  RATIO_16_9("16:9"),
  RATIO_4_3("4:3");

  fun next(): AspectRatioMode {
    val all = entries
    return all[(ordinal + 1) % all.size]
  }
}

enum class SortOrder(val label: String) {
  TITLE("Title"),
  DATE("Date"),
  DURATION("Duration"),
  SIZE("Size"),
  TYPE("Type"),
  PATH("Path")
}

enum class SortDirection(val label: String) {
  ASC("Asc"),
  DESC("Desc");

  fun toggle(): SortDirection = if (this == ASC) DESC else ASC
}

enum class ViewMode {
  LIST,
  GRID
}

enum class LibraryDisplayMode(val label: String) {
  FOLDERS("Folders"),
  VIDEOS("Videos")
}

enum class SubtitleColorPreset(val label: String, val argb: Long) {
  WHITE("White", 0xFFFFFFFF),
  CINEMA_YELLOW("Yellow", 0xFFFFE066),
  ELECTRIC_CYAN("Cyan", 0xFF00E5FF),
  SOFT_MINT("Mint", 0xFF69F0AE)
}

enum class SubtitleBackgroundStyle(val label: String) {
  TRANSLUCENT_PILL("Pill"),
  SOLID_BOX("Box"),
  SHADOW_ONLY("Shadow")
}

enum class TranscriptionMode(val label: String, val hint: String) {
  FAST("Fast", "Quicker decoding"),
  ACCURATE("Accurate", "Cleaner audio & timing")
}

enum class VideoDecoderMode(val label: String, val shortLabel: String, val hint: String) {
  AUTO("Auto", "AUTO", "HW first, SW fallback"),
  HW("Hardware", "HW", "Fastest & lowest battery"),
  SW("Software", "SW", "Wide compatibility");

  fun next(): VideoDecoderMode {
    val all = entries
    return all[(ordinal + 1) % all.size]
  }
}

enum class AppLanguage(val label: String, val tag: String) {
  SYSTEM("System", ""),
  EN("English", "en"),
  AR("العربية", "ar")
}

@Immutable
data class StorageOverview(
  val thumbnailCount: Int = 0,
  val thumbnailBytes: Long = 0L,
  val sttModelCount: Int = 0,
  val sttModelBytes: Long = 0L,
  val translationModelCount: Int = 0,
  val translationBackupBytes: Long = 0L
) {
  val totalMeasuredBytes: Long get() = thumbnailBytes + sttModelBytes + translationBackupBytes
}

@Immutable
data class SubtitleStylePrefs(
  val fontSizeSp: Float = 19f,
  val colorPreset: SubtitleColorPreset = SubtitleColorPreset.WHITE,
  val backgroundStyle: SubtitleBackgroundStyle = SubtitleBackgroundStyle.TRANSLUCENT_PILL,
  val bottomMarginDp: Float = 44f,
  val syncOffsetMs: Long = 0L,
  val defaultPlaybackSpeed: Float = 1.0f,
  val sortOrder: SortOrder = SortOrder.DATE,
  val sortDirection: SortDirection = SortDirection.DESC,
  val viewMode: ViewMode = ViewMode.LIST,
  val libraryDisplayMode: LibraryDisplayMode = LibraryDisplayMode.FOLDERS,
  val selectedSttLanguageCode: String = "en",
  val selectedTranslateLanguageCode: String = "ar",
  val transcriptionMode: TranscriptionMode = TranscriptionMode.ACCURATE,
  val removeMusicForStt: Boolean = false,
  val videoDecoderMode: VideoDecoderMode = VideoDecoderMode.AUTO,
  val volumeBoostPercent: Int = 100,
  val dualSubtitlesEnabled: Boolean = false,
  val backgroundAudioEnabled: Boolean = false,
  val appLanguage: AppLanguage = AppLanguage.SYSTEM,
  val githubRepo: String = "",
  val lockedFolderUris: Set<String> = emptySet(),
  val pinHash: String = "",
  val pinSalt: String = "",
  val biometricLockEnabled: Boolean = true
) {
  val hasPin: Boolean get() = pinHash.isNotBlank() && pinSalt.isNotBlank()
}

sealed interface TranscriptionState {
  data object Idle : TranscriptionState
  data class PreparingModel(
    val videoUri: String,
    val videoTitle: String,
    val languageCode: String = "en",
    val languageLabel: String = "English"
  ) : TranscriptionState
  data class Transcribing(
    val videoUri: String,
    val videoTitle: String,
    val progress: Float,
    val stageLabel: String,
    val latestPhrase: String,
    val languageCode: String = "en",
    val languageLabel: String = "English"
  ) : TranscriptionState
  data class Completed(
    val videoUri: String,
    val videoTitle: String,
    val trackId: Long,
    val cueCount: Int,
    val languageCode: String = "en",
    val languageLabel: String = "English"
  ) : TranscriptionState
  data class Error(
    val videoUri: String,
    val videoTitle: String,
    val message: String,
    val languageCode: String = "en",
    val languageLabel: String = "English"
  ) : TranscriptionState
}

@Immutable
data class FolderBrowserItem(
  val uri: String,
  val name: String,
  val isRootLink: Boolean,
  val isMediaStoreBucket: Boolean = false,
  val displayPath: String = "",
  val videoCount: Int,
  val subfolderCount: Int,
  val totalSizeBytes: Long,
  val subtitledCount: Int,
  val lastScannedMs: Long,
  val previewVideoUri: String? = null
)

@Immutable
data class VideoBrowserItem(
  val uri: String,
  val parentFolderUri: String,
  val rootTreeUri: String?,
  val title: String,
  val extension: String,
  val displayPath: String = "",
  val durationMs: Long,
  val sizeBytes: Long,
  val width: Int,
  val height: Int,
  val lastPositionMs: Long,
  val lastPlayedMs: Long,
  val lastModifiedMs: Long,
  val activeSubtitleTrackId: Long?,
  val subtitleTrackCount: Int
) {
  val resumeProgress: Float
    get() = if (durationMs > 0 && lastPositionMs > 0) {
      (lastPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

  val hasSubtitles: Boolean
    get() = subtitleTrackCount > 0

  val resolutionLabel: String
    get() = when {
      width >= 3800 || height >= 2100 -> "4K"
      width >= 1900 || height >= 1050 -> "1080p"
      width >= 1200 || height >= 700 -> "720p"
      height >= 450 -> "${height}p"
      else -> extension.uppercase()
    }
}

@Immutable
data class SubtitleTrackOverview(
  val trackId: Long,
  val videoUri: String,
  val videoTitle: String,
  val videoDurationMs: Long,
  val label: String,
  val languageCode: String,
  val source: String,
  val cueCount: Int,
  val createdAtMs: Long,
  val sampleText: String
)

@Immutable
data class TimedCue(
  val index: Int,
  val startMs: Long,
  val endMs: Long,
  val text: String
)

data class FolderContents(
  val subfolders: List<FolderBrowserItem>,
  val videos: List<VideoBrowserItem>
)

data class DeviceScanResult(
  val totalVideos: Int,
  val totalFolders: Int,
  val addedCount: Int,
  val updatedCount: Int,
  val removedCount: Int
) {
  val hasChanges: Boolean get() = addedCount > 0 || updatedCount > 0 || removedCount > 0
}

data class WordToken(
  val word: String,
  val startSec: Double,
  val endSec: Double,
  val confidence: Double
)

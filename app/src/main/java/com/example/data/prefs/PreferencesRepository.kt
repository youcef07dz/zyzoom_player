package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.LibraryDisplayMode
import com.example.data.model.SortDirection
import com.example.data.model.SortOrder
import com.example.data.model.SubtitleBackgroundStyle
import com.example.data.model.SubtitleColorPreset
import com.example.data.model.SubtitleStylePrefs
import com.example.data.model.TranscriptionMode
import com.example.data.model.VideoDecoderMode
import com.example.data.model.ViewMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.subFrameDataStore: DataStore<Preferences> by preferencesDataStore(name = "subframe_prefs")

class PreferencesRepository(private val context: Context) {
  private object Keys {
    val FONT_SIZE_SP = floatPreferencesKey("font_size_sp")
    val COLOR_PRESET = stringPreferencesKey("color_preset")
    val BG_STYLE = stringPreferencesKey("bg_style")
    val BOTTOM_MARGIN_DP = floatPreferencesKey("bottom_margin_dp")
    val SYNC_OFFSET_MS = longPreferencesKey("sync_offset_ms")
    val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
    val SORT_ORDER = stringPreferencesKey("sort_order")
    val SORT_DIRECTION = stringPreferencesKey("sort_direction")
    val VIEW_MODE = stringPreferencesKey("view_mode")
    val LIBRARY_DISPLAY_MODE = stringPreferencesKey("library_display_mode")
    val SELECTED_STT_LANGUAGE_CODE = stringPreferencesKey("selected_stt_language_code")
    val SELECTED_TRANSLATE_LANGUAGE_CODE = stringPreferencesKey("selected_translate_language_code")
    val TRANSCRIPTION_MODE = stringPreferencesKey("transcription_mode")
    val VIDEO_DECODER_MODE = stringPreferencesKey("video_decoder_mode")
  }

  val prefsFlow: Flow<SubtitleStylePrefs> = context.subFrameDataStore.data.map { prefs ->
    SubtitleStylePrefs(
      fontSizeSp = (prefs[Keys.FONT_SIZE_SP] ?: 19f).coerceIn(13f, 34f),
      colorPreset = prefs[Keys.COLOR_PRESET]?.let { runCatching { SubtitleColorPreset.valueOf(it) }.getOrNull() }
        ?: SubtitleColorPreset.WHITE,
      backgroundStyle = prefs[Keys.BG_STYLE]?.let { runCatching { SubtitleBackgroundStyle.valueOf(it) }.getOrNull() }
        ?: SubtitleBackgroundStyle.TRANSLUCENT_PILL,
      bottomMarginDp = (prefs[Keys.BOTTOM_MARGIN_DP] ?: 44f).coerceIn(12f, 160f),
      syncOffsetMs = (prefs[Keys.SYNC_OFFSET_MS] ?: 0L).coerceIn(-10_000L, 10_000L),
      defaultPlaybackSpeed = (prefs[Keys.PLAYBACK_SPEED] ?: 1.0f).coerceIn(0.5f, 2.0f),
      sortOrder = prefs[Keys.SORT_ORDER]?.let { raw ->
        // Handle legacy "NAME" key gracefully
        if (raw == "NAME") SortOrder.TITLE else runCatching { SortOrder.valueOf(raw) }.getOrNull()
      } ?: SortOrder.DATE,
      sortDirection = prefs[Keys.SORT_DIRECTION]?.let { runCatching { SortDirection.valueOf(it) }.getOrNull() }
        ?: SortDirection.DESC,
      viewMode = prefs[Keys.VIEW_MODE]?.let { runCatching { ViewMode.valueOf(it) }.getOrNull() }
        ?: ViewMode.LIST,
      libraryDisplayMode = prefs[Keys.LIBRARY_DISPLAY_MODE]
        ?.let { runCatching { LibraryDisplayMode.valueOf(it) }.getOrNull() }
        ?: LibraryDisplayMode.FOLDERS,
      selectedSttLanguageCode = prefs[Keys.SELECTED_STT_LANGUAGE_CODE] ?: "en",
      selectedTranslateLanguageCode = prefs[Keys.SELECTED_TRANSLATE_LANGUAGE_CODE] ?: "ar",
      transcriptionMode = prefs[Keys.TRANSCRIPTION_MODE]
        ?.let { runCatching { TranscriptionMode.valueOf(it) }.getOrNull() }
        ?: TranscriptionMode.ACCURATE,
      videoDecoderMode = prefs[Keys.VIDEO_DECODER_MODE]
        ?.let { runCatching { VideoDecoderMode.valueOf(it) }.getOrNull() }
        ?: VideoDecoderMode.AUTO
    )
  }

  suspend fun updateFontSize(sizeSp: Float) {
    context.subFrameDataStore.edit { it[Keys.FONT_SIZE_SP] = sizeSp.coerceIn(13f, 34f) }
  }

  suspend fun updateColorPreset(preset: SubtitleColorPreset) {
    context.subFrameDataStore.edit { it[Keys.COLOR_PRESET] = preset.name }
  }

  suspend fun updateBackgroundStyle(style: SubtitleBackgroundStyle) {
    context.subFrameDataStore.edit { it[Keys.BG_STYLE] = style.name }
  }

  suspend fun updateBottomMargin(marginDp: Float) {
    context.subFrameDataStore.edit { it[Keys.BOTTOM_MARGIN_DP] = marginDp.coerceIn(12f, 160f) }
  }

  suspend fun updateSyncOffset(offsetMs: Long) {
    context.subFrameDataStore.edit { it[Keys.SYNC_OFFSET_MS] = offsetMs.coerceIn(-10_000L, 10_000L) }
  }

  suspend fun updatePlaybackSpeed(speed: Float) {
    context.subFrameDataStore.edit { it[Keys.PLAYBACK_SPEED] = speed.coerceIn(0.5f, 2.0f) }
  }

  suspend fun updateSortOrder(order: SortOrder) {
    context.subFrameDataStore.edit { it[Keys.SORT_ORDER] = order.name }
  }

  suspend fun updateSortDirection(direction: SortDirection) {
    context.subFrameDataStore.edit { it[Keys.SORT_DIRECTION] = direction.name }
  }

  suspend fun updateViewMode(mode: ViewMode) {
    context.subFrameDataStore.edit { it[Keys.VIEW_MODE] = mode.name }
  }

  suspend fun updateLibraryDisplayMode(mode: LibraryDisplayMode) {
    context.subFrameDataStore.edit { it[Keys.LIBRARY_DISPLAY_MODE] = mode.name }
  }

  suspend fun updateSelectedSttLanguage(languageCode: String) {
    context.subFrameDataStore.edit { it[Keys.SELECTED_STT_LANGUAGE_CODE] = languageCode }
  }

  suspend fun updateSelectedTranslateLanguage(languageCode: String) {
    context.subFrameDataStore.edit { it[Keys.SELECTED_TRANSLATE_LANGUAGE_CODE] = languageCode }
  }

  suspend fun updateTranscriptionMode(mode: TranscriptionMode) {
    context.subFrameDataStore.edit { it[Keys.TRANSCRIPTION_MODE] = mode.name }
  }

  suspend fun updateVideoDecoderMode(mode: VideoDecoderMode) {
    context.subFrameDataStore.edit { it[Keys.VIDEO_DECODER_MODE] = mode.name }
  }
}

package com.f2w.subframe.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.f2w.subframe.data.model.AppLanguage
import com.f2w.subframe.data.model.LibraryDisplayMode
import com.f2w.subframe.data.model.SortDirection
import com.f2w.subframe.data.model.SortOrder
import com.f2w.subframe.data.model.SubtitleBackgroundStyle
import com.f2w.subframe.data.model.SubtitleColorPreset
import com.f2w.subframe.data.model.SubtitleStylePrefs
import com.f2w.subframe.data.model.TranscriptionMode
import com.f2w.subframe.data.model.VideoDecoderMode
import com.f2w.subframe.data.model.ViewMode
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
    val REMOVE_MUSIC_FOR_STT = booleanPreferencesKey("remove_music_for_stt")
    val VIDEO_DECODER_MODE = stringPreferencesKey("video_decoder_mode")
    val VOLUME_BOOST_PERCENT = intPreferencesKey("volume_boost_percent")
    val DUAL_SUBTITLES_ENABLED = booleanPreferencesKey("dual_subtitles_enabled")
    val BACKGROUND_AUDIO_ENABLED = booleanPreferencesKey("background_audio_enabled")
    val APP_LANGUAGE = stringPreferencesKey("app_language")
    val GITHUB_REPO = stringPreferencesKey("github_repo")
    val LOCKED_FOLDER_URIS = stringSetPreferencesKey("locked_folder_uris")
    val PIN_HASH = stringPreferencesKey("pin_hash")
    val PIN_SALT = stringPreferencesKey("pin_salt")
    val BIOMETRIC_LOCK_ENABLED = booleanPreferencesKey("biometric_lock_enabled")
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
      removeMusicForStt = prefs[Keys.REMOVE_MUSIC_FOR_STT] ?: false,
      videoDecoderMode = prefs[Keys.VIDEO_DECODER_MODE]
        ?.let { runCatching { VideoDecoderMode.valueOf(it) }.getOrNull() }
        ?: VideoDecoderMode.AUTO,
      volumeBoostPercent = (prefs[Keys.VOLUME_BOOST_PERCENT] ?: 100).coerceIn(100, 500),
      dualSubtitlesEnabled = prefs[Keys.DUAL_SUBTITLES_ENABLED] ?: false,
      backgroundAudioEnabled = prefs[Keys.BACKGROUND_AUDIO_ENABLED] ?: false,
      appLanguage = prefs[Keys.APP_LANGUAGE]
        ?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
        ?: AppLanguage.SYSTEM,
      githubRepo = prefs[Keys.GITHUB_REPO] ?: "",
      lockedFolderUris = prefs[Keys.LOCKED_FOLDER_URIS] ?: emptySet(),
      pinHash = prefs[Keys.PIN_HASH] ?: "",
      pinSalt = prefs[Keys.PIN_SALT] ?: "",
      biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK_ENABLED] ?: true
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

  suspend fun updateRemoveMusicForStt(enabled: Boolean) {
    context.subFrameDataStore.edit { it[Keys.REMOVE_MUSIC_FOR_STT] = enabled }
  }

  suspend fun updateVideoDecoderMode(mode: VideoDecoderMode) {
    context.subFrameDataStore.edit { it[Keys.VIDEO_DECODER_MODE] = mode.name }
  }

  suspend fun updateVolumeBoostPercent(percent: Int) {
    context.subFrameDataStore.edit { it[Keys.VOLUME_BOOST_PERCENT] = percent.coerceIn(100, 500) }
  }

  suspend fun updateDualSubtitlesEnabled(enabled: Boolean) {
    context.subFrameDataStore.edit { it[Keys.DUAL_SUBTITLES_ENABLED] = enabled }
  }

  suspend fun updateBackgroundAudioEnabled(enabled: Boolean) {
    context.subFrameDataStore.edit { it[Keys.BACKGROUND_AUDIO_ENABLED] = enabled }
  }

  suspend fun updateAppLanguage(language: AppLanguage) {
    context.subFrameDataStore.edit { it[Keys.APP_LANGUAGE] = language.name }
  }

  suspend fun updateGithubRepo(repoSlug: String) {
    context.subFrameDataStore.edit { it[Keys.GITHUB_REPO] = repoSlug.trim() }
  }

  suspend fun setFolderLocked(folderUri: String, locked: Boolean) {
    context.subFrameDataStore.edit { prefs ->
      val current = (prefs[Keys.LOCKED_FOLDER_URIS] ?: emptySet()).toMutableSet()
      if (locked) current.add(folderUri) else current.remove(folderUri)
      prefs[Keys.LOCKED_FOLDER_URIS] = current
    }
  }

  suspend fun setPinHash(hash: String, salt: String) {
    context.subFrameDataStore.edit {
      it[Keys.PIN_HASH] = hash
      it[Keys.PIN_SALT] = salt
    }
  }

  suspend fun clearPin() {
    context.subFrameDataStore.edit {
      it.remove(Keys.PIN_HASH)
      it.remove(Keys.PIN_SALT)
      it[Keys.LOCKED_FOLDER_URIS] = emptySet()
    }
  }

  suspend fun updateBiometricLockEnabled(enabled: Boolean) {
    context.subFrameDataStore.edit { it[Keys.BIOMETRIC_LOCK_ENABLED] = enabled }
  }
}

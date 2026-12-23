package com.f2w.subframe.ui.player

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.f2w.subframe.data.db.SubtitleTrackEntity
import com.f2w.subframe.data.model.SubtitleBackgroundStyle
import com.f2w.subframe.data.model.SubtitleColorPreset
import com.f2w.subframe.data.model.SubtitleStylePrefs
import com.f2w.subframe.data.model.TimedCue
import com.f2w.subframe.data.model.TranscriptionMode
import com.f2w.subframe.data.model.TranscriptionState
import com.f2w.subframe.data.model.VideoDecoderMode
import com.f2w.subframe.data.prefs.PreferencesRepository
import com.f2w.subframe.data.repository.MediaLibraryRepository
import com.f2w.subframe.data.repository.SubtitleRepository
import com.f2w.subframe.data.subtitle.LanguageModelState
import com.f2w.subframe.data.subtitle.OfflineSttEngine
import com.f2w.subframe.data.subtitle.SttLanguageCatalog
import com.f2w.subframe.data.subtitle.SubtitleTranslator
import com.f2w.subframe.data.subtitle.TranslationLanguageCatalog
import com.f2w.subframe.data.subtitle.TranslationModelManager
import com.f2w.subframe.data.subtitle.TranslationModelState
import com.f2w.subframe.data.subtitle.TranslationState
import com.f2w.subframe.data.subtitle.VoskModelManager
import com.f2w.subframe.ui.library.PendingSrtExport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PlayerUiState(
  val videoUri: String = "",
  val videoTitle: String = "",
  val initialPositionMs: Long = 0L,
  val tracks: List<SubtitleTrackEntity> = emptyList(),
  val activeTrackId: Long? = null,
  val activeTrackLanguage: String = "en",
  val cues: List<TimedCue> = emptyList(),
  val secondaryTrackId: Long? = null,
  val secondaryTrackLanguage: String = "en",
  val secondaryCues: List<TimedCue> = emptyList(),
  val prefs: SubtitleStylePrefs = SubtitleStylePrefs(),
  val transcriptionState: TranscriptionState = TranscriptionState.Idle,
  val translationState: TranslationState = TranslationState.Idle,
  val languageModelStates: Map<String, LanguageModelState> = emptyMap(),
  val translationModelStates: Map<String, TranslationModelState> = emptyMap()
) {
  val isTranscribingThisVideo: Boolean
    get() = when (transcriptionState) {
      is TranscriptionState.PreparingModel -> transcriptionState.videoUri == videoUri
      is TranscriptionState.Transcribing -> transcriptionState.videoUri == videoUri
      else -> false
    }

  val isTranslatingThisVideo: Boolean
    get() = when (translationState) {
      is TranslationState.DownloadingModel -> translationState.videoUri == videoUri
      is TranslationState.Translating -> translationState.videoUri == videoUri
      else -> false
    }

  val firstTranslatableTrackId: Long?
    get() {
      val targetNorm = TranslationLanguageCatalog.normalizeCode(prefs.selectedTranslateLanguageCode)
      return tracks.firstOrNull {
        it.id == activeTrackId && TranslationLanguageCatalog.normalizeCode(it.languageCode) != targetNorm
      }?.id ?: tracks.firstOrNull {
        TranslationLanguageCatalog.normalizeCode(it.languageCode) != targetNorm
      }?.id
    }
}

sealed interface PlayerEvent {
  data class ShowToast(val message: String) : PlayerEvent
  data class LaunchCreateSrt(val export: PendingSrtExport) : PlayerEvent
  data class LaunchShareIntent(val intent: Intent) : PlayerEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModel(
  private val videoUri: String,
  private val initialTitle: String,
  private val mediaRepo: MediaLibraryRepository,
  private val subtitleRepo: SubtitleRepository,
  private val prefsRepo: PreferencesRepository,
  private val sttEngine: OfflineSttEngine,
  private val subtitleTranslator: SubtitleTranslator,
  private val modelManager: VoskModelManager,
  private val translationModelManager: TranslationModelManager
) : ViewModel() {

  private val _initialPositionMs = MutableStateFlow(0L)
  private val _videoTitle = MutableStateFlow(initialTitle)
  private val _secondaryTrackId = MutableStateFlow<Long?>(null)
  private var pendingExport: PendingSrtExport? = null

  private val _events = MutableSharedFlow<PlayerEvent>()
  val events = _events.asSharedFlow()

  init {
    viewModelScope.launch {
      val meta = mediaRepo.getVideoMeta(videoUri) ?: run {
        mediaRepo.registerExternalVideo(Uri.parse(videoUri))
        mediaRepo.getVideoMeta(videoUri)
      }
      val resolvedTitle = meta?.title?.takeIf { it.isNotBlank() } ?: initialTitle
      if (meta != null) {
        if (meta.title.isNotBlank()) _videoTitle.value = meta.title
        val resumePos = if (meta.durationMs > 10_000L && meta.lastPositionMs > meta.durationMs - 5_000L) {
          0L
        } else {
          meta.lastPositionMs
        }
        _initialPositionMs.value = resumePos
      }
      // Auto-load matching <videoName>.srt / <videoName>.<lang>.srt from the same folder
      subtitleRepo.autoLoadMatchingSrt(videoUri, resolvedTitle)
        .onSuccess { loadedName ->
          if (!loadedName.isNullOrBlank()) {
            _events.emit(PlayerEvent.ShowToast("Auto-loaded $loadedName"))
          }
        }
    }
  }

  private val activeTrackIdFlow = mediaRepo.observeVideoMeta(videoUri)

  private val activeCuesFlow = activeTrackIdFlow.flatMapLatest { meta ->
    val trackId = meta?.activeSubtitleTrackId
    if (trackId != null) subtitleRepo.observeCues(trackId) else flowOf(emptyList())
  }

  private val resolvedSecondaryMetaFlow = combine(
    activeTrackIdFlow,
    subtitleRepo.observeTracksForVideo(videoUri),
    _secondaryTrackId,
    prefsRepo.prefsFlow
  ) { meta, tracks, requestedSecId, prefs ->
    if (!prefs.dualSubtitlesEnabled) return@combine null
    val activeId = meta?.activeSubtitleTrackId
    when {
      requestedSecId != null && requestedSecId != activeId -> tracks.firstOrNull { it.id == requestedSecId }
      else -> tracks.firstOrNull { it.id != activeId }
    }
  }.distinctUntilChanged()

  private val secondaryCuesFlow = resolvedSecondaryMetaFlow.flatMapLatest { track ->
    if (track != null) subtitleRepo.observeCues(track.id) else flowOf(emptyList())
  }

  private val cuesPairFlow = combine(activeCuesFlow, secondaryCuesFlow, resolvedSecondaryMetaFlow) { primary, secondary, secTrack ->
    Triple(primary, secondary, secTrack)
  }

  private val statusFlow = combine(
    sttEngine.state,
    subtitleTranslator.state,
    modelManager.modelStates,
    translationModelManager.modelStates
  ) { stt, tr, models, trModels -> StatusSlice(stt, tr, models, trModels) }

  val uiState: StateFlow<PlayerUiState> = combine(
    combine(_videoTitle, _initialPositionMs) { title, pos -> title to pos },
    combine(activeTrackIdFlow, subtitleRepo.observeTracksForVideo(videoUri)) { meta, tracks -> meta to tracks },
    cuesPairFlow,
    prefsRepo.prefsFlow,
    statusFlow
  ) { titlePos, metaTracks, cuesTriple, prefs, statuses ->
    val (title, initPos) = titlePos
    val (meta, tracks) = metaTracks
    val (cues, secondaryCues, resolvedSecondaryTrack) = cuesTriple
    val activeTrack = tracks.firstOrNull { it.id == meta?.activeSubtitleTrackId }
    PlayerUiState(
      videoUri = videoUri,
      videoTitle = title,
      initialPositionMs = initPos,
      tracks = tracks,
      activeTrackId = activeTrack?.id,
      activeTrackLanguage = activeTrack?.languageCode ?: "en",
      cues = if (activeTrack != null) cues else emptyList(),
      secondaryTrackId = resolvedSecondaryTrack?.id,
      secondaryTrackLanguage = resolvedSecondaryTrack?.languageCode ?: "en",
      secondaryCues = if (resolvedSecondaryTrack != null) secondaryCues else emptyList(),
      prefs = prefs,
      transcriptionState = statuses.sttState,
      translationState = statuses.trState,
      languageModelStates = statuses.modelStates,
      translationModelStates = statuses.trModelStates
    )
  }
    .flowOn(Dispatchers.Default)
    .distinctUntilChanged()
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = PlayerUiState(videoUri = videoUri, videoTitle = initialTitle)
    )

  fun saveProgress(positionMs: Long, durationMs: Long) {
    viewModelScope.launch {
      mediaRepo.updatePlaybackProgress(videoUri, positionMs, durationMs)
    }
  }

  fun generateSubtitles() {
    val selectedCode = uiState.value.prefs.selectedSttLanguageCode
    if (!modelManager.isLanguageReady(selectedCode)) {
      val lang = SttLanguageCatalog.findByCode(selectedCode)
      viewModelScope.launch {
        _events.emit(PlayerEvent.ShowToast("Download ${lang.displayName} in Languages first."))
      }
      return
    }
    sttEngine.startTranscription(
      videoUri = videoUri,
      videoTitle = _videoTitle.value,
      languageCode = selectedCode,
      mode = uiState.value.prefs.transcriptionMode,
      removeMusic = uiState.value.prefs.removeMusicForStt
    )
  }

  fun updateTranscriptionMode(mode: TranscriptionMode) {
    viewModelScope.launch {
      prefsRepo.updateTranscriptionMode(mode)
    }
  }

  fun updateRemoveMusicForStt(enabled: Boolean) {
    viewModelScope.launch {
      prefsRepo.updateRemoveMusicForStt(enabled)
    }
  }

  fun updateVideoDecoderMode(mode: VideoDecoderMode) {
    viewModelScope.launch {
      prefsRepo.updateVideoDecoderMode(mode)
    }
  }

  fun updateVolumeBoostPercent(percent: Int) {
    viewModelScope.launch {
      prefsRepo.updateVolumeBoostPercent(percent)
    }
  }

  fun updateBackgroundAudioEnabled(enabled: Boolean) {
    viewModelScope.launch {
      prefsRepo.updateBackgroundAudioEnabled(enabled)
    }
  }

  fun setDualSubtitlesEnabled(enabled: Boolean) {
    viewModelScope.launch {
      prefsRepo.updateDualSubtitlesEnabled(enabled)
      if (enabled && _secondaryTrackId.value == null) {
        val alt = uiState.value.tracks.firstOrNull { it.id != uiState.value.activeTrackId }
        _secondaryTrackId.value = alt?.id
      }
    }
  }

  fun selectSecondaryTrack(trackId: Long?) {
    _secondaryTrackId.value = trackId
    if (trackId != null && !uiState.value.prefs.dualSubtitlesEnabled) {
      viewModelScope.launch { prefsRepo.updateDualSubtitlesEnabled(true) }
    }
  }

  fun selectSttLanguage(languageCode: String) {
    viewModelScope.launch {
      prefsRepo.updateSelectedSttLanguage(languageCode)
      val lang = SttLanguageCatalog.findByCode(languageCode)
      _events.emit(PlayerEvent.ShowToast("Auto-Sub language: ${lang.displayName}"))
    }
  }

  fun downloadLanguage(languageCode: String) {
    modelManager.startManualDownload(languageCode) { result ->
      viewModelScope.launch {
        result.onSuccess { lang ->
          prefsRepo.updateSelectedSttLanguage(lang.code)
          _events.emit(
            PlayerEvent.ShowToast("${lang.displayName} saved to ${lang.backupRelativePath} & ready")
          )
        }.onFailure { err ->
          _events.emit(PlayerEvent.ShowToast(err.message ?: "Language download failed"))
        }
      }
    }
  }

  fun cancelLanguageDownload(languageCode: String) {
    modelManager.cancelDownload(languageCode)
  }

  fun unpackSavedLanguage(languageCode: String) {
    modelManager.unpackSavedBackup(languageCode) { result ->
      viewModelScope.launch {
        result.onSuccess { lang ->
          prefsRepo.updateSelectedSttLanguage(lang.code)
          _events.emit(PlayerEvent.ShowToast("${lang.displayName} unpacked & ready"))
        }.onFailure { err ->
          _events.emit(PlayerEvent.ShowToast(err.message ?: "Failed to unpack model"))
        }
      }
    }
  }

  fun restoreLanguageFromZip(uri: Uri) {
    viewModelScope.launch {
      modelManager.restoreFromZipUri(uri)
        .onSuccess { lang ->
          prefsRepo.updateSelectedSttLanguage(lang.code)
          _events.emit(PlayerEvent.ShowToast("Restored ${lang.displayName} offline model"))
        }
        .onFailure { err ->
          _events.emit(PlayerEvent.ShowToast(err.message ?: "Could not restore language ZIP"))
        }
    }
  }

  fun deleteLanguage(languageCode: String, deleteBackup: Boolean) {
    sttEngine.evictCachedModelIfIdle(languageCode)
    modelManager.deleteModel(languageCode, deleteBackup) {
      viewModelScope.launch {
        if (uiState.value.prefs.selectedSttLanguageCode == languageCode) {
          prefsRepo.updateSelectedSttLanguage("en")
        }
        val msg = if (deleteBackup) "Model and backup deleted" else "Cache removed (backup kept in Downloads)"
        _events.emit(PlayerEvent.ShowToast(msg))
      }
    }
  }

  fun cancelTranscription() {
    sttEngine.cancel()
  }

  fun dismissTranscriptionState() {
    sttEngine.clearTerminalState()
  }

  fun translateTrack(sourceTrackId: Long? = uiState.value.firstTranslatableTrackId) {
    if (sourceTrackId == null) {
      viewModelScope.launch {
        _events.emit(PlayerEvent.ShowToast("Generate or import subtitles first."))
      }
      return
    }
    val sourceTrack = uiState.value.tracks.firstOrNull { it.id == sourceTrackId }
    val sourceCode = sourceTrack?.languageCode ?: "en"
    val targetCode = uiState.value.prefs.selectedTranslateLanguageCode
    subtitleTranslator.translateTrack(videoUri, sourceTrackId, sourceCode, targetCode)
  }

  fun selectTranslateLanguage(languageCode: String) {
    viewModelScope.launch {
      val norm = TranslationLanguageCatalog.normalizeCode(languageCode)
      prefsRepo.updateSelectedTranslateLanguage(norm)
      val lang = TranslationLanguageCatalog.findByCode(norm)
      _events.emit(PlayerEvent.ShowToast("Translate target: ${lang.displayName}"))
    }
  }

  fun downloadTranslateLanguage(languageCode: String) {
    translationModelManager.startManualDownload(languageCode) { result ->
      viewModelScope.launch {
        result.onSuccess { lang ->
          prefsRepo.updateSelectedTranslateLanguage(lang.code)
          _events.emit(PlayerEvent.ShowToast("${lang.displayName} translation ready offline"))
        }.onFailure { err ->
          _events.emit(PlayerEvent.ShowToast(err.message ?: "Translation model download failed"))
        }
      }
    }
  }

  fun cancelTranslateDownload(languageCode: String) {
    translationModelManager.cancelDownload(languageCode)
  }

  fun deleteTranslateLanguage(languageCode: String) {
    translationModelManager.deleteModel(languageCode) { result ->
      viewModelScope.launch {
        result.onSuccess { lang ->
          _events.emit(PlayerEvent.ShowToast("Deleted ${lang.displayName} translation model"))
        }.onFailure { err ->
          _events.emit(PlayerEvent.ShowToast(err.message ?: "Failed to delete translation model"))
        }
      }
    }
  }

  fun cancelTranslation() {
    subtitleTranslator.cancel()
  }

  fun dismissTranslationState() {
    subtitleTranslator.clearTerminalState()
  }

  fun selectTrack(trackId: Long?) {
    viewModelScope.launch {
      mediaRepo.setActiveSubtitleTrack(videoUri, trackId)
    }
  }

  fun importSrt(uri: Uri, displayName: String) {
    viewModelScope.launch {
      subtitleRepo.importSrtFromUri(videoUri, uri, displayName)
        .onSuccess { _events.emit(PlayerEvent.ShowToast("Subtitle file imported")) }
        .onFailure { _events.emit(PlayerEvent.ShowToast(it.message ?: "Failed to import SRT")) }
    }
  }

  fun deleteTrack(trackId: Long) {
    viewModelScope.launch {
      subtitleRepo.deleteTrack(trackId, videoUri)
      _events.emit(PlayerEvent.ShowToast("Subtitle track deleted"))
    }
  }

  fun requestExportSrt(trackId: Long) {
    viewModelScope.launch {
      val offset = uiState.value.prefs.syncOffsetMs
      runCatching { subtitleRepo.buildSrtString(trackId, offset) }
        .onSuccess { (fileName, _) ->
          val export = PendingSrtExport(trackId, fileName, offset)
          pendingExport = export
          _events.emit(PlayerEvent.LaunchCreateSrt(export))
        }
        .onFailure { _events.emit(PlayerEvent.ShowToast("Could not prepare SRT export")) }
    }
  }

  fun completeExportSrt(targetUri: Uri) {
    val export = pendingExport ?: return
    pendingExport = null
    viewModelScope.launch {
      subtitleRepo.writeSrtToUri(export.trackId, targetUri, export.offsetMs)
        .onSuccess { name -> _events.emit(PlayerEvent.ShowToast("Saved $name")) }
        .onFailure { _events.emit(PlayerEvent.ShowToast(it.message ?: "Export failed")) }
    }
  }

  fun shareTrackSrt(trackId: Long) {
    viewModelScope.launch {
      val offset = uiState.value.prefs.syncOffsetMs
      subtitleRepo.createShareIntent(trackId, offset)
        .onSuccess { intent -> _events.emit(PlayerEvent.LaunchShareIntent(intent)) }
        .onFailure { _events.emit(PlayerEvent.ShowToast(it.message ?: "Share failed")) }
    }
  }

  fun adjustSyncOffset(deltaMs: Long) {
    viewModelScope.launch {
      val next = (uiState.value.prefs.syncOffsetMs + deltaMs).coerceIn(-10_000L, 10_000L)
      prefsRepo.updateSyncOffset(next)
    }
  }

  fun resetSyncOffset() {
    viewModelScope.launch { prefsRepo.updateSyncOffset(0L) }
  }

  fun updateFontSize(sizeSp: Float) {
    viewModelScope.launch { prefsRepo.updateFontSize(sizeSp) }
  }

  fun updateColorPreset(preset: SubtitleColorPreset) {
    viewModelScope.launch { prefsRepo.updateColorPreset(preset) }
  }

  fun updateBackgroundStyle(style: SubtitleBackgroundStyle) {
    viewModelScope.launch { prefsRepo.updateBackgroundStyle(style) }
  }

  fun updateBottomMargin(marginDp: Float) {
    viewModelScope.launch { prefsRepo.updateBottomMargin(marginDp) }
  }

  fun updatePlaybackSpeed(speed: Float) {
    viewModelScope.launch { prefsRepo.updatePlaybackSpeed(speed) }
  }

  private data class StatusSlice(
    val sttState: TranscriptionState,
    val trState: TranslationState,
    val modelStates: Map<String, LanguageModelState>,
    val trModelStates: Map<String, TranslationModelState>
  )

  class Factory(
    private val videoUri: String,
    private val initialTitle: String,
    private val mediaRepo: MediaLibraryRepository,
    private val subtitleRepo: SubtitleRepository,
    private val prefsRepo: PreferencesRepository,
    private val sttEngine: OfflineSttEngine,
    private val subtitleTranslator: SubtitleTranslator,
    private val modelManager: VoskModelManager,
    private val translationModelManager: TranslationModelManager
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return PlayerViewModel(
        videoUri,
        initialTitle,
        mediaRepo,
        subtitleRepo,
        prefsRepo,
        sttEngine,
        subtitleTranslator,
        modelManager,
        translationModelManager
      ) as T
    }
  }
}

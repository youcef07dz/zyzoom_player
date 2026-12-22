package com.example.ui.player

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.db.SubtitleTrackEntity
import com.example.data.model.SubtitleBackgroundStyle
import com.example.data.model.SubtitleColorPreset
import com.example.data.model.SubtitleStylePrefs
import com.example.data.model.TimedCue
import com.example.data.model.TranscriptionMode
import com.example.data.model.TranscriptionState
import com.example.data.model.VideoDecoderMode
import com.example.data.prefs.PreferencesRepository
import com.example.data.repository.MediaLibraryRepository
import com.example.data.repository.SubtitleRepository
import com.example.data.subtitle.LanguageModelState
import com.example.data.subtitle.OfflineSttEngine
import com.example.data.subtitle.SttLanguageCatalog
import com.example.data.subtitle.SubtitleTranslator
import com.example.data.subtitle.TranslationLanguageCatalog
import com.example.data.subtitle.TranslationModelManager
import com.example.data.subtitle.TranslationModelState
import com.example.data.subtitle.TranslationState
import com.example.data.subtitle.VoskModelManager
import com.example.ui.library.PendingSrtExport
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
  private val _pendingExport = MutableStateFlow<PendingSrtExport?>(null)
  val pendingExport: StateFlow<PendingSrtExport?> = _pendingExport.asStateFlow()

  private val _events = MutableSharedFlow<PlayerEvent>()
  val events = _events.asSharedFlow()

  init {
    viewModelScope.launch {
      val meta = mediaRepo.getVideoMeta(videoUri) ?: run {
        mediaRepo.registerExternalVideo(Uri.parse(videoUri))
        mediaRepo.getVideoMeta(videoUri)
      }
      if (meta != null) {
        if (meta.title.isNotBlank()) _videoTitle.value = meta.title
        val resumePos = if (meta.durationMs > 10_000L && meta.lastPositionMs > meta.durationMs - 5_000L) {
          0L
        } else {
          meta.lastPositionMs
        }
        _initialPositionMs.value = resumePos
      }
    }
  }

  private val activeTrackIdFlow = mediaRepo.observeVideoMeta(videoUri)

  private val activeCuesFlow = activeTrackIdFlow.flatMapLatest { meta ->
    val trackId = meta?.activeSubtitleTrackId
    if (trackId != null) subtitleRepo.observeCues(trackId) else flowOf(emptyList())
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
    activeCuesFlow,
    prefsRepo.prefsFlow,
    statusFlow
  ) { titlePos, metaTracks, cues, prefs, statuses ->
    val (title, initPos) = titlePos
    val (meta, tracks) = metaTracks
    val activeTrack = tracks.firstOrNull { it.id == meta?.activeSubtitleTrackId }
    PlayerUiState(
      videoUri = videoUri,
      videoTitle = title,
      initialPositionMs = initPos,
      tracks = tracks,
      activeTrackId = activeTrack?.id,
      activeTrackLanguage = activeTrack?.languageCode ?: "en",
      cues = if (activeTrack != null) cues else emptyList(),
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
      mode = uiState.value.prefs.transcriptionMode
    )
  }

  fun updateTranscriptionMode(mode: TranscriptionMode) {
    viewModelScope.launch {
      prefsRepo.updateTranscriptionMode(mode)
    }
  }

  fun updateVideoDecoderMode(mode: VideoDecoderMode) {
    viewModelScope.launch {
      prefsRepo.updateVideoDecoderMode(mode)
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
          _pendingExport.value = export
          _events.emit(PlayerEvent.LaunchCreateSrt(export))
        }
        .onFailure { _events.emit(PlayerEvent.ShowToast("Could not prepare SRT export")) }
    }
  }

  fun completeExportSrt(targetUri: Uri) {
    val export = _pendingExport.value ?: return
    _pendingExport.value = null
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

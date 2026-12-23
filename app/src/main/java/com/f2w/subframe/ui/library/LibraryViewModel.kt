package com.f2w.subframe.ui.library

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.f2w.subframe.BuildConfig
import com.f2w.subframe.data.media.ThumbnailCacheStats
import com.f2w.subframe.data.media.ThumbnailLoader
import com.f2w.subframe.data.model.AppLanguage
import com.f2w.subframe.data.model.FolderBrowserItem
import com.f2w.subframe.data.model.LibraryDisplayMode
import com.f2w.subframe.data.model.SortDirection
import com.f2w.subframe.data.model.SortOrder
import com.f2w.subframe.data.model.StorageOverview
import com.f2w.subframe.data.model.SubtitleStylePrefs
import com.f2w.subframe.data.model.SubtitleTrackOverview
import com.f2w.subframe.data.model.TranscriptionMode
import com.f2w.subframe.data.model.TranscriptionState
import com.f2w.subframe.data.model.VideoBrowserItem
import com.f2w.subframe.data.model.VideoDecoderMode
import com.f2w.subframe.data.model.ViewMode
import com.f2w.subframe.data.prefs.PreferencesRepository
import com.f2w.subframe.data.repository.MediaLibraryRepository
import com.f2w.subframe.data.repository.SubtitleRepository
import com.f2w.subframe.util.AppSecurity
import com.f2w.subframe.util.AppUpdateChecker
import com.f2w.subframe.util.UpdateCheckState
import com.f2w.subframe.data.subtitle.LanguageModelState
import com.f2w.subframe.data.subtitle.OfflineSttEngine
import com.f2w.subframe.data.subtitle.SttLanguageCatalog
import com.f2w.subframe.data.subtitle.TranslationLanguageCatalog
import com.f2w.subframe.data.subtitle.TranslationModelManager
import com.f2w.subframe.data.subtitle.TranslationModelState
import com.f2w.subframe.data.subtitle.VoskModelManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LibraryTab(val label: String) {
  LIBRARY("Library"),
  RECENT("Recent"),
  SUBTITLES("Subtitles")
}

enum class VideoQuickFilter(val label: String) {
  ALL("All"),
  SUBTITLED("CC"),
  UNWATCHED("New"),
  IN_PROGRESS("Watching")
}

@Immutable
data class FolderNavNode(
  val rootTreeUri: String,
  val folderUri: String,
  val title: String,
  val isMediaStoreBucket: Boolean = false,
  val displayPath: String = title
)

data class PendingSrtExport(
  val trackId: Long,
  val suggestedFileName: String,
  val offsetMs: Long
)

@Immutable
sealed interface LibrarySyncState {
  data object LoadingCache : LibrarySyncState
  data class NeedsPermission(val hasCachedContent: Boolean) : LibrarySyncState
  data class Scanning(val hasCachedContent: Boolean) : LibrarySyncState
  data object Ready : LibrarySyncState

  val isScanning: Boolean get() = this is Scanning
  val hasLoadedCache: Boolean get() = this !is LoadingCache
}

@Immutable
sealed interface FolderLoadState {
  data object Idle : FolderLoadState
  data class Loading(val folderUri: String) : FolderLoadState
  data object Ready : FolderLoadState

  val isLoading: Boolean get() = this is Loading
}

@Immutable
sealed interface LibraryNavigationMode {
  data object Videos : LibraryNavigationMode
  data object FoldersRoot : LibraryNavigationMode
  data class FolderDetail(val breadcrumb: List<FolderNavNode>) : LibraryNavigationMode {
    val currentNode: FolderNavNode get() = breadcrumb.last()
  }
}

@Immutable
data class LibraryUiState(
  val activeTab: LibraryTab = LibraryTab.LIBRARY,
  val navigationMode: LibraryNavigationMode = LibraryNavigationMode.FoldersRoot,
  val syncState: LibrarySyncState = LibrarySyncState.LoadingCache,
  val folderLoadState: FolderLoadState = FolderLoadState.Idle,
  val hasVideoPermission: Boolean = false,
  val rootFolders: List<FolderBrowserItem> = emptyList(),
  val allVideos: List<VideoBrowserItem> = emptyList(),
  val currentSubfolders: List<FolderBrowserItem> = emptyList(),
  val currentVideos: List<VideoBrowserItem> = emptyList(),
  val recentVideos: List<VideoBrowserItem> = emptyList(),
  val subtitleTracks: List<SubtitleTrackOverview> = emptyList(),
  val isSearchOpen: Boolean = false,
  val searchQuery: String = "",
  val activeFilter: VideoQuickFilter = VideoQuickFilter.ALL,
  val prefs: SubtitleStylePrefs = SubtitleStylePrefs(),
  val transcriptionState: TranscriptionState = TranscriptionState.Idle,
  val languageModelStates: Map<String, LanguageModelState> = emptyMap(),
  val translationModelStates: Map<String, TranslationModelState> = emptyMap()
)

sealed interface LibraryEvent {
  data class ShowToast(val message: String) : LibraryEvent
  data class LaunchPlayer(val videoUri: String, val videoTitle: String) : LibraryEvent
  data class LaunchShareIntent(val intent: Intent) : LibraryEvent
  data class LaunchCreateSrt(val export: PendingSrtExport) : LibraryEvent
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class LibraryViewModel(
  private val mediaRepo: MediaLibraryRepository,
  private val subtitleRepo: SubtitleRepository,
  private val prefsRepo: PreferencesRepository,
  private val sttEngine: OfflineSttEngine,
  private val modelManager: VoskModelManager,
  private val translationModelManager: TranslationModelManager,
  private val thumbnailLoader: ThumbnailLoader
) : ViewModel() {

  private val _storageOverview = MutableStateFlow(StorageOverview())
  val storageOverview: StateFlow<StorageOverview> = _storageOverview.asStateFlow()

  private val _isClearingThumbnailCache = MutableStateFlow(false)
  val isClearingThumbnailCache: StateFlow<Boolean> = _isClearingThumbnailCache.asStateFlow()

  private val _updateCheckState = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
  val updateCheckState: StateFlow<UpdateCheckState> = _updateCheckState.asStateFlow()

  private val _activeTab = MutableStateFlow(LibraryTab.LIBRARY)
  private val _breadcrumb = MutableStateFlow<List<FolderNavNode>>(emptyList())
  private val _hasVideoPermission = MutableStateFlow(false)
  private val _hasLoadedCache = MutableStateFlow(false)
  private val _isScanningDevice = MutableStateFlow(false)
  private val _safSubfolders = MutableStateFlow<List<FolderBrowserItem>>(emptyList())
  private val _safVideos = MutableStateFlow<List<VideoBrowserItem>>(emptyList())
  private val _folderLoadState = MutableStateFlow<FolderLoadState>(FolderLoadState.Idle)
  private val _isSearchOpen = MutableStateFlow(false)
  private val _searchQuery = MutableStateFlow("")
  private val _quickFilter = MutableStateFlow(VideoQuickFilter.ALL)

  private val _events = MutableSharedFlow<LibraryEvent>()
  val events = _events.asSharedFlow()

  private var latestTrackCounts: Map<String, Int> = emptyMap()
  private var mediaObserverJob: Job? = null
  private var activeScanJob: Job? = null
  private var folderLoadJob: Job? = null
  private var pendingExport: PendingSrtExport? = null

  init {
    viewModelScope.launch {
      subtitleRepo.trackCountsByVideo.collect { counts ->
        latestTrackCounts = counts
      }
    }
  }

  private val navFlow = combine(
    _activeTab,
    _breadcrumb,
    _safSubfolders,
    _safVideos,
    _folderLoadState
  ) { tab, crumb, subfolders, videos, folderLoadState ->
    NavSlice(tab, crumb, subfolders, videos, folderLoadState)
  }

  private val cachedLibraryFlow = combine(
    mediaRepo.cachedAutoFoldersFlow,
    mediaRepo.cachedDeviceVideosFlow.onEach { _hasLoadedCache.value = true },
    mediaRepo.rootFoldersFlow,
    mediaRepo.recentVideosFlow
  ) { autoFolders, deviceVideos, safFolders, recentVideos ->
    CachedLibrarySlice(autoFolders, deviceVideos, safFolders, recentVideos)
  }

  private val statusFlow = combine(
    _hasVideoPermission,
    _hasLoadedCache,
    _isScanningDevice
  ) { hasPerm, loadedCache, scanning ->
    Triple(hasPerm, loadedCache, scanning)
  }

  private val queryFlow = combine(
    _isSearchOpen,
    _searchQuery.debounce(100L),
    _quickFilter,
    prefsRepo.prefsFlow
  ) { open, q, filter, prefs ->
    QuerySlice(open, q, filter, prefs)
  }

  val uiState: StateFlow<LibraryUiState> = combine(
    navFlow,
    cachedLibraryFlow,
    statusFlow,
    queryFlow,
    combine(
      subtitleRepo.allTrackOverviews,
      sttEngine.state,
      modelManager.modelStates,
      translationModelManager.modelStates
    ) { t, s, m, tm -> SubSttSlice(t, s, m, tm) }
  ) { nav, cache, status, qState, subAndStt ->
    val (hasPerm, loadedCache, scanning) = status
    val query = qState.query.trim().lowercase()
    val prefs = qState.prefs
    val activeFilter = qState.filter
    val tracks = subAndStt.tracks
    val sttState = subAndStt.sttState
    val modelStates = subAndStt.modelStates
    val trModelStates = subAndStt.translationModelStates

    val mergedFolders = cache.autoFolders + cache.safFolders
    val filteredFolders = if (query.isEmpty()) mergedFolders else mergedFolders.filter {
      it.name.lowercase().contains(query) || it.displayPath.lowercase().contains(query)
    }

    val filteredAllVideos = sortVideos(
      cache.deviceVideos.filter {
        matchesFilter(it, activeFilter) && (query.isEmpty() || matchesQuery(it, query))
      },
      prefs.sortOrder,
      prefs.sortDirection
    )

    val currentCrumb = nav.crumb.lastOrNull()
    val rawSubfolders = if (currentCrumb?.isMediaStoreBucket == true) emptyList() else nav.subfolders
    val rawVideos = if (currentCrumb?.isMediaStoreBucket == true) {
      cache.deviceVideos.filter { it.parentFolderUri == currentCrumb.folderUri }
    } else {
      nav.videos
    }

    val filteredSubfolders = if (query.isEmpty()) rawSubfolders else rawSubfolders.filter {
      it.name.lowercase().contains(query)
    }

    val filteredCurrentVideos = sortVideos(
      rawVideos.filter {
        matchesFilter(it, activeFilter) && (query.isEmpty() || matchesQuery(it, query))
      },
      prefs.sortOrder,
      prefs.sortDirection
    )

    val filteredRecent = if (query.isEmpty()) cache.recentVideos else cache.recentVideos.filter {
      matchesQuery(it, query)
    }

    val filteredTracks = if (query.isEmpty()) tracks else tracks.filter {
      it.videoTitle.lowercase().contains(query) ||
        it.label.lowercase().contains(query) ||
        it.sampleText.lowercase().contains(query)
    }

    val hasCachedContent = cache.autoFolders.isNotEmpty() ||
      cache.safFolders.isNotEmpty() ||
      cache.deviceVideos.isNotEmpty() ||
      cache.recentVideos.isNotEmpty()
    val syncState = when {
      !loadedCache -> LibrarySyncState.LoadingCache
      scanning -> LibrarySyncState.Scanning(hasCachedContent)
      !hasPerm -> LibrarySyncState.NeedsPermission(hasCachedContent)
      else -> LibrarySyncState.Ready
    }

    val navigationMode = when {
      prefs.libraryDisplayMode == LibraryDisplayMode.VIDEOS -> LibraryNavigationMode.Videos
      nav.crumb.isEmpty() -> LibraryNavigationMode.FoldersRoot
      else -> LibraryNavigationMode.FolderDetail(nav.crumb)
    }

    LibraryUiState(
      activeTab = nav.tab,
      navigationMode = navigationMode,
      syncState = syncState,
      folderLoadState = nav.folderLoadState,
      hasVideoPermission = hasPerm,
      rootFolders = filteredFolders,
      allVideos = filteredAllVideos,
      currentSubfolders = filteredSubfolders,
      currentVideos = filteredCurrentVideos,
      recentVideos = filteredRecent,
      subtitleTracks = filteredTracks,
      isSearchOpen = qState.isSearchOpen,
      searchQuery = qState.query,
      activeFilter = activeFilter,
      prefs = prefs,
      transcriptionState = sttState,
      languageModelStates = modelStates,
      translationModelStates = trModelStates
    )
  }
    .flowOn(Dispatchers.Default)
    .distinctUntilChanged()
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = LibraryUiState()
    )

  fun onVideoPermissionUpdated(granted: Boolean) {
    _hasVideoPermission.value = granted
    if (granted) {
      startMediaStoreObserverIfNeeded()
      // Silent background sync — cached list renders immediately while diff updates in real time
      scanDeviceVideos(showToastOnComplete = false, silentDiffToast = true)
    } else {
      mediaObserverJob?.cancel()
      mediaObserverJob = null
    }
  }

  private fun startMediaStoreObserverIfNeeded() {
    if (mediaObserverJob?.isActive == true) return
    mediaObserverJob = viewModelScope.launch {
      mediaRepo.observeMediaStoreVideoChanges()
        .debounce(900L)
        .collect {
          if (_hasVideoPermission.value) {
            scanDeviceVideos(showToastOnComplete = false, silentDiffToast = true)
          }
        }
    }
  }

  fun scanDeviceVideos(showToastOnComplete: Boolean = false, silentDiffToast: Boolean = false) {
    if (activeScanJob?.isActive == true) return
    activeScanJob = viewModelScope.launch {
      _isScanningDevice.value = true
      try {
        val result = mediaRepo.scanDeviceVideos()
        if (showToastOnComplete) {
          _events.emit(
            LibraryEvent.ShowToast("Scanned ${result.totalVideos} videos in ${result.totalFolders} folders")
          )
        } else if (silentDiffToast && _hasLoadedCache.value && result.addedCount > 0) {
          val label = if (result.addedCount == 1) "video" else "videos"
          _events.emit(LibraryEvent.ShowToast("Found ${result.addedCount} new $label"))
        }
      } finally {
        _isScanningDevice.value = false
      }
    }
  }

  fun selectTab(tab: LibraryTab) {
    _activeTab.value = tab
  }

  fun setLibraryDisplayMode(mode: LibraryDisplayMode) {
    viewModelScope.launch {
      if (mode == LibraryDisplayMode.VIDEOS) {
        clearFolderNavigation()
      }
      prefsRepo.updateLibraryDisplayMode(mode)
    }
  }

  fun toggleSearch() {
    val next = !_isSearchOpen.value
    _isSearchOpen.value = next
    if (!next) _searchQuery.value = ""
  }

  fun updateSearchQuery(query: String) {
    _searchQuery.value = query
  }

  fun setQuickFilter(filter: VideoQuickFilter) {
    _quickFilter.value = if (_quickFilter.value == filter) VideoQuickFilter.ALL else filter
  }

  fun toggleViewMode() {
    viewModelScope.launch {
      val current = uiState.value.prefs.viewMode
      prefsRepo.updateViewMode(if (current == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST)
    }
  }

  fun setSortOrder(order: SortOrder) {
    viewModelScope.launch {
      val currentPrefs = uiState.value.prefs
      if (currentPrefs.sortOrder == order) {
        prefsRepo.updateSortDirection(currentPrefs.sortDirection.toggle())
      } else {
        prefsRepo.updateSortOrder(order)
        val defaultDir = when (order) {
          SortOrder.DATE, SortOrder.DURATION, SortOrder.SIZE -> SortDirection.DESC
          SortOrder.TITLE, SortOrder.TYPE, SortOrder.PATH -> SortDirection.ASC
        }
        prefsRepo.updateSortDirection(defaultDir)
      }
    }
  }

  fun toggleSortDirection() {
    viewModelScope.launch {
      prefsRepo.updateSortDirection(uiState.value.prefs.sortDirection.toggle())
    }
  }

  fun addFolder(treeUri: Uri) {
    viewModelScope.launch {
      val result = mediaRepo.addLinkedFolder(treeUri)
      result.onSuccess { folder ->
        _events.emit(LibraryEvent.ShowToast("Added folder: ${folder.name}"))
      }.onFailure { err ->
        _events.emit(LibraryEvent.ShowToast(err.message ?: "Unable to link folder."))
      }
    }
  }

  fun removeFolder(treeUri: String) {
    viewModelScope.launch {
      mediaRepo.removeLinkedFolder(treeUri)
      if (_breadcrumb.value.firstOrNull()?.rootTreeUri == treeUri) {
        clearFolderNavigation()
      }
      _events.emit(LibraryEvent.ShowToast("Folder removed from library"))
    }
  }

  fun refreshCurrentOrAllFolders() {
    viewModelScope.launch {
      val crumb = _breadcrumb.value.lastOrNull()
      if (crumb != null && !crumb.isMediaStoreBucket) {
        loadSafNode(crumb)
      } else {
        if (_hasVideoPermission.value) {
          scanDeviceVideos(showToastOnComplete = true, silentDiffToast = false)
        }
        uiState.value.rootFolders
          .filter { it.isRootLink }
          .forEach { mediaRepo.refreshLinkedFolder(it.uri) }
      }
    }
  }

  fun openRootFolder(folder: FolderBrowserItem) {
    if (folder.isMediaStoreBucket) {
      cancelPendingFolderLoad()
      val node = FolderNavNode(
        rootTreeUri = folder.uri,
        folderUri = folder.uri,
        title = folder.name,
        isMediaStoreBucket = true,
        displayPath = folder.displayPath
      )
      _safSubfolders.value = emptyList()
      _safVideos.value = emptyList()
      _folderLoadState.value = FolderLoadState.Ready
      _breadcrumb.value = listOf(node)
    } else {
      val node = FolderNavNode(
        rootTreeUri = folder.uri,
        folderUri = folder.uri,
        title = folder.name,
        isMediaStoreBucket = false,
        displayPath = folder.displayPath
      )
      _breadcrumb.value = listOf(node)
      loadSafNode(node)
    }
  }

  fun openSubfolder(folder: FolderBrowserItem) {
    val currentRoot = _breadcrumb.value.lastOrNull()?.rootTreeUri ?: return
    val node = FolderNavNode(
      rootTreeUri = currentRoot,
      folderUri = folder.uri,
      title = folder.name,
      isMediaStoreBucket = false,
      displayPath = folder.displayPath
    )
    _breadcrumb.value = _breadcrumb.value + node
    loadSafNode(node)
  }

  fun navigateBreadcrumbTo(index: Int) {
    if (index < 0) {
      clearFolderNavigation()
      return
    }
    val next = _breadcrumb.value.take(index + 1)
    _breadcrumb.value = next
    val target = next.lastOrNull() ?: return
    if (!target.isMediaStoreBucket) {
      loadSafNode(target)
    } else {
      cancelPendingFolderLoad()
      _folderLoadState.value = FolderLoadState.Ready
    }
  }

  fun navigateUpFolder(): Boolean {
    val current = _breadcrumb.value
    if (current.isEmpty()) return false
    if (current.size == 1) {
      clearFolderNavigation()
    } else {
      val parent = current.dropLast(1)
      _breadcrumb.value = parent
      val target = parent.last()
      if (!target.isMediaStoreBucket) {
        loadSafNode(target)
      } else {
        cancelPendingFolderLoad()
        _folderLoadState.value = FolderLoadState.Ready
      }
    }
    return true
  }

  private fun clearFolderNavigation() {
    cancelPendingFolderLoad()
    _breadcrumb.value = emptyList()
    _safSubfolders.value = emptyList()
    _safVideos.value = emptyList()
    _folderLoadState.value = FolderLoadState.Idle
  }

  private fun cancelPendingFolderLoad() {
    folderLoadJob?.cancel()
    folderLoadJob = null
  }

  private fun loadSafNode(node: FolderNavNode) {
    cancelPendingFolderLoad()
    folderLoadJob = viewModelScope.launch {
      _folderLoadState.value = FolderLoadState.Loading(node.folderUri)
      val contents = mediaRepo.loadFolderContents(
        rootTreeUriString = node.rootTreeUri,
        folderDocumentUriString = node.folderUri,
        folderDisplayPath = node.displayPath,
        subtitleCountMap = latestTrackCounts
      )
      if (_breadcrumb.value.lastOrNull()?.folderUri != node.folderUri) return@launch
      _safSubfolders.value = contents.subfolders
      _safVideos.value = contents.videos
      _folderLoadState.value = FolderLoadState.Ready

      val pendingUpdates = HashMap<String, Triple<Long, Int, Int>>()
      for (video in contents.videos) {
        if (_breadcrumb.value.lastOrNull()?.folderUri != node.folderUri) return@launch
        if (video.durationMs == 0L || video.width == 0) {
          val enriched = mediaRepo.enrichVideoMetadataIfNeeded(video.uri)
          if (enriched != null) {
            pendingUpdates[enriched.uri] = Triple(enriched.durationMs, enriched.width, enriched.height)
          }
        }
        // Flush in small batches to avoid hammering Compose with full list reallocations
        if (pendingUpdates.size >= 8 && _breadcrumb.value.lastOrNull()?.folderUri == node.folderUri) {
          applySafEnrichmentBatch(pendingUpdates)
          pendingUpdates.clear()
        }
      }
      if (pendingUpdates.isNotEmpty() && _breadcrumb.value.lastOrNull()?.folderUri == node.folderUri) {
        applySafEnrichmentBatch(pendingUpdates)
      }
    }
  }

  private fun applySafEnrichmentBatch(updates: Map<String, Triple<Long, Int, Int>>) {
    _safVideos.value = _safVideos.value.map { item ->
      val enriched = updates[item.uri] ?: return@map item
      item.copy(
        durationMs = enriched.first,
        width = enriched.second,
        height = enriched.third
      )
    }
  }

  fun openExternalVideo(uri: Uri) {
    viewModelScope.launch {
      runCatching {
        mediaRepo.registerExternalVideo(uri)
      }.onSuccess { video ->
        _events.emit(LibraryEvent.LaunchPlayer(video.uri, video.title))
      }.onFailure {
        _events.emit(LibraryEvent.ShowToast("Unable to open selected video."))
      }
    }
  }

  fun resetVideoProgress(videoUri: String) {
    viewModelScope.launch {
      mediaRepo.resetProgress(videoUri)
      _safVideos.value = _safVideos.value.map {
        if (it.uri == videoUri) it.copy(lastPositionMs = 0L) else it
      }
      _events.emit(LibraryEvent.ShowToast("Playback progress reset"))
    }
  }

  fun generateSubtitlesForVideo(videoUri: String, videoTitle: String) {
    val selectedCode = uiState.value.prefs.selectedSttLanguageCode
    if (!modelManager.isLanguageReady(selectedCode)) {
      val lang = SttLanguageCatalog.findByCode(selectedCode)
      viewModelScope.launch {
        _events.emit(LibraryEvent.ShowToast("Download ${lang.displayName} in Languages first."))
      }
      return
    }
    sttEngine.startTranscription(
      videoUri = videoUri,
      videoTitle = videoTitle,
      languageCode = selectedCode,
      mode = uiState.value.prefs.transcriptionMode,
      removeMusic = uiState.value.prefs.removeMusicForStt
    )
  }

  fun selectSttLanguage(languageCode: String) {
    viewModelScope.launch {
      prefsRepo.updateSelectedSttLanguage(languageCode)
      val lang = SttLanguageCatalog.findByCode(languageCode)
      _events.emit(LibraryEvent.ShowToast("Auto-Sub language: ${lang.displayName}"))
    }
  }

  fun downloadLanguage(languageCode: String) {
    modelManager.startManualDownload(languageCode) { result ->
      viewModelScope.launch {
        result.onSuccess { lang ->
          prefsRepo.updateSelectedSttLanguage(lang.code)
          _events.emit(
            LibraryEvent.ShowToast("${lang.displayName} saved to ${lang.backupRelativePath} & ready")
          )
        }.onFailure { err ->
          _events.emit(LibraryEvent.ShowToast(err.message ?: "Language download failed"))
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
          _events.emit(LibraryEvent.ShowToast("${lang.displayName} unpacked & ready"))
        }.onFailure { err ->
          _events.emit(LibraryEvent.ShowToast(err.message ?: "Failed to unpack model"))
        }
      }
    }
  }

  fun restoreLanguageFromZip(uri: Uri) {
    viewModelScope.launch {
      modelManager.restoreFromZipUri(uri)
        .onSuccess { lang ->
          prefsRepo.updateSelectedSttLanguage(lang.code)
          _events.emit(LibraryEvent.ShowToast("Restored ${lang.displayName} offline model"))
        }
        .onFailure { err ->
          _events.emit(LibraryEvent.ShowToast(err.message ?: "Could not restore language ZIP"))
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
        _events.emit(LibraryEvent.ShowToast(msg))
      }
    }
  }

  fun selectTranslateLanguage(languageCode: String) {
    viewModelScope.launch {
      val norm = TranslationLanguageCatalog.normalizeCode(languageCode)
      prefsRepo.updateSelectedTranslateLanguage(norm)
      val lang = TranslationLanguageCatalog.findByCode(norm)
      _events.emit(LibraryEvent.ShowToast("Translate target: ${lang.displayName}"))
    }
  }

  fun downloadTranslateLanguage(languageCode: String) {
    translationModelManager.startManualDownload(languageCode) { result ->
      viewModelScope.launch {
        result.onSuccess { lang ->
          prefsRepo.updateSelectedTranslateLanguage(lang.code)
          val state = translationModelManager.modelStates.value[lang.code]
          val savedMsg = if ((state as? TranslationModelState.Downloaded)?.savedInDownloads == true) {
            "${lang.displayName} saved to ${lang.backupRelativePath} & ready"
          } else {
            "${lang.displayName} translation ready offline"
          }
          _events.emit(LibraryEvent.ShowToast(savedMsg))
        }.onFailure { err ->
          _events.emit(LibraryEvent.ShowToast(err.message ?: "Translation model download failed"))
        }
      }
    }
  }

  fun cancelTranslateDownload(languageCode: String) {
    translationModelManager.cancelDownload(languageCode)
  }

  fun backupTranslateLanguage(languageCode: String) {
    translationModelManager.backupDownloadedModel(languageCode) { result ->
      viewModelScope.launch {
        result.onSuccess { lang ->
          _events.emit(LibraryEvent.ShowToast("Backed up ${lang.displayName} to ${lang.backupRelativePath}"))
        }.onFailure { err ->
          _events.emit(LibraryEvent.ShowToast(err.message ?: "Could not back up translation pack"))
        }
      }
    }
  }

  fun restoreSavedTranslateLanguage(languageCode: String) {
    translationModelManager.restoreSavedBackup(languageCode) { result ->
      viewModelScope.launch {
        result.onSuccess { lang ->
          prefsRepo.updateSelectedTranslateLanguage(lang.code)
          _events.emit(LibraryEvent.ShowToast("Restored ${lang.displayName} translation pack"))
        }.onFailure { err ->
          _events.emit(LibraryEvent.ShowToast(err.message ?: "Could not restore translation backup"))
        }
      }
    }
  }

  fun restoreTranslateLanguageFromZip(uri: Uri) {
    viewModelScope.launch {
      translationModelManager.restoreFromZipUri(uri)
        .onSuccess { lang ->
          val state = translationModelManager.modelStates.value[lang.code]
          if (state is TranslationModelState.Downloaded) {
            prefsRepo.updateSelectedTranslateLanguage(lang.code)
            _events.emit(LibraryEvent.ShowToast("Restored ${lang.displayName} translation pack"))
          } else {
            _events.emit(LibraryEvent.ShowToast("Saved ${lang.displayName} backup to ${lang.backupRelativePath}"))
          }
        }
        .onFailure { err ->
          _events.emit(LibraryEvent.ShowToast(err.message ?: "Could not restore translation ZIP"))
        }
    }
  }

  fun deleteTranslateLanguage(languageCode: String, deleteBackup: Boolean = false) {
    translationModelManager.deleteModel(languageCode, deleteBackupInDownloads = deleteBackup) { result ->
      viewModelScope.launch {
        result.onSuccess { lang ->
          val msg = if (deleteBackup) {
            "Deleted ${lang.displayName} translation & backup"
          } else {
            "Removed ${lang.displayName} cache (backup kept in Downloads)"
          }
          _events.emit(LibraryEvent.ShowToast(msg))
        }.onFailure { err ->
          _events.emit(LibraryEvent.ShowToast(err.message ?: "Failed to delete translation model"))
        }
      }
    }
  }

  fun cancelTranscription() {
    sttEngine.cancel()
  }

  fun dismissTranscriptionBanner() {
    sttEngine.clearTerminalState()
  }

  fun updateVideoDecoderMode(mode: VideoDecoderMode) {
    viewModelScope.launch {
      prefsRepo.updateVideoDecoderMode(mode)
    }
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

  fun refreshStorageOverview() {
    viewModelScope.launch {
      val thumbStats = thumbnailLoader.getCacheStats()
      val (sttCount, sttBytes) = modelManager.getInternalStorageStats()
      val translateCount = translationModelManager.getDownloadedCount()
      val (_, trBackupBytes) = translationModelManager.getBackupStorageStats()
      _storageOverview.value = StorageOverview(
        thumbnailCount = thumbStats.count,
        thumbnailBytes = thumbStats.sizeBytes,
        sttModelCount = sttCount,
        sttModelBytes = sttBytes,
        translationModelCount = translateCount,
        translationBackupBytes = trBackupBytes
      )
    }
  }

  fun clearThumbnailCache() {
    if (_isClearingThumbnailCache.value) return
    _isClearingThumbnailCache.value = true
    viewModelScope.launch {
      try {
        val clearedStats: ThumbnailCacheStats = thumbnailLoader.clearAllCaches()
        val (sttCount, sttBytes) = modelManager.getInternalStorageStats()
        val translateCount = translationModelManager.getDownloadedCount()
        val (_, trBackupBytes) = translationModelManager.getBackupStorageStats()
        _storageOverview.value = StorageOverview(
          thumbnailCount = clearedStats.count,
          thumbnailBytes = clearedStats.sizeBytes,
          sttModelCount = sttCount,
          sttModelBytes = sttBytes,
          translationModelCount = translateCount,
          translationBackupBytes = trBackupBytes
        )
        _events.emit(LibraryEvent.ShowToast("Thumbnail cache cleared"))
      } finally {
        _isClearingThumbnailCache.value = false
      }
    }
  }

  fun updateVolumeBoostPercent(percent: Int) {
    viewModelScope.launch {
      prefsRepo.updateVolumeBoostPercent(percent)
    }
  }

  fun updateAppLanguage(language: AppLanguage) {
    viewModelScope.launch {
      prefsRepo.updateAppLanguage(language)
    }
  }

  fun updateGithubRepo(rawRepo: String) {
    viewModelScope.launch {
      prefsRepo.updateGithubRepo(AppUpdateChecker.normalizeRepoSlug(rawRepo))
      if (_updateCheckState.value !is UpdateCheckState.Idle) {
        _updateCheckState.value = UpdateCheckState.Idle
      }
    }
  }

  fun checkForUpdates(rawRepo: String = uiState.value.prefs.githubRepo) {
    if (_updateCheckState.value is UpdateCheckState.Checking) return
    val normalized = AppUpdateChecker.normalizeRepoSlug(rawRepo)
    viewModelScope.launch {
      if (normalized != uiState.value.prefs.githubRepo) {
        prefsRepo.updateGithubRepo(normalized)
      }
      _updateCheckState.value = UpdateCheckState.Checking
      _updateCheckState.value = AppUpdateChecker.checkLatestRelease(
        rawRepo = normalized,
        currentVersion = BuildConfig.VERSION_NAME
      )
    }
  }

  fun setFolderLocked(folderUri: String, locked: Boolean) {
    viewModelScope.launch {
      prefsRepo.setFolderLocked(folderUri, locked)
      _events.emit(
        LibraryEvent.ShowToast(
          if (locked) "Folder locked" else "Folder unlocked"
        )
      )
    }
  }

  fun setNewPin(pin: String, pendingLockFolderUri: String? = null) {
    viewModelScope.launch {
      val salt = AppSecurity.generateSalt()
      val hash = AppSecurity.hashPin(pin, salt)
      prefsRepo.setPinHash(hash, salt)
      if (!pendingLockFolderUri.isNullOrBlank()) {
        prefsRepo.setFolderLocked(pendingLockFolderUri, true)
        _events.emit(LibraryEvent.ShowToast("PIN set & folder locked"))
      } else {
        _events.emit(LibraryEvent.ShowToast("Private folder PIN saved"))
      }
    }
  }

  fun verifyPin(pin: String): Boolean {
    val prefs = uiState.value.prefs
    return AppSecurity.verifyPin(pin, prefs.pinSalt, prefs.pinHash)
  }

  fun clearPin() {
    viewModelScope.launch {
      val lockedUris = uiState.value.prefs.lockedFolderUris
      lockedUris.forEach { uri -> prefsRepo.setFolderLocked(uri, false) }
      prefsRepo.clearPin()
      _events.emit(LibraryEvent.ShowToast("PIN removed & folders unlocked"))
    }
  }

  fun updateBiometricLockEnabled(enabled: Boolean) {
    viewModelScope.launch {
      prefsRepo.updateBiometricLockEnabled(enabled)
    }
  }

  fun requestExportSrt(trackId: Long) {
    viewModelScope.launch {
      val offset = uiState.value.prefs.syncOffsetMs
      runCatching { subtitleRepo.buildSrtString(trackId, offset) }
        .onSuccess { (fileName, _) ->
          val export = PendingSrtExport(trackId, fileName, offset)
          pendingExport = export
          _events.emit(LibraryEvent.LaunchCreateSrt(export))
        }
        .onFailure {
          _events.emit(LibraryEvent.ShowToast("Could not prepare SRT export."))
        }
    }
  }

  fun completeExportSrt(targetUri: Uri) {
    val export = pendingExport ?: return
    pendingExport = null
    viewModelScope.launch {
      subtitleRepo.writeSrtToUri(export.trackId, targetUri, export.offsetMs)
        .onSuccess { name -> _events.emit(LibraryEvent.ShowToast("Saved $name")) }
        .onFailure { _events.emit(LibraryEvent.ShowToast(it.message ?: "Export failed")) }
    }
  }

  fun shareTrackSrt(trackId: Long) {
    viewModelScope.launch {
      val offset = uiState.value.prefs.syncOffsetMs
      subtitleRepo.createShareIntent(trackId, offset)
        .onSuccess { intent -> _events.emit(LibraryEvent.LaunchShareIntent(intent)) }
        .onFailure { _events.emit(LibraryEvent.ShowToast(it.message ?: "Share failed")) }
    }
  }

  fun deleteSubtitleTrack(trackId: Long, videoUri: String) {
    viewModelScope.launch {
      subtitleRepo.deleteTrack(trackId, videoUri)
      _events.emit(LibraryEvent.ShowToast("Subtitle track deleted"))
    }
  }

  private fun matchesFilter(video: VideoBrowserItem, filter: VideoQuickFilter): Boolean =
    when (filter) {
      VideoQuickFilter.ALL -> true
      VideoQuickFilter.SUBTITLED -> video.hasSubtitles
      VideoQuickFilter.UNWATCHED -> video.lastPositionMs <= 1_000L
      VideoQuickFilter.IN_PROGRESS -> video.lastPositionMs > 1_000L && video.resumeProgress < 0.96f
    }

  private fun matchesQuery(video: VideoBrowserItem, query: String): Boolean =
    video.title.lowercase().contains(query) ||
      video.extension.lowercase().contains(query) ||
      video.displayPath.lowercase().contains(query)

  private data class QuerySlice(
    val isSearchOpen: Boolean,
    val query: String,
    val filter: VideoQuickFilter,
    val prefs: SubtitleStylePrefs
  )

  private fun sortVideos(
    videos: List<VideoBrowserItem>,
    order: SortOrder,
    direction: SortDirection
  ): List<VideoBrowserItem> {
    if (videos.size <= 1) return videos
    val comparator: Comparator<VideoBrowserItem> = when (order) {
      SortOrder.TITLE -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }
      SortOrder.DATE -> compareBy { it.lastModifiedMs }
      SortOrder.DURATION -> compareBy { it.durationMs }
      SortOrder.SIZE -> compareBy { it.sizeBytes }
      SortOrder.TYPE -> compareBy<VideoBrowserItem, String>(String.CASE_INSENSITIVE_ORDER) { it.extension }
        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
      SortOrder.PATH -> compareBy<VideoBrowserItem, String>(String.CASE_INSENSITIVE_ORDER) { it.displayPath }
        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
    }
    return videos.sortedWith(if (direction == SortDirection.DESC) comparator.reversed() else comparator)
  }

  private data class NavSlice(
    val tab: LibraryTab,
    val crumb: List<FolderNavNode>,
    val subfolders: List<FolderBrowserItem>,
    val videos: List<VideoBrowserItem>,
    val folderLoadState: FolderLoadState
  )

  private data class CachedLibrarySlice(
    val autoFolders: List<FolderBrowserItem>,
    val deviceVideos: List<VideoBrowserItem>,
    val safFolders: List<FolderBrowserItem>,
    val recentVideos: List<VideoBrowserItem>
  )

  private data class SubSttSlice(
    val tracks: List<SubtitleTrackOverview>,
    val sttState: TranscriptionState,
    val modelStates: Map<String, LanguageModelState>,
    val translationModelStates: Map<String, TranslationModelState>
  )

  class Factory(
    private val mediaRepo: MediaLibraryRepository,
    private val subtitleRepo: SubtitleRepository,
    private val prefsRepo: PreferencesRepository,
    private val sttEngine: OfflineSttEngine,
    private val modelManager: VoskModelManager,
    private val translationModelManager: TranslationModelManager,
    private val thumbnailLoader: ThumbnailLoader
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return LibraryViewModel(
        mediaRepo,
        subtitleRepo,
        prefsRepo,
        sttEngine,
        modelManager,
        translationModelManager,
        thumbnailLoader
      ) as T
    }
  }
}

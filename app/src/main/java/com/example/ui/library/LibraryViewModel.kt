package com.example.ui.library

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.FolderBrowserItem
import com.example.data.model.LibraryDisplayMode
import com.example.data.model.SortDirection
import com.example.data.model.SortOrder
import com.example.data.model.SubtitleStylePrefs
import com.example.data.model.SubtitleTrackOverview
import com.example.data.model.TranscriptionState
import com.example.data.model.VideoBrowserItem
import com.example.data.model.ViewMode
import com.example.data.prefs.PreferencesRepository
import com.example.data.repository.MediaLibraryRepository
import com.example.data.repository.SubtitleRepository
import com.example.data.subtitle.OfflineSttEngine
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
data class LibraryUiState(
  val activeTab: LibraryTab = LibraryTab.LIBRARY,
  val breadcrumb: List<FolderNavNode> = emptyList(),
  val hasVideoPermission: Boolean = false,
  val hasLoadedCache: Boolean = false,
  val isScanningDevice: Boolean = false,
  val rootFolders: List<FolderBrowserItem> = emptyList(),
  val allVideos: List<VideoBrowserItem> = emptyList(),
  val currentSubfolders: List<FolderBrowserItem> = emptyList(),
  val currentVideos: List<VideoBrowserItem> = emptyList(),
  val recentVideos: List<VideoBrowserItem> = emptyList(),
  val subtitleTracks: List<SubtitleTrackOverview> = emptyList(),
  val isLoadingFolder: Boolean = false,
  val isSearchOpen: Boolean = false,
  val searchQuery: String = "",
  val prefs: SubtitleStylePrefs = SubtitleStylePrefs(),
  val transcriptionState: TranscriptionState = TranscriptionState.Idle
) {
  val isInsideFolder: Boolean get() = breadcrumb.isNotEmpty()
  val currentFolderNode: FolderNavNode? get() = breadcrumb.lastOrNull()
  val isVideosOnlyMode: Boolean get() = prefs.libraryDisplayMode == LibraryDisplayMode.VIDEOS
}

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
  private val sttEngine: OfflineSttEngine
) : ViewModel() {

  private val _activeTab = MutableStateFlow(LibraryTab.LIBRARY)
  private val _breadcrumb = MutableStateFlow<List<FolderNavNode>>(emptyList())
  private val _hasVideoPermission = MutableStateFlow(false)
  private val _hasLoadedCache = MutableStateFlow(false)
  private val _isScanningDevice = MutableStateFlow(false)
  private val _safSubfolders = MutableStateFlow<List<FolderBrowserItem>>(emptyList())
  private val _safVideos = MutableStateFlow<List<VideoBrowserItem>>(emptyList())
  private val _isLoadingFolder = MutableStateFlow(false)
  private val _isSearchOpen = MutableStateFlow(false)
  private val _searchQuery = MutableStateFlow("")

  private val _events = MutableSharedFlow<LibraryEvent>()
  val events = _events.asSharedFlow()

  private var latestTrackCounts: Map<String, Int> = emptyMap()
  private var mediaObserverJob: Job? = null
  private var activeScanJob: Job? = null
  private val _pendingExport = MutableStateFlow<PendingSrtExport?>(null)
  val pendingExport: StateFlow<PendingSrtExport?> = _pendingExport.asStateFlow()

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
    _isLoadingFolder
  ) { tab, crumb, subfolders, videos, loading ->
    NavSlice(tab, crumb, subfolders, videos, loading)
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
    _searchQuery,
    prefsRepo.prefsFlow
  ) { open, q, prefs ->
    Triple(open, q, prefs)
  }

  val uiState: StateFlow<LibraryUiState> = combine(
    navFlow,
    cachedLibraryFlow,
    statusFlow,
    queryFlow,
    combine(subtitleRepo.allTrackOverviews, sttEngine.state) { t, s -> t to s }
  ) { nav, cache, status, qState, subAndStt ->
    val (hasPerm, loadedCache, scanning) = status
    val (searchOpen, rawQuery, prefs) = qState
    val (tracks, sttState) = subAndStt
    val query = rawQuery.trim().lowercase()

    val mergedFolders = cache.autoFolders + cache.safFolders
    val filteredFolders = if (query.isEmpty()) mergedFolders else mergedFolders.filter {
      it.name.lowercase().contains(query) || it.displayPath.lowercase().contains(query)
    }

    val filteredAllVideos = sortVideos(
      if (query.isEmpty()) cache.deviceVideos else cache.deviceVideos.filter { matchesQuery(it, query) },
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
      if (query.isEmpty()) rawVideos else rawVideos.filter { matchesQuery(it, query) },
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

    LibraryUiState(
      activeTab = nav.tab,
      breadcrumb = nav.crumb,
      hasVideoPermission = hasPerm,
      hasLoadedCache = loadedCache,
      isScanningDevice = scanning,
      rootFolders = filteredFolders,
      allVideos = filteredAllVideos,
      currentSubfolders = filteredSubfolders,
      currentVideos = filteredCurrentVideos,
      recentVideos = filteredRecent,
      subtitleTracks = filteredTracks,
      isLoadingFolder = nav.loading,
      isSearchOpen = searchOpen,
      searchQuery = rawQuery,
      prefs = prefs,
      transcriptionState = sttState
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
        _breadcrumb.value = emptyList()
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
        _breadcrumb.value = emptyList()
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
      val node = FolderNavNode(
        rootTreeUri = folder.uri,
        folderUri = folder.uri,
        title = folder.name,
        isMediaStoreBucket = true,
        displayPath = folder.displayPath
      )
      _safSubfolders.value = emptyList()
      _safVideos.value = emptyList()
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
      _breadcrumb.value = emptyList()
      _safSubfolders.value = emptyList()
      _safVideos.value = emptyList()
      return
    }
    val next = _breadcrumb.value.take(index + 1)
    _breadcrumb.value = next
    val target = next.lastOrNull() ?: return
    if (!target.isMediaStoreBucket) {
      loadSafNode(target)
    }
  }

  fun navigateUpFolder(): Boolean {
    val current = _breadcrumb.value
    if (current.isEmpty()) return false
    if (current.size == 1) {
      _breadcrumb.value = emptyList()
      _safSubfolders.value = emptyList()
      _safVideos.value = emptyList()
    } else {
      val parent = current.dropLast(1)
      _breadcrumb.value = parent
      val target = parent.last()
      if (!target.isMediaStoreBucket) {
        loadSafNode(target)
      }
    }
    return true
  }

  private fun loadSafNode(node: FolderNavNode) {
    viewModelScope.launch {
      _isLoadingFolder.value = true
      val contents = mediaRepo.loadFolderContents(
        rootTreeUriString = node.rootTreeUri,
        folderDocumentUriString = node.folderUri,
        folderDisplayPath = node.displayPath,
        subtitleCountMap = latestTrackCounts
      )
      _safSubfolders.value = contents.subfolders
      _safVideos.value = contents.videos
      _isLoadingFolder.value = false

      contents.videos.forEach { video ->
        if (video.durationMs == 0L || video.width == 0) {
          val enriched = mediaRepo.enrichVideoMetadataIfNeeded(video.uri)
          if (enriched != null) {
            _safVideos.value = _safVideos.value.map { item ->
              if (item.uri == enriched.uri) {
                item.copy(
                  durationMs = enriched.durationMs,
                  width = enriched.width,
                  height = enriched.height
                )
              } else item
            }
          }
        }
      }
    }
  }

  fun openExternalVideo(uri: Uri) {
    viewModelScope.launch {
      val video = mediaRepo.registerExternalVideo(uri)
      _events.emit(LibraryEvent.LaunchPlayer(video.uri, video.title))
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
    sttEngine.startEnglishTranscription(videoUri, videoTitle)
  }

  fun cancelTranscription() {
    sttEngine.cancel()
  }

  fun dismissTranscriptionBanner() {
    sttEngine.clearTerminalState()
  }

  fun requestExportSrt(trackId: Long) {
    viewModelScope.launch {
      val offset = uiState.value.prefs.syncOffsetMs
      runCatching { subtitleRepo.buildSrtString(trackId, offset) }
        .onSuccess { (fileName, _) ->
          val export = PendingSrtExport(trackId, fileName, offset)
          _pendingExport.value = export
          _events.emit(LibraryEvent.LaunchCreateSrt(export))
        }
        .onFailure {
          _events.emit(LibraryEvent.ShowToast("Could not prepare SRT export."))
        }
    }
  }

  fun completeExportSrt(targetUri: Uri) {
    val export = _pendingExport.value ?: return
    _pendingExport.value = null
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

  private fun matchesQuery(video: VideoBrowserItem, query: String): Boolean =
    video.title.lowercase().contains(query) ||
      video.extension.lowercase().contains(query) ||
      video.displayPath.lowercase().contains(query)

  private fun sortVideos(
    videos: List<VideoBrowserItem>,
    order: SortOrder,
    direction: SortDirection
  ): List<VideoBrowserItem> {
    if (videos.size <= 1) return videos
    val sorted = when (order) {
      SortOrder.TITLE -> videos.sortedBy { it.title.lowercase() }
      SortOrder.DATE -> videos.sortedBy { it.lastModifiedMs }
      SortOrder.DURATION -> videos.sortedBy { it.durationMs }
      SortOrder.SIZE -> videos.sortedBy { it.sizeBytes }
      SortOrder.TYPE -> videos.sortedWith(compareBy({ it.extension.lowercase() }, { it.title.lowercase() }))
      SortOrder.PATH -> videos.sortedWith(compareBy({ it.displayPath.lowercase() }, { it.title.lowercase() }))
    }
    return if (direction == SortDirection.DESC) sorted.asReversed() else sorted
  }

  private data class NavSlice(
    val tab: LibraryTab,
    val crumb: List<FolderNavNode>,
    val subfolders: List<FolderBrowserItem>,
    val videos: List<VideoBrowserItem>,
    val loading: Boolean
  )

  private data class CachedLibrarySlice(
    val autoFolders: List<FolderBrowserItem>,
    val deviceVideos: List<VideoBrowserItem>,
    val safFolders: List<FolderBrowserItem>,
    val recentVideos: List<VideoBrowserItem>
  )

  class Factory(
    private val mediaRepo: MediaLibraryRepository,
    private val subtitleRepo: SubtitleRepository,
    private val prefsRepo: PreferencesRepository,
    private val sttEngine: OfflineSttEngine
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return LibraryViewModel(mediaRepo, subtitleRepo, prefsRepo, sttEngine) as T
    }
  }
}

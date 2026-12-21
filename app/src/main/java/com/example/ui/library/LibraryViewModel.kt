package com.example.ui.library

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.FolderBrowserItem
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
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LibraryTab(val label: String) {
  FOLDERS("Folders"),
  RECENT("Recent"),
  SUBTITLES("Subtitles")
}

data class FolderNavNode(
  val rootTreeUri: String,
  val folderUri: String,
  val title: String
)

data class PendingSrtExport(
  val trackId: Long,
  val suggestedFileName: String,
  val offsetMs: Long
)

data class LibraryUiState(
  val activeTab: LibraryTab = LibraryTab.FOLDERS,
  val breadcrumb: List<FolderNavNode> = emptyList(),
  val rootFolders: List<FolderBrowserItem> = emptyList(),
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
}

sealed interface LibraryEvent {
  data class ShowToast(val message: String) : LibraryEvent
  data class LaunchPlayer(val videoUri: String, val videoTitle: String) : LibraryEvent
  data class LaunchShareIntent(val intent: Intent) : LibraryEvent
  data class LaunchCreateSrt(val export: PendingSrtExport) : LibraryEvent
}

class LibraryViewModel(
  private val mediaRepo: MediaLibraryRepository,
  private val subtitleRepo: SubtitleRepository,
  private val prefsRepo: PreferencesRepository,
  private val sttEngine: OfflineSttEngine
) : ViewModel() {

  private val _activeTab = MutableStateFlow(LibraryTab.FOLDERS)
  private val _breadcrumb = MutableStateFlow<List<FolderNavNode>>(emptyList())
  private val _rawSubfolders = MutableStateFlow<List<FolderBrowserItem>>(emptyList())
  private val _rawVideos = MutableStateFlow<List<VideoBrowserItem>>(emptyList())
  private val _isLoadingFolder = MutableStateFlow(false)
  private val _isSearchOpen = MutableStateFlow(false)
  private val _searchQuery = MutableStateFlow("")

  private val _events = MutableSharedFlow<LibraryEvent>()
  val events = _events.asSharedFlow()

  private var latestTrackCounts: Map<String, Int> = emptyMap()
  private val _pendingExport = MutableStateFlow<PendingSrtExport?>(null)
  val pendingExport: StateFlow<PendingSrtExport?> = _pendingExport.asStateFlow()

  init {
    viewModelScope.launch {
      subtitleRepo.trackCountsByVideo.collect { counts ->
        latestTrackCounts = counts
        _rawVideos.value = _rawVideos.value.map { video ->
          video.copy(subtitleTrackCount = counts[video.uri] ?: 0)
        }
      }
    }
  }

  private val folderAndSearchFlow = combine(
    _activeTab,
    _breadcrumb,
    _rawSubfolders,
    _rawVideos,
    _isLoadingFolder
  ) { tab, crumb, subfolders, videos, loading ->
    Tuple5(tab, crumb, subfolders, videos, loading)
  }

  private val queryFlow = combine(_isSearchOpen, _searchQuery, prefsRepo.prefsFlow) { open, q, prefs ->
    Triple(open, q, prefs)
  }

  val uiState: StateFlow<LibraryUiState> = combine(
    folderAndSearchFlow,
    queryFlow,
    mediaRepo.rootFoldersFlow,
    mediaRepo.recentVideosFlow,
    combine(subtitleRepo.allTrackOverviews, sttEngine.state) { t, s -> t to s }
  ) { fState, qState, rootFolders, recentVideos, subAndStt ->
    val (tab, crumb, subfolders, videos, loading) = fState
    val (searchOpen, rawQuery, prefs) = qState
    val (tracks, sttState) = subAndStt
    val query = rawQuery.trim().lowercase()

    val filteredRoots = if (query.isEmpty()) rootFolders else rootFolders.filter {
      it.name.lowercase().contains(query)
    }
    val filteredSubfolders = if (query.isEmpty()) subfolders else subfolders.filter {
      it.name.lowercase().contains(query)
    }
    val filteredVideos = sortVideos(
      if (query.isEmpty()) videos else videos.filter { it.title.lowercase().contains(query) },
      prefs.sortOrder
    )
    val filteredRecent = if (query.isEmpty()) recentVideos else recentVideos.filter {
      it.title.lowercase().contains(query)
    }
    val filteredTracks = if (query.isEmpty()) tracks else tracks.filter {
      it.videoTitle.lowercase().contains(query) ||
        it.label.lowercase().contains(query) ||
        it.sampleText.lowercase().contains(query)
    }

    LibraryUiState(
      activeTab = tab,
      breadcrumb = crumb,
      rootFolders = filteredRoots,
      currentSubfolders = filteredSubfolders,
      currentVideos = filteredVideos,
      recentVideos = filteredRecent,
      subtitleTracks = filteredTracks,
      isLoadingFolder = loading,
      isSearchOpen = searchOpen,
      searchQuery = rawQuery,
      prefs = prefs,
      transcriptionState = sttState
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = LibraryUiState()
  )

  fun selectTab(tab: LibraryTab) {
    _activeTab.value = tab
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
      prefsRepo.updateSortOrder(order)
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
      if (crumb != null) {
        loadNode(crumb)
      } else {
        uiState.value.rootFolders.forEach { mediaRepo.refreshLinkedFolder(it.uri) }
      }
    }
  }

  fun openRootFolder(folder: FolderBrowserItem) {
    val node = FolderNavNode(rootTreeUri = folder.uri, folderUri = folder.uri, title = folder.name)
    _breadcrumb.value = listOf(node)
    loadNode(node)
  }

  fun openSubfolder(folder: FolderBrowserItem) {
    val currentRoot = _breadcrumb.value.lastOrNull()?.rootTreeUri ?: return
    val node = FolderNavNode(rootTreeUri = currentRoot, folderUri = folder.uri, title = folder.name)
    _breadcrumb.value = _breadcrumb.value + node
    loadNode(node)
  }

  fun navigateBreadcrumbTo(index: Int) {
    if (index < 0) {
      _breadcrumb.value = emptyList()
      _rawSubfolders.value = emptyList()
      _rawVideos.value = emptyList()
      return
    }
    val next = _breadcrumb.value.take(index + 1)
    _breadcrumb.value = next
    next.lastOrNull()?.let { loadNode(it) }
  }

  fun navigateUpFolder(): Boolean {
    val current = _breadcrumb.value
    if (current.isEmpty()) return false
    if (current.size == 1) {
      _breadcrumb.value = emptyList()
      _rawSubfolders.value = emptyList()
      _rawVideos.value = emptyList()
    } else {
      val parent = current.dropLast(1)
      _breadcrumb.value = parent
      loadNode(parent.last())
    }
    return true
  }

  private fun loadNode(node: FolderNavNode) {
    viewModelScope.launch {
      _isLoadingFolder.value = true
      val contents = mediaRepo.loadFolderContents(
        rootTreeUriString = node.rootTreeUri,
        folderDocumentUriString = node.folderUri,
        subtitleCountMap = latestTrackCounts
      )
      _rawSubfolders.value = contents.subfolders
      _rawVideos.value = contents.videos
      _isLoadingFolder.value = false

      // Enrich duration/resolution lazily in background for smooth display
      contents.videos.forEach { video ->
        if (video.durationMs == 0L || video.width == 0) {
          val enriched = mediaRepo.enrichVideoMetadataIfNeeded(video.uri)
          if (enriched != null) {
            _rawVideos.value = _rawVideos.value.map { item ->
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
      _rawVideos.value = _rawVideos.value.map {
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

  private fun sortVideos(videos: List<VideoBrowserItem>, order: SortOrder): List<VideoBrowserItem> =
    when (order) {
      SortOrder.NAME -> videos.sortedBy { it.title.lowercase() }
      SortOrder.DATE -> videos.sortedByDescending { it.lastModifiedMs }
      SortOrder.DURATION -> videos.sortedByDescending { it.durationMs }
      SortOrder.SIZE -> videos.sortedByDescending { it.sizeBytes }
    }

  private data class Tuple5<A, B, C, D, E>(
    val a: A,
    val b: B,
    val c: C,
    val d: D,
    val e: E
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

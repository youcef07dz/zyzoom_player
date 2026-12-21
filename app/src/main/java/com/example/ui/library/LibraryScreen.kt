package com.example.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.media.ThumbnailLoader
import com.example.data.model.SortOrder
import com.example.data.model.ViewMode
import com.example.ui.components.TranscriptionStatusBanner
import com.example.ui.theme.CyanMuted
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OnElectricCyan
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
  uiState: LibraryUiState,
  thumbnailLoader: ThumbnailLoader,
  onSelectTab: (LibraryTab) -> Unit,
  onAddFolderClick: () -> Unit,
  onOpenVideoClick: () -> Unit,
  onOpenRootFolder: (com.example.data.model.FolderBrowserItem) -> Unit,
  onOpenSubfolder: (com.example.data.model.FolderBrowserItem) -> Unit,
  onRemoveRootFolder: (String) -> Unit,
  onNavigateBreadcrumb: (Int) -> Unit,
  onNavigateUpFolder: () -> Boolean,
  onRefresh: () -> Unit,
  onToggleSearch: () -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onToggleViewMode: () -> Unit,
  onSortOrderChange: (SortOrder) -> Unit,
  onPlayVideo: (String, String) -> Unit,
  onGenerateSubtitles: (String, String) -> Unit,
  onResetProgress: (String) -> Unit,
  onCancelTranscription: () -> Unit,
  onDismissTranscription: () -> Unit,
  onExportSrt: (Long) -> Unit,
  onShareSrt: (Long) -> Unit,
  onDeleteTrack: (Long, String) -> Unit
) {
  BackHandler(enabled = uiState.activeTab == LibraryTab.FOLDERS && uiState.isInsideFolder) {
    onNavigateUpFolder()
  }

  var sortMenuOpen by remember { mutableStateOf(false) }

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxSize()
      .background(OledBlack)
  ) {
    val isWideScreen = maxWidth >= 600.dp

    Row(modifier = Modifier.fillMaxSize()) {
      if (isWideScreen) {
        NavigationRail(
          containerColor = ObsidianSurface,
          contentColor = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.fillMaxHeight()
        ) {
          Spacer(Modifier.height(16.dp))
          LibraryTab.entries.forEach { tab ->
            val selected = uiState.activeTab == tab
            NavigationRailItem(
              selected = selected,
              onClick = { onSelectTab(tab) },
              icon = {
                Icon(
                  imageVector = tabIcon(tab, selected),
                  contentDescription = tab.label
                )
              },
              label = { Text(tab.label) },
              colors = NavigationRailItemDefaults.colors(
                selectedIconColor = ElectricCyan,
                selectedTextColor = ElectricCyan,
                indicatorColor = CyanMuted,
                unselectedIconColor = TextSecondary,
                unselectedTextColor = TextSecondary
              )
            )
          }
        }
      }

      Scaffold(
        modifier = Modifier.weight(1f),
        containerColor = OledBlack,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .background(
                Brush.verticalGradient(
                  colors = listOf(Color(0xFF06161C), OledBlack)
                )
              )
          ) {
            TopAppBar(
              colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                titleContentColor = MaterialTheme.colorScheme.onBackground
              ),
              navigationIcon = {
                if (uiState.activeTab == LibraryTab.FOLDERS && uiState.isInsideFolder) {
                  IconButton(
                    onClick = { onNavigateUpFolder() },
                    modifier = Modifier.testTag("folder_back_button")
                  ) {
                    Icon(
                      imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                      contentDescription = stringResource(R.string.cd_back),
                      tint = MaterialTheme.colorScheme.onSurface
                    )
                  }
                }
              },
              title = {
                if (uiState.activeTab == LibraryTab.FOLDERS && uiState.isInsideFolder) {
                  Text(
                    text = uiState.currentFolderNode?.title ?: stringResource(R.string.nav_folders),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                } else {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                      shape = RoundedCornerShape(8.dp),
                      color = CyanMuted,
                      border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                      modifier = Modifier.size(30.dp)
                    ) {
                      Box(contentAlignment = Alignment.Center) {
                        Icon(
                          imageVector = Icons.Rounded.Subtitles,
                          contentDescription = null,
                          tint = ElectricCyan,
                          modifier = Modifier.size(18.dp)
                        )
                      }
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                      text = if (uiState.activeTab == LibraryTab.FOLDERS) {
                        stringResource(R.string.app_name)
                      } else {
                        uiState.activeTab.label
                      },
                      style = MaterialTheme.typography.headlineMedium,
                      fontWeight = FontWeight.Bold
                    )
                  }
                }
              },
              actions = {
                IconButton(
                  onClick = onToggleSearch,
                  modifier = Modifier.testTag("search_toggle_button")
                ) {
                  Icon(
                    imageVector = if (uiState.isSearchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                    contentDescription = stringResource(R.string.cd_search),
                    tint = MaterialTheme.colorScheme.onSurface
                  )
                }
                if (uiState.activeTab == LibraryTab.FOLDERS && uiState.isInsideFolder) {
                  IconButton(
                    onClick = onToggleViewMode,
                    modifier = Modifier.testTag("view_mode_toggle_button")
                  ) {
                    Icon(
                      imageVector = if (uiState.prefs.viewMode == ViewMode.LIST) {
                        Icons.Rounded.GridView
                      } else {
                        Icons.AutoMirrored.Rounded.ViewList
                      },
                      contentDescription = stringResource(R.string.cd_toggle_view),
                      tint = MaterialTheme.colorScheme.onSurface
                    )
                  }
                  Box {
                    IconButton(
                      onClick = { sortMenuOpen = true },
                      modifier = Modifier.testTag("sort_button")
                    ) {
                      Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                        contentDescription = stringResource(R.string.cd_sort),
                        tint = MaterialTheme.colorScheme.onSurface
                      )
                    }
                    DropdownMenu(
                      expanded = sortMenuOpen,
                      onDismissRequest = { sortMenuOpen = false },
                      containerColor = SlateElevated
                    ) {
                      SortOrder.entries.forEach { order ->
                        DropdownMenuItem(
                          text = {
                            Text(
                              text = order.label,
                              color = if (uiState.prefs.sortOrder == order) ElectricCyan else MaterialTheme.colorScheme.onSurface
                            )
                          },
                          onClick = {
                            sortMenuOpen = false
                            onSortOrderChange(order)
                          }
                        )
                      }
                    }
                  }
                } else if (uiState.activeTab == LibraryTab.FOLDERS) {
                  IconButton(
                    onClick = onOpenVideoClick,
                    modifier = Modifier.testTag("open_single_video_icon")
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.PlayCircleOutline,
                      contentDescription = stringResource(R.string.action_open_video),
                      tint = ElectricCyan
                    )
                  }
                  if (uiState.rootFolders.isNotEmpty()) {
                    IconButton(
                      onClick = onRefresh,
                      modifier = Modifier.testTag("refresh_folders_button")
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh folders",
                        tint = TextSecondary
                      )
                    }
                  }
                }
              }
            )

            AnimatedVisibility(visible = uiState.isSearchOpen) {
              OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Search folders, videos, or subtitles…", color = TextTertiary) },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = ElectricCyan) },
                trailingIcon = {
                  if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                      Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_clear_search),
                        tint = TextSecondary
                      )
                    }
                  }
                },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                  focusedContainerColor = SlateSurface,
                  unfocusedContainerColor = SlateSurface,
                  focusedBorderColor = ElectricCyan,
                  unfocusedBorderColor = HairlineBorder,
                  focusedTextColor = MaterialTheme.colorScheme.onSurface,
                  unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 6.dp)
                  .testTag("library_search_input")
              )
            }

            if (uiState.activeTab == LibraryTab.FOLDERS && uiState.isInsideFolder) {
              BreadcrumbBar(
                nodes = uiState.breadcrumb,
                onNavigate = onNavigateBreadcrumb
              )
            }
          }
        },
        floatingActionButton = {
          if (uiState.activeTab == LibraryTab.FOLDERS && !uiState.isInsideFolder && uiState.rootFolders.isNotEmpty()) {
            FloatingActionButton(
              onClick = onAddFolderClick,
              containerColor = ElectricCyan,
              contentColor = OnElectricCyan,
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.testTag("add_folder_fab")
            ) {
              Icon(
                imageVector = Icons.Rounded.CreateNewFolder,
                contentDescription = stringResource(R.string.action_add_folder)
              )
            }
          }
        },
        bottomBar = {
          if (!isWideScreen) {
            NavigationBar(
              containerColor = ObsidianSurface,
              tonalElevation = 0.dp
            ) {
              LibraryTab.entries.forEach { tab ->
                val selected = uiState.activeTab == tab
                NavigationBarItem(
                  selected = selected,
                  onClick = { onSelectTab(tab) },
                  icon = {
                    Icon(
                      imageVector = tabIcon(tab, selected),
                      contentDescription = tab.label
                    )
                  },
                  label = { Text(tab.label) },
                  colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = ElectricCyan,
                    selectedTextColor = ElectricCyan,
                    indicatorColor = CyanMuted,
                    unselectedIconColor = TextSecondary,
                    unselectedTextColor = TextSecondary
                  ),
                  modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                )
              }
            }
          }
        }
      ) { innerPadding ->
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
        ) {
          when (uiState.activeTab) {
            LibraryTab.FOLDERS -> {
              if (!uiState.isInsideFolder) {
                FoldersRootContent(
                  uiState = uiState,
                  thumbnailLoader = thumbnailLoader,
                  onAddFolderClick = onAddFolderClick,
                  onOpenVideoClick = onOpenVideoClick,
                  onOpenRootFolder = onOpenRootFolder,
                  onRemoveRootFolder = onRemoveRootFolder,
                  onPlayVideo = onPlayVideo
                )
              } else {
                FolderDetailContent(
                  uiState = uiState,
                  thumbnailLoader = thumbnailLoader,
                  onOpenSubfolder = onOpenSubfolder,
                  onPlayVideo = onPlayVideo,
                  onGenerateSubtitles = onGenerateSubtitles,
                  onResetProgress = onResetProgress
                )
              }
            }

            LibraryTab.RECENT -> RecentTabContent(
              uiState = uiState,
              thumbnailLoader = thumbnailLoader,
              onOpenVideoClick = onOpenVideoClick,
              onPlayVideo = onPlayVideo,
              onGenerateSubtitles = onGenerateSubtitles,
              onResetProgress = onResetProgress
            )

            LibraryTab.SUBTITLES -> SubtitlesTabContent(
              uiState = uiState,
              onPlayVideo = onPlayVideo,
              onExportSrt = onExportSrt,
              onShareSrt = onShareSrt,
              onDeleteTrack = onDeleteTrack
            )
          }

          TranscriptionStatusBanner(
            state = uiState.transcriptionState,
            onCancel = onCancelTranscription,
            onDismiss = onDismissTranscription,
            onOpenCompleted = onPlayVideo,
            modifier = Modifier
              .align(Alignment.BottomCenter)
              .padding(bottom = 8.dp)
          )
        }
      }
    }
  }
}

private fun tabIcon(tab: LibraryTab, selected: Boolean) = when (tab) {
  LibraryTab.FOLDERS -> if (selected) Icons.Rounded.Folder else Icons.Outlined.Folder
  LibraryTab.RECENT -> if (selected) Icons.Rounded.History else Icons.Outlined.History
  LibraryTab.SUBTITLES -> if (selected) Icons.Rounded.Subtitles else Icons.Outlined.Subtitles
}

@Composable
private fun BreadcrumbBar(
  nodes: List<FolderNavNode>,
  onNavigate: (Int) -> Unit
) {
  LazyRow(
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(2.dp)
  ) {
    item {
      Text(
        text = "Library",
        style = MaterialTheme.typography.labelLarge,
        color = TextSecondary,
        modifier = Modifier
          .clip(RoundedCornerShape(8.dp))
          .clickable { onNavigate(-1) }
          .padding(horizontal = 8.dp, vertical = 6.dp)
      )
    }
    itemsIndexed(nodes) { index, node ->
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Rounded.ChevronRight,
          contentDescription = null,
          tint = TextTertiary,
          modifier = Modifier.size(16.dp)
        )
        val isLast = index == nodes.lastIndex
        Text(
          text = node.title,
          style = MaterialTheme.typography.labelLarge,
          color = if (isLast) ElectricCyan else TextSecondary,
          maxLines = 1,
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = !isLast) { onNavigate(index) }
            .padding(horizontal = 8.dp, vertical = 6.dp)
        )
      }
    }
  }
}

@Composable
private fun FoldersRootContent(
  uiState: LibraryUiState,
  thumbnailLoader: ThumbnailLoader,
  onAddFolderClick: () -> Unit,
  onOpenVideoClick: () -> Unit,
  onOpenRootFolder: (com.example.data.model.FolderBrowserItem) -> Unit,
  onRemoveRootFolder: (String) -> Unit,
  onPlayVideo: (String, String) -> Unit
) {
  if (uiState.rootFolders.isEmpty() && uiState.recentVideos.isEmpty()) {
    EmptyLibraryHero(
      onAddFolderClick = onAddFolderClick,
      onOpenVideoClick = onOpenVideoClick
    )
    return
  }

  LazyColumn(
    contentPadding = PaddingValues(
      start = 16.dp,
      end = 16.dp,
      top = 8.dp,
      bottom = 96.dp
    ),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    if (uiState.recentVideos.isNotEmpty() && uiState.searchQuery.isBlank()) {
      item {
        SectionHeader(title = "Continue Watching")
      }
      item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          items(uiState.recentVideos.take(10), key = { it.uri }) { video ->
            ContinueWatchingCard(
              video = video,
              thumbnailLoader = thumbnailLoader,
              onClick = { onPlayVideo(video.uri, video.title) }
            )
          }
        }
      }
      item { Spacer(Modifier.height(4.dp)) }
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        SectionHeader(title = "Video Folders")
        Surface(
          shape = RoundedCornerShape(99.dp),
          color = SlateSurface,
          border = BorderStroke(1.dp, HairlineBorder)
        ) {
          Text(
            text = stringResource(R.string.label_offline_engine),
            style = MaterialTheme.typography.labelSmall,
            color = ElectricCyan,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
          )
        }
      }
    }

    if (uiState.rootFolders.isEmpty()) {
      item {
        OutlinedButton(
          onClick = onAddFolderClick,
          modifier = Modifier.fillMaxWidth(),
          border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f))
        ) {
          Icon(Icons.Rounded.CreateNewFolder, null, tint = ElectricCyan)
          Spacer(Modifier.width(8.dp))
          Text(stringResource(R.string.action_add_folder), color = ElectricCyan)
        }
      }
    } else {
      items(uiState.rootFolders, key = { it.uri }) { folder ->
        FolderRowCard(
          folder = folder,
          thumbnailLoader = thumbnailLoader,
          onClick = { onOpenRootFolder(folder) },
          onRemove = { onRemoveRootFolder(folder.uri) }
        )
      }
    }
  }
}

@Composable
private fun FolderDetailContent(
  uiState: LibraryUiState,
  thumbnailLoader: ThumbnailLoader,
  onOpenSubfolder: (com.example.data.model.FolderBrowserItem) -> Unit,
  onPlayVideo: (String, String) -> Unit,
  onGenerateSubtitles: (String, String) -> Unit,
  onResetProgress: (String) -> Unit
) {
  if (uiState.isLoadingFolder) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      CircularProgressIndicator(color = ElectricCyan)
    }
    return
  }

  if (uiState.currentSubfolders.isEmpty() && uiState.currentVideos.isEmpty()) {
    SimpleEmptyState(
      icon = Icons.Rounded.VideoLibrary,
      title = stringResource(R.string.empty_folder_title),
      body = stringResource(R.string.empty_folder_body)
    )
    return
  }

  if (uiState.prefs.viewMode == ViewMode.GRID && uiState.currentSubfolders.isEmpty()) {
    LazyVerticalGrid(
      columns = GridCells.Adaptive(minSize = 160.dp),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.fillMaxSize()
    ) {
      items(uiState.currentVideos, key = { it.uri }) { video ->
        VideoGridCard(
          video = video,
          thumbnailLoader = thumbnailLoader,
          onPlay = { onPlayVideo(video.uri, video.title) },
          onGenerateSubtitles = { onGenerateSubtitles(video.uri, video.title) }
        )
      }
    }
    return
  }

  LazyColumn(
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    if (uiState.currentSubfolders.isNotEmpty()) {
      item { SectionHeader(title = "Subfolders") }
      items(uiState.currentSubfolders, key = { it.uri }) { sub ->
        FolderRowCard(
          folder = sub,
          thumbnailLoader = thumbnailLoader,
          onClick = { onOpenSubfolder(sub) },
          onRemove = null
        )
      }
    }

    if (uiState.currentVideos.isNotEmpty()) {
      item {
        Spacer(Modifier.height(if (uiState.currentSubfolders.isNotEmpty()) 6.dp else 0.dp))
        SectionHeader(title = "Videos (${uiState.currentVideos.size})")
      }
      if (uiState.prefs.viewMode == ViewMode.GRID) {
        val chunked = uiState.currentVideos.chunked(2)
        items(chunked.size) { rowIdx ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            chunked[rowIdx].forEach { video ->
              VideoGridCard(
                video = video,
                thumbnailLoader = thumbnailLoader,
                onPlay = { onPlayVideo(video.uri, video.title) },
                onGenerateSubtitles = { onGenerateSubtitles(video.uri, video.title) },
                modifier = Modifier.weight(1f)
              )
            }
            if (chunked[rowIdx].size == 1) {
              Spacer(Modifier.weight(1f))
            }
          }
        }
      } else {
        items(uiState.currentVideos, key = { it.uri }) { video ->
          VideoListRowCard(
            video = video,
            thumbnailLoader = thumbnailLoader,
            onPlay = { onPlayVideo(video.uri, video.title) },
            onGenerateSubtitles = { onGenerateSubtitles(video.uri, video.title) },
            onResetProgress = { onResetProgress(video.uri) }
          )
        }
      }
    }
  }
}

@Composable
private fun RecentTabContent(
  uiState: LibraryUiState,
  thumbnailLoader: ThumbnailLoader,
  onOpenVideoClick: () -> Unit,
  onPlayVideo: (String, String) -> Unit,
  onGenerateSubtitles: (String, String) -> Unit,
  onResetProgress: (String) -> Unit
) {
  if (uiState.recentVideos.isEmpty()) {
    SimpleEmptyState(
      icon = Icons.Rounded.History,
      title = stringResource(R.string.empty_recent_title),
      body = stringResource(R.string.empty_recent_body),
      primaryActionLabel = stringResource(R.string.action_open_video),
      onPrimaryAction = onOpenVideoClick
    )
    return
  }

  LazyColumn(
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    items(uiState.recentVideos, key = { it.uri }) { video ->
      VideoListRowCard(
        video = video,
        thumbnailLoader = thumbnailLoader,
        onPlay = { onPlayVideo(video.uri, video.title) },
        onGenerateSubtitles = { onGenerateSubtitles(video.uri, video.title) },
        onResetProgress = { onResetProgress(video.uri) }
      )
    }
  }
}

@Composable
private fun SubtitlesTabContent(
  uiState: LibraryUiState,
  onPlayVideo: (String, String) -> Unit,
  onExportSrt: (Long) -> Unit,
  onShareSrt: (Long) -> Unit,
  onDeleteTrack: (Long, String) -> Unit
) {
  if (uiState.subtitleTracks.isEmpty()) {
    SimpleEmptyState(
      icon = Icons.Rounded.Subtitles,
      title = stringResource(R.string.empty_subtitles_title),
      body = stringResource(R.string.empty_subtitles_body)
    )
    return
  }

  LazyColumn(
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    items(uiState.subtitleTracks, key = { it.trackId }) { track ->
      SubtitleLibraryCard(
        track = track,
        onPlayVideo = { onPlayVideo(track.videoUri, track.videoTitle) },
        onExportSrt = { onExportSrt(track.trackId) },
        onShareSrt = { onShareSrt(track.trackId) },
        onDelete = { onDeleteTrack(track.trackId, track.videoUri) }
      )
    }
  }
}

@Composable
private fun EmptyLibraryHero(
  onAddFolderClick: () -> Unit,
  onOpenVideoClick: () -> Unit
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 24.dp),
    contentAlignment = Alignment.Center
  ) {
    Column(
      modifier = Modifier.widthIn(max = 420.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Image(
        painter = painterResource(R.drawable.img_empty_cinema_1797890948207),
        contentDescription = stringResource(R.string.cd_empty_cinema),
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .fillMaxWidth()
          .height(210.dp)
          .clip(RoundedCornerShape(24.dp))
      )
      Spacer(Modifier.height(24.dp))
      Text(
        text = stringResource(R.string.empty_library_title),
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center
      )
      Spacer(Modifier.height(10.dp))
      Text(
        text = stringResource(R.string.empty_library_body),
        style = MaterialTheme.typography.bodyLarge,
        color = TextSecondary,
        textAlign = TextAlign.Center
      )
      Spacer(Modifier.height(16.dp))
      Surface(
        shape = RoundedCornerShape(99.dp),
        color = CyanMuted.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
      ) {
        Text(
          text = stringResource(R.string.label_offline_engine),
          style = MaterialTheme.typography.labelSmall,
          color = ElectricCyan,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
      }
      Spacer(Modifier.height(28.dp))
      Button(
        onClick = onAddFolderClick,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = ElectricCyan,
          contentColor = OnElectricCyan
        ),
        modifier = Modifier
          .fillMaxWidth()
          .height(52.dp)
          .testTag("empty_add_folder_button")
      ) {
        Icon(Icons.Rounded.CreateNewFolder, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(
          text = stringResource(R.string.action_add_folder),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold
        )
      }
      Spacer(Modifier.height(12.dp))
      OutlinedButton(
        onClick = onOpenVideoClick,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier
          .fillMaxWidth()
          .height(52.dp)
          .testTag("empty_open_video_button")
      ) {
        Icon(Icons.Rounded.PlayCircleOutline, contentDescription = null, tint = ElectricCyan)
        Spacer(Modifier.width(8.dp))
        Text(
          text = stringResource(R.string.action_open_video),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface
        )
      }
    }
  }
}

@Composable
private fun SimpleEmptyState(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  body: String,
  primaryActionLabel: String? = null,
  onPrimaryAction: (() -> Unit)? = null
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 32.dp),
    contentAlignment = Alignment.Center
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.widthIn(max = 360.dp)
    ) {
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = SlateSurface,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.size(72.dp)
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ElectricCyan.copy(alpha = 0.8f),
            modifier = Modifier.size(34.dp)
          )
        }
      }
      Spacer(Modifier.height(18.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center
      )
      Spacer(Modifier.height(8.dp))
      Text(
        text = body,
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        textAlign = TextAlign.Center
      )
      if (primaryActionLabel != null && onPrimaryAction != null) {
        Spacer(Modifier.height(20.dp))
        Button(
          onClick = onPrimaryAction,
          colors = ButtonDefaults.buttonColors(
            containerColor = ElectricCyan,
            contentColor = OnElectricCyan
          ),
          shape = RoundedCornerShape(14.dp)
        ) {
          Text(primaryActionLabel)
        }
      }
    }
  }
}

@Composable
private fun SectionHeader(title: String) {
  Text(
    text = title,
    style = MaterialTheme.typography.titleMedium,
    color = TextSecondary,
    modifier = Modifier.padding(vertical = 4.dp)
  )
}

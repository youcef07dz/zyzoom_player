package com.f2w.subframe.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import androidx.compose.ui.unit.sp
import androidx.compose.material3.minimumInteractiveComponentSize
import com.f2w.subframe.R
import com.f2w.subframe.data.media.ThumbnailLoader
import com.f2w.subframe.data.model.LibraryDisplayMode
import com.f2w.subframe.data.model.SortDirection
import com.f2w.subframe.data.model.SortOrder
import com.f2w.subframe.data.model.ViewMode
import com.f2w.subframe.data.subtitle.SttLanguageCatalog
import com.f2w.subframe.ui.components.TranscriptionStatusBanner
import com.f2w.subframe.ui.theme.CyanMuted
import com.f2w.subframe.ui.theme.ElectricCyan
import com.f2w.subframe.ui.theme.HairlineBorder
import com.f2w.subframe.ui.theme.ObsidianSurface
import com.f2w.subframe.ui.theme.OledBlack
import com.f2w.subframe.ui.theme.OnElectricCyan
import com.f2w.subframe.ui.theme.SlateElevated
import com.f2w.subframe.ui.theme.SlateSurface
import com.f2w.subframe.ui.theme.TextSecondary
import com.f2w.subframe.ui.theme.TextTertiary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
  uiState: LibraryUiState,
  thumbnailLoader: ThumbnailLoader,
  onSelectTab: (LibraryTab) -> Unit,
  onLibraryDisplayModeChange: (LibraryDisplayMode) -> Unit,
  onQuickFilterChange: (VideoQuickFilter) -> Unit,
  onRequestVideoPermission: () -> Unit,
  onAddFolderClick: () -> Unit,
  onOpenVideoClick: () -> Unit,
  onOpenRootFolder: (com.f2w.subframe.data.model.FolderBrowserItem) -> Unit,
  onOpenSubfolder: (com.f2w.subframe.data.model.FolderBrowserItem) -> Unit,
  onToggleLockFolder: (String, Boolean) -> Unit,
  onRemoveRootFolder: (String) -> Unit,
  onNavigateBreadcrumb: (Int) -> Unit,
  onNavigateUpFolder: () -> Boolean,
  onRefresh: () -> Unit,
  onToggleSearch: () -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onToggleViewMode: () -> Unit,
  onSortOrderChange: (SortOrder) -> Unit,
  onToggleSortDirection: () -> Unit,
  onPlayVideo: (String, String) -> Unit,
  onGenerateSubtitles: (String, String) -> Unit,
  onResetProgress: (String) -> Unit,
  onCancelTranscription: () -> Unit,
  onDismissTranscription: () -> Unit,
  onExportSrt: (Long) -> Unit,
  onShareSrt: (Long) -> Unit,
  onDeleteTrack: (Long, String) -> Unit,
  onOpenLanguages: () -> Unit,
  onOpenSettings: () -> Unit
) {
  val folderDetail = uiState.navigationMode as? LibraryNavigationMode.FolderDetail
  val isInsideFolder = uiState.activeTab == LibraryTab.LIBRARY && folderDetail != null
  val isVideosOnlyMode = uiState.navigationMode is LibraryNavigationMode.Videos

  BackHandler(enabled = isInsideFolder) {
    onNavigateUpFolder()
  }

  var sortMenuOpen by remember { mutableStateOf(false) }
  val searchFocusRequester = remember { FocusRequester() }
  LaunchedEffect(uiState.isSearchOpen) {
    if (uiState.isSearchOpen) {
      runCatching { searchFocusRequester.requestFocus() }
    }
  }
  val isLibraryRoot = uiState.activeTab == LibraryTab.LIBRARY &&
    uiState.navigationMode !is LibraryNavigationMode.FolderDetail
  val showSortAndViewControls = uiState.activeTab == LibraryTab.LIBRARY &&
    uiState.navigationMode !is LibraryNavigationMode.FoldersRoot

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
          Spacer(Modifier.height(12.dp))
          LibraryTab.entries.forEach { tab ->
            val selected = uiState.activeTab == tab
            NavigationRailItem(
              selected = selected,
              onClick = { onSelectTab(tab) },
              icon = {
                Icon(
                  imageVector = tabIcon(tab, selected),
                  contentDescription = tab.label,
                  modifier = Modifier.size(20.dp)
                )
              },
              label = { Text(tab.label, fontSize = 11.sp) },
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
              expandedHeight = 52.dp,
              colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                titleContentColor = MaterialTheme.colorScheme.onBackground
              ),
              navigationIcon = {
                if (isInsideFolder) {
                  IconButton(
                    onClick = { onNavigateUpFolder() },
                    modifier = Modifier.testTag("folder_back_button")
                  ) {
                    Icon(
                      imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                      contentDescription = stringResource(R.string.cd_back),
                      tint = MaterialTheme.colorScheme.onSurface,
                      modifier = Modifier.size(21.dp)
                    )
                  }
                }
              },
              title = {
                if (isInsideFolder && folderDetail != null) {
                  Text(
                    text = folderDetail.currentNode.title,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                } else {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                      shape = RoundedCornerShape(7.dp),
                      color = CyanMuted,
                      border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                      modifier = Modifier.size(26.dp)
                    ) {
                      Box(contentAlignment = Alignment.Center) {
                        Icon(
                          imageVector = Icons.Rounded.Subtitles,
                          contentDescription = null,
                          tint = ElectricCyan,
                          modifier = Modifier.size(16.dp)
                        )
                      }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                      text = if (uiState.activeTab == LibraryTab.LIBRARY) {
                        stringResource(R.string.app_name)
                      } else {
                        uiState.activeTab.label
                      },
                      style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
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
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(21.dp)
                  )
                }
                if (showSortAndViewControls) {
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
                      tint = MaterialTheme.colorScheme.onSurface,
                      modifier = Modifier.size(21.dp)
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
                        tint = ElectricCyan,
                        modifier = Modifier.size(21.dp)
                      )
                    }
                    SortDropdownMenu(
                      expanded = sortMenuOpen,
                      activeOrder = uiState.prefs.sortOrder,
                      activeDirection = uiState.prefs.sortDirection,
                      onDismiss = { sortMenuOpen = false },
                      onSelectOrder = {
                        sortMenuOpen = false
                        onSortOrderChange(it)
                      },
                      onToggleDirection = {
                        sortMenuOpen = false
                        onToggleSortDirection()
                      }
                    )
                  }
                }
                if (!showSortAndViewControls && uiState.activeTab == LibraryTab.LIBRARY) {
                  IconButton(
                    onClick = onOpenVideoClick,
                    modifier = Modifier.testTag("open_single_video_icon")
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.PlayCircleOutline,
                      contentDescription = stringResource(R.string.action_open_video),
                      tint = ElectricCyan,
                      modifier = Modifier.size(21.dp)
                    )
                  }
                }
                if (uiState.activeTab == LibraryTab.LIBRARY) {
                  IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("refresh_folders_button")
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.Refresh,
                      contentDescription = "Rescan videos",
                      tint = TextSecondary,
                      modifier = Modifier.size(20.dp)
                    )
                  }
                }
                IconButton(
                  onClick = onOpenSettings,
                  modifier = Modifier.testTag("open_settings_button")
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                  )
                }
              }
            )

            // Ultra-thin non-blocking background sync indicator
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(1.5.dp)
            ) {
              if (uiState.syncState is LibrarySyncState.Scanning) {
                LinearProgressIndicator(
                  modifier = Modifier.fillMaxSize(),
                  color = ElectricCyan.copy(alpha = 0.85f),
                  trackColor = Color.Transparent
                )
              }
            }

            AnimatedVisibility(
              visible = uiState.isSearchOpen,
              enter = expandVertically(tween(140)) + fadeIn(tween(120)),
              exit = shrinkVertically(tween(120)) + fadeOut(tween(100))
            ) {
              OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Search title, format, or path…", color = TextTertiary, fontSize = 13.5.sp) },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = ElectricCyan, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                  if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                      Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_clear_search),
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                      )
                    }
                  }
                },
                shape = RoundedCornerShape(12.dp),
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
                  .padding(horizontal = 12.dp, vertical = 4.dp)
                  .focusRequester(searchFocusRequester)
                  .testTag("library_search_input")
              )
            }

            if (isLibraryRoot) {
              LibraryModeToggleRow(
                activeMode = uiState.prefs.libraryDisplayMode,
                folderCount = uiState.rootFolders.size,
                videoCount = uiState.allVideos.size,
                onSelectMode = onLibraryDisplayModeChange
              )
            }

            if (showSortAndViewControls) {
              SortStatusStrip(
                count = if (isVideosOnlyMode) uiState.allVideos.size else uiState.currentVideos.size,
                activeFilter = uiState.activeFilter,
                sortOrder = uiState.prefs.sortOrder,
                sortDirection = uiState.prefs.sortDirection,
                onSelectFilter = onQuickFilterChange,
                onOpenSortMenu = { sortMenuOpen = true },
                onToggleDirection = onToggleSortDirection
              )
            }

            if (isInsideFolder && folderDetail != null) {
              BreadcrumbBar(
                nodes = folderDetail.breadcrumb,
                onNavigate = onNavigateBreadcrumb
              )
            }
          }
        },
        floatingActionButton = {
          if (uiState.activeTab == LibraryTab.LIBRARY &&
            uiState.navigationMode is LibraryNavigationMode.FoldersRoot &&
            uiState.rootFolders.isNotEmpty()
          ) {
            FloatingActionButton(
              onClick = onAddFolderClick,
              containerColor = ElectricCyan,
              contentColor = OnElectricCyan,
              shape = RoundedCornerShape(14.dp),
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
            Column(modifier = Modifier.fillMaxWidth()) {
              HorizontalDivider(thickness = 0.5.dp, color = HairlineBorder.copy(alpha = 0.75f))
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
                        contentDescription = tab.label,
                        modifier = Modifier.size(20.dp)
                      )
                    },
                    label = { Text(tab.label, fontSize = 11.sp, maxLines = 1) },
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
        }
      ) { innerPadding ->
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
        ) {
          val paneKey = when (uiState.activeTab) {
            LibraryTab.LIBRARY -> when (uiState.navigationMode) {
              LibraryNavigationMode.Videos -> LibraryPaneKey.VIDEOS
              LibraryNavigationMode.FoldersRoot -> LibraryPaneKey.FOLDERS_ROOT
              is LibraryNavigationMode.FolderDetail -> LibraryPaneKey.FOLDER_DETAIL
            }
            LibraryTab.RECENT -> LibraryPaneKey.RECENT
            LibraryTab.SUBTITLES -> LibraryPaneKey.SUBTITLES
          }
          AnimatedContent(
            targetState = paneKey,
            transitionSpec = {
              fadeIn(tween(115)) togetherWith fadeOut(tween(90))
            },
            label = "library_pane_transition"
          ) { key ->
            when (key) {
              LibraryPaneKey.VIDEOS -> AllVideosTabContent(
                uiState = uiState,
                thumbnailLoader = thumbnailLoader,
                onRequestVideoPermission = onRequestVideoPermission,
                onOpenVideoClick = onOpenVideoClick,
                onResetFilter = { onQuickFilterChange(VideoQuickFilter.ALL) },
                onPlayVideo = onPlayVideo,
                onGenerateSubtitles = onGenerateSubtitles,
                onResetProgress = onResetProgress
              )

              LibraryPaneKey.FOLDERS_ROOT -> FoldersRootContent(
                uiState = uiState,
                thumbnailLoader = thumbnailLoader,
                onRequestVideoPermission = onRequestVideoPermission,
                onAddFolderClick = onAddFolderClick,
                onOpenVideoClick = onOpenVideoClick,
                onOpenRootFolder = onOpenRootFolder,
                onToggleLockFolder = onToggleLockFolder,
                onRemoveRootFolder = onRemoveRootFolder,
                onPlayVideo = onPlayVideo,
                onOpenLanguages = onOpenLanguages
              )

              LibraryPaneKey.FOLDER_DETAIL -> FolderDetailContent(
                uiState = uiState,
                thumbnailLoader = thumbnailLoader,
                onOpenSubfolder = onOpenSubfolder,
                onToggleLockFolder = onToggleLockFolder,
                onPlayVideo = onPlayVideo,
                onGenerateSubtitles = onGenerateSubtitles,
                onResetProgress = onResetProgress
              )

              LibraryPaneKey.RECENT -> RecentTabContent(
                uiState = uiState,
                thumbnailLoader = thumbnailLoader,
                onOpenVideoClick = onOpenVideoClick,
                onPlayVideo = onPlayVideo,
                onGenerateSubtitles = onGenerateSubtitles,
                onResetProgress = onResetProgress
              )

              LibraryPaneKey.SUBTITLES -> SubtitlesTabContent(
                uiState = uiState,
                onPlayVideo = onPlayVideo,
                onExportSrt = onExportSrt,
                onShareSrt = onShareSrt,
                onDeleteTrack = onDeleteTrack
              )
            }
          }

          TranscriptionStatusBanner(
            state = uiState.transcriptionState,
            onCancel = onCancelTranscription,
            onDismiss = onDismissTranscription,
            onOpenCompleted = onPlayVideo,
            modifier = Modifier
              .align(Alignment.BottomCenter)
              .padding(bottom = 6.dp)
          )
        }
      }
    }
  }
}

private enum class LibraryPaneKey {
  VIDEOS,
  FOLDERS_ROOT,
  FOLDER_DETAIL,
  RECENT,
  SUBTITLES
}

private fun tabIcon(tab: LibraryTab, selected: Boolean) = when (tab) {
  LibraryTab.LIBRARY -> if (selected) Icons.Rounded.VideoLibrary else Icons.Outlined.VideoLibrary
  LibraryTab.RECENT -> if (selected) Icons.Rounded.History else Icons.Outlined.History
  LibraryTab.SUBTITLES -> if (selected) Icons.Rounded.Subtitles else Icons.Outlined.Subtitles
}

@Composable
private fun LibraryModeToggleRow(
  activeMode: LibraryDisplayMode,
  folderCount: Int,
  videoCount: Int,
  onSelectMode: (LibraryDisplayMode) -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    Surface(
      shape = RoundedCornerShape(10.dp),
      color = ObsidianSurface,
      border = BorderStroke(0.5.dp, HairlineBorder),
      modifier = Modifier.weight(1f)
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
      ) {
        LibraryDisplayMode.entries.forEach { mode ->
          val selected = mode == activeMode
          val icon = if (mode == LibraryDisplayMode.FOLDERS) {
            if (selected) Icons.Rounded.Folder else Icons.Outlined.Folder
          } else {
            if (selected) Icons.Rounded.VideoLibrary else Icons.Outlined.VideoLibrary
          }
          val count = if (mode == LibraryDisplayMode.FOLDERS) folderCount else videoCount
          val pillBg by animateColorAsState(
            targetValue = if (selected) CyanMuted else Color.Transparent,
            animationSpec = tween(140),
            label = "mode_pill_bg"
          )
          val pillFg by animateColorAsState(
            targetValue = if (selected) ElectricCyan else TextSecondary,
            animationSpec = tween(140),
            label = "mode_pill_fg"
          )
          Box(
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(8.dp))
              .background(pillBg)
              .clickable { onSelectMode(mode) }
              .padding(vertical = 6.dp, horizontal = 8.dp)
              .testTag("mode_toggle_${mode.name.lowercase()}"),
            contentAlignment = Alignment.Center
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
              Icon(
                imageVector = icon,
                contentDescription = null,
                tint = pillFg,
                modifier = Modifier.size(15.dp)
              )
              Text(
                text = if (count > 0) "${mode.label} ($count)" else mode.label,
                style = MaterialTheme.typography.labelMedium.copy(
                  fontSize = 12.sp,
                  fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = pillFg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SortDropdownMenu(
  expanded: Boolean,
  activeOrder: SortOrder,
  activeDirection: SortDirection,
  onDismiss: () -> Unit,
  onSelectOrder: (SortOrder) -> Unit,
  onToggleDirection: () -> Unit
) {
  DropdownMenu(
    expanded = expanded,
    onDismissRequest = onDismiss,
    containerColor = SlateElevated
  ) {
    SortOrder.entries.forEach { order ->
      val selected = activeOrder == order
      DropdownMenuItem(
        text = {
          Text(
            text = order.label,
            color = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
          )
        },
        trailingIcon = if (selected) {
          {
            Icon(
              imageVector = if (activeDirection == SortDirection.ASC) {
                Icons.Rounded.ArrowUpward
              } else {
                Icons.Rounded.ArrowDownward
              },
              contentDescription = activeDirection.label,
              tint = ElectricCyan,
              modifier = Modifier.size(16.dp)
            )
          }
        } else null,
        onClick = { onSelectOrder(order) }
      )
    }
    HorizontalDivider(color = HairlineBorder)
    DropdownMenuItem(
      text = {
        Text(
          text = if (activeDirection == SortDirection.ASC) "Ascending (A→Z / Low→High)" else "Descending (Z→A / High→Low)",
          color = TextSecondary,
          fontSize = 12.sp
        )
      },
      leadingIcon = {
        Icon(
          imageVector = if (activeDirection == SortDirection.ASC) {
            Icons.Rounded.ArrowUpward
          } else {
            Icons.Rounded.ArrowDownward
          },
          contentDescription = null,
          tint = ElectricCyan,
          modifier = Modifier.size(16.dp)
        )
      },
      onClick = onToggleDirection
    )
  }
}

@Composable
private fun SortStatusStrip(
  count: Int,
  activeFilter: VideoQuickFilter,
  sortOrder: SortOrder,
  sortDirection: SortDirection,
  onSelectFilter: (VideoQuickFilter) -> Unit,
  onOpenSortMenu: () -> Unit,
  onToggleDirection: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    LazyRow(
      modifier = Modifier.weight(1f),
      horizontalArrangement = Arrangement.spacedBy(5.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      items(
        items = VideoQuickFilter.entries,
        key = { it.name },
        contentType = { "filter_chip" }
      ) { filter ->
        val selected = filter == activeFilter
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = if (selected) CyanMuted else SlateSurface,
          border = BorderStroke(0.5.dp, if (selected) ElectricCyan.copy(alpha = 0.7f) else HairlineBorder),
          onClick = { onSelectFilter(filter) },
          modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}")
        ) {
          Text(
            text = if (filter == VideoQuickFilter.ALL) "${filter.label} · $count" else filter.label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
            color = if (selected) ElectricCyan else TextSecondary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
          )
        }
      }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = SlateSurface,
        border = BorderStroke(0.5.dp, HairlineBorder),
        onClick = onOpenSortMenu,
        modifier = Modifier.testTag("sort_chip")
      ) {
        Text(
          text = sortOrder.label,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
          color = ElectricCyan,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
      }
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = SlateSurface,
        border = BorderStroke(0.5.dp, HairlineBorder),
        onClick = onToggleDirection,
        modifier = Modifier.testTag("sort_direction_chip")
      ) {
        Box(modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
          Icon(
            imageVector = if (sortDirection == SortDirection.ASC) {
              Icons.Rounded.ArrowUpward
            } else {
              Icons.Rounded.ArrowDownward
            },
            contentDescription = sortDirection.label,
            tint = ElectricCyan,
            modifier = Modifier.size(13.dp)
          )
        }
      }
    }
  }
}

@Composable
private fun BreadcrumbBar(
  nodes: List<FolderNavNode>,
  onNavigate: (Int) -> Unit
) {
  LazyRow(
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(2.dp)
  ) {
    item {
      Text(
        text = "Library",
        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
        color = TextSecondary,
        modifier = Modifier
          .clip(RoundedCornerShape(6.dp))
          .clickable { onNavigate(-1) }
          .padding(horizontal = 6.dp, vertical = 4.dp)
      )
    }
    itemsIndexed(nodes) { index, node ->
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Rounded.ChevronRight,
          contentDescription = null,
          tint = TextTertiary,
          modifier = Modifier.size(14.dp)
        )
        val isLast = index == nodes.lastIndex
        Text(
          text = node.title,
          style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
          color = if (isLast) ElectricCyan else TextSecondary,
          maxLines = 1,
          modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(enabled = !isLast) { onNavigate(index) }
            .padding(horizontal = 6.dp, vertical = 4.dp)
        )
      }
    }
  }
}

@Composable
private fun FoldersRootContent(
  uiState: LibraryUiState,
  thumbnailLoader: ThumbnailLoader,
  onRequestVideoPermission: () -> Unit,
  onAddFolderClick: () -> Unit,
  onOpenVideoClick: () -> Unit,
  onOpenRootFolder: (com.f2w.subframe.data.model.FolderBrowserItem) -> Unit,
  onToggleLockFolder: (String, Boolean) -> Unit,
  onRemoveRootFolder: (String) -> Unit,
  onPlayVideo: (String, String) -> Unit,
  onOpenLanguages: () -> Unit
) {
  when (uiState.syncState) {
    LibrarySyncState.LoadingCache -> {
      Box(modifier = Modifier.fillMaxSize())
      return
    }
    is LibrarySyncState.NeedsPermission,
    LibrarySyncState.Ready -> {
      if (uiState.rootFolders.isEmpty() && uiState.recentVideos.isEmpty()) {
        EmptyLibraryHero(
          hasVideoPermission = uiState.hasVideoPermission,
          onRequestVideoPermission = onRequestVideoPermission,
          onAddFolderClick = onAddFolderClick,
          onOpenVideoClick = onOpenVideoClick
        )
        return
      }
    }
    is LibrarySyncState.Scanning -> Unit
  }

  LazyColumn(
    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 84.dp),
    verticalArrangement = Arrangement.spacedBy(7.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    if (!uiState.hasVideoPermission) {
      item(key = "perm_banner", contentType = "banner") {
        PermissionScanBanner(onGrantClick = onRequestVideoPermission)
      }
    }

    if (uiState.recentVideos.isNotEmpty() && uiState.searchQuery.isBlank()) {
      item(key = "continue_header", contentType = "header") { SectionHeader(title = "Continue Watching") }
      item(key = "continue_row", contentType = "carousel") {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(
            items = uiState.recentVideos.take(10),
            key = { it.uri },
            contentType = { "continue_card" }
          ) { video ->
            ContinueWatchingCard(
              video = video,
              thumbnailLoader = thumbnailLoader,
              onClick = { onPlayVideo(video.uri, video.title) }
            )
          }
        }
      }
      item(key = "continue_spacer", contentType = "spacer") { Spacer(Modifier.height(2.dp)) }
    }

    item(key = "folders_header", contentType = "header") {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        SectionHeader(title = "Folders (${uiState.rootFolders.size})")
        val activeLang = SttLanguageCatalog.findByCode(uiState.prefs.selectedSttLanguageCode)
        Surface(
          shape = RoundedCornerShape(99.dp),
          color = SlateSurface,
          border = BorderStroke(0.5.dp, ElectricCyan.copy(alpha = 0.45f)),
          onClick = onOpenLanguages,
          modifier = Modifier.testTag("library_language_pill")
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Icon(Icons.Rounded.Language, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(12.dp))
            Text(
              text = "Vosk ${activeLang.shortTag} Offline",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
              color = ElectricCyan
            )
          }
        }
      }
    }

    items(
      items = uiState.rootFolders,
      key = { it.uri },
      contentType = { "folder_row" }
    ) { folder ->
      val isLocked = folder.uri in uiState.prefs.lockedFolderUris
      FolderRowCard(
        folder = folder,
        thumbnailLoader = thumbnailLoader,
        isLocked = isLocked,
        onClick = { onOpenRootFolder(folder) },
        onToggleLock = { onToggleLockFolder(folder.uri, !isLocked) },
        onRemove = if (folder.isRootLink) ({ onRemoveRootFolder(folder.uri) }) else null
      )
    }
  }
}

@Composable
private fun AllVideosTabContent(
  uiState: LibraryUiState,
  thumbnailLoader: ThumbnailLoader,
  onRequestVideoPermission: () -> Unit,
  onOpenVideoClick: () -> Unit,
  onResetFilter: () -> Unit,
  onPlayVideo: (String, String) -> Unit,
  onGenerateSubtitles: (String, String) -> Unit,
  onResetProgress: (String) -> Unit
) {
  when (uiState.syncState) {
    LibrarySyncState.LoadingCache -> {
      Box(modifier = Modifier.fillMaxSize())
      return
    }

    is LibrarySyncState.NeedsPermission -> {
      if (uiState.allVideos.isEmpty() && uiState.activeFilter == VideoQuickFilter.ALL) {
        SimpleEmptyState(
          icon = Icons.Rounded.PermMedia,
          title = "Auto-scan device videos",
          body = "Allow video access so SubFrame can automatically list every video and sort by size, duration, date, title, type, or path.",
          primaryActionLabel = "Allow & Scan Videos",
          onPrimaryAction = onRequestVideoPermission
        )
        return
      }
    }

    LibrarySyncState.Ready -> {
      if (uiState.allVideos.isEmpty()) {
        if (uiState.activeFilter != VideoQuickFilter.ALL) {
          SimpleEmptyState(
            icon = Icons.Rounded.VideoLibrary,
            title = "No ${uiState.activeFilter.label} videos",
            body = "No videos match the active filter right now.",
            primaryActionLabel = "Show All Videos",
            onPrimaryAction = onResetFilter
          )
        } else {
          SimpleEmptyState(
            icon = Icons.Rounded.VideoLibrary,
            title = "No videos found",
            body = "Add videos to your device or open a video file directly.",
            primaryActionLabel = stringResource(R.string.action_open_video),
            onPrimaryAction = onOpenVideoClick
          )
        }
        return
      }
    }

    is LibrarySyncState.Scanning -> Unit
  }

  if (uiState.prefs.viewMode == ViewMode.GRID) {
    LazyVerticalGrid(
      columns = GridCells.Adaptive(minSize = 148.dp),
      contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 84.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.fillMaxSize()
    ) {
      items(
        items = uiState.allVideos,
        key = { it.uri },
        contentType = { "video_grid" }
      ) { video ->
        VideoGridCard(
          video = video,
          thumbnailLoader = thumbnailLoader,
          onPlay = { onPlayVideo(video.uri, video.title) },
          onGenerateSubtitles = { onGenerateSubtitles(video.uri, video.title) }
        )
      }
    }
  } else {
    LazyColumn(
      contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 84.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxSize()
    ) {
      items(
        items = uiState.allVideos,
        key = { it.uri },
        contentType = { "video_row" }
      ) { video ->
        VideoListRowCard(
          video = video,
          thumbnailLoader = thumbnailLoader,
          onPlay = { onPlayVideo(video.uri, video.title) },
          onGenerateSubtitles = { onGenerateSubtitles(video.uri, video.title) },
          onResetProgress = { onResetProgress(video.uri) },
          showPath = true
        )
      }
    }
  }
}

@Composable
private fun PermissionScanBanner(onGrantClick: () -> Unit) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = CyanMuted.copy(alpha = 0.45f),
    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth()
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Icon(Icons.Rounded.PermMedia, null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
      Spacer(Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Auto-scan all videos",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface
        )
        Text(
          text = "Grant access to list & sort device folders automatically.",
          style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.5.sp),
          color = TextSecondary
        )
      }
      Button(
        onClick = onGrantClick,
        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = OnElectricCyan),
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
        modifier = Modifier.height(36.dp)
      ) {
        Text("Scan", fontSize = 12.sp, fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
private fun FolderDetailContent(
  uiState: LibraryUiState,
  thumbnailLoader: ThumbnailLoader,
  onOpenSubfolder: (com.f2w.subframe.data.model.FolderBrowserItem) -> Unit,
  onToggleLockFolder: (String, Boolean) -> Unit,
  onPlayVideo: (String, String) -> Unit,
  onGenerateSubtitles: (String, String) -> Unit,
  onResetProgress: (String) -> Unit
) {
  if (uiState.folderLoadState is FolderLoadState.Loading) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      CircularProgressIndicator(color = ElectricCyan, modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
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
      columns = GridCells.Adaptive(minSize = 148.dp),
      contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 84.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.fillMaxSize()
    ) {
      items(
        items = uiState.currentVideos,
        key = { it.uri },
        contentType = { "video_grid" }
      ) { video ->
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

  val chunkedVideos = remember(uiState.currentVideos) { uiState.currentVideos.chunked(2) }

  LazyColumn(
    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 84.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    if (uiState.currentSubfolders.isNotEmpty()) {
      item(key = "subfolders_header", contentType = "header") { SectionHeader(title = "Subfolders") }
      items(
        items = uiState.currentSubfolders,
        key = { it.uri },
        contentType = { "folder_row" }
      ) { sub ->
        val isLocked = sub.uri in uiState.prefs.lockedFolderUris
        FolderRowCard(
          folder = sub,
          thumbnailLoader = thumbnailLoader,
          isLocked = isLocked,
          onClick = { onOpenSubfolder(sub) },
          onToggleLock = { onToggleLockFolder(sub.uri, !isLocked) },
          onRemove = null
        )
      }
    }

    if (uiState.currentVideos.isNotEmpty()) {
      if (uiState.currentSubfolders.isNotEmpty()) {
        item(key = "folder_videos_header", contentType = "header") {
          Spacer(Modifier.height(4.dp))
          SectionHeader(title = "Videos (${uiState.currentVideos.size})")
        }
      }
      if (uiState.prefs.viewMode == ViewMode.GRID) {
        val chunked = chunkedVideos
        items(
          count = chunked.size,
          key = { idx -> chunked[idx].first().uri },
          contentType = { "video_grid_row" }
        ) { rowIdx ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
        items(
          items = uiState.currentVideos,
          key = { it.uri },
          contentType = { "video_row" }
        ) { video ->
          VideoListRowCard(
            video = video,
            thumbnailLoader = thumbnailLoader,
            onPlay = { onPlayVideo(video.uri, video.title) },
            onGenerateSubtitles = { onGenerateSubtitles(video.uri, video.title) },
            onResetProgress = { onResetProgress(video.uri) },
            showPath = uiState.prefs.sortOrder == SortOrder.PATH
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
    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 84.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    items(
      items = uiState.recentVideos,
      key = { it.uri },
      contentType = { "recent_row" }
    ) { video ->
      VideoListRowCard(
        video = video,
        thumbnailLoader = thumbnailLoader,
        onPlay = { onPlayVideo(video.uri, video.title) },
        onGenerateSubtitles = { onGenerateSubtitles(video.uri, video.title) },
        onResetProgress = { onResetProgress(video.uri) },
        showPath = true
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
    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 84.dp),
    verticalArrangement = Arrangement.spacedBy(7.dp),
    modifier = Modifier.fillMaxSize()
  ) {
    items(
      items = uiState.subtitleTracks,
      key = { it.trackId },
      contentType = { "subtitle_track" }
    ) { track ->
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
  hasVideoPermission: Boolean,
  onRequestVideoPermission: () -> Unit,
  onAddFolderClick: () -> Unit,
  onOpenVideoClick: () -> Unit
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 20.dp),
    contentAlignment = Alignment.Center
  ) {
    Column(
      modifier = Modifier.widthIn(max = 380.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Image(
        painter = painterResource(R.drawable.img_empty_cinema_1797890948207),
        contentDescription = stringResource(R.string.cd_empty_cinema),
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .fillMaxWidth()
          .height(168.dp)
          .clip(RoundedCornerShape(18.dp))
      )
      Spacer(Modifier.height(16.dp))
      Text(
        text = stringResource(R.string.empty_library_title),
        style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp),
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center
      )
      Spacer(Modifier.height(6.dp))
      Text(
        text = stringResource(R.string.empty_library_body),
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        textAlign = TextAlign.Center
      )
      Spacer(Modifier.height(18.dp))
      if (!hasVideoPermission) {
        Button(
          onClick = onRequestVideoPermission,
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = ElectricCyan,
            contentColor = OnElectricCyan
          ),
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("empty_scan_videos_button")
        ) {
          Icon(Icons.Rounded.PermMedia, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("Auto-Scan Device Videos", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(10.dp))
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        OutlinedButton(
          onClick = onAddFolderClick,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, if (hasVideoPermission) ElectricCyan else HairlineBorder),
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("empty_add_folder_button")
        ) {
          Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.action_add_folder),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
          )
        }
        OutlinedButton(
          onClick = onOpenVideoClick,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, HairlineBorder),
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("empty_open_video_button")
        ) {
          Icon(Icons.Rounded.PlayCircleOutline, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.action_open_video),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
          )
        }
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
      .padding(horizontal = 28.dp),
    contentAlignment = Alignment.Center
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.widthIn(max = 320.dp)
    ) {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = SlateSurface,
        border = BorderStroke(0.5.dp, HairlineBorder),
        modifier = Modifier.size(56.dp)
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ElectricCyan.copy(alpha = 0.85f),
            modifier = Modifier.size(28.dp)
          )
        }
      }
      Spacer(Modifier.height(14.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center
      )
      Spacer(Modifier.height(6.dp))
      Text(
        text = body,
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        textAlign = TextAlign.Center
      )
      if (primaryActionLabel != null && onPrimaryAction != null) {
        Spacer(Modifier.height(16.dp))
        Button(
          onClick = onPrimaryAction,
          colors = ButtonDefaults.buttonColors(
            containerColor = ElectricCyan,
            contentColor = OnElectricCyan
          ),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.height(48.dp)
        ) {
          Text(primaryActionLabel, fontWeight = FontWeight.SemiBold)
        }
      }
    }
  }
}

@Composable
private fun SectionHeader(title: String) {
  Text(
    text = title,
    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, letterSpacing = 0.4.sp),
    color = TextSecondary,
    modifier = Modifier.padding(vertical = 2.dp, horizontal = 2.dp)
  )
}

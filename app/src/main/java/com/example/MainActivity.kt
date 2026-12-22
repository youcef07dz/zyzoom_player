package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.repository.MediaLibraryRepository
import com.example.ui.library.LanguagesSheet
import com.example.ui.library.LanguagesSheetTab
import com.example.ui.library.LibraryEvent
import com.example.ui.library.LibraryScreen
import com.example.ui.library.LibraryViewModel
import com.example.ui.library.SettingsSheet
import com.example.ui.player.PlayerEvent
import com.example.ui.player.PlayerScreen
import com.example.ui.player.PlayerViewModel
import com.example.ui.theme.SubFrameTheme

private sealed interface AppRoute {
  data object Library : AppRoute
  data class Player(val videoUri: String, val videoTitle: String) : AppRoute
}

private sealed interface RootOverlay {
  data object None : RootOverlay
  data class Languages(val tab: LanguagesSheetTab) : RootOverlay
  data object Settings : RootOverlay
}

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    val app = application as SubFrameApp
    val initialExternalUri = if (intent?.action == Intent.ACTION_VIEW) {
      intent?.data?.toString()
    } else null

    setContent {
      SubFrameTheme {
        SubFrameRoot(
          app = app,
          initialExternalUri = initialExternalUri
        )
      }
    }
  }
}

@Composable
private fun SubFrameRoot(
  app: SubFrameApp,
  initialExternalUri: String?
) {
  val context = LocalContext.current
  var route by remember {
    mutableStateOf<AppRoute>(
      initialExternalUri?.let { uri ->
        AppRoute.Player(videoUri = uri, videoTitle = uri.substringAfterLast('/').ifBlank { "Video" })
      } ?: AppRoute.Library
    )
  }
  var overlay by remember { mutableStateOf<RootOverlay>(RootOverlay.None) }

  // Close transient overlays whenever the active route changes
  LaunchedEffect(route) {
    overlay = RootOverlay.None
  }

  val libraryViewModel: LibraryViewModel = viewModel(
    factory = LibraryViewModel.Factory(
      mediaRepo = app.mediaLibraryRepository,
      subtitleRepo = app.subtitleRepository,
      prefsRepo = app.preferencesRepository,
      sttEngine = app.offlineSttEngine,
      modelManager = app.voskModelManager,
      translationModelManager = app.translationModelManager,
      thumbnailLoader = app.thumbnailLoader
    )
  )

  val videoPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    libraryViewModel.onVideoPermissionUpdated(granted)
  }

  var askedAutoPermission by rememberSaveable { mutableStateOf(false) }
  LaunchedEffect(Unit) {
    val alreadyGranted = MediaLibraryRepository.hasVideoPermission(context)
    libraryViewModel.onVideoPermissionUpdated(alreadyGranted)
    if (!alreadyGranted && !askedAutoPermission && initialExternalUri == null) {
      askedAutoPermission = true
      videoPermissionLauncher.launch(MediaLibraryRepository.requiredVideoPermission())
    }
  }

  val openFolderLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocumentTree()
  ) { uri: Uri? ->
    if (uri != null) libraryViewModel.addFolder(uri)
  }

  val openVideoLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri: Uri? ->
    if (uri != null) libraryViewModel.openExternalVideo(uri)
  }

  val exportLibrarySrtLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/x-subrip")
  ) { uri: Uri? ->
    if (uri != null) libraryViewModel.completeExportSrt(uri)
  }

  val restoreLangZipLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri: Uri? ->
    if (uri != null) libraryViewModel.restoreLanguageFromZip(uri)
  }

  LaunchedEffect(libraryViewModel) {
    libraryViewModel.events.collect { event ->
      when (event) {
        is LibraryEvent.ShowToast -> Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
        is LibraryEvent.LaunchPlayer -> route = AppRoute.Player(event.videoUri, event.videoTitle)
        is LibraryEvent.LaunchShareIntent -> context.startActivity(Intent.createChooser(event.intent, "Share subtitles"))
        is LibraryEvent.LaunchCreateSrt -> exportLibrarySrtLauncher.launch(event.export.suggestedFileName)
      }
    }
  }

  val libraryUiState by libraryViewModel.uiState.collectAsStateWithLifecycle()
  val thumbnailCacheStats by libraryViewModel.thumbnailCacheStats.collectAsStateWithLifecycle()
  val isClearingThumbnailCache by libraryViewModel.isClearingThumbnailCache.collectAsStateWithLifecycle()

  AnimatedContent(
    targetState = route,
    transitionSpec = {
      fadeIn(tween(150)) togetherWith fadeOut(tween(120))
    },
    label = "root_screen_transition"
  ) { activeRoute ->
    when (activeRoute) {
      is AppRoute.Player -> {
        val playerViewModel: PlayerViewModel = viewModel(
          key = activeRoute.videoUri,
          factory = PlayerViewModel.Factory(
            videoUri = activeRoute.videoUri,
            initialTitle = activeRoute.videoTitle,
            mediaRepo = app.mediaLibraryRepository,
            subtitleRepo = app.subtitleRepository,
            prefsRepo = app.preferencesRepository,
            sttEngine = app.offlineSttEngine,
            subtitleTranslator = app.subtitleTranslator,
            modelManager = app.voskModelManager,
            translationModelManager = app.translationModelManager
          )
        )
        val playerUiState by playerViewModel.uiState.collectAsStateWithLifecycle()

        val importSrtLauncher = rememberLauncherForActivityResult(
          contract = ActivityResultContracts.OpenDocument()
        ) { uri: Uri? ->
          if (uri != null) {
            val displayName = queryDisplayName(context, uri) ?: "Imported.srt"
            playerViewModel.importSrt(uri, displayName)
          }
        }

        val exportPlayerSrtLauncher = rememberLauncherForActivityResult(
          contract = ActivityResultContracts.CreateDocument("application/x-subrip")
        ) { uri: Uri? ->
          if (uri != null) playerViewModel.completeExportSrt(uri)
        }

        LaunchedEffect(playerViewModel) {
          playerViewModel.events.collect { event ->
            when (event) {
              is PlayerEvent.ShowToast -> Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
              is PlayerEvent.LaunchCreateSrt -> exportPlayerSrtLauncher.launch(event.export.suggestedFileName)
              is PlayerEvent.LaunchShareIntent -> context.startActivity(Intent.createChooser(event.intent, "Share subtitles"))
            }
          }
        }

        PlayerScreen(
          uiState = playerUiState,
          onBack = { route = AppRoute.Library },
          onSaveProgress = playerViewModel::saveProgress,
          onGenerateEnglishSubtitles = playerViewModel::generateSubtitles,
          onOpenLanguages = { overlay = RootOverlay.Languages(LanguagesSheetTab.SPEECH) },
          onOpenTranslateLanguages = { overlay = RootOverlay.Languages(LanguagesSheetTab.TRANSLATE) },
          onCancelTranscription = playerViewModel::cancelTranscription,
          onDismissTranscription = playerViewModel::dismissTranscriptionState,
          onTranslateToArabic = playerViewModel::translateTrack,
          onCancelTranslation = playerViewModel::cancelTranslation,
          onDismissTranslation = playerViewModel::dismissTranslationState,
          onSelectTrack = playerViewModel::selectTrack,
          onImportSrtClick = { importSrtLauncher.launch(arrayOf("*/*")) },
          onExportSrt = playerViewModel::requestExportSrt,
          onShareSrt = playerViewModel::shareTrackSrt,
          onDeleteTrack = playerViewModel::deleteTrack,
          onAdjustSync = playerViewModel::adjustSyncOffset,
          onResetSync = playerViewModel::resetSyncOffset,
          onFontSizeChange = playerViewModel::updateFontSize,
          onColorPresetChange = playerViewModel::updateColorPreset,
          onBackgroundStyleChange = playerViewModel::updateBackgroundStyle,
          onBottomMarginChange = playerViewModel::updateBottomMargin,
          onPlaybackSpeedChange = playerViewModel::updatePlaybackSpeed,
          onTranscriptionModeChange = playerViewModel::updateTranscriptionMode,
          onVideoDecoderModeChange = playerViewModel::updateVideoDecoderMode
        )
      }

      AppRoute.Library -> {
        LibraryScreen(
          uiState = libraryUiState,
          thumbnailLoader = app.thumbnailLoader,
          onSelectTab = libraryViewModel::selectTab,
          onLibraryDisplayModeChange = libraryViewModel::setLibraryDisplayMode,
          onQuickFilterChange = libraryViewModel::setQuickFilter,
          onRequestVideoPermission = {
            videoPermissionLauncher.launch(MediaLibraryRepository.requiredVideoPermission())
          },
          onAddFolderClick = { openFolderLauncher.launch(null) },
          onOpenVideoClick = { openVideoLauncher.launch(arrayOf("video/*")) },
          onOpenRootFolder = libraryViewModel::openRootFolder,
          onOpenSubfolder = libraryViewModel::openSubfolder,
          onRemoveRootFolder = libraryViewModel::removeFolder,
          onNavigateBreadcrumb = libraryViewModel::navigateBreadcrumbTo,
          onNavigateUpFolder = libraryViewModel::navigateUpFolder,
          onRefresh = libraryViewModel::refreshCurrentOrAllFolders,
          onToggleSearch = libraryViewModel::toggleSearch,
          onSearchQueryChange = libraryViewModel::updateSearchQuery,
          onToggleViewMode = libraryViewModel::toggleViewMode,
          onSortOrderChange = libraryViewModel::setSortOrder,
          onToggleSortDirection = libraryViewModel::toggleSortDirection,
          onPlayVideo = { uri, title -> route = AppRoute.Player(uri, title) },
          onGenerateSubtitles = libraryViewModel::generateSubtitlesForVideo,
          onResetProgress = libraryViewModel::resetVideoProgress,
          onCancelTranscription = libraryViewModel::cancelTranscription,
          onDismissTranscription = libraryViewModel::dismissTranscriptionBanner,
          onExportSrt = libraryViewModel::requestExportSrt,
          onShareSrt = libraryViewModel::shareTrackSrt,
          onDeleteTrack = libraryViewModel::deleteSubtitleTrack,
          onOpenLanguages = { overlay = RootOverlay.Languages(LanguagesSheetTab.SPEECH) },
          onOpenSettings = { overlay = RootOverlay.Settings }
        )
      }
    }
  }

  // Single hoisted LanguagesSheet host shared across Library & Player (preferences/models stay in sync)
  when (val activeOverlay = overlay) {
    RootOverlay.None -> Unit
    is RootOverlay.Languages -> {
      LanguagesSheet(
        initialTab = activeOverlay.tab,
        selectedLanguageCode = libraryUiState.prefs.selectedSttLanguageCode,
        modelStates = libraryUiState.languageModelStates,
        selectedTranslateLanguageCode = libraryUiState.prefs.selectedTranslateLanguageCode,
        translationModelStates = libraryUiState.translationModelStates,
        onSelectLanguage = {
          libraryViewModel.selectSttLanguage(it)
          overlay = RootOverlay.None
        },
        onDownloadLanguage = libraryViewModel::downloadLanguage,
        onCancelDownload = libraryViewModel::cancelLanguageDownload,
        onUnpackSavedLanguage = libraryViewModel::unpackSavedLanguage,
        onRestoreFromZipClick = { restoreLangZipLauncher.launch(arrayOf("application/zip", "*/*")) },
        onDeleteLanguage = libraryViewModel::deleteLanguage,
        onSelectTranslateLanguage = {
          libraryViewModel.selectTranslateLanguage(it)
          overlay = RootOverlay.None
        },
        onDownloadTranslateLanguage = libraryViewModel::downloadTranslateLanguage,
        onCancelTranslateDownload = libraryViewModel::cancelTranslateDownload,
        onDeleteTranslateLanguage = libraryViewModel::deleteTranslateLanguage,
        onDismiss = { overlay = RootOverlay.None }
      )
    }
    RootOverlay.Settings -> {
      SettingsSheet(
        prefs = libraryUiState.prefs,
        thumbnailCacheStats = thumbnailCacheStats,
        isClearingThumbnailCache = isClearingThumbnailCache,
        onRefreshCacheStats = libraryViewModel::refreshThumbnailCacheStats,
        onClearThumbnailCache = libraryViewModel::clearThumbnailCache,
        onVideoDecoderModeChange = libraryViewModel::updateVideoDecoderMode,
        onTranscriptionModeChange = libraryViewModel::updateTranscriptionMode,
        onOpenLanguages = { overlay = RootOverlay.Languages(LanguagesSheetTab.SPEECH) },
        onDismiss = { overlay = RootOverlay.None }
      )
    }
  }
}

private fun queryDisplayName(context: android.content.Context, uri: Uri): String? {
  return runCatching {
    context.contentResolver.query(
      uri,
      arrayOf(OpenableColumns.DISPLAY_NAME),
      null,
      null,
      null
    )?.use { cursor ->
      if (cursor.moveToFirst()) cursor.getString(0) else null
    }
  }.getOrNull()
}

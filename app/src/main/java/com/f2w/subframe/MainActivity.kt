package com.f2w.subframe

import android.app.Activity
import android.content.Context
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.f2w.subframe.data.model.AppLanguage
import com.f2w.subframe.data.model.FolderBrowserItem
import com.f2w.subframe.data.repository.MediaLibraryRepository
import com.f2w.subframe.ui.library.LanguagesSheet
import com.f2w.subframe.ui.library.LanguagesSheetTab
import com.f2w.subframe.ui.library.LibraryEvent
import com.f2w.subframe.ui.library.LibraryScreen
import com.f2w.subframe.ui.library.LibraryViewModel
import com.f2w.subframe.ui.library.PinDialogMode
import com.f2w.subframe.ui.library.PinLockDialog
import com.f2w.subframe.ui.library.SettingsSheet
import com.f2w.subframe.ui.player.PlayerEvent
import com.f2w.subframe.ui.player.PlayerScreen
import com.f2w.subframe.ui.player.PlayerViewModel
import com.f2w.subframe.ui.theme.SubFrameTheme
import com.f2w.subframe.util.AppSecurity
import com.f2w.subframe.util.LocalePrefs
import com.f2w.subframe.util.findActivity

private sealed interface AppRoute {
  data object Library : AppRoute
  data class Player(val videoUri: String, val videoTitle: String) : AppRoute
}

private sealed interface RootOverlay {
  data object None : RootOverlay
  data class Languages(val tab: LanguagesSheetTab) : RootOverlay
  data object Settings : RootOverlay
}

private sealed interface PinPromptState {
  data object None : PinPromptState
  data class SetNew(val pendingLockFolderUri: String? = null) : PinPromptState
  data class VerifyOpenFolder(val folder: FolderBrowserItem, val isSubfolder: Boolean) : PinPromptState
  data class VerifyUnlockFolder(val folderUri: String) : PinPromptState
  data object RemovePin : PinPromptState
}

class MainActivity : ComponentActivity() {
  override fun attachBaseContext(newBase: Context) {
    super.attachBaseContext(LocalePrefs.wrapContextWithLocale(newBase))
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    val app = application as SubFrameApp
    val initialExternalUri = if (intent?.action == Intent.ACTION_VIEW) {
      intent?.data?.toString()
    } else null
    val activeLocale = LocalePrefs.getSavedLanguage(this)

    setContent {
      val layoutDirection = when (activeLocale) {
        AppLanguage.AR -> LayoutDirection.Rtl
        AppLanguage.EN -> LayoutDirection.Ltr
        AppLanguage.SYSTEM -> LocalLayoutDirection.current
      }

      CompositionLocalProvider(
        LocalLayoutDirection provides layoutDirection
      ) {
        SubFrameTheme {
          SubFrameRoot(
            app = app,
            hostActivity = this@MainActivity,
            activeLocale = activeLocale,
            initialExternalUri = initialExternalUri
          )
        }
      }
    }
  }
}

@Composable
private fun SubFrameRoot(
  app: SubFrameApp,
  hostActivity: Activity,
  activeLocale: AppLanguage,
  initialExternalUri: String?
) {
  val context = LocalContext.current
  val activity = remember(context, hostActivity) { context.findActivity() ?: hostActivity }

  var route by remember {
    mutableStateOf<AppRoute>(
      initialExternalUri?.let { uri ->
        AppRoute.Player(videoUri = uri, videoTitle = uri.substringAfterLast('/').ifBlank { "Video" })
      } ?: AppRoute.Library
    )
  }
  var overlay by remember { mutableStateOf<RootOverlay>(RootOverlay.None) }
  var pinPrompt by remember { mutableStateOf<PinPromptState>(PinPromptState.None) }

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

  val restoreTranslateZipLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri: Uri? ->
    if (uri != null) libraryViewModel.restoreTranslateLanguageFromZip(uri)
  }

  LaunchedEffect(libraryViewModel) {
    libraryViewModel.events.collect { event ->
      when (event) {
        is LibraryEvent.ShowToast -> Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
        is LibraryEvent.LaunchPlayer -> route = AppRoute.Player(event.videoUri, event.videoTitle)
        is LibraryEvent.LaunchShareIntent -> runCatching {
          context.startActivity(Intent.createChooser(event.intent, "Share subtitles"))
        }
        is LibraryEvent.LaunchCreateSrt -> runCatching {
          exportLibrarySrtLauncher.launch(event.export.suggestedFileName)
        }
      }
    }
  }

  val libraryUiState by libraryViewModel.uiState.collectAsStateWithLifecycle()
  val storageOverview by libraryViewModel.storageOverview.collectAsStateWithLifecycle()
  val isClearingThumbnailCache by libraryViewModel.isClearingThumbnailCache.collectAsStateWithLifecycle()
  val updateCheckState by libraryViewModel.updateCheckState.collectAsStateWithLifecycle()

  fun requestProtectedAction(
    subtitle: String,
    fallbackPrompt: PinPromptState,
    onAuthenticated: () -> Unit
  ) {
    val prefs = libraryUiState.prefs
    val canBio = prefs.biometricLockEnabled && AppSecurity.isBiometricAvailable(activity)
    if (canBio) {
      AppSecurity.showBiometricPrompt(
        activity = activity,
        title = "SubFrame Private Folder",
        subtitle = subtitle,
        negativeLabel = "Use PIN",
        onSuccess = onAuthenticated,
        onFallbackToPin = { pinPrompt = fallbackPrompt }
      )
    } else {
      pinPrompt = fallbackPrompt
    }
  }

  when (val activeRoute = route) {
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
              is PlayerEvent.LaunchCreateSrt -> runCatching {
                exportPlayerSrtLauncher.launch(event.export.suggestedFileName)
              }
              is PlayerEvent.LaunchShareIntent -> runCatching {
                context.startActivity(Intent.createChooser(event.intent, "Share subtitles"))
              }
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
          onImportSrtClick = { runCatching { importSrtLauncher.launch(arrayOf("*/*")) } },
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
          onRemoveMusicForSttChange = playerViewModel::updateRemoveMusicForStt,
          onVideoDecoderModeChange = playerViewModel::updateVideoDecoderMode,
          onVolumeBoostChange = playerViewModel::updateVolumeBoostPercent,
          onBackgroundAudioChange = playerViewModel::updateBackgroundAudioEnabled,
          onToggleDualSubtitles = playerViewModel::setDualSubtitlesEnabled,
          onSelectSecondaryTrack = playerViewModel::selectSecondaryTrack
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
            runCatching {
              videoPermissionLauncher.launch(MediaLibraryRepository.requiredVideoPermission())
            }
          },
          onAddFolderClick = { runCatching { openFolderLauncher.launch(null) } },
          onOpenVideoClick = { runCatching { openVideoLauncher.launch(arrayOf("video/*")) } },
          onOpenRootFolder = { folder ->
            if (folder.uri in libraryUiState.prefs.lockedFolderUris && libraryUiState.prefs.hasPin) {
              requestProtectedAction(
                subtitle = "Unlock ${folder.name}",
                fallbackPrompt = PinPromptState.VerifyOpenFolder(folder, isSubfolder = false),
                onAuthenticated = { libraryViewModel.openRootFolder(folder) }
              )
            } else {
              libraryViewModel.openRootFolder(folder)
            }
          },
          onOpenSubfolder = { folder ->
            if (folder.uri in libraryUiState.prefs.lockedFolderUris && libraryUiState.prefs.hasPin) {
              requestProtectedAction(
                subtitle = "Unlock ${folder.name}",
                fallbackPrompt = PinPromptState.VerifyOpenFolder(folder, isSubfolder = true),
                onAuthenticated = { libraryViewModel.openSubfolder(folder) }
              )
            } else {
              libraryViewModel.openSubfolder(folder)
            }
          },
          onToggleLockFolder = { folderUri, shouldLock ->
            if (shouldLock) {
              if (!libraryUiState.prefs.hasPin) {
                pinPrompt = PinPromptState.SetNew(pendingLockFolderUri = folderUri)
              } else {
                libraryViewModel.setFolderLocked(folderUri, true)
              }
            } else {
              if (libraryUiState.prefs.hasPin) {
                requestProtectedAction(
                  subtitle = "Remove folder lock",
                  fallbackPrompt = PinPromptState.VerifyUnlockFolder(folderUri),
                  onAuthenticated = { libraryViewModel.setFolderLocked(folderUri, false) }
                )
              } else {
                libraryViewModel.setFolderLocked(folderUri, false)
              }
            }
          },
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

  // Single hoisted LanguagesSheet / SettingsSheet host shared across Library & Player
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
        onRestoreFromZipClick = {
          runCatching { restoreLangZipLauncher.launch(arrayOf("application/zip", "*/*")) }
        },
        onDeleteLanguage = libraryViewModel::deleteLanguage,
        onSelectTranslateLanguage = {
          libraryViewModel.selectTranslateLanguage(it)
          overlay = RootOverlay.None
        },
        onDownloadTranslateLanguage = libraryViewModel::downloadTranslateLanguage,
        onCancelTranslateDownload = libraryViewModel::cancelTranslateDownload,
        onBackupTranslateLanguage = libraryViewModel::backupTranslateLanguage,
        onRestoreSavedTranslateLanguage = libraryViewModel::restoreSavedTranslateLanguage,
        onRestoreTranslateFromZipClick = {
          runCatching { restoreTranslateZipLauncher.launch(arrayOf("application/zip", "*/*")) }
        },
        onDeleteTranslateLanguage = libraryViewModel::deleteTranslateLanguage,
        onDismiss = { overlay = RootOverlay.None }
      )
    }
    RootOverlay.Settings -> {
      SettingsSheet(
        prefs = libraryUiState.prefs,
        storageOverview = storageOverview,
        isClearingThumbnailCache = isClearingThumbnailCache,
        updateCheckState = updateCheckState,
        onRefreshStorageOverview = libraryViewModel::refreshStorageOverview,
        onClearThumbnailCache = libraryViewModel::clearThumbnailCache,
        onAppLanguageChange = { lang ->
          overlay = RootOverlay.None
          LocalePrefs.saveLanguage(activity, lang)
          libraryViewModel.updateAppLanguage(lang)
          if (lang != activeLocale) {
            activity.window.decorView.post {
              runCatching { activity.recreate() }
            }
          }
        },
        onVideoDecoderModeChange = libraryViewModel::updateVideoDecoderMode,
        onTranscriptionModeChange = libraryViewModel::updateTranscriptionMode,
        onRemoveMusicForSttChange = libraryViewModel::updateRemoveMusicForStt,
        onVolumeBoostChange = libraryViewModel::updateVolumeBoostPercent,
        onSetOrChangePinClick = { pinPrompt = PinPromptState.SetNew() },
        onRemovePinClick = { pinPrompt = PinPromptState.RemovePin },
        onBiometricLockChange = libraryViewModel::updateBiometricLockEnabled,
        onGithubRepoChange = libraryViewModel::updateGithubRepo,
        onCheckForUpdates = libraryViewModel::checkForUpdates,
        onOpenLanguages = { overlay = RootOverlay.Languages(LanguagesSheetTab.SPEECH) },
        onOpenTranslateLanguages = { overlay = RootOverlay.Languages(LanguagesSheetTab.TRANSLATE) },
        onDismiss = { overlay = RootOverlay.None }
      )
    }
  }

  // Hoisted PIN lock dialog for Private Folders & Settings
  when (val prompt = pinPrompt) {
    PinPromptState.None -> Unit
    is PinPromptState.SetNew -> {
      PinLockDialog(
        mode = PinDialogMode.SET_NEW,
        title = if (libraryUiState.prefs.hasPin) "Change PIN" else "Set Private Folder PIN",
        subtitle = "Enter a 4-digit PIN to protect private folders",
        showBiometricButton = false,
        onVerifyPin = { false },
        onSetNewPin = { pin ->
          libraryViewModel.setNewPin(pin, pendingLockFolderUri = prompt.pendingLockFolderUri)
          pinPrompt = PinPromptState.None
        },
        onBiometricClick = {},
        onDismiss = { pinPrompt = PinPromptState.None }
      )
    }
    is PinPromptState.VerifyOpenFolder -> {
      val showBio = libraryUiState.prefs.biometricLockEnabled && AppSecurity.isBiometricAvailable(activity)
      PinLockDialog(
        mode = PinDialogMode.VERIFY,
        title = "Locked Folder",
        subtitle = "Enter PIN to open ${prompt.folder.name}",
        showBiometricButton = showBio,
        onVerifyPin = { entered ->
          val ok = libraryViewModel.verifyPin(entered)
          if (ok) {
            pinPrompt = PinPromptState.None
            if (prompt.isSubfolder) {
              libraryViewModel.openSubfolder(prompt.folder)
            } else {
              libraryViewModel.openRootFolder(prompt.folder)
            }
          }
          ok
        },
        onSetNewPin = {},
        onBiometricClick = {
          AppSecurity.showBiometricPrompt(
            activity = activity,
            title = "SubFrame Private Folder",
            subtitle = "Unlock ${prompt.folder.name}",
            negativeLabel = "Use PIN",
            onSuccess = {
              pinPrompt = PinPromptState.None
              if (prompt.isSubfolder) {
                libraryViewModel.openSubfolder(prompt.folder)
              } else {
                libraryViewModel.openRootFolder(prompt.folder)
              }
            },
            onFallbackToPin = {}
          )
        },
        onDismiss = { pinPrompt = PinPromptState.None }
      )
    }
    is PinPromptState.VerifyUnlockFolder -> {
      val showBio = libraryUiState.prefs.biometricLockEnabled && AppSecurity.isBiometricAvailable(activity)
      PinLockDialog(
        mode = PinDialogMode.VERIFY,
        title = "Unlock Folder",
        subtitle = "Enter PIN to remove folder lock",
        showBiometricButton = showBio,
        onVerifyPin = { entered ->
          val ok = libraryViewModel.verifyPin(entered)
          if (ok) {
            pinPrompt = PinPromptState.None
            libraryViewModel.setFolderLocked(prompt.folderUri, false)
          }
          ok
        },
        onSetNewPin = {},
        onBiometricClick = {
          AppSecurity.showBiometricPrompt(
            activity = activity,
            title = "SubFrame Private Folder",
            subtitle = "Remove folder lock",
            negativeLabel = "Use PIN",
            onSuccess = {
              pinPrompt = PinPromptState.None
              libraryViewModel.setFolderLocked(prompt.folderUri, false)
            },
            onFallbackToPin = {}
          )
        },
        onDismiss = { pinPrompt = PinPromptState.None }
      )
    }
    PinPromptState.RemovePin -> {
      PinLockDialog(
        mode = PinDialogMode.REMOVE,
        title = "Remove PIN",
        subtitle = "Enter your current PIN to unlock all folders",
        showBiometricButton = false,
        onVerifyPin = { entered ->
          val ok = libraryViewModel.verifyPin(entered)
          if (ok) {
            pinPrompt = PinPromptState.None
            libraryViewModel.clearPin()
          }
          ok
        },
        onSetNewPin = {},
        onBiometricClick = {},
        onDismiss = { pinPrompt = PinPromptState.None }
      )
    }
  }
}

private fun queryDisplayName(context: Context, uri: Uri): String? {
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

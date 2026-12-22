package com.f2w.subframe.ui.player

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.f2w.subframe.R
import com.f2w.subframe.data.model.AspectRatioMode
import com.f2w.subframe.data.model.SubtitleBackgroundStyle
import com.f2w.subframe.data.model.SubtitleColorPreset
import com.f2w.subframe.data.model.SubtitleStylePrefs
import com.f2w.subframe.data.model.TimedCue
import com.f2w.subframe.data.model.TranscriptionMode
import com.f2w.subframe.data.model.VideoDecoderMode
import com.f2w.subframe.data.subtitle.SttLanguageCatalog
import com.f2w.subframe.service.BackgroundPlaybackService
import com.f2w.subframe.service.PlaybackSessionHolder
import com.f2w.subframe.ui.components.TranscriptionStatusBanner
import com.f2w.subframe.ui.theme.CyanMuted
import com.f2w.subframe.ui.theme.ElectricCyan
import com.f2w.subframe.ui.theme.HairlineBorder
import com.f2w.subframe.ui.theme.MonoTimeStyle
import com.f2w.subframe.ui.theme.OledBlack
import com.f2w.subframe.ui.theme.OnElectricCyan
import com.f2w.subframe.ui.theme.SlateElevated
import com.f2w.subframe.util.Formatters
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt

private fun resolvePlaybackPhase(player: Player): PlaybackPhase = when {
  player.playbackState == Player.STATE_ENDED -> PlaybackPhase.ENDED
  player.playbackState == Player.STATE_BUFFERING -> PlaybackPhase.BUFFERING
  player.playbackState == Player.STATE_IDLE -> PlaybackPhase.PREPARING
  player.isPlaying -> PlaybackPhase.PLAYING
  else -> PlaybackPhase.PAUSED
}

private fun extractTrackOptions(tracks: Tracks, trackType: @C.TrackType Int): List<MediaTrackOption> {
  val list = mutableListOf<MediaTrackOption>()
  var indexCounter = 1
  for (group in tracks.groups) {
    if (group.type != trackType) continue
    for (i in 0 until group.length) {
      if (!group.isTrackSupported(i)) continue
      val format = group.getTrackFormat(i)
      val langName = format.language?.takeIf { it.isNotBlank() && it != C.LANGUAGE_UNDETERMINED }?.let { code ->
        runCatching {
          Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH).ifBlank { code.uppercase() }
        }.getOrDefault(code.uppercase())
      }
      val label = format.label?.takeIf { it.isNotBlank() }
        ?: langName
        ?: if (trackType == C.TRACK_TYPE_AUDIO) "Audio $indexCounter" else "Track $indexCounter"
      val details = buildList {
        if (trackType == C.TRACK_TYPE_AUDIO) {
          if (format.channelCount > 0) add(if (format.channelCount >= 6) "${format.channelCount - 1}.1" else "${format.channelCount}ch")
          if (format.sampleRate > 0) add("${format.sampleRate / 1000} kHz")
        }
        format.sampleMimeType?.substringAfter('/')?.uppercase()?.let { add(it) }
      }.joinToString(" · ")
      list.add(
        MediaTrackOption(
          group = group.mediaTrackGroup,
          trackIndex = i,
          title = label,
          subtitle = details,
          isSelected = group.isTrackSelected(i)
        )
      )
      indexCounter++
    }
  }
  return list
}

private fun applyLoudnessBoost(enhancer: LoudnessEnhancer?, percent: Int) {
  if (enhancer == null) return
  runCatching {
    if (percent <= 100) {
      enhancer.setTargetGain(0)
      enhancer.enabled = false
    } else {
      val gainMb = (2000.0 * log10(percent / 100.0)).roundToInt().coerceIn(0, 1500)
      enhancer.setTargetGain(gainMb)
      enhancer.enabled = true
    }
  }
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
  uiState: PlayerUiState,
  onBack: () -> Unit,
  onSaveProgress: (Long, Long) -> Unit,
  onGenerateEnglishSubtitles: () -> Unit,
  onOpenLanguages: () -> Unit,
  onOpenTranslateLanguages: () -> Unit,
  onCancelTranscription: () -> Unit,
  onDismissTranscription: () -> Unit,
  onTranslateToArabic: (Long?) -> Unit,
  onCancelTranslation: () -> Unit,
  onDismissTranslation: () -> Unit,
  onSelectTrack: (Long?) -> Unit,
  onImportSrtClick: () -> Unit,
  onExportSrt: (Long) -> Unit,
  onShareSrt: (Long) -> Unit,
  onDeleteTrack: (Long) -> Unit,
  onAdjustSync: (Long) -> Unit,
  onResetSync: () -> Unit,
  onFontSizeChange: (Float) -> Unit,
  onColorPresetChange: (SubtitleColorPreset) -> Unit,
  onBackgroundStyleChange: (SubtitleBackgroundStyle) -> Unit,
  onBottomMarginChange: (Float) -> Unit,
  onPlaybackSpeedChange: (Float) -> Unit,
  onTranscriptionModeChange: (TranscriptionMode) -> Unit,
  onVideoDecoderModeChange: (VideoDecoderMode) -> Unit,
  onVolumeBoostChange: (Int) -> Unit,
  onBackgroundAudioChange: (Boolean) -> Unit,
  onToggleDualSubtitles: (Boolean) -> Unit,
  onSelectSecondaryTrack: (Long?) -> Unit
) {
  val context = LocalContext.current
  val view = LocalView.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val activity = remember(context) { context.findActivity() }
  val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
  val maxVolume = remember(audioManager) { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }

  var chromeState by remember { mutableStateOf<PlayerChromeState>(PlayerChromeState.ControlsVisible) }
  var aspectMode by remember { mutableStateOf(AspectRatioMode.FIT) }
  var sheetState by remember { mutableStateOf<PlayerSheetState>(PlayerSheetState.None) }
  var isLandscapeForced by remember { mutableStateOf(false) }

  // Zoom & Pan state
  var zoomScale by remember { mutableFloatStateOf(1f) }
  var panOffset by remember { mutableStateOf(Offset.Zero) }
  var viewportSize by remember { mutableStateOf(IntSize.Zero) }

  // A-B Loop state
  var loopStartMs by remember(uiState.videoUri) { mutableStateOf<Long?>(null) }
  var loopEndMs by remember(uiState.videoUri) { mutableStateOf<Long?>(null) }

  // Media3 Tracks
  var audioTrackOptions by remember { mutableStateOf<List<MediaTrackOption>>(emptyList()) }
  var embeddedSubOptions by remember { mutableStateOf<List<MediaTrackOption>>(emptyList()) }
  var isEmbeddedSubDisabled by remember { mutableStateOf(false) }

  var playbackPhase by remember { mutableStateOf(PlaybackPhase.PREPARING) }
  val durationState = remember { mutableLongStateOf(0L) }
  val positionState = remember { mutableLongStateOf(0L) }
  var hasAppliedInitialSeek by remember { mutableStateOf(false) }
  var interactionTick by remember { mutableLongStateOf(0L) }

  var hudState by remember { mutableStateOf<GestureHudState>(GestureHudState.Hidden) }
  var hudEventSeq by remember { mutableLongStateOf(0L) }
  var audioSessionId by remember { mutableIntStateOf(C.AUDIO_SESSION_ID_UNSET) }

  val latestChromeState by rememberUpdatedState(chromeState)
  val latestOnSaveProgress by rememberUpdatedState(onSaveProgress)
  val latestOnBack by rememberUpdatedState(onBack)
  val latestOnVideoDecoderModeChange by rememberUpdatedState(onVideoDecoderModeChange)
  val latestDecoderMode by rememberUpdatedState(uiState.prefs.videoDecoderMode)
  val latestBgAudioEnabled by rememberUpdatedState(uiState.prefs.backgroundAudioEnabled)
  val latestPlaybackSpeed by rememberUpdatedState(uiState.prefs.defaultPlaybackSpeed)
  val latestVolumeBoost by rememberUpdatedState(uiState.prefs.volumeBoostPercent)
  val latestLoopStart by rememberUpdatedState(loopStartMs)
  val latestLoopEnd by rememberUpdatedState(loopEndMs)
  val latestZoomScale by rememberUpdatedState(zoomScale)

  var activeDecoderChip by remember { mutableStateOf("") }
  var pendingSwitchPositionMs by remember(uiState.videoUri) { mutableLongStateOf(-1L) }
  var pendingSwitchPlayWhenReady by remember(uiState.videoUri) { mutableStateOf(true) }

  val notificationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { /* Service still starts safely; notification visibility follows OS grant */ }

  val handleBackgroundAudioToggle: (Boolean) -> Unit = { enabled ->
    onBackgroundAudioChange(enabled)
    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS
      ) == PackageManager.PERMISSION_GRANTED
      if (!granted) {
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
    if (!enabled) {
      BackgroundPlaybackService.stop(context)
    }
  }

  val exoPlayer = remember(uiState.videoUri, uiState.prefs.videoDecoderMode) {
    val existingPlayer = PlaybackSessionHolder.activePlayer
    if (existingPlayer != null &&
      PlaybackSessionHolder.activeVideoUri == uiState.videoUri &&
      pendingSwitchPositionMs < 0L
    ) {
      hasAppliedInitialSeek = true
      existingPlayer
    } else {
      val resumePos = pendingSwitchPositionMs
      val resumePlay = pendingSwitchPlayWhenReady
      pendingSwitchPositionMs = -1L
      PlaybackSessionHolder.releaseAndClear()
      ExoPlayer.Builder(context, buildDecoderRenderersFactory(context, uiState.prefs.videoDecoderMode)).build().apply {
        setMediaItem(MediaItem.fromUri(Uri.parse(uiState.videoUri)))
        if (resumePos >= 0L) {
          seekTo(resumePos)
          positionState.longValue = resumePos
        }
        playWhenReady = resumePlay
        prepare()
      }.also {
        PlaybackSessionHolder.attach(it, uiState.videoUri, uiState.videoTitle)
      }
    }
  }

  // Real LoudnessEnhancer for Volume Boost up to 500%
  val loudnessEnhancer = remember(exoPlayer, audioSessionId) {
    if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId != 0) {
      runCatching { LoudnessEnhancer(audioSessionId) }.getOrNull()
    } else null
  }
  DisposableEffect(loudnessEnhancer) {
    applyLoudnessBoost(loudnessEnhancer, latestVolumeBoost)
    onDispose {
      runCatching { loudnessEnhancer?.release() }
    }
  }
  LaunchedEffect(loudnessEnhancer, uiState.prefs.volumeBoostPercent) {
    applyLoudnessBoost(loudnessEnhancer, uiState.prefs.volumeBoostPercent)
  }

  // Live local preview of subtitle style while dragging sliders
  var previewFontSizeSp by remember(uiState.prefs.fontSizeSp) { mutableFloatStateOf(uiState.prefs.fontSizeSp) }
  var previewBottomMarginDp by remember(uiState.prefs.bottomMarginDp) { mutableFloatStateOf(uiState.prefs.bottomMarginDp) }
  val effectivePrefs by remember(uiState.prefs) {
    derivedStateOf {
      uiState.prefs.copy(
        fontSizeSp = previewFontSizeSp,
        bottomMarginDp = previewBottomMarginDp
      )
    }
  }

  LaunchedEffect(uiState.videoTitle) {
    if (PlaybackSessionHolder.activeVideoUri == uiState.videoUri) {
      PlaybackSessionHolder.activeVideoTitle = uiState.videoTitle
    }
  }

  LaunchedEffect(uiState.initialPositionMs, exoPlayer) {
    if (!hasAppliedInitialSeek && uiState.initialPositionMs > 2_000L) {
      exoPlayer.seekTo(uiState.initialPositionMs)
      positionState.longValue = uiState.initialPositionMs
      hasAppliedInitialSeek = true
    }
  }

  LaunchedEffect(uiState.prefs.defaultPlaybackSpeed, exoPlayer) {
    exoPlayer.playbackParameters = PlaybackParameters(uiState.prefs.defaultPlaybackSpeed)
  }

  // Pause on background UNLESS Play-as-Audio (backgroundAudioEnabled) is ON -> keep playing with notification!
  DisposableEffect(lifecycleOwner, exoPlayer) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> {
          BackgroundPlaybackService.stop(context)
        }
        Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
          latestOnSaveProgress(
            exoPlayer.currentPosition.coerceAtLeast(0L),
            exoPlayer.duration.coerceAtLeast(0L)
          )
          if (latestBgAudioEnabled && exoPlayer.isPlaying) {
            PlaybackSessionHolder.attach(exoPlayer, uiState.videoUri, uiState.videoTitle)
            BackgroundPlaybackService.start(context)
          } else if (!latestBgAudioEnabled && exoPlayer.isPlaying) {
            exoPlayer.pause()
          }
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  // Keep screen on only while actively playing
  DisposableEffect(view, activity, playbackPhase.isPlaying) {
    val window = activity?.window
    if (playbackPhase.isPlaying) {
      window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    } else {
      window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    onDispose {}
  }

  DisposableEffect(view, activity) {
    val window = activity?.window
    val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }
    insetsController?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    insetsController?.hide(WindowInsetsCompat.Type.systemBars())

    onDispose {
      window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      insetsController?.show(WindowInsetsCompat.Type.systemBars())
      activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
      val attrs = window?.attributes
      if (attrs != null) {
        attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = attrs
      }
    }
  }

  DisposableEffect(exoPlayer) {
    activeDecoderChip = ""
    audioSessionId = exoPlayer.audioSessionId
    audioTrackOptions = extractTrackOptions(exoPlayer.currentTracks, C.TRACK_TYPE_AUDIO)
    embeddedSubOptions = extractTrackOptions(exoPlayer.currentTracks, C.TRACK_TYPE_TEXT)

    val listener = object : Player.Listener {
      override fun onIsPlayingChanged(playing: Boolean) {
        playbackPhase = resolvePlaybackPhase(exoPlayer)
      }

      override fun onPlaybackStateChanged(playbackState: Int) {
        playbackPhase = resolvePlaybackPhase(exoPlayer)
        val dur = exoPlayer.duration
        if (dur > 0) durationState.longValue = dur
      }

      override fun onAudioSessionIdChanged(newSessionId: Int) {
        audioSessionId = newSessionId
      }

      override fun onTracksChanged(tracks: Tracks) {
        audioTrackOptions = extractTrackOptions(tracks, C.TRACK_TYPE_AUDIO)
        embeddedSubOptions = extractTrackOptions(tracks, C.TRACK_TYPE_TEXT)
        isEmbeddedSubDisabled = exoPlayer.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
      }

      override fun onPlayerError(error: PlaybackException) {
        val isDecoderError = when (error.errorCode) {
          PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
          PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
          PlaybackException.ERROR_CODE_DECODING_FAILED,
          PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
          PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES -> true
          else -> false
        }
        if (isDecoderError) {
          when (latestDecoderMode) {
            VideoDecoderMode.HW -> {
              val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)
              if (resumePos > 0L) pendingSwitchPositionMs = resumePos
              pendingSwitchPlayWhenReady = exoPlayer.playWhenReady
              latestOnVideoDecoderModeChange(VideoDecoderMode.AUTO)
              Toast.makeText(
                context,
                "Hardware decoder unavailable — switched to Auto",
                Toast.LENGTH_SHORT
              ).show()
            }
            VideoDecoderMode.AUTO -> {
              Toast.makeText(
                context,
                "Try switching decoder to SW in the top bar",
                Toast.LENGTH_SHORT
              ).show()
            }
            VideoDecoderMode.SW -> Unit
          }
        }
      }
    }
    val analyticsListener = object : AnalyticsListener {
      override fun onVideoDecoderInitialized(
        eventTime: AnalyticsListener.EventTime,
        decoderName: String,
        initializedTimestampMs: Long,
        initializationDurationMs: Long
      ) {
        activeDecoderChip = shortCodecLabel(decoderName)
      }
    }
    exoPlayer.addListener(listener)
    exoPlayer.addAnalyticsListener(analyticsListener)
    playbackPhase = resolvePlaybackPhase(exoPlayer)
    onDispose {
      latestOnSaveProgress(
        exoPlayer.currentPosition.coerceAtLeast(0L),
        exoPlayer.duration.coerceAtLeast(0L)
      )
      exoPlayer.removeAnalyticsListener(analyticsListener)
      exoPlayer.removeListener(listener)
      // Keep player alive if user enabled Background Audio and is leaving via Back while playing
      if (latestBgAudioEnabled && exoPlayer.isPlaying && pendingSwitchPositionMs < 0L) {
        PlaybackSessionHolder.attach(exoPlayer, uiState.videoUri, uiState.videoTitle)
        BackgroundPlaybackService.start(context)
      } else {
        BackgroundPlaybackService.stop(context)
        PlaybackSessionHolder.releaseAndClear(exoPlayer)
      }
    }
  }

  // Adaptive polling + A-B loop enforcement
  val hasActiveCues = uiState.cues.isNotEmpty() || uiState.secondaryCues.isNotEmpty()
  val hasActiveLoop = loopStartMs != null && loopEndMs != null
  val needsFastPolling = playbackPhase.isPlaying && (
    chromeState.areControlsVisible || hasActiveCues || hasActiveLoop || sheetState == PlayerSheetState.Subtitles
    )
  LaunchedEffect(exoPlayer, playbackPhase.isPlaying, needsFastPolling) {
    while (true) {
      val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
      val dur = exoPlayer.duration.coerceAtLeast(0L)
      val a = latestLoopStart
      val b = latestLoopEnd
      if (a != null && b != null && b > a + 200L && pos >= b) {
        exoPlayer.seekTo(a)
        positionState.longValue = a
      } else if (positionState.longValue != pos) {
        positionState.longValue = pos
      }
      if (dur > 0 && durationState.longValue != dur) durationState.longValue = dur
      if (!playbackPhase.isPlaying) break
      delay(if (needsFastPolling) 100L else 450L)
    }
  }

  LaunchedEffect(exoPlayer, playbackPhase.isPlaying) {
    while (playbackPhase.isPlaying) {
      delay(5_000L)
      latestOnSaveProgress(
        exoPlayer.currentPosition.coerceAtLeast(0L),
        exoPlayer.duration.coerceAtLeast(0L)
      )
    }
  }

  LaunchedEffect(chromeState, playbackPhase.isPlaying, sheetState, interactionTick) {
    if (chromeState == PlayerChromeState.ControlsVisible &&
      playbackPhase.isPlaying &&
      sheetState == PlayerSheetState.None
    ) {
      delay(3_200L)
      chromeState = chromeState.autoHide()
    }
  }

  val hudDismissKey = when (val state = hudState) {
    is GestureHudState.Skip -> state.eventSeq
    is GestureHudState.AspectRatio -> state.eventSeq
    is GestureHudState.Decoder -> state.eventSeq
    is GestureHudState.Zoom -> state.eventSeq
    is GestureHudState.Loop -> state.eventSeq
    else -> state.shouldAutoDismiss
  }
  LaunchedEffect(hudState.shouldAutoDismiss, hudDismissKey) {
    if (hudState.shouldAutoDismiss) {
      delay(750L)
      hudState = GestureHudState.Hidden
    }
  }

  BackHandler {
    if (chromeState.isLocked) {
      chromeState = PlayerChromeState.Locked(showUnlockButton = true)
    } else {
      latestOnSaveProgress(
        exoPlayer.currentPosition.coerceAtLeast(0L),
        exoPlayer.duration.coerceAtLeast(0L)
      )
      latestOnBack()
    }
  }

  val resizeMode = when (aspectMode) {
    AspectRatioMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    AspectRatioMode.CROP -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    AspectRatioMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    AspectRatioMode.RATIO_16_9, AspectRatioMode.RATIO_4_3 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
  }

  val aspectModifier = when (aspectMode) {
    AspectRatioMode.RATIO_16_9 -> Modifier.fillMaxWidth().aspectRatio(16f / 9f)
    AspectRatioMode.RATIO_4_3 -> Modifier.fillMaxWidth().aspectRatio(4f / 3f)
    else -> Modifier.fillMaxSize()
  }

  val displayTitle = remember(uiState.videoTitle) {
    uiState.videoTitle.substringBeforeLast('.')
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(OledBlack)
      .onSizeChanged { viewportSize = it }
  ) {
    // Video rendering surface with hardware-accelerated Pinch-to-Zoom & Pan
    Box(
      modifier = Modifier
        .fillMaxSize()
        .graphicsLayer {
          scaleX = zoomScale
          scaleY = zoomScale
          translationX = panOffset.x
          translationY = panOffset.y
        },
      contentAlignment = Alignment.Center
    ) {
      AndroidView(
        factory = { ctx ->
          PlayerView(ctx).apply {
            useController = false
            keepScreenOn = false
            player = exoPlayer
            setResizeMode(resizeMode)
            subtitleView?.setStyle(
              CaptionStyleCompat(
                android.graphics.Color.WHITE,
                android.graphics.Color.argb(140, 0, 0, 0),
                android.graphics.Color.TRANSPARENT,
                CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                android.graphics.Color.BLACK,
                null
              )
            )
          }
        },
        update = { playerView ->
          if (playerView.player !== exoPlayer) playerView.player = exoPlayer
          if (playerView.resizeMode != resizeMode) playerView.resizeMode = resizeMode
          // Hide embedded caption view if custom Room subtitle overlay is active so they don't collide
          playerView.subtitleView?.visibility = if (uiState.activeTrackId != null) {
            android.view.View.GONE
          } else {
            android.view.View.VISIBLE
          }
        },
        modifier = aspectModifier
      )
    }

    // Unified gesture handler: Tap, Double-tap Skip/ResetZoom, Swipe Seek/Vol/Bright, Pinch-to-Zoom & Pan, Hold-to-2x!
    Box(
      modifier = Modifier
        .fillMaxSize()
        .pointerInput(maxVolume) {
          val touchSlop = viewConfiguration.touchSlop
          val doubleTapWindowMs = 240L
          val longPressBoostMs = 420L
          var lastTapTimeMs = 0L
          var lastTapRight = false

          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val downTimeMs = System.currentTimeMillis()
            val startPosPx = down.position
            var gesture: ActiveTouchGesture = ActiveTouchGesture.None
            var totalDragX = 0f
            var totalDragY = 0f
            var wasMultiTouch = false
            val isRightSide = startPosPx.x >= size.width / 2f
            val isEdgeZone = startPosPx.x < size.width * 0.35f || startPosPx.x > size.width * 0.65f

            while (true) {
              val event = awaitPointerEvent()
              val pressedChanges = event.changes.filter { it.pressed }
              if (pressedChanges.isEmpty()) {
                event.changes.forEach { it.consume() }
                break
              }

              // Multi-touch Pinch-to-Zoom & Pan
              if (!latestChromeState.isLocked && pressedChanges.size >= 2) {
                wasMultiTouch = true
                if (gesture is ActiveTouchGesture.SpeedBoost) {
                  exoPlayer.playbackParameters = PlaybackParameters(latestPlaybackSpeed)
                }
                gesture = ActiveTouchGesture.None
                val zoomChange = event.calculateZoom()
                val panChange = event.calculatePan()
                val newScale = (zoomScale * zoomChange).coerceIn(1f, 4f)
                val maxX = ((viewportSize.width * (newScale - 1f)) / 2f).coerceAtLeast(0f)
                val maxY = ((viewportSize.height * (newScale - 1f)) / 2f).coerceAtLeast(0f)
                zoomScale = newScale
                panOffset = if (newScale <= 1.01f) {
                  Offset.Zero
                } else {
                  Offset(
                    x = (panOffset.x + panChange.x).coerceIn(-maxX, maxX),
                    y = (panOffset.y + panChange.y).coerceIn(-maxY, maxY)
                  )
                }
                hudEventSeq++
                hudState = GestureHudState.Zoom(scale = newScale, eventSeq = hudEventSeq)
                event.changes.forEach { it.consume() }
                continue
              }

              if (wasMultiTouch) {
                event.changes.forEach { it.consume() }
                continue
              }

              val change = event.changes.firstOrNull { it.id == down.id } ?: break
              val delta = change.positionChange()
              totalDragX += delta.x
              totalDragY += delta.y

              // If zoomed in and dragging single finger, pan video smoothly instead of seeking
              if (!latestChromeState.isLocked && latestZoomScale > 1.05f &&
                gesture is ActiveTouchGesture.None &&
                (abs(totalDragX) > touchSlop || abs(totalDragY) > touchSlop)
              ) {
                val maxX = ((viewportSize.width * (zoomScale - 1f)) / 2f).coerceAtLeast(0f)
                val maxY = ((viewportSize.height * (zoomScale - 1f)) / 2f).coerceAtLeast(0f)
                panOffset = Offset(
                  x = (panOffset.x + delta.x).coerceIn(-maxX, maxX),
                  y = (panOffset.y + delta.y).coerceIn(-maxY, maxY)
                )
                wasMultiTouch = true // suppress tap toggle on lift
                change.consume()
                continue
              }

              // Hold-to-2x speed when finger stays still long enough
              if (!latestChromeState.isLocked &&
                gesture is ActiveTouchGesture.None &&
                abs(totalDragX) <= touchSlop &&
                abs(totalDragY) <= touchSlop &&
                (System.currentTimeMillis() - downTimeMs) >= longPressBoostMs &&
                exoPlayer.isPlaying
              ) {
                gesture = ActiveTouchGesture.SpeedBoost
                exoPlayer.playbackParameters = PlaybackParameters(2.0f)
                hudState = GestureHudState.SpeedBoost
              }

              if (!latestChromeState.isLocked && gesture is ActiveTouchGesture.None) {
                if (abs(totalDragX) > touchSlop || abs(totalDragY) > touchSlop) {
                  gesture = if (abs(totalDragX) > abs(totalDragY) * 1.15f) {
                    val startSeekMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                    ActiveTouchGesture.Seek(startMs = startSeekMs, pendingMs = startSeekMs)
                  } else if (isRightSide) {
                    ActiveTouchGesture.Volume(
                      startVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                    )
                  } else {
                    val currentBright = activity?.window?.attributes?.screenBrightness ?: -1f
                    val startBrightness = if (currentBright in 0f..1f) {
                      currentBright
                    } else {
                      runCatching {
                        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
                      }.getOrDefault(0.5f)
                    }
                    ActiveTouchGesture.Brightness(startLevel = startBrightness)
                  }
                }
              }

              when (val active = gesture) {
                is ActiveTouchGesture.Seek -> {
                  change.consume()
                  val maxDur = durationState.longValue.coerceAtLeast(0L)
                  val deltaMs = ((totalDragX / size.width.coerceAtLeast(1)) * 90_000f).toLong()
                  val targetMs = (active.startMs + deltaMs).coerceIn(0L, maxDur)
                  active.pendingMs = targetMs
                  hudState = GestureHudState.Seek(
                    deltaMs = targetMs - active.startMs,
                    targetMs = targetMs,
                    durationMs = maxDur,
                    isDragging = true
                  )
                }

                is ActiveTouchGesture.Volume -> {
                  change.consume()
                  val fractionDelta = -totalDragY / (size.height * 0.6f)
                  val targetFloat = (active.startVolume.toFloat() / maxVolume + fractionDelta).coerceIn(0f, 1f)
                  audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (targetFloat * maxVolume).roundToInt(), 0)
                  hudState = GestureHudState.Volume(level = targetFloat, isDragging = true)
                }

                is ActiveTouchGesture.Brightness -> {
                  change.consume()
                  val fractionDelta = -totalDragY / (size.height * 0.6f)
                  val targetBright = (active.startLevel + fractionDelta).coerceIn(0.02f, 1f)
                  activity?.window?.let { win ->
                    val attrs = win.attributes
                    attrs.screenBrightness = targetBright
                    win.attributes = attrs
                  }
                  hudState = GestureHudState.Brightness(level = targetBright, isDragging = true)
                }

                ActiveTouchGesture.SpeedBoost -> {
                  change.consume()
                }

                ActiveTouchGesture.None -> Unit
              }
            }

            when (val finished = gesture) {
              is ActiveTouchGesture.Seek -> {
                exoPlayer.seekTo(finished.pendingMs)
                positionState.longValue = finished.pendingMs
                hudState = hudState.settled()
              }

              ActiveTouchGesture.SpeedBoost -> {
                exoPlayer.playbackParameters = PlaybackParameters(latestPlaybackSpeed)
                hudState = hudState.settled()
              }

              is ActiveTouchGesture.Volume,
              is ActiveTouchGesture.Brightness -> {
                hudState = hudState.settled()
              }

              ActiveTouchGesture.None -> {
                if (!wasMultiTouch) {
                  val now = System.currentTimeMillis()
                  if (!latestChromeState.isLocked &&
                    !isEdgeZone &&
                    latestZoomScale > 1.05f &&
                    (now - lastTapTimeMs) <= doubleTapWindowMs
                  ) {
                    zoomScale = 1f
                    panOffset = Offset.Zero
                    hudEventSeq++
                    hudState = GestureHudState.Zoom(scale = 1f, eventSeq = hudEventSeq)
                    lastTapTimeMs = 0L
                  } else if (!latestChromeState.isLocked &&
                    isEdgeZone &&
                    (now - lastTapTimeMs) <= doubleTapWindowMs &&
                    lastTapRight == isRightSide
                  ) {
                    val delta = if (isRightSide) 10_000L else -10_000L
                    val maxDur = durationState.longValue.coerceAtLeast(0L)
                    val target = (exoPlayer.currentPosition + delta).coerceIn(0L, maxDur)
                    exoPlayer.seekTo(target)
                    positionState.longValue = target
                    hudEventSeq++
                    hudState = GestureHudState.Skip(forward = isRightSide, eventSeq = hudEventSeq)
                    lastTapTimeMs = 0L
                  } else {
                    val nextChrome = latestChromeState.toggleOnTap()
                    chromeState = nextChrome
                    if (nextChrome.areControlsVisible) interactionTick++
                    lastTapTimeMs = now
                    lastTapRight = isRightSide
                  }
                }
              }
            }
          }
        }
    )

    // Isolated live subtitle overlay (supports Bilingual Dual Subtitles stacked!)
    SubtitleOverlayLayer(
      primaryCues = uiState.cues,
      primaryIsRtl = SttLanguageCatalog.isRtlLanguage(uiState.activeTrackLanguage),
      secondaryCues = if (uiState.prefs.dualSubtitlesEnabled) uiState.secondaryCues else emptyList(),
      secondaryIsRtl = SttLanguageCatalog.isRtlLanguage(uiState.secondaryTrackLanguage),
      positionState = positionState,
      prefs = effectivePrefs,
      controlsVisible = chromeState.areControlsVisible,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .windowInsetsPadding(WindowInsets.navigationBars)
    )

    if (playbackPhase.isBuffering) {
      CircularProgressIndicator(
        color = ElectricCyan,
        strokeWidth = 2.5.dp,
        modifier = Modifier
          .size(36.dp)
          .align(Alignment.Center)
      )
    }

    GestureHudOverlay(
      state = hudState,
      modifier = Modifier.align(
        if (hudState is GestureHudState.SpeedBoost) Alignment.TopCenter else Alignment.Center
      ).padding(top = if (hudState is GestureHudState.SpeedBoost) 52.dp else 0.dp)
    )

    // Screen lock unlock button
    val lockedChrome = chromeState as? PlayerChromeState.Locked
    AnimatedVisibility(
      visible = lockedChrome?.showUnlockButton == true,
      enter = fadeIn(tween(90)),
      exit = fadeOut(tween(120)),
      modifier = Modifier
        .align(Alignment.CenterStart)
        .padding(start = 16.dp)
    ) {
      Surface(
        shape = CircleShape,
        color = OledBlack.copy(alpha = 0.82f),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f))
      ) {
        IconButton(
          onClick = {
            chromeState = chromeState.unlock()
            interactionTick++
          },
          modifier = Modifier.testTag("player_unlock_button")
        ) {
          Icon(
            imageVector = Icons.Rounded.LockOpen,
            contentDescription = stringResource(R.string.cd_unlock),
            tint = ElectricCyan,
            modifier = Modifier.size(20.dp)
          )
        }
      }
    }

    // Crisp fast top & bottom control bars
    AnimatedVisibility(
      visible = chromeState.areControlsVisible,
      enter = fadeIn(tween(90)),
      exit = fadeOut(tween(130)),
      modifier = Modifier.fillMaxSize()
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        // Compact Top Bar
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .align(Alignment.TopCenter)
            .background(
              Brush.verticalGradient(
                listOf(OledBlack.copy(alpha = 0.88f), Color.Transparent)
              )
            )
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 4.dp, vertical = 2.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          IconButton(
            onClick = {
              latestOnSaveProgress(
                exoPlayer.currentPosition.coerceAtLeast(0L),
                exoPlayer.duration.coerceAtLeast(0L)
              )
              latestOnBack()
            },
            modifier = Modifier.testTag("player_back_button")
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(R.string.cd_back),
              tint = Color.White,
              modifier = Modifier.size(20.dp)
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = displayTitle,
              style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp, lineHeight = 17.sp),
              color = Color.White,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
              if (uiState.activeTrackId != null) {
                Text(
                  text = "${uiState.activeTrackLanguage.uppercase()} CC${if (uiState.prefs.dualSubtitlesEnabled && uiState.secondaryTrackId != null) "+${uiState.secondaryTrackLanguage.uppercase()}" else ""}",
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                  color = ElectricCyan
                )
              }
              if (aspectMode != AspectRatioMode.FIT) {
                Text(
                  text = aspectMode.label,
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                  color = Color.White.copy(alpha = 0.72f)
                )
              }
              if (uiState.prefs.videoDecoderMode == VideoDecoderMode.AUTO && activeDecoderChip.isNotBlank()) {
                Text(
                  text = activeDecoderChip,
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                  color = Color.White.copy(alpha = 0.72f)
                )
              }
              if (uiState.prefs.volumeBoostPercent > 100) {
                Text(
                  text = "${uiState.prefs.volumeBoostPercent}%",
                  style = MonoTimeStyle.copy(fontSize = 9.5.sp),
                  color = ElectricCyan
                )
              }
            }
          }
          val currentDecoderMode = uiState.prefs.videoDecoderMode
          val isManualDecoder = currentDecoderMode != VideoDecoderMode.AUTO
          Box(
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .padding(horizontal = 1.dp),
            contentAlignment = Alignment.Center
          ) {
            Surface(
              shape = RoundedCornerShape(7.dp),
              color = if (isManualDecoder) CyanMuted else SlateElevated.copy(alpha = 0.72f),
              border = BorderStroke(
                width = 0.75.dp,
                color = if (isManualDecoder) ElectricCyan.copy(alpha = 0.7f) else HairlineBorder
              ),
              onClick = {
                interactionTick++
                val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)
                if (resumePos > 0L) pendingSwitchPositionMs = resumePos
                pendingSwitchPlayWhenReady = exoPlayer.playWhenReady
                val nextMode = currentDecoderMode.next()
                onVideoDecoderModeChange(nextMode)
                hudEventSeq++
                hudState = GestureHudState.Decoder(mode = nextMode, eventSeq = hudEventSeq)
              },
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .semantics {
                  contentDescription = "Video decoder: ${currentDecoderMode.label}"
                }
                .testTag("player_decoder_button")
            ) {
              Text(
                text = currentDecoderMode.shortLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                  fontSize = 9.5.sp,
                  fontWeight = FontWeight.Bold,
                  letterSpacing = 0.4.sp
                ),
                color = if (isManualDecoder) ElectricCyan else Color.White,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
              )
            }
          }
          IconButton(
            onClick = {
              interactionTick++
              sheetState = PlayerSheetState.Tracks
            },
            modifier = Modifier.testTag("player_tracks_button")
          ) {
            Icon(
              imageVector = Icons.Rounded.Audiotrack,
              contentDescription = stringResource(R.string.title_audio_tracks),
              tint = if (uiState.prefs.volumeBoostPercent > 100 || uiState.prefs.backgroundAudioEnabled) ElectricCyan else Color.White,
              modifier = Modifier.size(19.dp)
            )
          }
          IconButton(
            onClick = {
              interactionTick++
              isLandscapeForced = !isLandscapeForced
              activity?.requestedOrientation = if (isLandscapeForced) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
              } else {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
              }
            },
            modifier = Modifier.testTag("player_rotate_button")
          ) {
            Icon(
              imageVector = Icons.Rounded.ScreenRotation,
              contentDescription = stringResource(R.string.cd_rotate),
              tint = Color.White,
              modifier = Modifier.size(19.dp)
            )
          }
          IconButton(
            onClick = {
              interactionTick++
              aspectMode = aspectMode.next()
              hudEventSeq++
              hudState = GestureHudState.AspectRatio(mode = aspectMode, eventSeq = hudEventSeq)
            },
            modifier = Modifier.testTag("player_aspect_button")
          ) {
            Icon(
              imageVector = Icons.Rounded.AspectRatio,
              contentDescription = stringResource(R.string.cd_aspect_ratio),
              tint = if (aspectMode != AspectRatioMode.FIT) ElectricCyan else Color.White,
              modifier = Modifier.size(19.dp)
            )
          }
          IconButton(
            onClick = {
              sheetState = PlayerSheetState.None
              chromeState = chromeState.lock()
            },
            modifier = Modifier.testTag("player_lock_button")
          ) {
            Icon(
              imageVector = Icons.Rounded.Lock,
              contentDescription = stringResource(R.string.cd_lock),
              tint = Color.White,
              modifier = Modifier.size(19.dp)
            )
          }
        }

        // Compact Bottom Control Bar
        PlayerBottomControls(
          uiState = uiState,
          positionState = positionState,
          durationState = durationState,
          isPlaying = playbackPhase.isPlaying,
          loopStartMs = loopStartMs,
          loopEndMs = loopEndMs,
          onCycleLoop = {
            interactionTick++
            val nowPos = exoPlayer.currentPosition.coerceAtLeast(0L)
            hudEventSeq++
            when {
              loopStartMs == null -> {
                loopStartMs = nowPos
                loopEndMs = null
                hudState = GestureHudState.Loop("Loop A: ${Formatters.formatDuration(nowPos)}", hudEventSeq)
              }
              loopEndMs == null -> {
                val a = loopStartMs ?: 0L
                if (nowPos > a + 500L) {
                  loopEndMs = nowPos
                  hudState = GestureHudState.Loop(
                    "Loop A–B: ${Formatters.formatDuration(a)} – ${Formatters.formatDuration(nowPos)}",
                    hudEventSeq
                  )
                } else {
                  loopStartMs = nowPos
                  hudState = GestureHudState.Loop("Loop A: ${Formatters.formatDuration(nowPos)}", hudEventSeq)
                }
              }
              else -> {
                loopStartMs = null
                loopEndMs = null
                hudState = GestureHudState.Loop("Loop cleared", hudEventSeq)
              }
            }
          },
          onSeek = { targetMs ->
            interactionTick++
            exoPlayer.seekTo(targetMs)
            positionState.longValue = targetMs
          },
          onSkipBy = { deltaMs ->
            interactionTick++
            val target = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, durationState.longValue.coerceAtLeast(0L))
            exoPlayer.seekTo(target)
            positionState.longValue = target
          },
          onTogglePlay = {
            interactionTick++
            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
          },
          onOpenSpeed = {
            interactionTick++
            sheetState = PlayerSheetState.Speed
          },
          onOpenSubtitles = {
            interactionTick++
            sheetState = PlayerSheetState.Subtitles
          },
          onCancelTranscription = onCancelTranscription,
          onDismissTranscription = onDismissTranscription,
          modifier = Modifier
            .fillMaxWidth()
            .align(Alignment.BottomCenter)
        )
      }
    }
  }

  when (sheetState) {
    PlayerSheetState.Subtitles -> {
      SubtitleControlSheet(
        uiState = uiState,
        effectivePrefs = effectivePrefs,
        positionState = positionState,
        onDismiss = { sheetState = PlayerSheetState.None },
        onSelectTrack = onSelectTrack,
        onGenerateEnglish = onGenerateEnglishSubtitles,
        onOpenLanguages = onOpenLanguages,
        onOpenTranslateLanguages = onOpenTranslateLanguages,
        onTranslateToArabic = onTranslateToArabic,
        onCancelTranslation = onCancelTranslation,
        onDismissTranslation = onDismissTranslation,
        onImportSrt = onImportSrtClick,
        onExportSrt = onExportSrt,
        onShareSrt = onShareSrt,
        onDeleteTrack = onDeleteTrack,
        onAdjustSync = onAdjustSync,
        onResetSync = onResetSync,
        onFontSizePreview = { previewFontSizeSp = it },
        onFontSizeCommit = onFontSizeChange,
        onColorPresetChange = onColorPresetChange,
        onBackgroundStyleChange = onBackgroundStyleChange,
        onBottomMarginPreview = { previewBottomMarginDp = it },
        onBottomMarginCommit = onBottomMarginChange,
        onTranscriptionModeChange = onTranscriptionModeChange,
        onToggleDualSubtitles = onToggleDualSubtitles,
        onSelectSecondaryTrack = onSelectSecondaryTrack,
        onSeekToCue = { targetMs ->
          exoPlayer.seekTo(targetMs)
          positionState.longValue = targetMs
        }
      )
    }

    PlayerSheetState.Tracks -> {
      TracksAndAudioSheet(
        audioTracks = audioTrackOptions,
        embeddedSubtitleTracks = embeddedSubOptions,
        isEmbeddedSubtitleDisabled = isEmbeddedSubDisabled,
        volumeBoostPercent = uiState.prefs.volumeBoostPercent,
        backgroundAudioEnabled = uiState.prefs.backgroundAudioEnabled,
        onSelectAudioTrack = { option ->
          exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setOverrideForType(TrackSelectionOverride(option.group, option.trackIndex))
            .build()
        },
        onSelectEmbeddedSubtitle = { option ->
          val builder = exoPlayer.trackSelectionParameters.buildUpon()
          if (option == null) {
            builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
              .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            isEmbeddedSubDisabled = true
          } else {
            // Turn off custom Room subtitle overlay so embedded stream renders visibly
            onSelectTrack(null)
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
              .setOverrideForType(TrackSelectionOverride(option.group, option.trackIndex))
            isEmbeddedSubDisabled = false
          }
          exoPlayer.trackSelectionParameters = builder.build()
        },
        onVolumeBoostChange = { percent ->
          onVolumeBoostChange(percent)
          applyLoudnessBoost(loudnessEnhancer, percent)
        },
        onBackgroundAudioChange = handleBackgroundAudioToggle,
        onDismiss = { sheetState = PlayerSheetState.None }
      )
    }

    PlayerSheetState.Speed -> {
      PlaybackSpeedSheet(
        currentSpeed = uiState.prefs.defaultPlaybackSpeed,
        onLiveSpeedPreview = { speed ->
          exoPlayer.playbackParameters = PlaybackParameters(speed)
        },
        onCommitSpeed = { speed ->
          exoPlayer.playbackParameters = PlaybackParameters(speed)
          onPlaybackSpeedChange(speed)
        },
        onDismiss = { sheetState = PlayerSheetState.None }
      )
    }

    PlayerSheetState.None -> Unit
  }
}

@Composable
private fun SubtitleOverlayLayer(
  primaryCues: List<TimedCue>,
  primaryIsRtl: Boolean,
  secondaryCues: List<TimedCue>,
  secondaryIsRtl: Boolean,
  positionState: LongState,
  prefs: SubtitleStylePrefs,
  controlsVisible: Boolean,
  modifier: Modifier = Modifier
) {
  val primaryText by remember(primaryCues, prefs.syncOffsetMs) {
    derivedStateOf {
      findActiveCue(primaryCues, positionState.longValue - prefs.syncOffsetMs)?.text
    }
  }
  val secondaryText by remember(secondaryCues, prefs.syncOffsetMs) {
    derivedStateOf {
      if (secondaryCues.isEmpty()) null
      else findActiveCue(secondaryCues, positionState.longValue - prefs.syncOffsetMs)?.text
    }
  }

  val pText = primaryText
  val sText = secondaryText
  if (pText != null || sText != null) {
    Column(
      modifier = modifier.padding(
        horizontal = 16.dp,
        vertical = (prefs.bottomMarginDp + if (controlsVisible) 64f else 0f).dp
      ),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      if (pText != null) {
        StyledSubtitleText(
          text = pText,
          prefs = prefs,
          isRtl = primaryIsRtl
        )
      }
      if (sText != null) {
        val secondaryPrefs = prefs.copy(
          fontSizeSp = (prefs.fontSizeSp * 0.84f).coerceAtLeast(12f),
          colorPreset = if (prefs.colorPreset == SubtitleColorPreset.WHITE) {
            SubtitleColorPreset.CINEMA_YELLOW
          } else {
            SubtitleColorPreset.WHITE
          }
        )
        StyledSubtitleText(
          text = sText,
          prefs = secondaryPrefs,
          isRtl = secondaryIsRtl
        )
      }
    }
  }
}

@Composable
private fun PlayerBottomControls(
  uiState: PlayerUiState,
  positionState: LongState,
  durationState: LongState,
  isPlaying: Boolean,
  loopStartMs: Long?,
  loopEndMs: Long?,
  onCycleLoop: () -> Unit,
  onSeek: (Long) -> Unit,
  onSkipBy: (Long) -> Unit,
  onTogglePlay: () -> Unit,
  onOpenSpeed: () -> Unit,
  onOpenSubtitles: () -> Unit,
  onCancelTranscription: () -> Unit,
  onDismissTranscription: () -> Unit,
  modifier: Modifier = Modifier
) {
  Column(
    modifier = modifier
      .background(
        Brush.verticalGradient(
          listOf(Color.Transparent, OledBlack.copy(alpha = 0.9f))
        )
      )
      .windowInsetsPadding(WindowInsets.navigationBars)
      .padding(horizontal = 10.dp, vertical = 2.dp)
  ) {
    TranscriptionStatusBanner(
      state = uiState.transcriptionState,
      onCancel = onCancelTranscription,
      onDismiss = onDismissTranscription,
      onOpenCompleted = { _, _ -> onDismissTranscription() },
      modifier = Modifier.padding(bottom = 2.dp)
    )

    ScrubberRow(
      positionState = positionState,
      durationState = durationState,
      loopStartMs = loopStartMs,
      loopEndMs = loopEndMs,
      onSeek = onSeek
    )

    Box(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier.align(Alignment.CenterStart),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = SlateElevated.copy(alpha = 0.78f),
          border = BorderStroke(0.5.dp, HairlineBorder),
          onClick = onOpenSpeed,
          modifier = Modifier.testTag("player_speed_button")
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
          ) {
            Icon(Icons.Rounded.Speed, null, tint = ElectricCyan, modifier = Modifier.size(13.dp))
            Text(
              text = Formatters.formatSpeed(uiState.prefs.defaultPlaybackSpeed),
              style = MonoTimeStyle.copy(fontSize = 10.sp),
              color = Color.White
            )
          }
        }
        val loopActive = loopStartMs != null
        val loopLabel = when {
          loopStartMs == null -> "A-B"
          loopEndMs == null -> "A…"
          else -> "A↔B"
        }
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = if (loopActive) CyanMuted else SlateElevated.copy(alpha = 0.78f),
          border = BorderStroke(0.5.dp, if (loopActive) ElectricCyan.copy(alpha = 0.75f) else HairlineBorder),
          onClick = onCycleLoop,
          modifier = Modifier.testTag("player_ab_loop_button")
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
          ) {
            Icon(
              Icons.Rounded.Repeat,
              contentDescription = "A-B Loop",
              tint = if (loopActive) ElectricCyan else Color.White.copy(alpha = 0.8f),
              modifier = Modifier.size(12.dp)
            )
            Text(
              text = loopLabel,
              style = MonoTimeStyle.copy(fontSize = 9.5.sp),
              color = if (loopActive) ElectricCyan else Color.White.copy(alpha = 0.85f)
            )
          }
        }
      }

      Row(
        modifier = Modifier.align(Alignment.Center),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        IconButton(
          onClick = { onSkipBy(-10_000L) },
          modifier = Modifier.testTag("player_rewind_button")
        ) {
          Icon(
            imageVector = Icons.Rounded.FastRewind,
            contentDescription = "Rewind 10 seconds",
            tint = Color.White,
            modifier = Modifier.size(23.dp)
          )
        }
        Surface(
          shape = CircleShape,
          color = ElectricCyan,
          onClick = onTogglePlay,
          modifier = Modifier.testTag("player_play_pause_button")
        ) {
          Box(
            modifier = Modifier.size(48.dp),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
              contentDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play),
              tint = OnElectricCyan,
              modifier = Modifier.size(26.dp)
            )
          }
        }
        IconButton(
          onClick = { onSkipBy(10_000L) },
          modifier = Modifier.testTag("player_forward_button")
        ) {
          Icon(
            imageVector = Icons.Rounded.FastForward,
            contentDescription = "Forward 10 seconds",
            tint = Color.White,
            modifier = Modifier.size(23.dp)
          )
        }
      }

      IconButton(
        onClick = onOpenSubtitles,
        modifier = Modifier
          .align(Alignment.CenterEnd)
          .testTag("player_subtitles_button")
      ) {
        Box(contentAlignment = Alignment.Center) {
          if (uiState.isTranscribingThisVideo) {
            CircularProgressIndicator(
              modifier = Modifier.size(28.dp),
              color = ElectricCyan,
              strokeWidth = 2.dp
            )
          }
          Icon(
            imageVector = Icons.Rounded.Subtitles,
            contentDescription = stringResource(R.string.cd_subtitles),
            tint = if (uiState.activeTrackId != null || uiState.isTranscribingThisVideo) ElectricCyan else Color.White,
            modifier = Modifier.size(21.dp)
          )
        }
      }
    }
  }
}

@Composable
private fun ScrubberRow(
  positionState: LongState,
  durationState: LongState,
  loopStartMs: Long?,
  loopEndMs: Long?,
  onSeek: (Long) -> Unit
) {
  var scrubberState by remember { mutableStateOf<ScrubberState>(ScrubberState.Idle) }

  val currentPositionMs = positionState.longValue
  val durationMs = durationState.longValue
  val dragging = scrubberState as? ScrubberState.Dragging
  val displayedFraction = when {
    dragging != null -> dragging.fraction
    durationMs > 0 -> (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    else -> 0f
  }

  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      text = Formatters.formatDuration(
        if (dragging != null) (dragging.fraction * durationMs).toLong() else currentPositionMs
      ),
      style = MonoTimeStyle.copy(fontSize = 11.sp),
      color = ElectricCyan
    )
    Slider(
      value = displayedFraction,
      onValueChange = { scrubberState = ScrubberState.Dragging(it) },
      onValueChangeFinished = {
        val finished = (scrubberState as? ScrubberState.Dragging)?.fraction
        scrubberState = ScrubberState.Idle
        if (finished != null && durationMs > 0) {
          onSeek((finished * durationMs).toLong())
        }
      },
      colors = SliderDefaults.colors(
        thumbColor = ElectricCyan,
        activeTrackColor = ElectricCyan,
        inactiveTrackColor = Color.White.copy(alpha = 0.25f)
      ),
      modifier = Modifier
        .weight(1f)
        .height(32.dp)
        .padding(horizontal = 8.dp)
        .drawWithContent {
          drawContent()
          if (durationMs > 0L) {
            val yCenter = size.height / 2f
            loopStartMs?.let { a ->
              val x = (a.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) * size.width
              drawLine(
                color = Color(0xFF00E5FF),
                start = Offset(x, yCenter - 9.dp.toPx()),
                end = Offset(x, yCenter + 9.dp.toPx()),
                strokeWidth = 2.5.dp.toPx()
              )
            }
            loopEndMs?.let { b ->
              val x = (b.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) * size.width
              drawLine(
                color = Color(0xFFFFE066),
                start = Offset(x, yCenter - 9.dp.toPx()),
                end = Offset(x, yCenter + 9.dp.toPx()),
                strokeWidth = 2.5.dp.toPx()
              )
            }
          }
        }
        .testTag("player_seek_slider")
    )
    Text(
      text = Formatters.formatDuration(durationMs),
      style = MonoTimeStyle.copy(fontSize = 11.sp),
      color = Color.White.copy(alpha = 0.85f)
    )
  }
}

@Composable
private fun GestureHudOverlay(
  state: GestureHudState,
  modifier: Modifier = Modifier
) {
  AnimatedVisibility(
    visible = state !is GestureHudState.Hidden,
    enter = fadeIn(tween(80)),
    exit = fadeOut(tween(110)),
    modifier = modifier
  ) {
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = OledBlack.copy(alpha = 0.84f),
      border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
    ) {
      when (state) {
        is GestureHudState.Brightness -> {
          HudMeterContent(icon = Icons.Rounded.Brightness6, level = state.level, label = state.label)
        }
        is GestureHudState.Volume -> {
          HudMeterContent(icon = Icons.AutoMirrored.Rounded.VolumeUp, level = state.level, label = state.label)
        }
        is GestureHudState.Seek -> {
          Text(
            text = state.label,
            style = MonoTimeStyle.copy(fontSize = 14.sp),
            color = ElectricCyan,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
          )
        }
        is GestureHudState.Skip -> {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
          ) {
            Icon(
              imageVector = if (state.forward) Icons.Rounded.FastForward else Icons.Rounded.FastRewind,
              contentDescription = null,
              tint = ElectricCyan,
              modifier = Modifier.size(20.dp)
            )
            Text(text = state.label, style = MonoTimeStyle.copy(fontSize = 14.sp), color = Color.White)
          }
        }
        is GestureHudState.AspectRatio -> {
          HudTextContent(state.label)
        }
        is GestureHudState.Decoder -> {
          HudTextContent(state.label)
        }
        is GestureHudState.Zoom -> {
          HudTextContent(state.label)
        }
        is GestureHudState.Loop -> {
          HudTextContent(state.message)
        }
        GestureHudState.SpeedBoost -> {
          Text(
            text = GestureHudState.SpeedBoost.label,
            style = MonoTimeStyle.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Bold),
            color = ElectricCyan,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
          )
        }
        GestureHudState.Hidden -> Unit
      }
    }
  }
}

@Composable
private fun HudTextContent(label: String) {
  Text(
    text = label,
    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp),
    color = ElectricCyan,
    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
  )
}

@Composable
private fun HudMeterContent(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  level: Float,
  label: String
) {
  Column(
    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    Icon(icon, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
    Box(
      modifier = Modifier
        .width(5.dp)
        .height(72.dp)
        .clip(RoundedCornerShape(3.dp))
        .background(Color.White.copy(alpha = 0.2f)),
      contentAlignment = Alignment.BottomCenter
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .fillMaxHeight(level.coerceIn(0f, 1f))
          .clip(RoundedCornerShape(3.dp))
          .background(ElectricCyan)
      )
    }
    Text(text = label, style = MonoTimeStyle.copy(fontSize = 11.sp), color = Color.White)
  }
}

private fun findActiveCue(cues: List<TimedCue>, adjustedPosMs: Long): TimedCue? {
  if (cues.isEmpty()) return null
  var lo = 0
  var hi = cues.lastIndex
  while (lo <= hi) {
    val mid = (lo + hi) ushr 1
    val cue = cues[mid]
    when {
      adjustedPosMs < cue.startMs -> hi = mid - 1
      adjustedPosMs > cue.endMs -> lo = mid + 1
      else -> return cue
    }
  }
  return null
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}

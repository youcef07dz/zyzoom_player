package com.example.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.model.AspectRatioMode
import com.example.data.model.SubtitleStylePrefs
import com.example.data.model.TimedCue
import com.example.data.model.TranscriptionState
import com.example.data.subtitle.SttLanguageCatalog
import com.example.ui.components.TranscriptionStatusBanner
import com.example.ui.theme.CyanMuted
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.MonoTimeStyle
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OnElectricCyan
import com.example.ui.theme.SlateElevated
import com.example.util.Formatters
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private fun resolvePlaybackPhase(player: Player): PlaybackPhase = when {
  player.playbackState == Player.STATE_ENDED -> PlaybackPhase.ENDED
  player.playbackState == Player.STATE_BUFFERING -> PlaybackPhase.BUFFERING
  player.playbackState == Player.STATE_IDLE -> PlaybackPhase.PREPARING
  player.isPlaying -> PlaybackPhase.PLAYING
  else -> PlaybackPhase.PAUSED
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
  onColorPresetChange: (com.example.data.model.SubtitleColorPreset) -> Unit,
  onBackgroundStyleChange: (com.example.data.model.SubtitleBackgroundStyle) -> Unit,
  onBottomMarginChange: (Float) -> Unit,
  onPlaybackSpeedChange: (Float) -> Unit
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

  var playbackPhase by remember { mutableStateOf(PlaybackPhase.PREPARING) }
  val durationState = remember { mutableLongStateOf(0L) }
  // Isolated state holder: NEVER read .longValue at the root PlayerScreen scope!
  // Only SubtitleOverlayLayer and the scrubber read it, eliminating 8+ full-screen recompositions/sec.
  val positionState = remember { mutableLongStateOf(0L) }
  var hasAppliedInitialSeek by remember { mutableStateOf(false) }
  var interactionTick by remember { mutableLongStateOf(0L) }

  // Explicit transient HUD state machine
  var hudState by remember { mutableStateOf<GestureHudState>(GestureHudState.Hidden) }
  var hudEventSeq by remember { mutableLongStateOf(0L) }

  val latestChromeState by rememberUpdatedState(chromeState)
  val latestOnSaveProgress by rememberUpdatedState(onSaveProgress)
  val latestOnBack by rememberUpdatedState(onBack)

  val exoPlayer = remember(uiState.videoUri) {
    ExoPlayer.Builder(context).build().apply {
      setMediaItem(MediaItem.fromUri(Uri.parse(uiState.videoUri)))
      playWhenReady = true
      prepare()
    }
  }

  // Live local preview of subtitle style while dragging sliders (zero disk thrash)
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

  // Pause & save automatically when app goes to background; restore system UI on exit
  DisposableEffect(lifecycleOwner, exoPlayer) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
        if (exoPlayer.isPlaying) exoPlayer.pause()
        latestOnSaveProgress(
          exoPlayer.currentPosition.coerceAtLeast(0L),
          exoPlayer.duration.coerceAtLeast(0L)
        )
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  // Keep screen on only while actively playing to save battery when paused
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
    val listener = object : Player.Listener {
      override fun onIsPlayingChanged(playing: Boolean) {
        playbackPhase = resolvePlaybackPhase(exoPlayer)
      }

      override fun onPlaybackStateChanged(playbackState: Int) {
        playbackPhase = resolvePlaybackPhase(exoPlayer)
        val dur = exoPlayer.duration
        if (dur > 0) durationState.longValue = dur
      }
    }
    exoPlayer.addListener(listener)
    playbackPhase = resolvePlaybackPhase(exoPlayer)
    onDispose {
      latestOnSaveProgress(
        exoPlayer.currentPosition.coerceAtLeast(0L),
        exoPlayer.duration.coerceAtLeast(0L)
      )
      exoPlayer.removeListener(listener)
      exoPlayer.release()
    }
  }

  // Adaptive polling: fast only when subtitles or controls need it, ultra-light otherwise
  val hasActiveCues = uiState.cues.isNotEmpty()
  val needsFastPolling = playbackPhase.isPlaying && (
    chromeState.areControlsVisible || hasActiveCues || sheetState == PlayerSheetState.Subtitles
    )
  LaunchedEffect(exoPlayer, playbackPhase.isPlaying, needsFastPolling) {
    while (true) {
      val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
      val dur = exoPlayer.duration.coerceAtLeast(0L)
      if (positionState.longValue != pos) positionState.longValue = pos
      if (dur > 0 && durationState.longValue != dur) durationState.longValue = dur
      if (!playbackPhase.isPlaying) break
      delay(if (needsFastPolling) 110L else 450L)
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

  // Auto-hide HUD only once dragging finishes (no coroutine restart on every pixel moved!)
  val hudDismissKey = when (val state = hudState) {
    is GestureHudState.Skip -> state.eventSeq
    is GestureHudState.AspectRatio -> state.eventSeq
    else -> state.shouldAutoDismiss
  }
  LaunchedEffect(hudState.shouldAutoDismiss, hudDismissKey) {
    if (hudState.shouldAutoDismiss) {
      delay(700L)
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
  ) {
    // Video rendering surface
    Box(
      modifier = Modifier.fillMaxSize(),
      contentAlignment = Alignment.Center
    ) {
      AndroidView(
        factory = { ctx ->
          PlayerView(ctx).apply {
            useController = false
            keepScreenOn = false
            player = exoPlayer
            setResizeMode(resizeMode)
          }
        },
        update = { playerView ->
          if (playerView.player !== exoPlayer) playerView.player = exoPlayer
          if (playerView.resizeMode != resizeMode) playerView.resizeMode = resizeMode
        },
        modifier = aspectModifier
      )
    }

    // Unified ultra-responsive 0ms gesture handler
    Box(
      modifier = Modifier
        .fillMaxSize()
        .pointerInput(maxVolume) {
          val touchSlop = viewConfiguration.touchSlop
          val doubleTapWindowMs = 230L
          var lastTapTimeMs = 0L
          var lastTapRight = false

          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val startPosPx = down.position
            var gesture: ActiveTouchGesture = ActiveTouchGesture.None
            var totalDragX = 0f
            var totalDragY = 0f
            val isRightSide = startPosPx.x >= size.width / 2f
            val isEdgeZone = startPosPx.x < size.width * 0.35f || startPosPx.x > size.width * 0.65f

            while (true) {
              val event = awaitPointerEvent()
              val change = event.changes.firstOrNull { it.id == down.id } ?: break
              if (!change.pressed) {
                change.consume()
                break
              }

              val delta = change.positionChange()
              totalDragX += delta.x
              totalDragY += delta.y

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

                ActiveTouchGesture.None -> Unit
              }
            }

            when (val finished = gesture) {
              is ActiveTouchGesture.Seek -> {
                exoPlayer.seekTo(finished.pendingMs)
                positionState.longValue = finished.pendingMs
                hudState = hudState.settled()
              }

              is ActiveTouchGesture.Volume,
              is ActiveTouchGesture.Brightness -> {
                hudState = hudState.settled()
              }

              ActiveTouchGesture.None -> {
                val now = System.currentTimeMillis()
                if (!latestChromeState.isLocked &&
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
    )

    // Isolated live subtitle overlay: only recomposes when active cue text changes!
    SubtitleOverlayLayer(
      cues = uiState.cues,
      positionState = positionState,
      prefs = effectivePrefs,
      isRtl = SttLanguageCatalog.isRtlLanguage(uiState.activeTrackLanguage),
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
      modifier = Modifier.align(Alignment.Center)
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
            .padding(horizontal = 4.dp, vertical = 4.dp),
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
              modifier = Modifier.size(21.dp)
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = displayTitle,
              style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.5.sp, lineHeight = 18.sp),
              color = Color.White,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              if (uiState.activeTrackId != null) {
                Text(
                  text = "${uiState.activeTrackLanguage.uppercase()} CC${if (uiState.prefs.syncOffsetMs != 0L) " · ${Formatters.formatSyncOffset(uiState.prefs.syncOffsetMs)}" else ""}",
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                  color = ElectricCyan
                )
              }
              if (aspectMode != AspectRatioMode.FIT) {
                Text(
                  text = aspectMode.label,
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                  color = Color.White.copy(alpha = 0.7f)
                )
              }
            }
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
              modifier = Modifier.size(20.dp)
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
              modifier = Modifier.size(20.dp)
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
              modifier = Modifier.size(20.dp)
            )
          }
        }

        // Compact Bottom Control Bar
        PlayerBottomControls(
          uiState = uiState,
          positionState = positionState,
          durationState = durationState,
          isPlaying = playbackPhase.isPlaying,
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
          onAutoSubClick = {
            interactionTick++
            if (uiState.isTranscribingThisVideo) onCancelTranscription() else onGenerateEnglishSubtitles()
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
        onSeekToCue = { targetMs ->
          exoPlayer.seekTo(targetMs)
          positionState.longValue = targetMs
        }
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
  cues: List<TimedCue>,
  positionState: LongState,
  prefs: SubtitleStylePrefs,
  isRtl: Boolean,
  controlsVisible: Boolean,
  modifier: Modifier = Modifier
) {
  // derivedStateOf ensures StyledSubtitleText recomposes ONLY when the cue text actually changes!
  val activeCueText by remember(cues, prefs.syncOffsetMs) {
    derivedStateOf {
      findActiveCue(cues, positionState.longValue - prefs.syncOffsetMs)?.text
    }
  }
  val text = activeCueText
  if (text != null) {
    StyledSubtitleText(
      text = text,
      prefs = prefs,
      isRtl = isRtl,
      modifier = modifier.padding(
        horizontal = 16.dp,
        vertical = (prefs.bottomMarginDp + if (controlsVisible) 76f else 0f).dp
      )
    )
  }
}

@Composable
private fun PlayerBottomControls(
  uiState: PlayerUiState,
  positionState: LongState,
  durationState: LongState,
  isPlaying: Boolean,
  onSeek: (Long) -> Unit,
  onSkipBy: (Long) -> Unit,
  onTogglePlay: () -> Unit,
  onOpenSpeed: () -> Unit,
  onOpenSubtitles: () -> Unit,
  onAutoSubClick: () -> Unit,
  onCancelTranscription: () -> Unit,
  onDismissTranscription: () -> Unit,
  modifier: Modifier = Modifier
) {
  Column(
    modifier = modifier
      .background(
        Brush.verticalGradient(
          listOf(Color.Transparent, OledBlack.copy(alpha = 0.92f))
        )
      )
      .windowInsetsPadding(WindowInsets.navigationBars)
      .padding(horizontal = 12.dp, vertical = 6.dp)
  ) {
    TranscriptionStatusBanner(
      state = uiState.transcriptionState,
      onCancel = onCancelTranscription,
      onDismiss = onDismissTranscription,
      onOpenCompleted = { _, _ -> onDismissTranscription() },
      modifier = Modifier.padding(bottom = 4.dp)
    )

    // Isolated scrubber row: ONLY this row reads positionState / durationState
    ScrubberRow(
      positionState = positionState,
      durationState = durationState,
      onSeek = onSeek
    )

    // Compact Controls Row (all touch targets >= 48.dp)
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = SlateElevated.copy(alpha = 0.82f),
          border = BorderStroke(0.5.dp, HairlineBorder),
          onClick = onOpenSpeed,
          modifier = Modifier.testTag("player_speed_button")
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
          ) {
            Icon(Icons.Rounded.Speed, null, tint = ElectricCyan, modifier = Modifier.size(14.dp))
            Text(
              text = Formatters.formatSpeed(uiState.prefs.defaultPlaybackSpeed),
              style = MonoTimeStyle.copy(fontSize = 11.sp),
              color = Color.White
            )
          }
        }
        IconButton(
          onClick = onOpenSubtitles,
          modifier = Modifier.testTag("player_subtitles_button")
        ) {
          Icon(
            imageVector = Icons.Rounded.Subtitles,
            contentDescription = stringResource(R.string.cd_subtitles),
            tint = if (uiState.activeTrackId != null) ElectricCyan else Color.White,
            modifier = Modifier.size(21.dp)
          )
        }
      }

      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
          onClick = { onSkipBy(-10_000L) },
          modifier = Modifier.testTag("player_rewind_button")
        ) {
          Icon(
            imageVector = Icons.Rounded.FastRewind,
            contentDescription = "Rewind 10 seconds",
            tint = Color.White,
            modifier = Modifier.size(24.dp)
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
              modifier = Modifier.size(28.dp)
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
            modifier = Modifier.size(24.dp)
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (uiState.isTranscribingThisVideo) CyanMuted else ElectricCyan,
        border = if (uiState.isTranscribingThisVideo) BorderStroke(1.dp, ElectricCyan) else null,
        onClick = onAutoSubClick,
        modifier = Modifier.testTag("player_auto_sub_button")
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          if (uiState.isTranscribingThisVideo) {
            CircularProgressIndicator(
              modifier = Modifier.size(13.dp),
              color = ElectricCyan,
              strokeWidth = 2.dp
            )
            val pct = (uiState.transcriptionState as? TranscriptionState.Transcribing)
              ?.progress?.times(100)?.toInt() ?: 0
            Text(
              text = "$pct%",
              style = MonoTimeStyle.copy(fontSize = 11.sp),
              color = ElectricCyan
            )
          } else {
            val activeLang = SttLanguageCatalog.findByCode(uiState.prefs.selectedSttLanguageCode)
            Icon(
              imageVector = Icons.Rounded.AutoAwesome,
              contentDescription = stringResource(R.string.action_generate_subtitles),
              tint = OnElectricCyan,
              modifier = Modifier.size(15.dp)
            )
            Text(
              text = if (activeLang.code == "en") {
                stringResource(R.string.action_auto_sub)
              } else {
                "Sub · ${activeLang.shortTag}"
              },
              style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
              fontWeight = FontWeight.Bold,
              color = OnElectricCyan
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ScrubberRow(
  positionState: LongState,
  durationState: LongState,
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
          HudMeterContent(
            icon = Icons.Rounded.Brightness6,
            level = state.level,
            label = state.label
          )
        }

        is GestureHudState.Volume -> {
          HudMeterContent(
            icon = Icons.AutoMirrored.Rounded.VolumeUp,
            level = state.level,
            label = state.label
          )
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
          Text(
            text = state.label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp),
            color = ElectricCyan,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
          )
        }

        GestureHudState.Hidden -> Unit
      }
    }
  }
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
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = ElectricCyan,
      modifier = Modifier.size(20.dp)
    )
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

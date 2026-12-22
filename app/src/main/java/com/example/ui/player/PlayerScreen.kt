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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.model.AspectRatioMode
import com.example.data.model.TimedCue
import com.example.data.model.TranscriptionState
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

private enum class GestureHudMode { NONE, BRIGHTNESS, VOLUME, SEEK, SKIP_BACK, SKIP_FWD, ASPECT }
private enum class ActiveDrag { NONE, BRIGHTNESS, VOLUME, SEEK }

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
  uiState: PlayerUiState,
  onBack: () -> Unit,
  onSaveProgress: (Long, Long) -> Unit,
  onGenerateEnglishSubtitles: () -> Unit,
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
  val activity = remember(context) { context.findActivity() }
  val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
  val maxVolume = remember(audioManager) { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }

  var controlsVisible by remember { mutableStateOf(true) }
  var isLocked by remember { mutableStateOf(false) }
  var aspectMode by remember { mutableStateOf(AspectRatioMode.FIT) }
  var showSubtitleSheet by remember { mutableStateOf(false) }
  var showSpeedSheet by remember { mutableStateOf(false) }
  var isLandscapeForced by remember { mutableStateOf(false) }

  var isPlaying by remember { mutableStateOf(true) }
  var isBuffering by remember { mutableStateOf(false) }
  var durationMs by remember { mutableLongStateOf(0L) }
  var currentPositionMs by remember { mutableLongStateOf(0L) }
  var hasAppliedInitialSeek by remember { mutableStateOf(false) }
  var interactionTick by remember { mutableLongStateOf(0L) }

  // Gesture HUD state
  var hudMode by remember { mutableStateOf(GestureHudMode.NONE) }
  var hudLevel by remember { mutableFloatStateOf(0f) }
  var hudLabel by remember { mutableStateOf("") }
  var hudTriggerKey by remember { mutableLongStateOf(0L) }

  // Keep latest locked state accessible inside single pointerInput without restarting gesture detector
  val latestLocked = remember { mutableStateOf(isLocked) }
  latestLocked.value = isLocked
  val latestDuration = remember { mutableLongStateOf(durationMs) }
  latestDuration.longValue = durationMs

  val exoPlayer = remember(uiState.videoUri) {
    ExoPlayer.Builder(context).build().apply {
      setMediaItem(MediaItem.fromUri(Uri.parse(uiState.videoUri)))
      playWhenReady = true
      prepare()
    }
  }

  LaunchedEffect(uiState.initialPositionMs, exoPlayer) {
    if (!hasAppliedInitialSeek && uiState.initialPositionMs > 2_000L) {
      exoPlayer.seekTo(uiState.initialPositionMs)
      hasAppliedInitialSeek = true
    }
  }

  LaunchedEffect(uiState.prefs.defaultPlaybackSpeed, exoPlayer) {
    exoPlayer.playbackParameters = PlaybackParameters(uiState.prefs.defaultPlaybackSpeed)
  }

  DisposableEffect(view, activity) {
    val window = activity?.window
    window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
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
        isPlaying = playing
      }

      override fun onPlaybackStateChanged(playbackState: Int) {
        isBuffering = playbackState == Player.STATE_BUFFERING
        val dur = exoPlayer.duration
        if (dur > 0) durationMs = dur
      }
    }
    exoPlayer.addListener(listener)
    onDispose {
      onSaveProgress(exoPlayer.currentPosition.coerceAtLeast(0L), exoPlayer.duration.coerceAtLeast(0L))
      exoPlayer.removeListener(listener)
      exoPlayer.release()
    }
  }

  // Adaptive polling: only poll fast when subtitles are active or controls are visible
  val needsFastPolling = controlsVisible || uiState.cues.isNotEmpty() || showSubtitleSheet
  LaunchedEffect(exoPlayer, isPlaying, needsFastPolling) {
    while (true) {
      val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
      val dur = exoPlayer.duration.coerceAtLeast(0L)
      currentPositionMs = pos
      if (dur > 0) durationMs = dur
      delay(if (isPlaying && needsFastPolling) 120L else 400L)
    }
  }

  LaunchedEffect(exoPlayer, isPlaying) {
    while (isPlaying) {
      delay(5_000L)
      onSaveProgress(exoPlayer.currentPosition.coerceAtLeast(0L), exoPlayer.duration.coerceAtLeast(0L))
    }
  }

  LaunchedEffect(controlsVisible, isPlaying, isLocked, showSubtitleSheet, showSpeedSheet, interactionTick) {
    if (controlsVisible && isPlaying && !isLocked && !showSubtitleSheet && !showSpeedSheet) {
      delay(3_200L)
      controlsVisible = false
    }
  }

  LaunchedEffect(hudTriggerKey) {
    if (hudMode != GestureHudMode.NONE) {
      delay(750L)
      hudMode = GestureHudMode.NONE
    }
  }

  BackHandler {
    if (isLocked) {
      controlsVisible = true
    } else {
      onSaveProgress(exoPlayer.currentPosition.coerceAtLeast(0L), exoPlayer.duration.coerceAtLeast(0L))
      onBack()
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
            keepScreenOn = true
            player = exoPlayer
            setResizeMode(resizeMode)
          }
        },
        update = { playerView ->
          if (playerView.player !== exoPlayer) playerView.player = exoPlayer
          playerView.resizeMode = resizeMode
        },
        modifier = aspectModifier
      )
    }

    // Unified ultra-responsive 0ms gesture handler:
    // - Single tap toggles controls INSTANTLY (no 300ms doubleTapTimeout stall!)
    // - Rapid second tap on left/right edge (< 230ms) skips -10s / +10s
    // - Vertical drag left/right adjusts brightness/volume; horizontal drag seeks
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
            var dragMode = ActiveDrag.NONE
            var totalDragX = 0f
            var totalDragY = 0f
            var startSeekMs = 0L
            var pendingSeekMs = 0L
            var startBrightness = 0.5f
            var startVolume = 0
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

              if (!latestLocked.value && dragMode == ActiveDrag.NONE) {
                if (abs(totalDragX) > touchSlop || abs(totalDragY) > touchSlop) {
                  dragMode = if (abs(totalDragX) > abs(totalDragY) * 1.15f) {
                    startSeekMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                    pendingSeekMs = startSeekMs
                    ActiveDrag.SEEK
                  } else if (isRightSide) {
                    startVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                    ActiveDrag.VOLUME
                  } else {
                    val currentBright = activity?.window?.attributes?.screenBrightness ?: -1f
                    startBrightness = if (currentBright in 0f..1f) {
                      currentBright
                    } else {
                      runCatching {
                        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
                      }.getOrDefault(0.5f)
                    }
                    ActiveDrag.BRIGHTNESS
                  }
                }
              }

              when (dragMode) {
                ActiveDrag.SEEK -> {
                  change.consume()
                  val maxDur = latestDuration.longValue.coerceAtLeast(0L)
                  val deltaMs = ((totalDragX / size.width.coerceAtLeast(1)) * 90_000f).toLong()
                  pendingSeekMs = (startSeekMs + deltaMs).coerceIn(0L, maxDur)
                  hudMode = GestureHudMode.SEEK
                  hudLabel = "${Formatters.formatDelta(pendingSeekMs - startSeekMs)}   ${Formatters.formatDuration(pendingSeekMs)} / ${Formatters.formatDuration(maxDur)}"
                  hudTriggerKey++
                }

                ActiveDrag.VOLUME -> {
                  change.consume()
                  val fractionDelta = -totalDragY / (size.height * 0.6f)
                  val targetFloat = (startVolume.toFloat() / maxVolume + fractionDelta).coerceIn(0f, 1f)
                  audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (targetFloat * maxVolume).roundToInt(), 0)
                  hudMode = GestureHudMode.VOLUME
                  hudLevel = targetFloat
                  hudLabel = "${(targetFloat * 100).roundToInt()}%"
                  hudTriggerKey++
                }

                ActiveDrag.BRIGHTNESS -> {
                  change.consume()
                  val fractionDelta = -totalDragY / (size.height * 0.6f)
                  val targetBright = (startBrightness + fractionDelta).coerceIn(0.02f, 1f)
                  activity?.window?.let { win ->
                    val attrs = win.attributes
                    attrs.screenBrightness = targetBright
                    win.attributes = attrs
                  }
                  hudMode = GestureHudMode.BRIGHTNESS
                  hudLevel = targetBright
                  hudLabel = "${(targetBright * 100).roundToInt()}%"
                  hudTriggerKey++
                }

                ActiveDrag.NONE -> Unit
              }
            }

            // Finger lifted
            if (dragMode == ActiveDrag.SEEK) {
              exoPlayer.seekTo(pendingSeekMs)
              currentPositionMs = pendingSeekMs
            } else if (dragMode == ActiveDrag.NONE) {
              val now = System.currentTimeMillis()
              if (!latestLocked.value && isEdgeZone && (now - lastTapTimeMs) <= doubleTapWindowMs && lastTapRight == isRightSide) {
                // Double-tap skip!
                val delta = if (isRightSide) 10_000L else -10_000L
                val maxDur = latestDuration.longValue.coerceAtLeast(0L)
                val target = (exoPlayer.currentPosition + delta).coerceIn(0L, maxDur)
                exoPlayer.seekTo(target)
                currentPositionMs = target
                hudMode = if (isRightSide) GestureHudMode.SKIP_FWD else GestureHudMode.SKIP_BACK
                hudLabel = if (isRightSide) "+10s" else "−10s"
                hudTriggerKey++
                lastTapTimeMs = 0L
              } else {
                // 0ms INSTANT toggle!
                controlsVisible = !controlsVisible
                if (controlsVisible) interactionTick++
                lastTapTimeMs = now
                lastTapRight = isRightSide
              }
            }
          }
        }
    )

    // Isolated live subtitle overlay
    SubtitleOverlayLayer(
      cues = uiState.cues,
      currentPositionMs = currentPositionMs,
      prefs = uiState.prefs,
      isRtl = uiState.activeTrackLanguage == "ar",
      controlsVisible = controlsVisible && !isLocked,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .windowInsetsPadding(WindowInsets.navigationBars)
    )

    if (isBuffering) {
      CircularProgressIndicator(
        color = ElectricCyan,
        strokeWidth = 2.5.dp,
        modifier = Modifier
          .size(36.dp)
          .align(Alignment.Center)
      )
    }

    GestureHudOverlay(
      mode = hudMode,
      level = hudLevel,
      label = hudLabel,
      modifier = Modifier.align(Alignment.Center)
    )

    // Screen lock unlock button
    if (isLocked) {
      AnimatedVisibility(
        visible = controlsVisible,
        enter = fadeIn(tween(90)),
        exit = fadeOut(tween(120)),
        modifier = Modifier
          .align(Alignment.CenterStart)
          .padding(start = 16.dp)
      ) {
        Surface(
          shape = CircleShape,
          color = OledBlack.copy(alpha = 0.8f),
          border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f))
        ) {
          IconButton(
            onClick = { isLocked = false },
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
    }

    // Crisp fast top & bottom control bars
    AnimatedVisibility(
      visible = controlsVisible && !isLocked,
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
                listOf(OledBlack.copy(alpha = 0.86f), Color.Transparent)
              )
            )
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 4.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          IconButton(
            onClick = {
              onSaveProgress(exoPlayer.currentPosition.coerceAtLeast(0L), exoPlayer.duration.coerceAtLeast(0L))
              onBack()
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
              text = uiState.videoTitle.substringBeforeLast('.'),
              style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.5.sp, lineHeight = 18.sp),
              color = Color.White,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            if (uiState.activeTrackId != null) {
              Text(
                text = "${uiState.activeTrackLanguage.uppercase()} CC${if (uiState.prefs.syncOffsetMs != 0L) " · ${Formatters.formatSyncOffset(uiState.prefs.syncOffsetMs)}" else ""}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = ElectricCyan
              )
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
              hudMode = GestureHudMode.ASPECT
              hudLabel = aspectMode.label
              hudTriggerKey++
            },
            modifier = Modifier.testTag("player_aspect_button")
          ) {
            Icon(
              imageVector = Icons.Rounded.AspectRatio,
              contentDescription = stringResource(R.string.cd_aspect_ratio),
              tint = Color.White,
              modifier = Modifier.size(20.dp)
            )
          }
          IconButton(
            onClick = { isLocked = true },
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
          currentPositionMs = currentPositionMs,
          durationMs = durationMs,
          isPlaying = isPlaying,
          onSeek = { targetMs ->
            interactionTick++
            exoPlayer.seekTo(targetMs)
            currentPositionMs = targetMs
          },
          onSkipBy = { deltaMs ->
            interactionTick++
            val target = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, durationMs.coerceAtLeast(0L))
            exoPlayer.seekTo(target)
            currentPositionMs = target
          },
          onTogglePlay = {
            interactionTick++
            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
          },
          onOpenSpeed = {
            interactionTick++
            showSpeedSheet = true
          },
          onOpenSubtitles = {
            interactionTick++
            showSubtitleSheet = true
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

  if (showSubtitleSheet) {
    SubtitleControlSheet(
      uiState = uiState,
      currentPositionMs = currentPositionMs,
      onDismiss = { showSubtitleSheet = false },
      onSelectTrack = onSelectTrack,
      onGenerateEnglish = onGenerateEnglishSubtitles,
      onTranslateToArabic = onTranslateToArabic,
      onCancelTranslation = onCancelTranslation,
      onDismissTranslation = onDismissTranslation,
      onImportSrt = onImportSrtClick,
      onExportSrt = onExportSrt,
      onShareSrt = onShareSrt,
      onDeleteTrack = onDeleteTrack,
      onAdjustSync = onAdjustSync,
      onResetSync = onResetSync,
      onFontSizeChange = onFontSizeChange,
      onColorPresetChange = onColorPresetChange,
      onBackgroundStyleChange = onBackgroundStyleChange,
      onBottomMarginChange = onBottomMarginChange,
      onSeekToCue = { targetMs ->
        exoPlayer.seekTo(targetMs)
        currentPositionMs = targetMs
      }
    )
  }

  if (showSpeedSheet) {
    PlaybackSpeedSheet(
      currentSpeed = uiState.prefs.defaultPlaybackSpeed,
      onSelectSpeed = onPlaybackSpeedChange,
      onDismiss = { showSpeedSheet = false }
    )
  }
}

@Composable
private fun SubtitleOverlayLayer(
  cues: List<TimedCue>,
  currentPositionMs: Long,
  prefs: com.example.data.model.SubtitleStylePrefs,
  isRtl: Boolean,
  controlsVisible: Boolean,
  modifier: Modifier = Modifier
) {
  val activeCue = remember(cues, currentPositionMs, prefs.syncOffsetMs) {
    findActiveCue(cues, currentPositionMs - prefs.syncOffsetMs)
  }
  if (activeCue != null) {
    StyledSubtitleText(
      text = activeCue.text,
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
  currentPositionMs: Long,
  durationMs: Long,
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
  var isDragging by remember { mutableStateOf(false) }
  var dragFraction by remember { mutableFloatStateOf(0f) }

  val displayedFraction = if (isDragging) {
    dragFraction
  } else if (durationMs > 0) {
    (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
  } else 0f

  Column(
    modifier = modifier
      .background(
        Brush.verticalGradient(
          listOf(Color.Transparent, OledBlack.copy(alpha = 0.9f))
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

    // Slimmer Scrubber Row
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(
        text = Formatters.formatDuration(
          if (isDragging) (dragFraction * durationMs).toLong() else currentPositionMs
        ),
        style = MonoTimeStyle.copy(fontSize = 11.sp),
        color = ElectricCyan
      )
      Slider(
        value = displayedFraction,
        onValueChange = {
          isDragging = true
          dragFraction = it
        },
        onValueChangeFinished = {
          isDragging = false
          if (durationMs > 0) {
            onSeek((dragFraction * durationMs).toLong())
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
            Icon(
              imageVector = Icons.Rounded.AutoAwesome,
              contentDescription = stringResource(R.string.action_generate_subtitles),
              tint = OnElectricCyan,
              modifier = Modifier.size(15.dp)
            )
            Text(
              text = stringResource(R.string.action_auto_sub),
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
private fun GestureHudOverlay(
  mode: GestureHudMode,
  level: Float,
  label: String,
  modifier: Modifier = Modifier
) {
  AnimatedVisibility(
    visible = mode != GestureHudMode.NONE,
    enter = fadeIn(tween(80)),
    exit = fadeOut(tween(110)),
    modifier = modifier
  ) {
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = OledBlack.copy(alpha = 0.82f),
      border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
    ) {
      when (mode) {
        GestureHudMode.BRIGHTNESS, GestureHudMode.VOLUME -> {
          Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Icon(
              imageVector = if (mode == GestureHudMode.BRIGHTNESS) {
                Icons.Rounded.Brightness6
              } else {
                Icons.AutoMirrored.Rounded.VolumeUp
              },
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

        GestureHudMode.SEEK -> {
          Text(
            text = label,
            style = MonoTimeStyle.copy(fontSize = 14.sp),
            color = ElectricCyan,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
          )
        }

        GestureHudMode.SKIP_BACK, GestureHudMode.SKIP_FWD -> {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
          ) {
            Icon(
              imageVector = if (mode == GestureHudMode.SKIP_FWD) Icons.Rounded.FastForward else Icons.Rounded.FastRewind,
              contentDescription = null,
              tint = ElectricCyan,
              modifier = Modifier.size(20.dp)
            )
            Text(text = label, style = MonoTimeStyle.copy(fontSize = 14.sp), color = Color.White)
          }
        }

        GestureHudMode.ASPECT -> {
          Text(
            text = "Aspect: $label",
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp),
            color = ElectricCyan,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
          )
        }

        GestureHudMode.NONE -> Unit
      }
    }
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

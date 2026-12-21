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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import kotlin.math.roundToInt

private enum class GestureHudMode { NONE, BRIGHTNESS, VOLUME, SEEK, SKIP_BACK, SKIP_FWD, ASPECT }

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
  uiState: PlayerUiState,
  onBack: () -> Unit,
  onSaveProgress: (Long, Long) -> Unit,
  onGenerateEnglishSubtitles: () -> Unit,
  onCancelTranscription: () -> Unit,
  onDismissTranscription: () -> Unit,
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
  var currentPositionMs by remember { mutableLongStateOf(0L) }
  var durationMs by remember { mutableLongStateOf(0L) }
  var isBuffering by remember { mutableStateOf(false) }
  var seekSliderValue by remember { mutableFloatStateOf(0f) }
  var isDraggingSlider by remember { mutableStateOf(false) }
  var hasAppliedInitialSeek by remember { mutableStateOf(false) }

  // Gesture HUD state
  var hudMode by remember { mutableStateOf(GestureHudMode.NONE) }
  var hudLevel by remember { mutableFloatStateOf(0f) }
  var hudLabel by remember { mutableStateOf("") }
  var pendingSeekMs by remember { mutableLongStateOf(0L) }
  var hudTriggerKey by remember { mutableLongStateOf(0L) }

  // ExoPlayer instance
  val exoPlayer = remember(uiState.videoUri) {
    ExoPlayer.Builder(context).build().apply {
      setMediaItem(MediaItem.fromUri(Uri.parse(uiState.videoUri)))
      playWhenReady = true
      prepare()
    }
  }

  // Apply initial resume position once ready
  LaunchedEffect(uiState.initialPositionMs, exoPlayer) {
    if (!hasAppliedInitialSeek && uiState.initialPositionMs > 2_000L) {
      exoPlayer.seekTo(uiState.initialPositionMs)
      hasAppliedInitialSeek = true
    }
  }

  // Sync playback speed from preferences
  LaunchedEffect(uiState.prefs.defaultPlaybackSpeed, exoPlayer) {
    exoPlayer.playbackParameters = PlaybackParameters(uiState.prefs.defaultPlaybackSpeed)
  }

  // Keep screen on + immersive fullscreen bars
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

  // ExoPlayer listener + cleanup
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

  // Live position polling (smooth subtitle updates ~100ms)
  LaunchedEffect(exoPlayer) {
    while (true) {
      val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
      val dur = exoPlayer.duration.coerceAtLeast(0L)
      currentPositionMs = pos
      if (dur > 0) durationMs = dur
      if (!isDraggingSlider && dur > 0) {
        seekSliderValue = pos.toFloat() / dur.toFloat()
      }
      delay(100L)
    }
  }

  // Periodic resume checkpoint
  LaunchedEffect(exoPlayer, isPlaying) {
    while (isPlaying) {
      delay(5_000L)
      onSaveProgress(exoPlayer.currentPosition.coerceAtLeast(0L), exoPlayer.duration.coerceAtLeast(0L))
    }
  }

  // Auto-hide controls
  LaunchedEffect(controlsVisible, isPlaying, isLocked, showSubtitleSheet, showSpeedSheet, isDraggingSlider) {
    if (controlsVisible && isPlaying && !isLocked && !showSubtitleSheet && !showSpeedSheet && !isDraggingSlider) {
      delay(3_600L)
      controlsVisible = false
    }
  }

  // Auto-dismiss transient gesture HUDs
  LaunchedEffect(hudTriggerKey) {
    if (hudMode != GestureHudMode.NONE) {
      delay(950L)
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

  val activeCue = remember(uiState.cues, currentPositionMs, uiState.prefs.syncOffsetMs) {
    findActiveCue(uiState.cues, currentPositionMs - uiState.prefs.syncOffsetMs)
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
    // Video surface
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

    // Gesture capture layer
    Box(
      modifier = Modifier
        .fillMaxSize()
        .pointerInput(isLocked) {
          detectTapGestures(
            onTap = { controlsVisible = !controlsVisible },
            onDoubleTap = { offset ->
              if (isLocked) return@detectTapGestures
              val isRight = offset.x >= size.width / 2f
              val delta = if (isRight) 10_000L else -10_000L
              val target = (exoPlayer.currentPosition + delta).coerceIn(0L, durationMs.coerceAtLeast(0L))
              exoPlayer.seekTo(target)
              hudMode = if (isRight) GestureHudMode.SKIP_FWD else GestureHudMode.SKIP_BACK
              hudLabel = if (isRight) "+10s" else "−10s"
              hudTriggerKey++
            }
          )
        }
        .pointerInput(isLocked, maxVolume) {
          if (isLocked) return@pointerInput
          var isRightSide = false
          var startBrightness = 0.5f
          var startVolume = 0
          var totalDragY = 0f

          detectVerticalDragGestures(
            onDragStart = { offset ->
              isRightSide = offset.x >= size.width / 2f
              totalDragY = 0f
              val windowAttrs = activity?.window?.attributes
              val currentBright = windowAttrs?.screenBrightness ?: -1f
              startBrightness = if (currentBright in 0f..1f) {
                currentBright
              } else {
                runCatching {
                  Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
                }.getOrDefault(0.5f)
              }
              startVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            },
            onVerticalDrag = { change, dragAmount ->
              change.consume()
              totalDragY -= dragAmount
              val deltaFraction = totalDragY / (size.height * 0.65f)
              if (isRightSide) {
                val targetVolFloat = (startVolume.toFloat() / maxVolume + deltaFraction).coerceIn(0f, 1f)
                val targetVolInt = (targetVolFloat * maxVolume).roundToInt()
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVolInt, 0)
                hudMode = GestureHudMode.VOLUME
                hudLevel = targetVolFloat
                hudLabel = "${(targetVolFloat * 100).roundToInt()}%"
                hudTriggerKey++
              } else {
                val targetBright = (startBrightness + deltaFraction).coerceIn(0.02f, 1f)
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
            }
          )
        }
        .pointerInput(isLocked, durationMs) {
          if (isLocked) return@pointerInput
          var startPos = 0L
          var totalDragX = 0f

          detectHorizontalDragGestures(
            onDragStart = {
              startPos = exoPlayer.currentPosition.coerceAtLeast(0L)
              pendingSeekMs = startPos
              totalDragX = 0f
            },
            onHorizontalDrag = { change, dragAmount ->
              change.consume()
              totalDragX += dragAmount
              val windowRangeMs = 90_000f
              val deltaMs = ((totalDragX / size.width.coerceAtLeast(1)) * windowRangeMs).toLong()
              val maxDur = durationMs.coerceAtLeast(0L)
              pendingSeekMs = (startPos + deltaMs).coerceIn(0L, maxDur)
              hudMode = GestureHudMode.SEEK
              hudLabel = "${Formatters.formatDelta(pendingSeekMs - startPos)}   ${Formatters.formatDuration(pendingSeekMs)} / ${Formatters.formatDuration(maxDur)}"
              hudTriggerKey++
            },
            onDragEnd = {
              if (hudMode == GestureHudMode.SEEK) {
                exoPlayer.seekTo(pendingSeekMs)
              }
            }
          )
        }
    )

    // Live Custom Styled Subtitle Overlay
    if (activeCue != null) {
      StyledSubtitleText(
        text = activeCue.text,
        prefs = uiState.prefs,
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .windowInsetsPadding(WindowInsets.navigationBars)
          .padding(
            horizontal = 20.dp,
            vertical = (uiState.prefs.bottomMarginDp + if (controlsVisible && !isLocked) 88f else 0f).dp
          )
      )
    }

    // Buffering indicator
    if (isBuffering) {
      CircularProgressIndicator(
        color = ElectricCyan,
        modifier = Modifier.align(Alignment.Center)
      )
    }

    // Gesture HUD overlays
    GestureHudOverlay(
      mode = hudMode,
      level = hudLevel,
      label = hudLabel,
      modifier = Modifier.align(Alignment.Center)
    )

    // Floating Lock overlay when locked
    if (isLocked) {
      AnimatedVisibility(
        visible = controlsVisible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
          .align(Alignment.CenterStart)
          .padding(start = 20.dp)
      ) {
        Surface(
          shape = CircleShape,
          color = OledBlack.copy(alpha = 0.78f),
          border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f))
        ) {
          IconButton(
            onClick = { isLocked = false },
            modifier = Modifier.testTag("player_unlock_button")
          ) {
            Icon(
              imageVector = Icons.Rounded.LockOpen,
              contentDescription = stringResource(R.string.cd_unlock),
              tint = ElectricCyan
            )
          }
        }
      }
    }

    // Top & Bottom Player Control Chrome
    AnimatedVisibility(
      visible = controlsVisible && !isLocked,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.fillMaxSize()
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        // Top bar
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
            .padding(horizontal = 8.dp, vertical = 10.dp),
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
              tint = Color.White
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = uiState.videoTitle.substringBeforeLast('.'),
              style = MaterialTheme.typography.titleMedium,
              color = Color.White,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            if (uiState.activeTrackId != null) {
              Text(
                text = "English subtitles active${if (uiState.prefs.syncOffsetMs != 0L) " (${Formatters.formatSyncOffset(uiState.prefs.syncOffsetMs)})" else ""}",
                style = MaterialTheme.typography.labelSmall,
                color = ElectricCyan
              )
            }
          }
          IconButton(
            onClick = {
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
              tint = Color.White
            )
          }
          IconButton(
            onClick = {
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
              tint = Color.White
            )
          }
          IconButton(
            onClick = { isLocked = true },
            modifier = Modifier.testTag("player_lock_button")
          ) {
            Icon(
              imageVector = Icons.Rounded.Lock,
              contentDescription = stringResource(R.string.cd_lock),
              tint = Color.White
            )
          }
        }

        // Bottom control bar
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .align(Alignment.BottomCenter)
            .background(
              Brush.verticalGradient(
                listOf(Color.Transparent, OledBlack.copy(alpha = 0.92f))
              )
            )
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
          // Live Vosk Transcription Banner inside player when active
          TranscriptionStatusBanner(
            state = uiState.transcriptionState,
            onCancel = onCancelTranscription,
            onDismiss = onDismissTranscription,
            onOpenCompleted = { _, _ -> onDismissTranscription() },
            modifier = Modifier.padding(bottom = 8.dp)
          )

          // Timecode + Scrub Slider
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = Formatters.formatDuration(
                if (isDraggingSlider) (seekSliderValue * durationMs).toLong() else currentPositionMs
              ),
              style = MonoTimeStyle,
              color = ElectricCyan
            )
            Slider(
              value = seekSliderValue.coerceIn(0f, 1f),
              onValueChange = { fraction ->
                isDraggingSlider = true
                seekSliderValue = fraction
              },
              onValueChangeFinished = {
                isDraggingSlider = false
                if (durationMs > 0) {
                  exoPlayer.seekTo((seekSliderValue * durationMs).toLong())
                }
              },
              colors = SliderDefaults.colors(
                thumbColor = ElectricCyan,
                activeTrackColor = ElectricCyan,
                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
              ),
              modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp)
                .testTag("player_seek_slider")
            )
            Text(
              text = Formatters.formatDuration(durationMs),
              style = MonoTimeStyle,
              color = Color.White.copy(alpha = 0.85f)
            )
          }

          Spacer(Modifier.height(4.dp))

          // Action buttons row
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            // Left cluster: Speed + Subtitles sheet
            Row(verticalAlignment = Alignment.CenterVertically) {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = SlateElevated.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, HairlineBorder),
                onClick = { showSpeedSheet = true },
                modifier = Modifier.testTag("player_speed_button")
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  Icon(Icons.Rounded.Speed, null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                  Text(
                    text = Formatters.formatSpeed(uiState.prefs.defaultPlaybackSpeed),
                    style = MonoTimeStyle,
                    color = Color.White
                  )
                }
              }
              Spacer(Modifier.width(4.dp))
              IconButton(
                onClick = { showSubtitleSheet = true },
                modifier = Modifier.testTag("player_subtitles_button")
              ) {
                Icon(
                  imageVector = Icons.Rounded.Subtitles,
                  contentDescription = stringResource(R.string.cd_subtitles),
                  tint = if (uiState.activeTrackId != null) ElectricCyan else Color.White
                )
              }
            }

            // Center cluster: -10s / Play-Pause / +10s
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              IconButton(
                onClick = {
                  val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                  exoPlayer.seekTo(target)
                },
                modifier = Modifier.testTag("player_rewind_button")
              ) {
                Icon(
                  imageVector = Icons.Rounded.FastRewind,
                  contentDescription = "Rewind 10 seconds",
                  tint = Color.White,
                  modifier = Modifier.size(28.dp)
                )
              }
              Surface(
                shape = CircleShape,
                color = ElectricCyan,
                onClick = {
                  if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                },
                modifier = Modifier.testTag("player_play_pause_button")
              ) {
                Box(
                  modifier = Modifier.size(54.dp),
                  contentAlignment = Alignment.Center
                ) {
                  Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play),
                    tint = OnElectricCyan,
                    modifier = Modifier.size(32.dp)
                  )
                }
              }
              IconButton(
                onClick = {
                  val target = (exoPlayer.currentPosition + 10_000L).coerceAtMost(durationMs.coerceAtLeast(0L))
                  exoPlayer.seekTo(target)
                },
                modifier = Modifier.testTag("player_forward_button")
              ) {
                Icon(
                  imageVector = Icons.Rounded.FastForward,
                  contentDescription = "Forward 10 seconds",
                  tint = Color.White,
                  modifier = Modifier.size(28.dp)
                )
              }
            }

            // Right: Prominent 1-Tap Offline Auto-Sub button!
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (uiState.isTranscribingThisVideo) CyanMuted else ElectricCyan,
              border = if (uiState.isTranscribingThisVideo) BorderStroke(1.dp, ElectricCyan) else null,
              onClick = {
                if (uiState.isTranscribingThisVideo) {
                  onCancelTranscription()
                } else {
                  onGenerateEnglishSubtitles()
                }
              },
              modifier = Modifier.testTag("player_auto_sub_button")
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
              ) {
                if (uiState.isTranscribingThisVideo) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(15.dp),
                    color = ElectricCyan,
                    strokeWidth = 2.dp
                  )
                  val pct = (uiState.transcriptionState as? TranscriptionState.Transcribing)
                    ?.progress?.times(100)?.toInt() ?: 0
                  Text(
                    text = "$pct%",
                    style = MonoTimeStyle,
                    color = ElectricCyan
                  )
                } else {
                  Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = stringResource(R.string.action_generate_subtitles),
                    tint = OnElectricCyan,
                    modifier = Modifier.size(16.dp)
                  )
                  Text(
                    text = stringResource(R.string.action_auto_sub),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = OnElectricCyan
                  )
                }
              }
            }
          }
        }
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
      onSeekToCue = { targetMs -> exoPlayer.seekTo(targetMs) }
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
private fun GestureHudOverlay(
  mode: GestureHudMode,
  level: Float,
  label: String,
  modifier: Modifier = Modifier
) {
  AnimatedVisibility(
    visible = mode != GestureHudMode.NONE,
    enter = fadeIn(),
    exit = fadeOut(),
    modifier = modifier
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = OledBlack.copy(alpha = 0.8f),
      border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
    ) {
      when (mode) {
        GestureHudMode.BRIGHTNESS, GestureHudMode.VOLUME -> {
          Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(
              imageVector = if (mode == GestureHudMode.BRIGHTNESS) {
                Icons.Rounded.Brightness6
              } else {
                Icons.AutoMirrored.Rounded.VolumeUp
              },
              contentDescription = null,
              tint = ElectricCyan,
              modifier = Modifier.size(22.dp)
            )
            Box(
              modifier = Modifier
                .width(6.dp)
                .height(84.dp)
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
            Text(text = label, style = MonoTimeStyle, color = Color.White)
          }
        }

        GestureHudMode.SEEK -> {
          Text(
            text = label,
            style = MonoTimeStyle.copy(fontSize = 15.sp),
            color = ElectricCyan,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
          )
        }

        GestureHudMode.SKIP_BACK, GestureHudMode.SKIP_FWD -> {
          Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Icon(
              imageVector = if (mode == GestureHudMode.SKIP_FWD) Icons.Rounded.FastForward else Icons.Rounded.FastRewind,
              contentDescription = null,
              tint = ElectricCyan
            )
            Text(text = label, style = MonoTimeStyle.copy(fontSize = 16.sp), color = Color.White)
          }
        }

        GestureHudMode.ASPECT -> {
          Text(
            text = "Aspect: $label",
            style = MaterialTheme.typography.titleMedium,
            color = ElectricCyan,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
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

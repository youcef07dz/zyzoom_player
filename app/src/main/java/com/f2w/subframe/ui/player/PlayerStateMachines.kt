package com.f2w.subframe.ui.player

import androidx.compose.runtime.Immutable
import com.f2w.subframe.data.model.AspectRatioMode
import com.f2w.subframe.data.model.VideoDecoderMode
import com.f2w.subframe.util.Formatters
import kotlin.math.roundToInt

/**
 * Explicit playback lifecycle derived from ExoPlayer state callbacks.
 */
enum class PlaybackPhase {
  PREPARING,
  PLAYING,
  PAUSED,
  BUFFERING,
  ENDED;

  val isPlaying: Boolean get() = this == PLAYING
  val isBuffering: Boolean get() = this == BUFFERING
}

/**
 * Mutually exclusive player chrome visibility/lock state.
 */
@Immutable
sealed interface PlayerChromeState {
  data object Hidden : PlayerChromeState
  data object ControlsVisible : PlayerChromeState
  data class Locked(val showUnlockButton: Boolean = true) : PlayerChromeState

  val isLocked: Boolean get() = this is Locked
  val areControlsVisible: Boolean get() = this is ControlsVisible

  fun toggleOnTap(): PlayerChromeState = when (this) {
    Hidden -> ControlsVisible
    ControlsVisible -> Hidden
    is Locked -> Locked(showUnlockButton = !showUnlockButton)
  }

  fun lock(): PlayerChromeState = Locked(showUnlockButton = true)
  fun unlock(): PlayerChromeState = ControlsVisible
  fun autoHide(): PlayerChromeState = when (this) {
    ControlsVisible -> Hidden
    Hidden -> Hidden
    is Locked -> this
  }
}

/**
 * Mutually exclusive modal bottom sheets inside PlayerScreen.
 */
@Immutable
sealed interface PlayerSheetState {
  data object None : PlayerSheetState
  data object Subtitles : PlayerSheetState
  data object Speed : PlayerSheetState
  data object Tracks : PlayerSheetState
}

/**
 * Explicit transient HUD overlay state.
 */
@Immutable
sealed interface GestureHudState {
  data object Hidden : GestureHudState

  data class Brightness(
    val level: Float,
    override val isDragging: Boolean
  ) : GestureHudState {
    val label: String get() = "${(level * 100f).roundToInt()}%"
  }

  data class Volume(
    val level: Float,
    override val isDragging: Boolean
  ) : GestureHudState {
    val label: String get() = "${(level * 100f).roundToInt()}%"
  }

  data class Seek(
    val deltaMs: Long,
    val targetMs: Long,
    val durationMs: Long,
    override val isDragging: Boolean
  ) : GestureHudState {
    val label: String
      get() = "${Formatters.formatDelta(deltaMs)}   ${Formatters.formatDuration(targetMs)} / ${Formatters.formatDuration(durationMs)}"
  }

  data class Skip(val forward: Boolean, val eventSeq: Long) : GestureHudState {
    val label: String get() = if (forward) "+10s" else "−10s"
  }

  data class AspectRatio(val mode: AspectRatioMode, val eventSeq: Long) : GestureHudState {
    val label: String get() = "Aspect: ${mode.label}"
  }

  data class Decoder(val mode: VideoDecoderMode, val eventSeq: Long) : GestureHudState {
    val label: String get() = "Decoder: ${mode.label}"
  }

  data class Zoom(val scale: Float, val eventSeq: Long) : GestureHudState {
    val label: String get() = "Zoom: ${(scale * 100f).roundToInt()}%"
  }

  data class Loop(val message: String, val eventSeq: Long) : GestureHudState

  data object SpeedBoost : GestureHudState {
    override val isDragging: Boolean = true
    val label: String get() = "2.0× »"
  }

  val isDragging: Boolean get() = false

  val shouldAutoDismiss: Boolean
    get() = this != Hidden && !isDragging

  fun settled(): GestureHudState = when (this) {
    is Brightness -> copy(isDragging = false)
    is Volume -> copy(isDragging = false)
    is Seek -> copy(isDragging = false)
    SpeedBoost -> Hidden
    Hidden, is Skip, is AspectRatio, is Decoder, is Zoom, is Loop -> this
  }
}

/**
 * Explicit drag state for the video timeline scrubber.
 */
@Immutable
sealed interface ScrubberState {
  data object Idle : ScrubberState
  data class Dragging(val fraction: Float) : ScrubberState
}

/**
 * Explicit active pointer gesture mode while handling touch events on the player canvas.
 */
sealed interface ActiveTouchGesture {
  data object None : ActiveTouchGesture
  data class Seek(val startMs: Long, var pendingMs: Long) : ActiveTouchGesture
  data class Volume(val startVolume: Int) : ActiveTouchGesture
  data class Brightness(val startLevel: Float) : ActiveTouchGesture
  data object SpeedBoost : ActiveTouchGesture
}

package com.f2w.subframe.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.f2w.subframe.MainActivity
import com.f2w.subframe.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object PlaybackSessionHolder {
  var activePlayer: ExoPlayer? = null
  var activeVideoUri: String = ""
  var activeVideoTitle: String = ""

  private val _isBackgroundServiceRunning = MutableStateFlow(false)
  val isBackgroundServiceRunning: StateFlow<Boolean> = _isBackgroundServiceRunning.asStateFlow()

  fun markServiceRunning(running: Boolean) {
    _isBackgroundServiceRunning.value = running
  }

  fun attach(player: ExoPlayer, videoUri: String, videoTitle: String) {
    activePlayer = player
    activeVideoUri = videoUri
    activeVideoTitle = videoTitle
  }

  fun releaseAndClear(expectedPlayer: ExoPlayer? = null) {
    val current = activePlayer ?: return
    if (expectedPlayer != null && current !== expectedPlayer) return
    activePlayer = null
    activeVideoUri = ""
    activeVideoTitle = ""
    runCatching { current.release() }
  }
}

class BackgroundPlaybackService : Service() {
  companion object {
    const val CHANNEL_ID = "subframe_background_playback"
    const val NOTIFICATION_ID = 4102

    const val ACTION_START = "com.f2w.subframe.action.BG_START"
    const val ACTION_TOGGLE_PLAY = "com.f2w.subframe.action.BG_TOGGLE_PLAY"
    const val ACTION_REWIND = "com.f2w.subframe.action.BG_REWIND"
    const val ACTION_FORWARD = "com.f2w.subframe.action.BG_FORWARD"
    const val ACTION_STOP = "com.f2w.subframe.action.BG_STOP"

    fun start(context: Context) {
      if (PlaybackSessionHolder.activePlayer == null) return
      val intent = Intent(context, BackgroundPlaybackService::class.java).apply {
        action = ACTION_START
      }
      runCatching {
        ContextCompat.startForegroundService(context, intent)
      }
    }

    fun stop(context: Context) {
      val intent = Intent(context, BackgroundPlaybackService::class.java)
      runCatching {
        context.stopService(intent)
      }
    }
  }

  private var attachedPlayer: ExoPlayer? = null
  private val playerListener = object : Player.Listener {
    override fun onIsPlayingChanged(isPlaying: Boolean) {
      updateNotification()
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
      if (playbackState == Player.STATE_ENDED) {
        stopPlaybackAndSelf()
      } else {
        updateNotification()
      }
    }
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    createNotificationChannel()
    PlaybackSessionHolder.markServiceRunning(true)
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val player = PlaybackSessionHolder.activePlayer
    if (player == null) {
      stopSelf()
      return START_NOT_STICKY
    }
    bindPlayerIfNeeded(player)

    when (intent?.action) {
      ACTION_TOGGLE_PLAY -> {
        if (player.isPlaying) player.pause() else player.play()
        updateNotification()
      }
      ACTION_REWIND -> {
        val target = (player.currentPosition - 10_000L).coerceAtLeast(0L)
        player.seekTo(target)
        updateNotification()
      }
      ACTION_FORWARD -> {
        val maxDur = player.duration.coerceAtLeast(0L)
        val target = (player.currentPosition + 10_000L).coerceAtMost(if (maxDur > 0L) maxDur else Long.MAX_VALUE)
        player.seekTo(target)
        updateNotification()
      }
      ACTION_STOP -> {
        stopPlaybackAndSelf()
        return START_NOT_STICKY
      }
      else -> {
        startForegroundWithNotification(buildNotification(player))
      }
    }
    return START_NOT_STICKY
  }

  override fun onDestroy() {
    attachedPlayer?.removeListener(playerListener)
    attachedPlayer = null
    PlaybackSessionHolder.markServiceRunning(false)
    super.onDestroy()
  }

  private fun bindPlayerIfNeeded(player: ExoPlayer) {
    if (attachedPlayer === player) return
    attachedPlayer?.removeListener(playerListener)
    attachedPlayer = player
    player.addListener(playerListener)
  }

  private fun stopPlaybackAndSelf() {
    attachedPlayer?.removeListener(playerListener)
    attachedPlayer = null
    PlaybackSessionHolder.releaseAndClear()
    runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
    stopSelf()
  }

  private fun startForegroundWithNotification(notification: Notification) {
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        startForeground(
          NOTIFICATION_ID,
          notification,
          ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        )
      } else {
        startForeground(NOTIFICATION_ID, notification)
      }
    }.onFailure {
      stopSelf()
    }
  }

  private fun updateNotification() {
    val player = attachedPlayer ?: return
    val manager = getSystemService(NotificationManager::class.java) ?: return
    runCatching { manager.notify(NOTIFICATION_ID, buildNotification(player)) }
  }

  private fun buildNotification(player: ExoPlayer): Notification {
    val openIntent = Intent(this, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val contentPending = PendingIntent.getActivity(
      this,
      0,
      openIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val title = PlaybackSessionHolder.activeVideoTitle.substringBeforeLast('.')
      .ifBlank { getString(R.string.app_name) }
    val statusText = if (player.isPlaying) {
      getString(R.string.notif_playing_bg)
    } else {
      getString(R.string.notif_paused_bg)
    }

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(android.R.drawable.ic_media_play)
      .setContentTitle(title)
      .setContentText(statusText)
      .setContentIntent(contentPending)
      .setOngoing(player.isPlaying)
      .setOnlyAlertOnce(true)
      .setSilent(true)
      .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
      .addAction(
        android.R.drawable.ic_media_rew,
        "-10s",
        servicePendingIntent(ACTION_REWIND, 1)
      )
      .addAction(
        if (player.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
        if (player.isPlaying) "Pause" else "Play",
        servicePendingIntent(ACTION_TOGGLE_PLAY, 2)
      )
      .addAction(
        android.R.drawable.ic_media_ff,
        "+10s",
        servicePendingIntent(ACTION_FORWARD, 3)
      )
      .addAction(
        android.R.drawable.ic_menu_close_clear_cancel,
        "Stop",
        servicePendingIntent(ACTION_STOP, 4)
      )
      .build()
  }

  private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent {
    val intent = Intent(this, BackgroundPlaybackService::class.java).apply { this.action = action }
    return PendingIntent.getService(
      this,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
  }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = getSystemService(NotificationManager::class.java) ?: return
      val channel = NotificationChannel(
        CHANNEL_ID,
        getString(R.string.notif_channel_playback),
        NotificationManager.IMPORTANCE_LOW
      ).apply {
        description = getString(R.string.notif_channel_playback_desc)
        setShowBadge(false)
      }
      manager.createNotificationChannel(channel)
    }
  }
}

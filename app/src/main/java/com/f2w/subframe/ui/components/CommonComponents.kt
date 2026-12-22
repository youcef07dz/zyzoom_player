package com.f2w.subframe.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.f2w.subframe.R
import com.f2w.subframe.data.media.ThumbnailLoader
import com.f2w.subframe.data.model.TranscriptionState
import com.f2w.subframe.ui.theme.CinemaError
import com.f2w.subframe.ui.theme.CinemaSuccess
import com.f2w.subframe.ui.theme.CyanMuted
import com.f2w.subframe.ui.theme.ElectricCyan
import com.f2w.subframe.ui.theme.HairlineBorder
import com.f2w.subframe.ui.theme.MonoTimeStyle
import com.f2w.subframe.ui.theme.SlateElevated
import com.f2w.subframe.ui.theme.SlateSurface
import com.f2w.subframe.ui.theme.TextSecondary

@Composable
fun VideoThumbnail(
  videoUri: String?,
  thumbnailLoader: ThumbnailLoader,
  lastModifiedMs: Long = 0L,
  modifier: Modifier = Modifier
) {
  var bitmap by remember(videoUri, lastModifiedMs) {
    mutableStateOf(thumbnailLoader.getCachedThumbnail(videoUri, lastModifiedMs))
  }
  LaunchedEffect(videoUri, lastModifiedMs) {
    if (bitmap == null && !videoUri.isNullOrBlank()) {
      bitmap = thumbnailLoader.loadThumbnail(videoUri, lastModifiedMs)
    }
  }

  Box(
    modifier = modifier
      .background(
        Brush.linearGradient(
          colors = listOf(SlateElevated, SlateSurface)
        )
      ),
    contentAlignment = Alignment.Center
  ) {
    val currentBitmap = bitmap
    if (currentBitmap != null && !currentBitmap.isRecycled) {
      val imageBitmap = remember(currentBitmap) { currentBitmap.asImageBitmap() }
      Image(
        bitmap = imageBitmap,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
    } else {
      Icon(
        imageVector = Icons.Rounded.Movie,
        contentDescription = null,
        tint = TextSecondary.copy(alpha = 0.5f),
        modifier = Modifier.size(28.dp)
      )
    }
  }
}

@Composable
fun CcBadge(
  label: String = "CC",
  highlighted: Boolean = true,
  modifier: Modifier = Modifier
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(6.dp),
    color = if (highlighted) CyanMuted.copy(alpha = 0.85f) else SlateElevated,
    border = BorderStroke(
      width = 1.dp,
      color = if (highlighted) ElectricCyan.copy(alpha = 0.65f) else HairlineBorder
    )
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
      Icon(
        imageVector = Icons.Rounded.Subtitles,
        contentDescription = null,
        tint = if (highlighted) ElectricCyan else TextSecondary,
        modifier = Modifier.size(11.dp)
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = if (highlighted) ElectricCyan else TextSecondary
      )
    }
  }
}

@Composable
fun TranscriptionStatusBanner(
  state: TranscriptionState,
  onCancel: () -> Unit,
  onDismiss: () -> Unit,
  onOpenCompleted: (String, String) -> Unit,
  modifier: Modifier = Modifier
) {
  val visible = state !is TranscriptionState.Idle
  AnimatedVisibility(
    visible = visible,
    enter = slideInVertically { it } + fadeIn(),
    exit = slideOutVertically { it } + fadeOut(),
    modifier = modifier
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = SlateElevated.copy(alpha = 0.96f),
      border = BorderStroke(
        width = 1.dp,
        color = when (state) {
          is TranscriptionState.Error -> CinemaError.copy(alpha = 0.6f)
          is TranscriptionState.Completed -> CinemaSuccess.copy(alpha = 0.6f)
          else -> ElectricCyan.copy(alpha = 0.5f)
        }
      ),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp)
        .testTag("transcription_status_banner")
    ) {
      when (state) {
        is TranscriptionState.PreparingModel -> {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            CircularProgressIndicator(
              modifier = Modifier.size(22.dp),
              color = ElectricCyan,
              strokeWidth = 2.5.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Preparing ${state.languageLabel} engine…",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
              )
              Text(
                text = state.videoTitle,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
            IconButton(
              onClick = onCancel,
              modifier = Modifier.testTag("cancel_transcription_button")
            ) {
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.action_cancel),
                tint = TextSecondary
              )
            }
          }
        }

        is TranscriptionState.Transcribing -> {
          Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = ElectricCyan,
                modifier = Modifier.size(18.dp)
              )
              Spacer(Modifier.width(8.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = state.stageLabel,
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                  text = state.latestPhrase.ifBlank { state.videoTitle },
                  style = MaterialTheme.typography.bodyMedium,
                  color = TextSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
              Text(
                text = "${(state.progress * 100).toInt()}%",
                style = MonoTimeStyle,
                color = ElectricCyan
              )
              IconButton(
                onClick = onCancel,
                modifier = Modifier.testTag("cancel_transcription_button")
              ) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = stringResource(R.string.action_cancel),
                  tint = TextSecondary
                )
              }
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
              progress = { state.progress.coerceIn(0.02f, 1f) },
              modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(4.dp)),
              color = ElectricCyan,
              trackColor = Color.White.copy(alpha = 0.12f),
              strokeCap = StrokeCap.Round
            )
          }
        }

        is TranscriptionState.Completed -> {
          Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(
              imageVector = Icons.Rounded.CheckCircle,
              contentDescription = null,
              tint = CinemaSuccess,
              modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "${state.cueCount} ${state.languageLabel} cues ready",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
              )
              Text(
                text = state.videoTitle,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
            TextButton(onClick = { onOpenCompleted(state.videoUri, state.videoTitle) }) {
              Text("Watch", color = ElectricCyan)
            }
            IconButton(onClick = onDismiss) {
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.action_done),
                tint = TextSecondary
              )
            }
          }
        }

        is TranscriptionState.Error -> {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(
              imageVector = Icons.Rounded.ErrorOutline,
              contentDescription = null,
              tint = CinemaError,
              modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Subtitle generation failed",
                style = MaterialTheme.typography.labelLarge,
                color = CinemaError
              )
              Text(
                text = state.message,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
              )
            }
            IconButton(onClick = onDismiss) {
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.action_done),
                tint = TextSecondary
              )
            }
          }
        }

        TranscriptionState.Idle -> Unit
      }
    }
  }
}

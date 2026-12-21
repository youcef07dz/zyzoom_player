package com.example.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.media.ThumbnailLoader
import com.example.data.model.FolderBrowserItem
import com.example.data.model.SubtitleTrackOverview
import com.example.data.model.VideoBrowserItem
import com.example.ui.components.CcBadge
import com.example.ui.components.VideoThumbnail
import com.example.ui.theme.CinemaError
import com.example.ui.theme.CyanMuted
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.MonoTimeStyle
import com.example.ui.theme.OledBlack
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.util.Formatters

@Composable
fun FolderRowCard(
  folder: FolderBrowserItem,
  thumbnailLoader: ThumbnailLoader,
  onClick: () -> Unit,
  onRemove: (() -> Unit)?,
  modifier: Modifier = Modifier
) {
  var menuOpen by remember { mutableStateOf(false) }

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .clickable(onClick = onClick)
      .testTag("folder_item_${folder.name}"),
    shape = RoundedCornerShape(16.dp),
    color = SlateSurface,
    border = BorderStroke(1.dp, HairlineBorder)
  ) {
    Row(
      modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        modifier = Modifier
          .size(width = 76.dp, height = 56.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(SlateElevated),
        contentAlignment = Alignment.Center
      ) {
        if (folder.previewVideoUri != null) {
          VideoThumbnail(
            videoUri = folder.previewVideoUri,
            thumbnailLoader = thumbnailLoader,
            modifier = Modifier.fillMaxSize()
          )
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(
                Brush.verticalGradient(
                  listOf(Color.Transparent, OledBlack.copy(alpha = 0.72f))
                )
              )
          )
          Icon(
            imageVector = Icons.Rounded.Folder,
            contentDescription = null,
            tint = ElectricCyan,
            modifier = Modifier
              .align(Alignment.BottomStart)
              .padding(6.dp)
              .size(16.dp)
          )
        } else {
          Icon(
            imageVector = Icons.Rounded.Folder,
            contentDescription = null,
            tint = ElectricCyan,
            modifier = Modifier.size(28.dp)
          )
        }
      }

      Spacer(Modifier.width(14.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = folder.name,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          val countParts = buildList {
            if (folder.videoCount > 0 || folder.subfolderCount == 0) {
              add("${folder.videoCount} ${if (folder.videoCount == 1) "video" else "videos"}")
            }
            if (folder.subfolderCount > 0) {
              add("${folder.subfolderCount} ${if (folder.subfolderCount == 1) "folder" else "folders"}")
            }
            if (folder.totalSizeBytes > 0) {
              add(Formatters.formatFileSize(folder.totalSizeBytes))
            }
          }
          Text(
            text = countParts.joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        if (folder.subtitledCount > 0) {
          Spacer(Modifier.height(6.dp))
          CcBadge(label = "${folder.subtitledCount} CC")
        }
      }

      if (onRemove != null) {
        Box {
          IconButton(onClick = { menuOpen = true }) {
            Icon(
              imageVector = Icons.Rounded.MoreVert,
              contentDescription = stringResource(R.string.cd_more_options),
              tint = TextSecondary
            )
          }
          DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            containerColor = SlateElevated
          ) {
            DropdownMenuItem(
              text = { Text(stringResource(R.string.action_remove_folder), color = CinemaError) },
              leadingIcon = {
                Icon(Icons.Rounded.FolderOff, contentDescription = null, tint = CinemaError)
              },
              onClick = {
                menuOpen = false
                onRemove()
              }
            )
          }
        }
      } else {
        Spacer(Modifier.width(12.dp))
      }
    }
  }
}

@Composable
fun VideoListRowCard(
  video: VideoBrowserItem,
  thumbnailLoader: ThumbnailLoader,
  onPlay: () -> Unit,
  onGenerateSubtitles: () -> Unit,
  onResetProgress: () -> Unit,
  modifier: Modifier = Modifier
) {
  var menuOpen by remember { mutableStateOf(false) }

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .clickable(onClick = onPlay)
      .testTag("video_item_${video.title}"),
    shape = RoundedCornerShape(16.dp),
    color = SlateSurface,
    border = BorderStroke(1.dp, HairlineBorder)
  ) {
    Row(
      modifier = Modifier.padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 2.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        modifier = Modifier
          .size(width = 112.dp, height = 66.dp)
          .clip(RoundedCornerShape(10.dp))
      ) {
        VideoThumbnail(
          videoUri = video.uri,
          thumbnailLoader = thumbnailLoader,
          modifier = Modifier.fillMaxSize()
        )
        if (video.durationMs > 0) {
          Surface(
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(4.dp),
            shape = RoundedCornerShape(5.dp),
            color = OledBlack.copy(alpha = 0.8f)
          ) {
            Text(
              text = Formatters.formatDuration(video.durationMs),
              style = MonoTimeStyle,
              color = Color.White,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
            )
          }
        }
        if (video.resumeProgress > 0.01f) {
          LinearProgressIndicator(
            progress = { video.resumeProgress },
            modifier = Modifier
              .align(Alignment.BottomCenter)
              .fillMaxWidth()
              .height(3.dp),
            color = ElectricCyan,
            trackColor = Color.White.copy(alpha = 0.25f)
          )
        }
      }

      Spacer(Modifier.width(12.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = video.title.substringBeforeLast('.'),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(5.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Surface(
            shape = RoundedCornerShape(4.dp),
            color = SlateElevated
          ) {
            Text(
              text = video.resolutionLabel,
              style = MaterialTheme.typography.labelSmall,
              color = SkyAccent,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
            )
          }
          if (video.sizeBytes > 0) {
            Text(
              text = Formatters.formatFileSize(video.sizeBytes),
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary
            )
          }
          if (video.hasSubtitles) {
            CcBadge(label = "EN CC")
          }
        }
      }

      Box {
        IconButton(
          onClick = { menuOpen = true },
          modifier = Modifier.testTag("video_menu_button")
        ) {
          Icon(
            imageVector = Icons.Rounded.MoreVert,
            contentDescription = stringResource(R.string.cd_more_options),
            tint = TextSecondary
          )
        }
        DropdownMenu(
          expanded = menuOpen,
          onDismissRequest = { menuOpen = false },
          containerColor = SlateElevated
        ) {
          DropdownMenuItem(
            text = { Text("Play") },
            leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, tint = ElectricCyan) },
            onClick = {
              menuOpen = false
              onPlay()
            }
          )
          DropdownMenuItem(
            text = { Text(stringResource(R.string.action_generate_subtitles)) },
            leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, tint = ElectricCyan) },
            onClick = {
              menuOpen = false
              onGenerateSubtitles()
            }
          )
          if (video.lastPositionMs > 0) {
            DropdownMenuItem(
              text = { Text("Reset progress") },
              leadingIcon = { Icon(Icons.Rounded.Replay, null, tint = TextSecondary) },
              onClick = {
                menuOpen = false
                onResetProgress()
              }
            )
          }
        }
      }
    }
  }
}

@Composable
fun VideoGridCard(
  video: VideoBrowserItem,
  thumbnailLoader: ThumbnailLoader,
  onPlay: () -> Unit,
  onGenerateSubtitles: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onPlay),
    shape = RoundedCornerShape(14.dp),
    color = SlateSurface,
    border = BorderStroke(1.dp, HairlineBorder)
  ) {
    Column {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .aspectRatio(16f / 10f)
      ) {
        VideoThumbnail(
          videoUri = video.uri,
          thumbnailLoader = thumbnailLoader,
          modifier = Modifier.fillMaxSize()
        )
        if (video.hasSubtitles) {
          CcBadge(
            label = "CC",
            modifier = Modifier
              .align(Alignment.TopStart)
              .padding(6.dp)
          )
        }
        if (video.durationMs > 0) {
          Surface(
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(6.dp),
            shape = RoundedCornerShape(5.dp),
            color = OledBlack.copy(alpha = 0.8f)
          ) {
            Text(
              text = Formatters.formatDuration(video.durationMs),
              style = MonoTimeStyle,
              color = Color.White,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
            )
          }
        }
        if (video.resumeProgress > 0.01f) {
          LinearProgressIndicator(
            progress = { video.resumeProgress },
            modifier = Modifier
              .align(Alignment.BottomCenter)
              .fillMaxWidth()
              .height(3.dp),
            color = ElectricCyan,
            trackColor = Color.White.copy(alpha = 0.25f)
          )
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = video.title.substringBeforeLast('.'),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = "${video.resolutionLabel} · ${Formatters.formatFileSize(video.sizeBytes)}",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 1
          )
        }
        IconButton(onClick = onGenerateSubtitles) {
          Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = stringResource(R.string.action_generate_subtitles),
            tint = ElectricCyan,
            modifier = Modifier.size(18.dp)
          )
        }
      }
    }
  }
}

@Composable
fun ContinueWatchingCard(
  video: VideoBrowserItem,
  thumbnailLoader: ThumbnailLoader,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    modifier = modifier
      .width(196.dp)
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(14.dp),
    color = SlateSurface,
    border = BorderStroke(1.dp, HairlineBorder)
  ) {
    Column {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(106.dp)
      ) {
        VideoThumbnail(
          videoUri = video.uri,
          thumbnailLoader = thumbnailLoader,
          modifier = Modifier.fillMaxSize()
        )
        if (video.hasSubtitles) {
          CcBadge(
            label = "CC",
            modifier = Modifier
              .align(Alignment.TopStart)
              .padding(6.dp)
          )
        }
        Surface(
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(6.dp),
          shape = RoundedCornerShape(5.dp),
          color = OledBlack.copy(alpha = 0.8f)
        ) {
          Text(
            text = Formatters.formatDuration(video.lastPositionMs),
            style = MonoTimeStyle,
            color = ElectricCyan,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
          )
        }
        LinearProgressIndicator(
          progress = { video.resumeProgress.coerceAtLeast(0.04f) },
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(3.dp),
          color = ElectricCyan,
          trackColor = Color.White.copy(alpha = 0.25f)
        )
      }
      Column(modifier = Modifier.padding(10.dp)) {
        Text(
          text = video.title.substringBeforeLast('.'),
          style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        if (video.durationMs > 0) {
          Text(
            text = "of ${Formatters.formatDuration(video.durationMs)}",
            style = MaterialTheme.typography.labelSmall,
            color = TextTertiary
          )
        }
      }
    }
  }
}

@Composable
fun SubtitleLibraryCard(
  track: SubtitleTrackOverview,
  onPlayVideo: () -> Unit,
  onExportSrt: () -> Unit,
  onShareSrt: () -> Unit,
  onDelete: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .clickable(onClick = onPlayVideo),
    shape = RoundedCornerShape(16.dp),
    color = SlateSurface,
    border = BorderStroke(1.dp, HairlineBorder)
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = CyanMuted.copy(alpha = 0.7f),
          modifier = Modifier.size(40.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Subtitles,
              contentDescription = null,
              tint = ElectricCyan,
              modifier = Modifier.size(20.dp)
            )
          }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = track.videoTitle.substringBeforeLast('.'),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = "${track.label} · ${track.cueCount} cues",
            style = MaterialTheme.typography.labelSmall,
            color = SkyAccent,
            maxLines = 1
          )
        }
      }

      if (track.sampleText.isNotBlank()) {
        Spacer(Modifier.height(10.dp))
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = SlateElevated,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = "\"${track.sampleText}\"",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
          )
        }
      }

      Spacer(Modifier.height(6.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
      ) {
        IconButton(onClick = onExportSrt, modifier = Modifier.testTag("export_srt_button")) {
          Icon(
            imageVector = Icons.Rounded.SaveAlt,
            contentDescription = stringResource(R.string.action_export_srt),
            tint = ElectricCyan,
            modifier = Modifier.size(20.dp)
          )
        }
        IconButton(onClick = onShareSrt, modifier = Modifier.testTag("share_srt_button")) {
          Icon(
            imageVector = Icons.Rounded.IosShare,
            contentDescription = stringResource(R.string.action_share_srt),
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(20.dp)
          )
        }
        IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_track_button")) {
          Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = stringResource(R.string.action_delete_track),
            tint = CinemaError.copy(alpha = 0.85f),
            modifier = Modifier.size(20.dp)
          )
        }
      }
    }
  }
}

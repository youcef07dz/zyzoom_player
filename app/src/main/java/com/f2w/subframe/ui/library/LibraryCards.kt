package com.f2w.subframe.ui.library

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
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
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
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.f2w.subframe.R
import com.f2w.subframe.data.media.ThumbnailLoader
import com.f2w.subframe.data.model.FolderBrowserItem
import com.f2w.subframe.data.model.SubtitleTrackOverview
import com.f2w.subframe.data.model.VideoBrowserItem
import com.f2w.subframe.ui.components.CcBadge
import com.f2w.subframe.ui.components.VideoThumbnail
import com.f2w.subframe.ui.theme.CinemaError
import com.f2w.subframe.ui.theme.CyanMuted
import com.f2w.subframe.ui.theme.ElectricCyan
import com.f2w.subframe.ui.theme.HairlineBorder
import com.f2w.subframe.ui.theme.MonoTimeStyle
import com.f2w.subframe.ui.theme.OledBlack
import com.f2w.subframe.ui.theme.SkyAccent
import com.f2w.subframe.ui.theme.SlateElevated
import com.f2w.subframe.ui.theme.SlateSurface
import com.f2w.subframe.ui.theme.TextSecondary
import com.f2w.subframe.ui.theme.TextTertiary
import com.f2w.subframe.util.Formatters

@Composable
fun FolderRowCard(
  folder: FolderBrowserItem,
  thumbnailLoader: ThumbnailLoader,
  isLocked: Boolean = false,
  onClick: () -> Unit,
  onToggleLock: (() -> Unit)? = null,
  onRemove: (() -> Unit)?,
  modifier: Modifier = Modifier
) {
  var menuOpen by remember { mutableStateOf(false) }

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .testTag("folder_item_${folder.name}"),
    shape = RoundedCornerShape(12.dp),
    color = SlateSurface,
    border = BorderStroke(0.5.dp, HairlineBorder)
  ) {
    Row(
      modifier = Modifier.padding(start = 8.dp, top = 7.dp, bottom = 7.dp, end = 2.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        modifier = Modifier
          .size(width = 58.dp, height = 44.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(SlateElevated),
        contentAlignment = Alignment.Center
      ) {
        if (isLocked) {
          Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = stringResource(R.string.label_lock_folder),
            tint = ElectricCyan,
            modifier = Modifier.size(22.dp)
          )
        } else if (folder.previewVideoUri != null) {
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
              .padding(4.dp)
              .size(14.dp)
          )
        } else {
          Icon(
            imageVector = Icons.Rounded.Folder,
            contentDescription = null,
            tint = ElectricCyan,
            modifier = Modifier.size(24.dp)
          )
        }
      }

      Spacer(Modifier.width(10.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = folder.name,
          style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.5.sp, lineHeight = 18.sp),
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          val countLabel = remember(folder.videoCount, folder.subfolderCount, folder.totalSizeBytes) {
            buildList {
              if (folder.videoCount > 0 || folder.subfolderCount == 0) {
                add("${folder.videoCount} ${if (folder.videoCount == 1) "vid" else "vids"}")
              }
              if (folder.subfolderCount > 0) {
                add("${folder.subfolderCount} ${if (folder.subfolderCount == 1) "dir" else "dirs"}")
              }
              if (folder.totalSizeBytes > 0) {
                add(Formatters.formatFileSize(folder.totalSizeBytes))
              }
            }.joinToString(" · ")
          }
          Text(
            text = countLabel,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          if (folder.subtitledCount > 0) {
            CcBadge(label = "${folder.subtitledCount} CC")
          }
        }
      }

      if (onRemove != null || onToggleLock != null) {
        Box {
          IconButton(onClick = { menuOpen = true }) {
            Icon(
              imageVector = Icons.Rounded.MoreVert,
              contentDescription = stringResource(R.string.cd_more_options),
              tint = TextSecondary,
              modifier = Modifier.size(19.dp)
            )
          }
          DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            containerColor = SlateElevated
          ) {
            if (onToggleLock != null) {
              DropdownMenuItem(
                text = {
                  Text(
                    text = stringResource(
                      if (isLocked) R.string.label_unlock_folder else R.string.label_lock_folder
                    ),
                    color = ElectricCyan
                  )
                },
                leadingIcon = {
                  Icon(
                    imageVector = if (isLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = ElectricCyan
                  )
                },
                onClick = {
                  menuOpen = false
                  onToggleLock()
                }
              )
            }
            if (onRemove != null) {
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
        }
      } else {
        Spacer(Modifier.width(10.dp))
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
  showPath: Boolean = false,
  modifier: Modifier = Modifier
) {
  var menuOpen by remember { mutableStateOf(false) }
  val displayTitle = remember(video.title) { video.title.substringBeforeLast('.') }
  val formattedDuration = remember(video.durationMs) { Formatters.formatDuration(video.durationMs) }
  val formattedSize = remember(video.sizeBytes) { Formatters.formatFileSize(video.sizeBytes) }
  val extUpper = remember(video.extension) { video.extension.uppercase() }

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onPlay)
      .testTag("video_item_${video.title}"),
    shape = RoundedCornerShape(12.dp),
    color = SlateSurface,
    border = BorderStroke(0.5.dp, HairlineBorder)
  ) {
    Row(
      modifier = Modifier.padding(start = 7.dp, top = 7.dp, bottom = 7.dp, end = 0.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        modifier = Modifier
          .size(width = 92.dp, height = 54.dp)
          .clip(RoundedCornerShape(8.dp))
      ) {
        VideoThumbnail(
          videoUri = video.uri,
          thumbnailLoader = thumbnailLoader,
          lastModifiedMs = video.lastModifiedMs,
          modifier = Modifier.fillMaxSize()
        )
        if (video.durationMs > 0) {
          Surface(
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(3.dp),
            shape = RoundedCornerShape(4.dp),
            color = OledBlack.copy(alpha = 0.82f)
          ) {
            Text(
              text = formattedDuration,
              style = MonoTimeStyle.copy(fontSize = 10.sp, lineHeight = 12.sp),
              color = Color.White,
              modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
            )
          }
        }
        if (video.resumeProgress > 0.01f) {
          LinearProgressIndicator(
            progress = { video.resumeProgress },
            modifier = Modifier
              .align(Alignment.BottomCenter)
              .fillMaxWidth()
              .height(2.5.dp),
            color = ElectricCyan,
            trackColor = Color.White.copy(alpha = 0.25f)
          )
        }
      }

      Spacer(Modifier.width(10.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = displayTitle,
          style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp, lineHeight = 17.5.sp),
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        if (showPath && video.displayPath.isNotBlank()) {
          Text(
            text = video.displayPath,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 13.sp),
            color = TextTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        Spacer(Modifier.height(3.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
          Surface(
            shape = RoundedCornerShape(4.dp),
            color = SlateElevated
          ) {
            Text(
              text = extUpper,
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
              color = SkyAccent,
              modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
            )
          }
          if (video.width > 0 || video.height > 0) {
            Text(
              text = video.resolutionLabel,
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
              color = TextSecondary
            )
          }
          if (video.sizeBytes > 0) {
            Text(
              text = formattedSize,
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
              color = TextSecondary
            )
          }
          if (video.hasSubtitles) {
            CcBadge(label = "CC")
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
            tint = TextSecondary,
            modifier = Modifier.size(19.dp)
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
  val displayTitle = remember(video.title) { video.title.substringBeforeLast('.') }
  val metaLabel = remember(video.resolutionLabel, video.sizeBytes) {
    "${video.resolutionLabel} · ${Formatters.formatFileSize(video.sizeBytes)}"
  }
  val formattedDuration = remember(video.durationMs) { Formatters.formatDuration(video.durationMs) }

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onPlay),
    shape = RoundedCornerShape(12.dp),
    color = SlateSurface,
    border = BorderStroke(0.5.dp, HairlineBorder)
  ) {
    Column {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .aspectRatio(16f / 9.5f)
      ) {
        VideoThumbnail(
          videoUri = video.uri,
          thumbnailLoader = thumbnailLoader,
          lastModifiedMs = video.lastModifiedMs,
          modifier = Modifier.fillMaxSize()
        )
        if (video.hasSubtitles) {
          CcBadge(
            label = "CC",
            modifier = Modifier
              .align(Alignment.TopStart)
              .padding(5.dp)
          )
        }
        if (video.durationMs > 0) {
          Surface(
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(5.dp),
            shape = RoundedCornerShape(4.dp),
            color = OledBlack.copy(alpha = 0.82f)
          ) {
            Text(
              text = formattedDuration,
              style = MonoTimeStyle.copy(fontSize = 10.sp, lineHeight = 12.sp),
              color = Color.White,
              modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
            )
          }
        }
        if (video.resumeProgress > 0.01f) {
          LinearProgressIndicator(
            progress = { video.resumeProgress },
            modifier = Modifier
              .align(Alignment.BottomCenter)
              .fillMaxWidth()
              .height(2.5.dp),
            color = ElectricCyan,
            trackColor = Color.White.copy(alpha = 0.25f)
          )
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 8.dp, end = 0.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = displayTitle,
            style = MaterialTheme.typography.bodyMedium.copy(
              fontWeight = FontWeight.Medium,
              fontSize = 12.5.sp,
              lineHeight = 15.sp
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = metaLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = TextSecondary,
            maxLines = 1
          )
        }
        IconButton(onClick = onGenerateSubtitles) {
          Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = stringResource(R.string.action_generate_subtitles),
            tint = ElectricCyan,
            modifier = Modifier.size(17.dp)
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
  val displayTitle = remember(video.title) { video.title.substringBeforeLast('.') }
  val positionLabel = remember(video.lastPositionMs) { Formatters.formatDuration(video.lastPositionMs) }
  val durationLabel = remember(video.durationMs) { Formatters.formatDuration(video.durationMs) }

  Surface(
    modifier = modifier
      .width(160.dp)
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(12.dp),
    color = SlateSurface,
    border = BorderStroke(0.5.dp, HairlineBorder)
  ) {
    Column {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(86.dp)
      ) {
        VideoThumbnail(
          videoUri = video.uri,
          thumbnailLoader = thumbnailLoader,
          lastModifiedMs = video.lastModifiedMs,
          modifier = Modifier.fillMaxSize()
        )
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                listOf(Color.Transparent, OledBlack.copy(alpha = 0.52f))
              )
            )
        )
        Surface(
          shape = androidx.compose.foundation.shape.CircleShape,
          color = OledBlack.copy(alpha = 0.65f),
          border = BorderStroke(0.75.dp, ElectricCyan.copy(alpha = 0.7f)),
          modifier = Modifier
            .align(Alignment.Center)
            .size(30.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.PlayArrow,
              contentDescription = null,
              tint = ElectricCyan,
              modifier = Modifier.size(18.dp)
            )
          }
        }
        if (video.hasSubtitles) {
          CcBadge(
            label = "CC",
            modifier = Modifier
              .align(Alignment.TopStart)
              .padding(4.dp)
          )
        }
        Surface(
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(4.dp),
          shape = RoundedCornerShape(4.dp),
          color = OledBlack.copy(alpha = 0.84f)
        ) {
          Text(
            text = positionLabel,
            style = MonoTimeStyle.copy(fontSize = 10.sp, lineHeight = 12.sp),
            color = ElectricCyan,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
          )
        }
        LinearProgressIndicator(
          progress = { video.resumeProgress.coerceAtLeast(0.04f) },
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(2.5.dp),
          color = ElectricCyan,
          trackColor = Color.White.copy(alpha = 0.25f)
        )
      }
      Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
        Text(
          text = displayTitle,
          style = MaterialTheme.typography.bodyMedium.copy(
            fontWeight = FontWeight.Medium,
            fontSize = 12.5.sp,
            lineHeight = 15.sp
          ),
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        if (video.durationMs > 0) {
          Text(
            text = "of $durationLabel",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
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
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onPlayVideo),
    shape = RoundedCornerShape(12.dp),
    color = SlateSurface,
    border = BorderStroke(0.5.dp, HairlineBorder)
  ) {
    Column(modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = CyanMuted.copy(alpha = 0.7f),
          modifier = Modifier.size(34.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Subtitles,
              contentDescription = null,
              tint = ElectricCyan,
              modifier = Modifier.size(18.dp)
            )
          }
        }
        Spacer(Modifier.width(10.dp))
        val displayTitle = remember(track.videoTitle) { track.videoTitle.substringBeforeLast('.') }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = displayTitle,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp, lineHeight = 17.sp),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = "${track.label} · ${track.cueCount} cues",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
            color = SkyAccent,
            maxLines = 1
          )
        }
        IconButton(onClick = onExportSrt, modifier = Modifier.testTag("export_srt_button")) {
          Icon(
            imageVector = Icons.Rounded.SaveAlt,
            contentDescription = stringResource(R.string.action_export_srt),
            tint = ElectricCyan,
            modifier = Modifier.size(19.dp)
          )
        }
        IconButton(onClick = onShareSrt, modifier = Modifier.testTag("share_srt_button")) {
          Icon(
            imageVector = Icons.Rounded.IosShare,
            contentDescription = stringResource(R.string.action_share_srt),
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(18.dp)
          )
        }
        IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_track_button")) {
          Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = stringResource(R.string.action_delete_track),
            tint = CinemaError.copy(alpha = 0.85f),
            modifier = Modifier.size(19.dp)
          )
        }
      }

      if (track.sampleText.isNotBlank()) {
        val isRtl = track.languageCode == "ar"
        Text(
          text = "\"${track.sampleText}\"",
          style = MaterialTheme.typography.bodyMedium.copy(
            fontSize = 12.sp,
            lineHeight = 16.sp,
            textDirection = if (isRtl) TextDirection.Rtl else TextDirection.Ltr
          ),
          color = TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, end = 10.dp)
        )
      }
    }
  }
}

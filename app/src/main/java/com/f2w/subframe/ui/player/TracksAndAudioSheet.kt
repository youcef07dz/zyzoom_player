package com.f2w.subframe.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SubtitlesOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.TrackGroup
import com.f2w.subframe.R
import com.f2w.subframe.ui.theme.CyanMuted
import com.f2w.subframe.ui.theme.ElectricCyan
import com.f2w.subframe.ui.theme.HairlineBorder
import com.f2w.subframe.ui.theme.MonoTimeStyle
import com.f2w.subframe.ui.theme.ObsidianSurface
import com.f2w.subframe.ui.theme.OnElectricCyan
import com.f2w.subframe.ui.theme.SlateElevated
import com.f2w.subframe.ui.theme.SlateSurface
import com.f2w.subframe.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Immutable
data class MediaTrackOption(
  val group: TrackGroup,
  val trackIndex: Int,
  val title: String,
  val subtitle: String,
  val isSelected: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TracksAndAudioSheet(
  audioTracks: List<MediaTrackOption>,
  embeddedSubtitleTracks: List<MediaTrackOption>,
  isEmbeddedSubtitleDisabled: Boolean,
  volumeBoostPercent: Int,
  backgroundAudioEnabled: Boolean,
  onSelectAudioTrack: (MediaTrackOption) -> Unit,
  onSelectEmbeddedSubtitle: (MediaTrackOption?) -> Unit,
  onVolumeBoostChange: (Int) -> Unit,
  onBackgroundAudioChange: (Boolean) -> Unit,
  onDismiss: () -> Unit
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = ObsidianSurface,
    contentColor = MaterialTheme.colorScheme.onSurface
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp)
        .padding(bottom = 22.dp)
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Icon(Icons.Rounded.Audiotrack, null, tint = ElectricCyan, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(10.dp))
        Text(
          text = stringResource(R.string.title_audio_tracks),
          style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onDismiss, modifier = Modifier.testTag("tracks_sheet_close")) {
          Icon(Icons.Rounded.Close, stringResource(R.string.action_done), tint = TextSecondary)
        }
      }

      // Volume Boost (up to 500%)
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = SlateSurface,
        border = BorderStroke(0.5.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Icon(
                Icons.AutoMirrored.Rounded.VolumeUp,
                null,
                tint = if (volumeBoostPercent > 100) ElectricCyan else TextSecondary,
                modifier = Modifier.size(18.dp)
              )
              Text(
                text = "Volume Boost",
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp),
                color = MaterialTheme.colorScheme.onSurface
              )
            }
            Text(
              text = "$volumeBoostPercent%",
              style = MonoTimeStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
              color = if (volumeBoostPercent > 100) ElectricCyan else TextSecondary
            )
          }
          Slider(
            value = volumeBoostPercent.toFloat(),
            onValueChange = { onVolumeBoostChange(((it / 10f).roundToInt() * 10).coerceIn(100, 500)) },
            valueRange = 100f..500f,
            colors = SliderDefaults.colors(
              thumbColor = ElectricCyan,
              activeTrackColor = ElectricCyan,
              inactiveTrackColor = Color.White.copy(alpha = 0.2f)
            ),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("volume_boost_slider")
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            listOf(100, 200, 350, 500).forEach { preset ->
              val selected = volumeBoostPercent == preset
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (selected) CyanMuted else SlateElevated,
                border = BorderStroke(
                  0.75.dp,
                  if (selected) ElectricCyan.copy(alpha = 0.7f) else HairlineBorder
                ),
                onClick = { onVolumeBoostChange(preset) },
                modifier = Modifier
                  .weight(1f)
                  .testTag("volume_boost_preset_$preset")
              ) {
                Text(
                  text = "$preset%",
                  style = MonoTimeStyle.copy(fontSize = 11.sp),
                  color = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier
                    .padding(vertical = 8.dp)
                    .fillMaxWidth(),
                  textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
              }
            }
          }
        }
      }

      // Background Audio / Play as Audio
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = SlateSurface,
        border = BorderStroke(0.5.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(
            Icons.Rounded.Headphones,
            null,
            tint = if (backgroundAudioEnabled) ElectricCyan else TextSecondary,
            modifier = Modifier.size(20.dp)
          )
          Spacer(Modifier.width(10.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Play as Audio (Background)",
              style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp),
              color = MaterialTheme.colorScheme.onSurface
            )
            Text(
              text = "Keep playing when you leave the app or turn off the screen",
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary
            )
          }
          Switch(
            checked = backgroundAudioEnabled,
            onCheckedChange = onBackgroundAudioChange,
            colors = SwitchDefaults.colors(
              checkedThumbColor = OnElectricCyan,
              checkedTrackColor = ElectricCyan
            ),
            modifier = Modifier.testTag("background_audio_switch")
          )
        }
      }

      // Audio Tracks
      Text(
        text = "Audio Tracks (${audioTracks.size})",
        style = MaterialTheme.typography.labelLarge,
        color = ElectricCyan
      )
      if (audioTracks.isEmpty()) {
        Text(
          text = "No selectable audio tracks reported by this file.",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary
        )
      } else {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = SlateSurface,
          border = BorderStroke(0.5.dp, HairlineBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column {
            audioTracks.forEachIndexed { idx, track ->
              TrackSelectionRow(
                icon = Icons.Rounded.Audiotrack,
                title = track.title,
                subtitle = track.subtitle,
                selected = track.isSelected,
                onClick = { onSelectAudioTrack(track) }
              )
              if (idx < audioTracks.lastIndex) {
                HorizontalDivider(color = HairlineBorder.copy(alpha = 0.5f))
              }
            }
          }
        }
      }

      // Embedded Subtitle Tracks
      Text(
        text = "Embedded Subtitles (${embeddedSubtitleTracks.size})",
        style = MaterialTheme.typography.labelLarge,
        color = ElectricCyan
      )
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = SlateSurface,
        border = BorderStroke(0.5.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column {
          TrackSelectionRow(
            icon = Icons.Rounded.SubtitlesOff,
            title = "Off",
            subtitle = "Hide embedded stream",
            selected = isEmbeddedSubtitleDisabled || embeddedSubtitleTracks.none { it.isSelected },
            onClick = { onSelectEmbeddedSubtitle(null) }
          )
          embeddedSubtitleTracks.forEach { track ->
            HorizontalDivider(color = HairlineBorder.copy(alpha = 0.5f))
            TrackSelectionRow(
              icon = Icons.Rounded.Subtitles,
              title = track.title,
              subtitle = track.subtitle,
              selected = !isEmbeddedSubtitleDisabled && track.isSelected,
              onClick = { onSelectEmbeddedSubtitle(track) }
            )
          }
        }
      }

      Spacer(Modifier.height(4.dp))
    }
  }
}

@Composable
private fun TrackSelectionRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
  selected: Boolean,
  onClick: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 12.dp, vertical = 11.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = if (selected) ElectricCyan else TextSecondary,
      modifier = Modifier.size(18.dp)
    )
    Spacer(Modifier.width(10.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium.copy(
          fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        ),
        color = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      if (subtitle.isNotBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
    if (selected) {
      Icon(Icons.Rounded.Check, null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
    }
  }
}

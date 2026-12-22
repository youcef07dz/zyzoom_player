package com.example.ui.library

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.R
import com.example.data.media.ThumbnailCacheStats
import com.example.data.model.SubtitleStylePrefs
import com.example.data.model.TranscriptionMode
import com.example.data.model.VideoDecoderMode
import com.example.data.subtitle.SttLanguageCatalog
import com.example.ui.theme.CinemaError
import com.example.ui.theme.CyanMuted
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TextSecondary
import com.example.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
  prefs: SubtitleStylePrefs,
  thumbnailCacheStats: ThumbnailCacheStats,
  isClearingThumbnailCache: Boolean,
  onRefreshCacheStats: () -> Unit,
  onClearThumbnailCache: () -> Unit,
  onVideoDecoderModeChange: (VideoDecoderMode) -> Unit,
  onTranscriptionModeChange: (TranscriptionMode) -> Unit,
  onOpenLanguages: () -> Unit,
  onDismiss: () -> Unit
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  LaunchedEffect(Unit) {
    onRefreshCacheStats()
  }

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
        .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Icon(
          imageVector = Icons.Rounded.Settings,
          contentDescription = null,
          tint = ElectricCyan,
          modifier = Modifier.size(21.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
          text = "Settings",
          style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f)
        )
        IconButton(
          onClick = onDismiss,
          modifier = Modifier.testTag("settings_sheet_close")
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = stringResource(R.string.action_done),
            tint = TextSecondary
          )
        }
      }

      // Playback Decoder section
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = SlateSurface,
        border = BorderStroke(0.5.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(Icons.Rounded.Memory, null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
            Column {
              Text(
                text = "Video Decoder",
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp),
                color = MaterialTheme.colorScheme.onSurface
              )
              Text(
                text = prefs.videoDecoderMode.hint,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
              )
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            VideoDecoderMode.entries.forEach { mode ->
              val selected = prefs.videoDecoderMode == mode
              Surface(
                shape = RoundedCornerShape(9.dp),
                color = if (selected) CyanMuted else SlateElevated,
                border = BorderStroke(
                  width = if (selected) 1.dp else 0.5.dp,
                  color = if (selected) ElectricCyan.copy(alpha = 0.75f) else HairlineBorder
                ),
                onClick = { onVideoDecoderModeChange(mode) },
                modifier = Modifier
                  .weight(1f)
                  .testTag("settings_decoder_${mode.name.lowercase()}")
              ) {
                Column(
                  modifier = Modifier.padding(vertical = 10.dp),
                  horizontalAlignment = Alignment.CenterHorizontally
                ) {
                  Text(
                    text = mode.shortLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurface
                  )
                }
              }
            }
          }

          HorizontalDivider(color = HairlineBorder.copy(alpha = 0.6f))

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(Icons.Rounded.Speed, null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
            Column {
              Text(
                text = "Transcription Mode",
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp),
                color = MaterialTheme.colorScheme.onSurface
              )
              Text(
                text = prefs.transcriptionMode.hint,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
              )
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            TranscriptionMode.entries.forEach { mode ->
              val selected = prefs.transcriptionMode == mode
              Surface(
                shape = RoundedCornerShape(9.dp),
                color = if (selected) CyanMuted else SlateElevated,
                border = BorderStroke(
                  width = if (selected) 1.dp else 0.5.dp,
                  color = if (selected) ElectricCyan.copy(alpha = 0.75f) else HairlineBorder
                ),
                onClick = { onTranscriptionModeChange(mode) },
                modifier = Modifier
                  .weight(1f)
                  .testTag("settings_transcription_${mode.name.lowercase()}")
              ) {
                Column(
                  modifier = Modifier.padding(vertical = 10.dp),
                  horizontalAlignment = Alignment.CenterHorizontally
                ) {
                  Text(
                    text = mode.label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurface
                  )
                }
              }
            }
          }
        }
      }

      // Offline Languages row
      val activeLang = SttLanguageCatalog.findByCode(prefs.selectedSttLanguageCode)
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = SlateSurface,
        border = BorderStroke(0.5.dp, HairlineBorder),
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .clickable(onClick = onOpenLanguages)
          .testTag("settings_open_languages_row")
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(Icons.Rounded.Language, null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(10.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.title_offline_languages),
              style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp),
              color = MaterialTheme.colorScheme.onSurface
            )
            Text(
              text = "Speech: ${activeLang.displayName}",
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = TextSecondary
          )
        }
      }

      // Storage & Thumbnail Cache section
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = SlateSurface,
        border = BorderStroke(0.5.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        val sizeText = if (thumbnailCacheStats.sizeBytes <= 0L) {
          "0 B"
        } else {
          Formatters.formatFileSize(thumbnailCacheStats.sizeBytes)
        }
        val countLabel = if (thumbnailCacheStats.count == 1) "thumbnail" else "thumbnails"
        val canClear = !isClearingThumbnailCache &&
          (thumbnailCacheStats.count > 0 || thumbnailCacheStats.sizeBytes > 0L)

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(Icons.Rounded.Image, null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(10.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Thumbnail Cache",
              style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp),
              color = MaterialTheme.colorScheme.onSurface
            )
            Text(
              text = "${thumbnailCacheStats.count} $countLabel · $sizeText",
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary
            )
          }
          if (isClearingThumbnailCache) {
            CircularProgressIndicator(
              modifier = Modifier
                .padding(horizontal = 16.dp)
                .size(18.dp),
              color = ElectricCyan,
              strokeWidth = 2.dp
            )
          } else {
            TextButton(
              onClick = onClearThumbnailCache,
              enabled = canClear,
              modifier = Modifier.testTag("settings_clear_thumbnail_cache_button")
            ) {
              Icon(
                imageVector = Icons.Rounded.DeleteSweep,
                contentDescription = null,
                tint = if (canClear) CinemaError else TextSecondary.copy(alpha = 0.5f),
                modifier = Modifier.size(17.dp)
              )
              Spacer(Modifier.width(4.dp))
              Text(
                text = "Clear",
                color = if (canClear) CinemaError else TextSecondary.copy(alpha = 0.5f)
              )
            }
          }
        }
      }

      Spacer(Modifier.height(2.dp))
    }
  }
}

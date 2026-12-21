package com.example.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.SubtitlesOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.SubtitleBackgroundStyle
import com.example.data.model.SubtitleColorPreset
import com.example.data.model.SubtitleStylePrefs
import com.example.data.model.TimedCue
import com.example.ui.theme.CinemaError
import com.example.ui.theme.CyanMuted
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.MonoTimeStyle
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OnElectricCyan
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TextSecondary
import com.example.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubtitleControlSheet(
  uiState: PlayerUiState,
  currentPositionMs: Long,
  onDismiss: () -> Unit,
  onSelectTrack: (Long?) -> Unit,
  onGenerateEnglish: () -> Unit,
  onImportSrt: () -> Unit,
  onExportSrt: (Long) -> Unit,
  onShareSrt: (Long) -> Unit,
  onDeleteTrack: (Long) -> Unit,
  onAdjustSync: (Long) -> Unit,
  onResetSync: () -> Unit,
  onFontSizeChange: (Float) -> Unit,
  onColorPresetChange: (SubtitleColorPreset) -> Unit,
  onBackgroundStyleChange: (SubtitleBackgroundStyle) -> Unit,
  onBottomMarginChange: (Float) -> Unit,
  onSeekToCue: (Long) -> Unit
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var selectedTab by remember { mutableIntStateOf(0) }
  val tabs = listOf(
    stringResource(R.string.label_tracks),
    stringResource(R.string.label_style),
    stringResource(R.string.label_transcript)
  )

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = ObsidianSurface,
    contentColor = MaterialTheme.colorScheme.onSurface
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(bottom = 24.dp)
    ) {
      TabRow(
        selectedTabIndex = selectedTab,
        containerColor = Color.Transparent,
        contentColor = ElectricCyan,
        indicator = { tabPositions ->
          if (selectedTab < tabPositions.size) {
            TabRowDefaults.SecondaryIndicator(
              modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
              color = ElectricCyan
            )
          }
        }
      ) {
        tabs.forEachIndexed { idx, title ->
          Tab(
            selected = selectedTab == idx,
            onClick = { selectedTab = idx },
            text = {
              Text(
                text = title,
                color = if (selectedTab == idx) ElectricCyan else TextSecondary,
                fontWeight = if (selectedTab == idx) FontWeight.SemiBold else FontWeight.Normal
              )
            },
            modifier = Modifier.testTag("subtitle_sheet_tab_$idx")
          )
        }
      }

      when (selectedTab) {
        0 -> TracksTabContent(
          uiState = uiState,
          onSelectTrack = onSelectTrack,
          onGenerateEnglish = {
            onGenerateEnglish()
            onDismiss()
          },
          onImportSrt = onImportSrt,
          onExportSrt = onExportSrt,
          onShareSrt = onShareSrt,
          onDeleteTrack = onDeleteTrack
        )

        1 -> StyleAndSyncTabContent(
          prefs = uiState.prefs,
          onAdjustSync = onAdjustSync,
          onResetSync = onResetSync,
          onFontSizeChange = onFontSizeChange,
          onColorPresetChange = onColorPresetChange,
          onBackgroundStyleChange = onBackgroundStyleChange,
          onBottomMarginChange = onBottomMarginChange
        )

        2 -> TranscriptTabContent(
          cues = uiState.cues,
          currentPositionMs = currentPositionMs,
          syncOffsetMs = uiState.prefs.syncOffsetMs,
          onSeekToCue = { cueStartMs ->
            onSeekToCue((cueStartMs + uiState.prefs.syncOffsetMs).coerceAtLeast(0L))
            onDismiss()
          }
        )
      }
    }
  }
}

@Composable
private fun TracksTabContent(
  uiState: PlayerUiState,
  onSelectTrack: (Long?) -> Unit,
  onGenerateEnglish: () -> Unit,
  onImportSrt: () -> Unit,
  onExportSrt: (Long) -> Unit,
  onShareSrt: (Long) -> Unit,
  onDeleteTrack: (Long) -> Unit
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(16.dp)
      .verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Button(
      onClick = onGenerateEnglish,
      shape = RoundedCornerShape(14.dp),
      colors = ButtonDefaults.buttonColors(
        containerColor = ElectricCyan,
        contentColor = OnElectricCyan
      ),
      modifier = Modifier
        .fillMaxWidth()
        .height(50.dp)
        .testTag("sheet_generate_subtitles_button")
    ) {
      Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
      Spacer(Modifier.width(8.dp))
      Text(
        text = if (uiState.tracks.isEmpty()) {
          stringResource(R.string.action_generate_subtitles)
        } else {
          "Regenerate English Subtitles"
        },
        fontWeight = FontWeight.SemiBold
      )
    }

    OutlinedButton(
      onClick = onImportSrt,
      shape = RoundedCornerShape(14.dp),
      border = BorderStroke(1.dp, HairlineBorder),
      modifier = Modifier
        .fillMaxWidth()
        .height(48.dp)
        .testTag("import_srt_button")
    ) {
      Icon(Icons.Rounded.FileOpen, contentDescription = null, tint = ElectricCyan)
      Spacer(Modifier.width(8.dp))
      Text(stringResource(R.string.action_import_srt), color = MaterialTheme.colorScheme.onSurface)
    }

    Spacer(Modifier.height(4.dp))

    // Off option
    TrackOptionRow(
      title = stringResource(R.string.label_subtitles_off),
      subtitle = "Hide subtitle overlay",
      selected = uiState.activeTrackId == null,
      leadingIcon = {
        Icon(
          Icons.Rounded.SubtitlesOff,
          contentDescription = null,
          tint = if (uiState.activeTrackId == null) ElectricCyan else TextSecondary
        )
      },
      onClick = { onSelectTrack(null) }
    )

    uiState.tracks.forEach { track ->
      val selected = uiState.activeTrackId == track.id
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) CyanMuted.copy(alpha = 0.45f) else SlateSurface,
        border = BorderStroke(1.dp, if (selected) ElectricCyan.copy(alpha = 0.7f) else HairlineBorder),
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .clickable { onSelectTrack(track.id) }
      ) {
        Column(modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 4.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = if (selected) Icons.Rounded.Check else Icons.Rounded.AutoAwesome,
              contentDescription = null,
              tint = if (selected) ElectricCyan else TextSecondary,
              modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = track.label,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
              )
              Text(
                text = "${track.cueCount} cues · ${track.languageCode.uppercase()}",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
              )
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
          ) {
            TextButton(onClick = { onExportSrt(track.id) }) {
              Icon(Icons.Rounded.SaveAlt, null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Save .SRT", color = ElectricCyan)
            }
            TextButton(onClick = { onShareSrt(track.id) }) {
              Icon(Icons.Rounded.IosShare, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Share", color = MaterialTheme.colorScheme.onSurface)
            }
            IconButton(onClick = { onDeleteTrack(track.id) }) {
              Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.action_delete_track), tint = CinemaError)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun TrackOptionRow(
  title: String,
  subtitle: String,
  selected: Boolean,
  leadingIcon: @Composable () -> Unit,
  onClick: () -> Unit
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = if (selected) CyanMuted.copy(alpha = 0.45f) else SlateSurface,
    border = BorderStroke(1.dp, if (selected) ElectricCyan.copy(alpha = 0.7f) else HairlineBorder),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick)
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      leadingIcon()
      Spacer(Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
      }
      if (selected) {
        Icon(Icons.Rounded.Check, contentDescription = null, tint = ElectricCyan)
      }
    }
  }
}

@Composable
private fun StyleAndSyncTabContent(
  prefs: SubtitleStylePrefs,
  onAdjustSync: (Long) -> Unit,
  onResetSync: () -> Unit,
  onFontSizeChange: (Float) -> Unit,
  onColorPresetChange: (SubtitleColorPreset) -> Unit,
  onBackgroundStyleChange: (SubtitleBackgroundStyle) -> Unit,
  onBottomMarginChange: (Float) -> Unit
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(16.dp)
      .verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    // Live Preview box
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(82.dp)
        .clip(RoundedCornerShape(14.dp))
        .background(OledBlack)
        .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp)),
      contentAlignment = Alignment.Center
    ) {
      StyledSubtitleText(
        text = "The future belongs to offline clarity.",
        prefs = prefs
      )
    }

    // Sync Offset controls
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(stringResource(R.string.label_sync_offset), style = MaterialTheme.typography.titleMedium)
        Text(
          text = Formatters.formatSyncOffset(prefs.syncOffsetMs),
          style = MonoTimeStyle,
          color = ElectricCyan
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        SyncStepButton("−500", Modifier.weight(1f)) { onAdjustSync(-500L) }
        SyncStepButton("−100", Modifier.weight(1f)) { onAdjustSync(-100L) }
        SyncStepButton("0", Modifier.weight(0.8f), highlighted = prefs.syncOffsetMs == 0L) { onResetSync() }
        SyncStepButton("+100", Modifier.weight(1f)) { onAdjustSync(100L) }
        SyncStepButton("+500", Modifier.weight(1f)) { onAdjustSync(500L) }
      }
    }

    // Font Size slider
    Column {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(R.string.label_text_size), style = MaterialTheme.typography.titleMedium)
        Text("${prefs.fontSizeSp.toInt()} sp", style = MonoTimeStyle, color = ElectricCyan)
      }
      Slider(
        value = prefs.fontSizeSp,
        onValueChange = onFontSizeChange,
        valueRange = 14f..32f,
        colors = SliderDefaults.colors(
          thumbColor = ElectricCyan,
          activeTrackColor = ElectricCyan,
          inactiveTrackColor = SlateElevated
        )
      )
    }

    // Color Presets
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(stringResource(R.string.label_color_preset), style = MaterialTheme.typography.titleMedium)
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SubtitleColorPreset.entries.forEach { preset ->
          val selected = prefs.colorPreset == preset
          FilterChip(
            selected = selected,
            onClick = { onColorPresetChange(preset) },
            leadingIcon = {
              Box(
                modifier = Modifier
                  .size(14.dp)
                  .clip(CircleShape)
                  .background(Color(preset.argb))
                  .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
              )
            },
            label = { Text(preset.label) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = CyanMuted,
              selectedLabelColor = ElectricCyan
            )
          )
        }
      }
    }

    // Background Style
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(stringResource(R.string.label_background_style), style = MaterialTheme.typography.titleMedium)
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SubtitleBackgroundStyle.entries.forEach { style ->
          val selected = prefs.backgroundStyle == style
          FilterChip(
            selected = selected,
            onClick = { onBackgroundStyleChange(style) },
            label = { Text(style.label) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = CyanMuted,
              selectedLabelColor = ElectricCyan
            )
          )
        }
      }
    }

    // Bottom Margin
    Column {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(R.string.label_bottom_margin), style = MaterialTheme.typography.titleMedium)
        Text("${prefs.bottomMarginDp.toInt()} dp", style = MonoTimeStyle, color = ElectricCyan)
      }
      Slider(
        value = prefs.bottomMarginDp,
        onValueChange = onBottomMarginChange,
        valueRange = 16f..140f,
        colors = SliderDefaults.colors(
          thumbColor = ElectricCyan,
          activeTrackColor = ElectricCyan,
          inactiveTrackColor = SlateElevated
        )
      )
    }
  }
}

@Composable
private fun SyncStepButton(
  label: String,
  modifier: Modifier = Modifier,
  highlighted: Boolean = false,
  onClick: () -> Unit
) {
  Surface(
    modifier = modifier
      .height(48.dp)
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(10.dp),
    color = if (highlighted) CyanMuted else SlateElevated,
    border = BorderStroke(1.dp, if (highlighted) ElectricCyan else HairlineBorder)
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = label,
        style = MonoTimeStyle,
        color = if (highlighted) ElectricCyan else MaterialTheme.colorScheme.onSurface
      )
    }
  }
}

@Composable
private fun TranscriptTabContent(
  cues: List<TimedCue>,
  currentPositionMs: Long,
  syncOffsetMs: Long,
  onSeekToCue: (Long) -> Unit
) {
  if (cues.isEmpty()) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(220.dp)
        .padding(24.dp),
      contentAlignment = Alignment.Center
    ) {
      Text(
        text = "No active subtitle track.\nGenerate English subtitles or import an .SRT file to browse the transcript.",
        style = MaterialTheme.typography.bodyLarge,
        color = TextSecondary,
        textAlign = TextAlign.Center
      )
    }
    return
  }

  val adjustedPos = currentPositionMs - syncOffsetMs
  val activeIndex = cues.indexOfFirst { adjustedPos in it.startMs..it.endMs }
  val listState = rememberLazyListState()

  LaunchedEffect(activeIndex) {
    if (activeIndex >= 0) {
      listState.animateScrollToItem((activeIndex - 1).coerceAtLeast(0))
    }
  }

  LazyColumn(
    state = listState,
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(max = 380.dp)
      .padding(horizontal = 16.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    items(cues, key = { it.index }) { cue ->
      val isCurrent = cue.index == activeIndex
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isCurrent) CyanMuted.copy(alpha = 0.55f) else SlateSurface,
        border = BorderStroke(1.dp, if (isCurrent) ElectricCyan.copy(alpha = 0.7f) else HairlineBorder),
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .clickable { onSeekToCue(cue.startMs) }
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.Top
        ) {
          Text(
            text = Formatters.formatDuration((cue.startMs + syncOffsetMs).coerceAtLeast(0L)),
            style = MonoTimeStyle,
            color = ElectricCyan,
            modifier = Modifier.width(56.dp)
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = cue.text.replace('\n', ' '),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackSpeedSheet(
  currentSpeed: Float,
  onSelectSpeed: (Float) -> Unit,
  onDismiss: () -> Unit
) {
  val presets = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = ObsidianSurface,
    contentColor = MaterialTheme.colorScheme.onSurface
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 8.dp)
        .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(stringResource(R.string.label_playback_speed), style = MaterialTheme.typography.titleLarge)
        Text(
          text = Formatters.formatSpeed(currentSpeed),
          style = MonoTimeStyle.copy(fontSize = 16.sp),
          color = ElectricCyan
        )
      }
      Slider(
        value = currentSpeed,
        onValueChange = { onSelectSpeed((kotlin.math.round(it * 20f) / 20f).coerceIn(0.5f, 2.0f)) },
        valueRange = 0.5f..2.0f,
        colors = SliderDefaults.colors(
          thumbColor = ElectricCyan,
          activeTrackColor = ElectricCyan,
          inactiveTrackColor = SlateElevated
        )
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        presets.forEach { speed ->
          val selected = kotlin.math.abs(currentSpeed - speed) < 0.02f
          Surface(
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .clip(RoundedCornerShape(10.dp))
              .clickable { onSelectSpeed(speed) },
            shape = RoundedCornerShape(10.dp),
            color = if (selected) CyanMuted else SlateElevated,
            border = BorderStroke(1.dp, if (selected) ElectricCyan else HairlineBorder)
          ) {
            Box(contentAlignment = Alignment.Center) {
              Text(
                text = Formatters.formatSpeed(speed).removeSuffix("×"),
                style = MonoTimeStyle,
                color = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurface
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun StyledSubtitleText(
  text: String,
  prefs: SubtitleStylePrefs,
  modifier: Modifier = Modifier
) {
  val textColor = Color(prefs.colorPreset.argb)
  val bgColor = when (prefs.backgroundStyle) {
    SubtitleBackgroundStyle.TRANSLUCENT_PILL -> OledBlack.copy(alpha = 0.68f)
    SubtitleBackgroundStyle.SOLID_BOX -> OledBlack.copy(alpha = 0.94f)
    SubtitleBackgroundStyle.SHADOW_ONLY -> Color.Transparent
  }
  val shadow = if (prefs.backgroundStyle == SubtitleBackgroundStyle.SHADOW_ONLY) {
    Shadow(color = Color.Black, blurRadius = 8f)
  } else null

  Box(
    modifier = modifier
      .clip(RoundedCornerShape(8.dp))
      .background(bgColor)
      .padding(horizontal = 12.dp, vertical = 5.dp),
    contentAlignment = Alignment.Center
  ) {
    Text(
      text = text,
      color = textColor,
      fontSize = prefs.fontSizeSp.sp,
      lineHeight = (prefs.fontSizeSp * 1.28f).sp,
      fontWeight = FontWeight.Medium,
      textAlign = TextAlign.Center,
      style = MaterialTheme.typography.bodyLarge.copy(shadow = shadow)
    )
  }
}

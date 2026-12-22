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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.SubtitlesOff
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.SubtitleBackgroundStyle
import com.example.data.model.SubtitleColorPreset
import com.example.data.model.SubtitleStylePrefs
import com.example.data.model.TimedCue
import com.example.data.subtitle.TranslationState
import com.example.ui.theme.CinemaError
import com.example.ui.theme.CinemaSuccess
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
  onTranslateToArabic: (Long?) -> Unit,
  onCancelTranslation: () -> Unit,
  onDismissTranslation: () -> Unit,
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
        .padding(bottom = 20.dp)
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
          onTranslateToArabic = onTranslateToArabic,
          onCancelTranslation = onCancelTranslation,
          onDismissTranslation = onDismissTranslation,
          onImportSrt = onImportSrt,
          onExportSrt = onExportSrt,
          onShareSrt = onShareSrt,
          onDeleteTrack = onDeleteTrack
        )

        1 -> StyleAndSyncTabContent(
          prefs = uiState.prefs,
          isRtl = uiState.activeTrackLanguage == "ar",
          onAdjustSync = onAdjustSync,
          onResetSync = onResetSync,
          onFontSizeChange = onFontSizeChange,
          onColorPresetChange = onColorPresetChange,
          onBackgroundStyleChange = onBackgroundStyleChange,
          onBottomMarginChange = onBottomMarginChange
        )

        2 -> TranscriptTabContent(
          cues = uiState.cues,
          isRtl = uiState.activeTrackLanguage == "ar",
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
  onTranslateToArabic: (Long?) -> Unit,
  onCancelTranslation: () -> Unit,
  onDismissTranslation: () -> Unit,
  onImportSrt: () -> Unit,
  onExportSrt: (Long) -> Unit,
  onShareSrt: (Long) -> Unit,
  onDeleteTrack: (Long) -> Unit
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(14.dp)
      .verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    Button(
      onClick = onGenerateEnglish,
      shape = RoundedCornerShape(12.dp),
      colors = ButtonDefaults.buttonColors(
        containerColor = ElectricCyan,
        contentColor = OnElectricCyan
      ),
      modifier = Modifier
        .fillMaxWidth()
        .height(48.dp)
        .testTag("sheet_generate_subtitles_button")
    ) {
      Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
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

    // Translate to Arabic action + live progress
    val trState = uiState.translationState
    val showTrCard = trState !is TranslationState.Idle && when (trState) {
      is TranslationState.DownloadingModel -> trState.videoUri == uiState.videoUri
      is TranslationState.Translating -> trState.videoUri == uiState.videoUri
      is TranslationState.Completed -> trState.videoUri == uiState.videoUri
      is TranslationState.Error -> trState.videoUri == uiState.videoUri
      TranslationState.Idle -> false
    }

    if (showTrCard) {
      TranslationProgressCard(
        state = trState,
        onCancel = onCancelTranslation,
        onDismiss = onDismissTranslation
      )
    } else {
      val englishTrackId = uiState.firstTranslatableEnglishTrackId
      OutlinedButton(
        onClick = { onTranslateToArabic(englishTrackId) },
        enabled = englishTrackId != null,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
          1.dp,
          if (englishTrackId != null) ElectricCyan.copy(alpha = 0.65f) else HairlineBorder
        ),
        modifier = Modifier
          .fillMaxWidth()
          .height(48.dp)
          .testTag("translate_to_arabic_button")
      ) {
        Icon(
          Icons.Rounded.Translate,
          contentDescription = null,
          tint = if (englishTrackId != null) ElectricCyan else TextSecondary,
          modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
          text = "Translate Subtitles to Arabic (العربية)",
          color = if (englishTrackId != null) ElectricCyan else TextSecondary,
          fontWeight = FontWeight.Medium
        )
      }
    }

    OutlinedButton(
      onClick = onImportSrt,
      shape = RoundedCornerShape(12.dp),
      border = BorderStroke(1.dp, HairlineBorder),
      modifier = Modifier
        .fillMaxWidth()
        .height(48.dp)
        .testTag("import_srt_button")
    ) {
      Icon(Icons.Rounded.FileOpen, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(8.dp))
      Text(stringResource(R.string.action_import_srt), color = MaterialTheme.colorScheme.onSurface)
    }

    Spacer(Modifier.height(2.dp))

    TrackOptionRow(
      title = stringResource(R.string.label_subtitles_off),
      subtitle = "Hide subtitle overlay",
      selected = uiState.activeTrackId == null,
      leadingIcon = {
        Icon(
          Icons.Rounded.SubtitlesOff,
          contentDescription = null,
          tint = if (uiState.activeTrackId == null) ElectricCyan else TextSecondary,
          modifier = Modifier.size(20.dp)
        )
      },
      onClick = { onSelectTrack(null) }
    )

    uiState.tracks.forEach { track ->
      val selected = uiState.activeTrackId == track.id
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) CyanMuted.copy(alpha = 0.45f) else SlateSurface,
        border = BorderStroke(1.dp, if (selected) ElectricCyan.copy(alpha = 0.7f) else HairlineBorder),
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .clickable { onSelectTrack(track.id) }
      ) {
        Column(modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 2.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = when {
                selected -> Icons.Rounded.Check
                track.languageCode == "ar" -> Icons.Rounded.Translate
                else -> Icons.Rounded.AutoAwesome
              },
              contentDescription = null,
              tint = if (selected) ElectricCyan else TextSecondary,
              modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = track.label,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                color = MaterialTheme.colorScheme.onSurface
              )
              Text(
                text = "${track.cueCount} cues · ${track.languageCode.uppercase()}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                color = TextSecondary
              )
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
          ) {
            if (track.languageCode != "ar") {
              TextButton(onClick = { onTranslateToArabic(track.id) }) {
                Icon(Icons.Rounded.Translate, null, tint = ElectricCyan, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("AR", color = ElectricCyan, fontSize = 12.sp)
              }
            }
            TextButton(onClick = { onExportSrt(track.id) }) {
              Icon(Icons.Rounded.SaveAlt, null, tint = ElectricCyan, modifier = Modifier.size(15.dp))
              Spacer(Modifier.width(4.dp))
              Text("Save .SRT", color = ElectricCyan, fontSize = 12.sp)
            }
            TextButton(onClick = { onShareSrt(track.id) }) {
              Icon(Icons.Rounded.IosShare, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(15.dp))
              Spacer(Modifier.width(4.dp))
              Text("Share", color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp)
            }
            IconButton(onClick = { onDeleteTrack(track.id) }) {
              Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.action_delete_track), tint = CinemaError, modifier = Modifier.size(18.dp))
            }
          }
        }
      }
    }
  }
}

@Composable
private fun TranslationProgressCard(
  state: TranslationState,
  onCancel: () -> Unit,
  onDismiss: () -> Unit
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = SlateElevated,
    border = BorderStroke(
      1.dp,
      when (state) {
        is TranslationState.Error -> CinemaError.copy(alpha = 0.65f)
        is TranslationState.Completed -> CinemaSuccess.copy(alpha = 0.65f)
        else -> ElectricCyan.copy(alpha = 0.55f)
      }
    ),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("translation_progress_card")
  ) {
    when (state) {
      is TranslationState.DownloadingModel -> {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            color = ElectricCyan,
            strokeWidth = 2.dp
          )
          Spacer(Modifier.width(10.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text("Preparing Arabic translator…", style = MaterialTheme.typography.labelLarge)
            Text("One-time on-device model download (~30 MB)", style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.5.sp), color = TextSecondary)
          }
          IconButton(onClick = onCancel) {
            Icon(Icons.Rounded.Close, stringResource(R.string.action_cancel), tint = TextSecondary)
          }
        }
      }

      is TranslationState.Translating -> {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Translate, null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
              text = "Translating to Arabic (${state.done}/${state.total})",
              style = MaterialTheme.typography.labelLarge,
              modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onCancel) {
              Icon(Icons.Rounded.Close, stringResource(R.string.action_cancel), tint = TextSecondary)
            }
          }
          LinearProgressIndicator(
            progress = { state.progress },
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

      is TranslationState.Completed -> {
        Row(
          modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(Icons.Rounded.Check, null, tint = CinemaSuccess, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          Text(
            text = "Arabic subtitles ready (${state.cueCount} cues)",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f)
          )
          IconButton(onClick = onDismiss) {
            Icon(Icons.Rounded.Close, stringResource(R.string.action_done), tint = TextSecondary)
          }
        }
      }

      is TranslationState.Error -> {
        Row(
          modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(Icons.Rounded.ErrorOutline, null, tint = CinemaError, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          Text(
            text = state.message,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
            color = CinemaError,
            modifier = Modifier.weight(1f)
          )
          IconButton(onClick = onDismiss) {
            Icon(Icons.Rounded.Close, stringResource(R.string.action_done), tint = TextSecondary)
          }
        }
      }

      TranslationState.Idle -> Unit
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
    shape = RoundedCornerShape(12.dp),
    color = if (selected) CyanMuted.copy(alpha = 0.45f) else SlateSurface,
    border = BorderStroke(1.dp, if (selected) ElectricCyan.copy(alpha = 0.7f) else HairlineBorder),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      leadingIcon()
      Spacer(Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp))
        Text(text = subtitle, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp), color = TextSecondary)
      }
      if (selected) {
        Icon(Icons.Rounded.Check, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
      }
    }
  }
}

@Composable
private fun StyleAndSyncTabContent(
  prefs: SubtitleStylePrefs,
  isRtl: Boolean,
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
      .padding(14.dp)
      .verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(74.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(OledBlack)
        .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp)),
      contentAlignment = Alignment.Center
    ) {
      StyledSubtitleText(
        text = if (isRtl) "الترجمة العربية جاهزة بدون تعقيد." else "The future belongs to offline clarity.",
        prefs = prefs,
        isRtl = isRtl
      )
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(stringResource(R.string.label_sync_offset), style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp))
        Text(
          text = Formatters.formatSyncOffset(prefs.syncOffsetMs),
          style = MonoTimeStyle,
          color = ElectricCyan
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        SyncStepButton("−500", Modifier.weight(1f)) { onAdjustSync(-500L) }
        SyncStepButton("−100", Modifier.weight(1f)) { onAdjustSync(-100L) }
        SyncStepButton("0", Modifier.weight(0.8f), highlighted = prefs.syncOffsetMs == 0L) { onResetSync() }
        SyncStepButton("+100", Modifier.weight(1f)) { onAdjustSync(100L) }
        SyncStepButton("+500", Modifier.weight(1f)) { onAdjustSync(500L) }
      }
    }

    Column {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(R.string.label_text_size), style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp))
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

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(stringResource(R.string.label_color_preset), style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SubtitleColorPreset.entries.forEach { preset ->
          val selected = prefs.colorPreset == preset
          FilterChip(
            selected = selected,
            onClick = { onColorPresetChange(preset) },
            leadingIcon = {
              Box(
                modifier = Modifier
                  .size(12.dp)
                  .clip(CircleShape)
                  .background(Color(preset.argb))
                  .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
              )
            },
            label = { Text(preset.label, fontSize = 12.sp) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = CyanMuted,
              selectedLabelColor = ElectricCyan
            )
          )
        }
      }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(stringResource(R.string.label_background_style), style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SubtitleBackgroundStyle.entries.forEach { style ->
          val selected = prefs.backgroundStyle == style
          FilterChip(
            selected = selected,
            onClick = { onBackgroundStyleChange(style) },
            label = { Text(style.label, fontSize = 12.sp) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = CyanMuted,
              selectedLabelColor = ElectricCyan
            )
          )
        }
      }
    }

    Column {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(R.string.label_bottom_margin), style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp))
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
        style = MonoTimeStyle.copy(fontSize = 11.5.sp),
        color = if (highlighted) ElectricCyan else MaterialTheme.colorScheme.onSurface
      )
    }
  }
}

@Composable
private fun TranscriptTabContent(
  cues: List<TimedCue>,
  isRtl: Boolean,
  currentPositionMs: Long,
  syncOffsetMs: Long,
  onSeekToCue: (Long) -> Unit
) {
  if (cues.isEmpty()) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(200.dp)
        .padding(24.dp),
      contentAlignment = Alignment.Center
    ) {
      Text(
        text = "No active subtitle track.\nGenerate English subtitles, translate to Arabic, or import an .SRT file to browse cues.",
        style = MaterialTheme.typography.bodyMedium,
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
      .heightIn(max = 360.dp)
      .padding(horizontal = 14.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(5.dp)
  ) {
    items(cues, key = { it.index }) { cue ->
      val isCurrent = cue.index == activeIndex
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isCurrent) CyanMuted.copy(alpha = 0.55f) else SlateSurface,
        border = BorderStroke(1.dp, if (isCurrent) ElectricCyan.copy(alpha = 0.7f) else HairlineBorder),
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(10.dp))
          .clickable { onSeekToCue(cue.startMs) }
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
          verticalAlignment = Alignment.Top
        ) {
          Text(
            text = Formatters.formatDuration((cue.startMs + syncOffsetMs).coerceAtLeast(0L)),
            style = MonoTimeStyle.copy(fontSize = 11.sp),
            color = ElectricCyan,
            modifier = Modifier.width(52.dp)
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = cue.text.replace('\n', ' '),
            style = MaterialTheme.typography.bodyMedium.copy(
              textDirection = if (isRtl) TextDirection.Rtl else TextDirection.Ltr
            ),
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
        .padding(horizontal = 18.dp, vertical = 6.dp)
        .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(stringResource(R.string.label_playback_speed), style = MaterialTheme.typography.titleMedium)
        Text(
          text = Formatters.formatSpeed(currentSpeed),
          style = MonoTimeStyle.copy(fontSize = 15.sp),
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
        horizontalArrangement = Arrangement.spacedBy(5.dp)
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
                style = MonoTimeStyle.copy(fontSize = 11.5.sp),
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
  isRtl: Boolean = false,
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
      style = MaterialTheme.typography.bodyLarge.copy(
        shadow = shadow,
        textDirection = if (isRtl) TextDirection.Rtl else TextDirection.Ltr
      )
    )
  }
}

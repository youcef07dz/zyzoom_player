package com.f2w.subframe.ui.library

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.f2w.subframe.BuildConfig
import com.f2w.subframe.R
import com.f2w.subframe.data.model.AppLanguage
import com.f2w.subframe.data.model.StorageOverview
import com.f2w.subframe.data.model.SubtitleStylePrefs
import com.f2w.subframe.data.model.TranscriptionMode
import com.f2w.subframe.data.model.VideoDecoderMode
import com.f2w.subframe.data.subtitle.SttLanguageCatalog
import com.f2w.subframe.ui.theme.CinemaError
import com.f2w.subframe.ui.theme.CyanMuted
import com.f2w.subframe.ui.theme.ElectricCyan
import com.f2w.subframe.ui.theme.HairlineBorder
import com.f2w.subframe.ui.theme.MonoTimeStyle
import com.f2w.subframe.ui.theme.ObsidianSurface
import com.f2w.subframe.ui.theme.OledBlack
import com.f2w.subframe.ui.theme.SlateElevated
import com.f2w.subframe.ui.theme.SlateSurface
import com.f2w.subframe.ui.theme.TextSecondary
import com.f2w.subframe.util.AppSecurity
import com.f2w.subframe.util.Formatters
import com.f2w.subframe.util.UpdateCheckState
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
  prefs: SubtitleStylePrefs,
  storageOverview: StorageOverview,
  isClearingThumbnailCache: Boolean,
  updateCheckState: UpdateCheckState,
  onRefreshStorageOverview: () -> Unit,
  onClearThumbnailCache: () -> Unit,
  onAppLanguageChange: (AppLanguage) -> Unit,
  onVideoDecoderModeChange: (VideoDecoderMode) -> Unit,
  onTranscriptionModeChange: (TranscriptionMode) -> Unit,
  onVolumeBoostChange: (Int) -> Unit,
  onSetOrChangePinClick: () -> Unit,
  onRemovePinClick: () -> Unit,
  onBiometricLockChange: (Boolean) -> Unit,
  onGithubRepoChange: (String) -> Unit,
  onCheckForUpdates: (String) -> Unit,
  onOpenLanguages: () -> Unit,
  onOpenTranslateLanguages: () -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val biometricAvailable = remember(context) { AppSecurity.isBiometricAvailable(context) }
  var repoInput by remember(prefs.githubRepo) { mutableStateOf(prefs.githubRepo) }

  LaunchedEffect(Unit) {
    onRefreshStorageOverview()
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
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp)
        .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      // Header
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
          text = stringResource(R.string.title_settings),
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

      // 1. App Language (English / Arabic RTL)
      SettingsSectionCard {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(Icons.Rounded.Language, null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
          Column {
            Text(
              text = "App Language",
              style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp),
              color = MaterialTheme.colorScheme.onSurface
            )
            Text(
              text = "Switches interface text and RTL layout",
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          AppLanguage.entries.forEach { lang ->
            val selected = prefs.appLanguage == lang
            SelectablePill(
              label = lang.label,
              selected = selected,
              onClick = { onAppLanguageChange(lang) },
              modifier = Modifier
                .weight(1f)
                .testTag("settings_app_lang_${lang.name.lowercase()}")
            )
          }
        }
      }

      // 2. Private Folder Lock (PIN + Biometric)
      SettingsSectionCard {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(Icons.Rounded.Lock, null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.title_pin_lock),
              style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp),
              color = MaterialTheme.colorScheme.onSurface
            )
            val lockedCount = prefs.lockedFolderUris.size
            val statusText = when {
              !prefs.hasPin -> "No PIN configured yet"
              lockedCount == 0 -> "PIN active · no locked folders"
              lockedCount == 1 -> "PIN active · 1 folder locked"
              else -> "PIN active · $lockedCount folders locked"
            }
            Text(
              text = statusText,
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Button(
            onClick = onSetOrChangePinClick,
            colors = ButtonDefaults.buttonColors(
              containerColor = CyanMuted,
              contentColor = ElectricCyan
            ),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
              .weight(1f)
              .testTag("settings_set_pin_button")
          ) {
            Text(if (prefs.hasPin) "Change PIN" else "Set 4-Digit PIN")
          }
          if (prefs.hasPin) {
            OutlinedButton(
              onClick = onRemovePinClick,
              border = BorderStroke(0.75.dp, CinemaError.copy(alpha = 0.6f)),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.testTag("settings_remove_pin_button")
            ) {
              Text("Remove", color = CinemaError)
            }
          }
        }

        if (biometricAvailable && prefs.hasPin) {
          HorizontalDivider(color = HairlineBorder.copy(alpha = 0.6f))
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(Icons.Rounded.Fingerprint, null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Biometric Unlock",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurface
              )
              Text(
                text = "Allow fingerprint / face unlock for locked folders",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
              )
            }
            Switch(
              checked = prefs.biometricLockEnabled,
              onCheckedChange = onBiometricLockChange,
              colors = SwitchDefaults.colors(
                checkedThumbColor = OledBlack,
                checkedTrackColor = ElectricCyan
              ),
              modifier = Modifier.testTag("settings_biometric_switch")
            )
          }
        }
      }

      // 3. Playback & Decoder section
      SettingsSectionCard {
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
            SelectablePill(
              label = mode.shortLabel,
              selected = prefs.videoDecoderMode == mode,
              onClick = { onVideoDecoderModeChange(mode) },
              modifier = Modifier
                .weight(1f)
                .testTag("settings_decoder_${mode.name.lowercase()}")
            )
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
            SelectablePill(
              label = mode.label,
              selected = prefs.transcriptionMode == mode,
              onClick = { onTranscriptionModeChange(mode) },
              modifier = Modifier
                .weight(1f)
                .testTag("settings_transcription_${mode.name.lowercase()}")
            )
          }
        }

        HorizontalDivider(color = HairlineBorder.copy(alpha = 0.6f))

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(Icons.Rounded.VolumeUp, null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text(
            text = "Volume Boost",
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
          )
          Text(
            text = "${prefs.volumeBoostPercent}%",
            style = MonoTimeStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
            color = ElectricCyan
          )
        }
        Slider(
          value = prefs.volumeBoostPercent.toFloat(),
          onValueChange = { raw ->
            val snapped = ((raw / 25f).roundToInt() * 25).coerceIn(100, 500)
            onVolumeBoostChange(snapped)
          },
          valueRange = 100f..500f,
          colors = SliderDefaults.colors(
            thumbColor = ElectricCyan,
            activeTrackColor = ElectricCyan,
            inactiveTrackColor = SlateElevated
          ),
          modifier = Modifier.testTag("settings_volume_boost_slider")
        )
      }

      // 4. Offline Languages link row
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

      // 5. Full Cache & Storage Overview
      SettingsSectionCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(Icons.Rounded.Storage, null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text(
            text = "Storage & Cache",
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
          )
          Text(
            text = Formatters.formatFileSize(storageOverview.totalMeasuredBytes),
            style = MonoTimeStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            color = ElectricCyan
          )
        }

        // Thumbnails row + Clear button
        val thumbSize = if (storageOverview.thumbnailBytes <= 0L) "0 B" else Formatters.formatFileSize(storageOverview.thumbnailBytes)
        val thumbWord = if (storageOverview.thumbnailCount == 1) "file" else "files"
        val canClearThumbs = !isClearingThumbnailCache &&
          (storageOverview.thumbnailCount > 0 || storageOverview.thumbnailBytes > 0L)

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(Icons.Rounded.Image, null, tint = TextSecondary, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Thumbnail Cache",
              style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
              color = MaterialTheme.colorScheme.onSurface
            )
            Text(
              text = "${storageOverview.thumbnailCount} $thumbWord · $thumbSize",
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
              enabled = canClearThumbs,
              modifier = Modifier.testTag("settings_clear_thumbnail_cache_button")
            ) {
              Icon(
                imageVector = Icons.Rounded.DeleteSweep,
                contentDescription = null,
                tint = if (canClearThumbs) CinemaError else TextSecondary.copy(alpha = 0.5f),
                modifier = Modifier.size(17.dp)
              )
              Spacer(Modifier.width(4.dp))
              Text(
                text = "Clear",
                color = if (canClearThumbs) CinemaError else TextSecondary.copy(alpha = 0.5f)
              )
            }
          }
        }

        HorizontalDivider(color = HairlineBorder.copy(alpha = 0.5f))

        // Speech models row
        val sttSize = if (storageOverview.sttModelBytes <= 0L) "0 B" else Formatters.formatFileSize(storageOverview.sttModelBytes)
        val sttWord = if (storageOverview.sttModelCount == 1) "model" else "models"
        StorageRowItem(
          icon = Icons.Rounded.GraphicEq,
          title = "Offline Speech Models",
          subtitle = "${storageOverview.sttModelCount} $sttWord · $sttSize",
          actionLabel = "Manage",
          onAction = onOpenLanguages
        )

        HorizontalDivider(color = HairlineBorder.copy(alpha = 0.5f))

        // Translation models row
        val trWord = if (storageOverview.translationModelCount == 1) "pack" else "packs"
        StorageRowItem(
          icon = Icons.Rounded.Translate,
          title = "Translation Packs",
          subtitle = "${storageOverview.translationModelCount} $trWord downloaded (ML Kit)",
          actionLabel = "Manage",
          onAction = onOpenTranslateLanguages
        )
      }

      // 6. App Version & GitHub Releases Update Check
      SettingsSectionCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(Icons.Rounded.SystemUpdate, null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "App Updates",
              style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp),
              color = MaterialTheme.colorScheme.onSurface
            )
            Text(
              text = "SubFrame v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary
            )
          }
        }

        OutlinedTextField(
          value = repoInput,
          onValueChange = {
            repoInput = it
            onGithubRepoChange(it)
          },
          singleLine = true,
          label = { Text("GitHub repo (owner/repo)") },
          placeholder = { Text("e.g. yourname/subframe") },
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = ElectricCyan,
            unfocusedBorderColor = HairlineBorder,
            focusedLabelColor = ElectricCyan,
            cursorColor = ElectricCyan
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_github_repo_input")
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Button(
            onClick = { onCheckForUpdates(repoInput) },
            enabled = updateCheckState !is UpdateCheckState.Checking,
            colors = ButtonDefaults.buttonColors(
              containerColor = CyanMuted,
              contentColor = ElectricCyan
            ),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.testTag("settings_check_updates_button")
          ) {
            if (updateCheckState is UpdateCheckState.Checking) {
              CircularProgressIndicator(
                modifier = Modifier.size(15.dp),
                color = ElectricCyan,
                strokeWidth = 2.dp
              )
              Spacer(Modifier.width(8.dp))
              Text("Checking…")
            } else {
              Text("Check for Updates")
            }
          }

          if (updateCheckState is UpdateCheckState.UpdateAvailable) {
            OutlinedButton(
              onClick = {
                runCatching {
                  context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(updateCheckState.releaseUrl))
                  )
                }
              },
              border = BorderStroke(0.75.dp, ElectricCyan.copy(alpha = 0.7f)),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.testTag("settings_download_update_button")
            ) {
              Icon(Icons.Rounded.OpenInBrowser, null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Download", color = ElectricCyan)
            }
          }
        }

        val statusMessage = when (updateCheckState) {
          UpdateCheckState.Idle -> null
          UpdateCheckState.Checking -> null
          is UpdateCheckState.UpToDate -> "You're up to date (v${updateCheckState.currentVersion})" to ElectricCyan
          is UpdateCheckState.UpdateAvailable -> "New release ${updateCheckState.latestVersion} available!" to ElectricCyan
          is UpdateCheckState.Error -> updateCheckState.message to CinemaError
        }
        if (statusMessage != null) {
          Text(
            text = statusMessage.first,
            style = MaterialTheme.typography.labelSmall,
            color = statusMessage.second
          )
        }
      }
    }
  }
}

@Composable
private fun SettingsSectionCard(
  content: @Composable () -> Unit
) {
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
      content()
    }
  }
}

@Composable
private fun SelectablePill(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(9.dp),
    color = if (selected) CyanMuted else SlateElevated,
    border = BorderStroke(
      width = if (selected) 1.dp else 0.5.dp,
      color = if (selected) ElectricCyan.copy(alpha = 0.75f) else HairlineBorder
    ),
    onClick = onClick,
    modifier = modifier
  ) {
    Row(
      modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

@Composable
private fun StorageRowItem(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
  actionLabel: String,
  onAction: () -> Unit
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(icon, null, tint = TextSecondary, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
        color = MaterialTheme.colorScheme.onSurface
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary
      )
    }
    TextButton(onClick = onAction) {
      Text(actionLabel, color = ElectricCyan)
    }
  }
}

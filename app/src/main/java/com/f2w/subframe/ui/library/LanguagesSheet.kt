package com.f2w.subframe.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.f2w.subframe.R
import com.f2w.subframe.data.subtitle.LanguageModelState
import com.f2w.subframe.data.subtitle.SttLanguage
import com.f2w.subframe.data.subtitle.SttLanguageCatalog
import com.f2w.subframe.data.subtitle.TranslationLanguage
import com.f2w.subframe.data.subtitle.TranslationLanguageCatalog
import com.f2w.subframe.data.subtitle.TranslationModelState
import com.f2w.subframe.ui.theme.CinemaError
import com.f2w.subframe.ui.theme.CinemaSuccess
import com.f2w.subframe.ui.theme.CyanMuted
import com.f2w.subframe.ui.theme.ElectricCyan
import com.f2w.subframe.ui.theme.HairlineBorder
import com.f2w.subframe.ui.theme.MonoTimeStyle
import com.f2w.subframe.ui.theme.ObsidianSurface
import com.f2w.subframe.ui.theme.OnElectricCyan
import com.f2w.subframe.ui.theme.SlateElevated
import com.f2w.subframe.ui.theme.SlateSurface
import com.f2w.subframe.ui.theme.TextSecondary
import com.f2w.subframe.ui.theme.TextTertiary

enum class LanguagesSheetTab(val label: String) {
  SPEECH("Speech (Vosk)"),
  TRANSLATE("Translate (ML Kit)")
}

private sealed interface DeleteLanguagePrompt {
  data object None : DeleteLanguagePrompt
  data class Speech(val language: SttLanguage, val hasBackup: Boolean) : DeleteLanguagePrompt
  data class Translate(val language: TranslationLanguage) : DeleteLanguagePrompt
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguagesSheet(
  initialTab: LanguagesSheetTab = LanguagesSheetTab.SPEECH,
  selectedLanguageCode: String,
  modelStates: Map<String, LanguageModelState>,
  selectedTranslateLanguageCode: String,
  translationModelStates: Map<String, TranslationModelState>,
  onSelectLanguage: (String) -> Unit,
  onDownloadLanguage: (String) -> Unit,
  onCancelDownload: (String) -> Unit,
  onUnpackSavedLanguage: (String) -> Unit,
  onRestoreFromZipClick: () -> Unit,
  onDeleteLanguage: (code: String, deleteBackup: Boolean) -> Unit,
  onSelectTranslateLanguage: (String) -> Unit,
  onDownloadTranslateLanguage: (String) -> Unit,
  onCancelTranslateDownload: (String) -> Unit,
  onDeleteTranslateLanguage: (String) -> Unit,
  onDismiss: () -> Unit
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var selectedTabIdx by remember(initialTab) { mutableIntStateOf(initialTab.ordinal) }
  var deletePrompt by remember { mutableStateOf<DeleteLanguagePrompt>(DeleteLanguagePrompt.None) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = ObsidianSurface,
    contentColor = MaterialTheme.colorScheme.onSurface
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(bottom = 16.dp)
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Icon(
          imageVector = if (selectedTabIdx == 0) Icons.Rounded.Language else Icons.Rounded.Translate,
          contentDescription = null,
          tint = ElectricCyan,
          modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.title_offline_languages),
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
            color = MaterialTheme.colorScheme.onSurface
          )
          Text(
            text = "Manual download only · Works fully offline once ready",
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.5.sp),
            color = TextSecondary
          )
        }
        IconButton(
          onClick = onDismiss,
          modifier = Modifier.testTag("languages_sheet_close")
        ) {
          Icon(Icons.Rounded.Close, stringResource(R.string.action_done), tint = TextSecondary)
        }
      }

      TabRow(
        selectedTabIndex = selectedTabIdx,
        containerColor = Color.Transparent,
        contentColor = ElectricCyan,
        indicator = { tabPositions ->
          if (selectedTabIdx < tabPositions.size) {
            TabRowDefaults.SecondaryIndicator(
              modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTabIdx]),
              color = ElectricCyan
            )
          }
        },
        modifier = Modifier.padding(top = 4.dp)
      ) {
        LanguagesSheetTab.entries.forEachIndexed { idx, tab ->
          Tab(
            selected = selectedTabIdx == idx,
            onClick = { selectedTabIdx = idx },
            text = {
              Text(
                text = tab.label,
                color = if (selectedTabIdx == idx) ElectricCyan else TextSecondary,
                fontWeight = if (selectedTabIdx == idx) FontWeight.SemiBold else FontWeight.Normal,
                fontSize = 13.sp
              )
            },
            modifier = Modifier.testTag("languages_tab_${tab.name.lowercase()}")
          )
        }
      }

      if (selectedTabIdx == LanguagesSheetTab.SPEECH.ordinal) {
        // Durable storage notice + Restore action for post-uninstall reinstalls
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = CyanMuted.copy(alpha = 0.35f),
          border = BorderStroke(0.75.dp, ElectricCyan.copy(alpha = 0.45f)),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(
              imageVector = Icons.Rounded.FolderZip,
              contentDescription = null,
              tint = ElectricCyan,
              modifier = Modifier.size(19.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Saved to Download/SubFrame/<lang>",
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                color = MaterialTheme.colorScheme.onSurface
              )
              Text(
                text = "Kept safe if you uninstall SubFrame. Restore any saved ZIP anytime.",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                color = TextSecondary
              )
            }
            Spacer(Modifier.width(6.dp))
            OutlinedButton(
              onClick = onRestoreFromZipClick,
              shape = RoundedCornerShape(9.dp),
              border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f)),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
              modifier = Modifier
                .height(48.dp)
                .testTag("restore_language_zip_button")
            ) {
              Icon(Icons.Rounded.Restore, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(15.dp))
              Spacer(Modifier.width(4.dp))
              Text("Restore", color = ElectricCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
          }
        }

        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 430.dp),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
          verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
          items(
            items = SttLanguageCatalog.languages,
            key = { it.code },
            contentType = { "stt_language_row" }
          ) { lang ->
            val state = modelStates[lang.code]
              ?: if (lang.isBundled) LanguageModelState.Bundled else LanguageModelState.NotInstalled
            val isSelected = selectedLanguageCode == lang.code
            LanguageModelRow(
              language = lang,
              state = state,
              isSelected = isSelected,
              onSelect = { onSelectLanguage(lang.code) },
              onDownload = { onDownloadLanguage(lang.code) },
              onCancel = { onCancelDownload(lang.code) },
              onUnpack = { onUnpackSavedLanguage(lang.code) },
              onRequestDelete = {
                val hasBackup = (state as? LanguageModelState.Ready)?.savedInDownloads == true ||
                  state is LanguageModelState.SavedInDownloads
                deletePrompt = DeleteLanguagePrompt.Speech(lang, hasBackup)
              }
            )
          }
        }
      } else {
        // Translate (ML Kit) manual download info banner
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = CyanMuted.copy(alpha = 0.35f),
          border = BorderStroke(0.75.dp, ElectricCyan.copy(alpha = 0.45f)),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(
              imageVector = Icons.Rounded.Translate,
              contentDescription = null,
              tint = ElectricCyan,
              modifier = Modifier.size(19.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "On-device subtitle translation",
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                color = MaterialTheme.colorScheme.onSurface
              )
              Text(
                text = "Download both source and target languages (~30 MB each) manually. Stored by Google ML Kit.",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                color = TextSecondary
              )
            }
          }
        }

        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 430.dp),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
          verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
          items(
            items = TranslationLanguageCatalog.languages,
            key = { it.code },
            contentType = { "translate_language_row" }
          ) { lang ->
            val state = translationModelStates[lang.code] ?: TranslationModelState.NotDownloaded
            val isTarget = selectedTranslateLanguageCode == lang.code
            TranslationLanguageRow(
              language = lang,
              state = state,
              isTarget = isTarget,
              onSelectTarget = { onSelectTranslateLanguage(lang.code) },
              onDownload = { onDownloadTranslateLanguage(lang.code) },
              onCancel = { onCancelTranslateDownload(lang.code) },
              onRequestDelete = { deletePrompt = DeleteLanguagePrompt.Translate(lang) }
            )
          }
        }
      }
    }
  }

  when (val prompt = deletePrompt) {
    DeleteLanguagePrompt.None -> Unit
    is DeleteLanguagePrompt.Speech -> {
      val deleteTarget = prompt.language
      AlertDialog(
        onDismissRequest = { deletePrompt = DeleteLanguagePrompt.None },
        containerColor = SlateElevated,
        title = { Text("Remove ${deleteTarget.displayName}?") },
        text = {
          Text(
            text = if (prompt.hasBackup) {
              "Remove only the internal cache to keep your backup ZIP in ${deleteTarget.backupRelativePath}, or delete both."
            } else {
              "This removes the unpacked offline model from app storage."
            },
            color = TextSecondary
          )
        },
        confirmButton = {
          TextButton(
            onClick = {
              onDeleteLanguage(deleteTarget.code, false)
              deletePrompt = DeleteLanguagePrompt.None
            }
          ) {
            Text(if (prompt.hasBackup) "Keep Backup" else "Remove", color = ElectricCyan)
          }
        },
        dismissButton = {
          Row {
            if (prompt.hasBackup) {
              TextButton(
                onClick = {
                  onDeleteLanguage(deleteTarget.code, true)
                  deletePrompt = DeleteLanguagePrompt.None
                }
              ) {
                Text("Delete Both", color = CinemaError)
              }
            }
            TextButton(onClick = { deletePrompt = DeleteLanguagePrompt.None }) {
              Text("Cancel", color = TextSecondary)
            }
          }
        }
      )
    }

    is DeleteLanguagePrompt.Translate -> {
      val deleteTrTarget = prompt.language
      AlertDialog(
        onDismissRequest = { deletePrompt = DeleteLanguagePrompt.None },
        containerColor = SlateElevated,
        title = { Text("Delete ${deleteTrTarget.displayName} translation?") },
        text = {
          Text(
            text = "Frees ~${deleteTrTarget.approxSizeMb} MB. You can manually download it again anytime.",
            color = TextSecondary
          )
        },
        confirmButton = {
          TextButton(
            onClick = {
              onDeleteTranslateLanguage(deleteTrTarget.code)
              deletePrompt = DeleteLanguagePrompt.None
            }
          ) {
            Text("Delete", color = CinemaError)
          }
        },
        dismissButton = {
          TextButton(onClick = { deletePrompt = DeleteLanguagePrompt.None }) {
            Text("Cancel", color = TextSecondary)
          }
        }
      )
    }
  }
}

@Composable
private fun TranslationLanguageRow(
  language: TranslationLanguage,
  state: TranslationModelState,
  isTarget: Boolean,
  onSelectTarget: () -> Unit,
  onDownload: () -> Unit,
  onCancel: () -> Unit,
  onRequestDelete: () -> Unit
) {
  val isDownloaded = state is TranslationModelState.Downloaded
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = if (isTarget) CyanMuted.copy(alpha = 0.42f) else SlateSurface,
    border = BorderStroke(
      width = if (isTarget) 1.dp else 0.75.dp,
      color = if (isTarget) ElectricCyan.copy(alpha = 0.75f) else HairlineBorder
    ),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onSelectTarget)
      .testTag("tr_language_row_${language.code}")
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (isTarget) ElectricCyan else SlateElevated,
        modifier = Modifier.width(44.dp)
      ) {
        Box(
          modifier = Modifier.padding(vertical = 6.dp),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = language.shortTag,
            style = MonoTimeStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
            color = if (isTarget) OnElectricCyan else ElectricCyan,
            maxLines = 1
          )
        }
      }
      Spacer(Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Text(
            text = language.displayName,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          if (language.isRtl) {
            Surface(
              shape = RoundedCornerShape(4.dp),
              color = SlateElevated,
              border = BorderStroke(0.5.dp, HairlineBorder)
            ) {
              Text(
                text = "RTL",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = ElectricCyan,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
              )
            }
          }
        }
        val subtitle = when (state) {
          TranslationModelState.Downloaded -> "${language.nativeName} · Downloaded offline"
          TranslationModelState.Downloading -> "${language.nativeName} · Downloading model…"
          is TranslationModelState.Error -> state.message
          TranslationModelState.NotDownloaded -> "${language.nativeName} · ~${language.approxSizeMb} MB"
        }
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.5.sp),
          color = when (state) {
            TranslationModelState.Downloaded -> CinemaSuccess
            is TranslationModelState.Error -> CinemaError
            TranslationModelState.Downloading -> ElectricCyan
            TranslationModelState.NotDownloaded -> TextSecondary
          },
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
      }

      when (state) {
        TranslationModelState.Downloaded -> {
          Row(verticalAlignment = Alignment.CenterVertically) {
            if (isTarget) {
              Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Active target language",
                tint = ElectricCyan,
                modifier = Modifier.size(20.dp)
              )
            } else {
              TextButton(
                onClick = onSelectTarget,
                modifier = Modifier.height(48.dp)
              ) {
                Text("Use", color = ElectricCyan, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
              }
            }
            IconButton(
              onClick = onRequestDelete,
              modifier = Modifier.testTag("delete_tr_lang_${language.code}")
            ) {
              Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Delete ${language.displayName} translation model",
                tint = TextSecondary,
                modifier = Modifier.size(19.dp)
              )
            }
          }
        }

        TranslationModelState.Downloading -> {
          Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              color = ElectricCyan,
              strokeWidth = 2.dp
            )
            IconButton(
              onClick = onCancel,
              modifier = Modifier.testTag("cancel_tr_download_${language.code}")
            ) {
              Icon(Icons.Rounded.Close, stringResource(R.string.action_cancel), tint = CinemaError)
            }
          }
        }

        TranslationModelState.NotDownloaded, is TranslationModelState.Error -> {
          OutlinedButton(
            onClick = onDownload,
            shape = RoundedCornerShape(9.dp),
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            modifier = Modifier
              .height(48.dp)
              .testTag("download_tr_lang_${language.code}")
          ) {
            Icon(Icons.Rounded.Download, null, tint = ElectricCyan, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text("${language.approxSizeMb} MB", color = ElectricCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
          }
        }
      }
    }
  }
}

@Composable
private fun LanguageModelRow(
  language: SttLanguage,
  state: LanguageModelState,
  isSelected: Boolean,
  onSelect: () -> Unit,
  onDownload: () -> Unit,
  onCancel: () -> Unit,
  onUnpack: () -> Unit,
  onRequestDelete: () -> Unit
) {
  val isUsable = state is LanguageModelState.Bundled || state is LanguageModelState.Ready
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = if (isSelected) CyanMuted.copy(alpha = 0.42f) else SlateSurface,
    border = BorderStroke(
      width = if (isSelected) 1.dp else 0.75.dp,
      color = if (isSelected) ElectricCyan.copy(alpha = 0.75f) else HairlineBorder
    ),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .clickable(enabled = isUsable, onClick = onSelect)
      .testTag("language_row_${language.code}")
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = if (isSelected) ElectricCyan else SlateElevated,
          modifier = Modifier.width(44.dp)
        ) {
          Box(
            modifier = Modifier.padding(vertical = 6.dp),
            contentAlignment = Alignment.Center
          ) {
            Text(
              text = language.shortTag,
              style = MonoTimeStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
              color = if (isSelected) OnElectricCyan else ElectricCyan,
              maxLines = 1
            )
          }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Text(
              text = language.displayName,
              style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            if (language.isRtl) {
              Surface(
                shape = RoundedCornerShape(4.dp),
                color = SlateElevated,
                border = BorderStroke(0.5.dp, HairlineBorder)
              ) {
                Text(
                  text = "RTL",
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                  color = ElectricCyan,
                  modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
              }
            }
          }
          val subtitle = buildSubtitle(language, state)
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.5.sp),
            color = when (state) {
              is LanguageModelState.Error -> CinemaError
              is LanguageModelState.Ready -> CinemaSuccess
              is LanguageModelState.Bundled -> ElectricCyan.copy(alpha = 0.9f)
              else -> TextSecondary
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        }

        when (state) {
          LanguageModelState.Bundled -> {
            if (isSelected) {
              Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Active language",
                tint = ElectricCyan,
                modifier = Modifier
                  .padding(horizontal = 12.dp)
                  .size(22.dp)
              )
            } else {
              TextButton(
                onClick = onSelect,
                modifier = Modifier.height(48.dp)
              ) {
                Text("Use", color = ElectricCyan, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
              }
            }
          }

          is LanguageModelState.Ready -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
              if (isSelected) {
                Icon(
                  imageVector = Icons.Rounded.CheckCircle,
                  contentDescription = "Active language",
                  tint = ElectricCyan,
                  modifier = Modifier.size(20.dp)
                )
              } else {
                TextButton(
                  onClick = onSelect,
                  modifier = Modifier.height(48.dp)
                ) {
                  Text("Use", color = ElectricCyan, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
              }
              IconButton(
                onClick = onRequestDelete,
                modifier = Modifier.testTag("delete_lang_${language.code}")
              ) {
                Icon(
                  imageVector = Icons.Rounded.DeleteOutline,
                  contentDescription = "Remove ${language.displayName}",
                  tint = TextSecondary,
                  modifier = Modifier.size(19.dp)
                )
              }
            }
          }

          is LanguageModelState.SavedInDownloads -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Button(
                onClick = onUnpack,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = OnElectricCyan),
                shape = RoundedCornerShape(9.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier
                  .height(48.dp)
                  .testTag("unpack_lang_${language.code}")
              ) {
                Icon(Icons.Rounded.SaveAlt, null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Unpack", fontSize = 12.sp, fontWeight = FontWeight.Bold)
              }
              IconButton(onClick = onRequestDelete) {
                Icon(
                  imageVector = Icons.Rounded.DeleteOutline,
                  contentDescription = "Delete saved ${language.displayName}",
                  tint = TextSecondary,
                  modifier = Modifier.size(18.dp)
                )
              }
            }
          }

          is LanguageModelState.Downloading -> {
            IconButton(
              onClick = onCancel,
              modifier = Modifier.testTag("cancel_download_${language.code}")
            ) {
              Icon(Icons.Rounded.Close, stringResource(R.string.action_cancel), tint = CinemaError)
            }
          }

          LanguageModelState.Extracting -> {
            Box(
              modifier = Modifier.size(48.dp),
              contentAlignment = Alignment.Center
            ) {
              CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = ElectricCyan,
                strokeWidth = 2.dp
              )
            }
          }

          LanguageModelState.NotInstalled, is LanguageModelState.Error -> {
            OutlinedButton(
              onClick = onDownload,
              shape = RoundedCornerShape(9.dp),
              border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
              modifier = Modifier
                .height(48.dp)
                .testTag("download_lang_${language.code}")
            ) {
              Icon(Icons.Rounded.Download, null, tint = ElectricCyan, modifier = Modifier.size(15.dp))
              Spacer(Modifier.width(4.dp))
              Text("${language.approxSizeMb} MB", color = ElectricCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
          }
        }
      }

      if (state is LanguageModelState.Downloading) {
        Column(
          modifier = Modifier.padding(end = 6.dp),
          verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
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
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text(
              text = "Saving to ${language.backupRelativePath}",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
              color = TextTertiary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f)
            )
            Text(
              text = "${formatMb(state.bytesRead)} / ${formatMb(state.totalBytes)}",
              style = MonoTimeStyle.copy(fontSize = 10.sp),
              color = ElectricCyan
            )
          }
        }
      }
    }
  }
}

private fun buildSubtitle(language: SttLanguage, state: LanguageModelState): String = when (state) {
  LanguageModelState.Bundled -> "${language.nativeName} · Built-in offline model"
  is LanguageModelState.Ready -> {
    val saved = if (state.savedInDownloads) " · Backed up in ${language.backupRelativePath}" else " · Ready offline"
    "${language.nativeName}$saved"
  }
  is LanguageModelState.SavedInDownloads -> {
    "${language.nativeName} · Found in ${language.backupRelativePath} (${formatMb(state.sizeBytes)})"
  }
  is LanguageModelState.Downloading -> "${language.nativeName} · Downloading ${(state.progress * 100).toInt()}%"
  LanguageModelState.Extracting -> "${language.nativeName} · Unpacking for offline use…"
  is LanguageModelState.Error -> state.message
  LanguageModelState.NotInstalled -> {
    val notePart = if (language.note.isNotBlank()) " · ${language.note}" else ""
    "${language.nativeName}$notePart · ~${language.approxSizeMb} MB"
  }
}

private fun formatMb(bytes: Long): String {
  if (bytes <= 0L) return "0 MB"
  val mb = bytes / (1024.0 * 1024.0)
  return if (mb >= 100) "${mb.toInt()} MB" else String.format(java.util.Locale.US, "%.1f MB", mb)
}

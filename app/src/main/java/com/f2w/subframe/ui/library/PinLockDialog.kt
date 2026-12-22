package com.f2w.subframe.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.f2w.subframe.R
import com.f2w.subframe.ui.theme.CinemaError
import com.f2w.subframe.ui.theme.ElectricCyan
import com.f2w.subframe.ui.theme.HairlineBorder
import com.f2w.subframe.ui.theme.MonoTimeStyle
import com.f2w.subframe.ui.theme.ObsidianSurface
import com.f2w.subframe.ui.theme.SlateElevated
import com.f2w.subframe.ui.theme.TextSecondary

enum class PinDialogMode {
  VERIFY,
  SET_NEW,
  REMOVE
}

@Composable
fun PinLockDialog(
  mode: PinDialogMode,
  title: String,
  subtitle: String,
  showBiometricButton: Boolean,
  onVerifyPin: (String) -> Boolean,
  onSetNewPin: (String) -> Unit,
  onBiometricClick: () -> Unit,
  onDismiss: () -> Unit
) {
  var enteredPin by remember { mutableStateOf("") }
  var confirmStage by remember { mutableStateOf(false) }
  var firstPin by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }

  fun handleDigit(digit: String) {
    if (enteredPin.length >= 4) return
    errorText = null
    val next = enteredPin + digit
    enteredPin = next
    if (next.length == 4) {
      when (mode) {
        PinDialogMode.VERIFY, PinDialogMode.REMOVE -> {
          if (!onVerifyPin(next)) {
            errorText = "Incorrect PIN. Try again."
            enteredPin = ""
          }
        }
        PinDialogMode.SET_NEW -> {
          if (!confirmStage) {
            firstPin = next
            enteredPin = ""
            confirmStage = true
          } else {
            if (next == firstPin) {
              onSetNewPin(next)
            } else {
              errorText = "PINs do not match. Start again."
              firstPin = ""
              enteredPin = ""
              confirmStage = false
            }
          }
        }
      }
    }
  }

  val promptSubtitle = when {
    errorText != null -> errorText!!
    mode == PinDialogMode.SET_NEW && confirmStage -> "Confirm your 4-digit PIN"
    else -> subtitle
  }

  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = ObsidianSurface,
      border = BorderStroke(1.dp, HairlineBorder),
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Surface(
          shape = CircleShape,
          color = ElectricCyan.copy(alpha = 0.14f),
          modifier = Modifier.size(44.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Lock, null, tint = ElectricCyan, modifier = Modifier.size(22.dp))
          }
        }
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
          color = MaterialTheme.colorScheme.onSurface
        )
        Text(
          text = promptSubtitle,
          style = MaterialTheme.typography.bodySmall,
          color = if (errorText != null) CinemaError else TextSecondary
        )

        // 4 PIN dots
        Row(
          horizontalArrangement = Arrangement.spacedBy(14.dp),
          modifier = Modifier.padding(vertical = 4.dp)
        ) {
          repeat(4) { index ->
            val filled = index < enteredPin.length
            Box(
              modifier = Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(if (filled) ElectricCyan else SlateElevated)
            )
          }
        }

        // Compact numeric keypad
        val rows = listOf(
          listOf("1", "2", "3"),
          listOf("4", "5", "6"),
          listOf("7", "8", "9")
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
              row.forEach { digit ->
                PinKeyButton(
                  label = digit,
                  onClick = { handleDigit(digit) },
                  modifier = Modifier.testTag("pin_key_$digit")
                )
              }
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (showBiometricButton) {
              Surface(
                shape = CircleShape,
                color = SlateElevated,
                modifier = Modifier
                  .size(58.dp)
                  .clip(CircleShape)
                  .clickable(onClick = onBiometricClick)
                  .testTag("pin_biometric_button")
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(Icons.Rounded.Fingerprint, "Use biometric", tint = ElectricCyan, modifier = Modifier.size(26.dp))
                }
              }
            } else {
              Spacer(Modifier.size(58.dp))
            }
            PinKeyButton(
              label = "0",
              onClick = { handleDigit("0") },
              modifier = Modifier.testTag("pin_key_0")
            )
            Surface(
              shape = CircleShape,
              color = SlateElevated,
              modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .clickable {
                  if (enteredPin.isNotEmpty()) {
                    enteredPin = enteredPin.dropLast(1)
                    errorText = null
                  }
                }
                .testTag("pin_key_backspace")
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.Backspace, "Backspace", tint = TextSecondary, modifier = Modifier.size(20.dp))
              }
            }
          }
        }

        TextButton(onClick = onDismiss) {
          Text(stringResource(R.string.action_cancel), color = TextSecondary)
        }
      }
    }
  }
}

@Composable
private fun PinKeyButton(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = CircleShape,
    color = SlateElevated,
    border = BorderStroke(0.5.dp, HairlineBorder),
    modifier = modifier
      .size(58.dp)
      .clip(CircleShape)
      .clickable(onClick = onClick)
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = label,
        style = MonoTimeStyle.copy(fontSize = 20.sp, fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onSurface
      )
    }
  }
}

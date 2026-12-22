package com.f2w.subframe.util

import android.app.Activity
import android.content.Context
import android.content.DialogInterface
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

object AppSecurity {
  fun generateSalt(): String {
    val bytes = ByteArray(16)
    SecureRandom().nextBytes(bytes)
    return Base64.encodeToString(bytes, Base64.NO_WRAP)
  }

  fun hashPin(pin: String, salt: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val input = "$salt:$pin".toByteArray(Charsets.UTF_8)
    var hash = digest.digest(input)
    // Light stretching so offline brute-force of a 4-digit PIN is slower
    repeat(1000) {
      digest.reset()
      digest.update(hash)
      hash = digest.digest(salt.toByteArray(Charsets.UTF_8))
    }
    return Base64.encodeToString(hash, Base64.NO_WRAP)
  }

  fun verifyPin(pin: String, salt: String, expectedHash: String): Boolean {
    if (salt.isBlank() || expectedHash.isBlank()) return false
    val candidate = hashPin(pin, salt)
    return MessageDigest.isEqual(
      candidate.toByteArray(Charsets.UTF_8),
      expectedHash.toByteArray(Charsets.UTF_8)
    )
  }

  fun isBiometricAvailable(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val mgr = context.getSystemService(BiometricManager::class.java) ?: return false
      mgr.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
        BiometricManager.BIOMETRIC_SUCCESS
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val mgr = context.getSystemService(BiometricManager::class.java) ?: return false
      @Suppress("DEPRECATION")
      mgr.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
    } else {
      context.packageManager.hasSystemFeature("android.hardware.fingerprint")
    }
  }

  fun showBiometricPrompt(
    activity: Activity,
    title: String,
    subtitle: String,
    negativeLabel: String,
    onSuccess: () -> Unit,
    onFallbackToPin: () -> Unit
  ) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
      onFallbackToPin()
      return
    }
    runCatching {
      val cancelSignal = CancellationSignal()
      val prompt = BiometricPrompt.Builder(activity)
        .setTitle(title)
        .setSubtitle(subtitle)
        .setNegativeButton(
          negativeLabel,
          activity.mainExecutor,
          DialogInterface.OnClickListener { _, _ -> onFallbackToPin() }
        )
        .build()

      prompt.authenticate(
        cancelSignal,
        activity.mainExecutor,
        object : BiometricPrompt.AuthenticationCallback() {
          override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
            onSuccess()
          }

          override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
            if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED) {
              onFallbackToPin()
            }
          }
        }
      )
    }.onFailure {
      onFallbackToPin()
    }
  }
}

package com.f2w.subframe.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.Build
import com.f2w.subframe.data.model.AppLanguage
import java.util.Locale

tailrec fun Context.findActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}

/**
 * Lightweight synchronous SharedPreferences mirror for [AppLanguage] so
 * [android.app.Activity.attachBaseContext] can apply the chosen locale and RTL
 * configuration before Compose starts — without swapping LocalContext to a bare
 * ContextImpl mid-composition (which crashes ModalBottomSheet, PlayerView, and
 * BiometricPrompt when switching to Arabic).
 */
object LocalePrefs {
  private const val PREFS_NAME = "subframe_locale_mirror"
  private const val KEY_APP_LANGUAGE = "app_language"

  fun getSavedLanguage(context: Context): AppLanguage {
    val raw = runCatching {
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(KEY_APP_LANGUAGE, null)
    }.getOrNull() ?: return AppLanguage.SYSTEM
    return runCatching { AppLanguage.valueOf(raw) }.getOrDefault(AppLanguage.SYSTEM)
  }

  fun saveLanguage(context: Context, language: AppLanguage) {
    runCatching {
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_APP_LANGUAGE, language.name)
        .commit()
    }
  }

  fun wrapContextWithLocale(base: Context): Context {
    val language = getSavedLanguage(base)
    if (language == AppLanguage.SYSTEM) return base
    val locale = Locale.forLanguageTag(language.tag)
    Locale.setDefault(locale)
    val config = Configuration(base.resources.configuration)
    config.setLocale(locale)
    config.setLayoutDirection(locale)
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
      base.createConfigurationContext(config)
    } else {
      @Suppress("DEPRECATION")
      base.resources.updateConfiguration(config, base.resources.displayMetrics)
      base
    }
  }
}

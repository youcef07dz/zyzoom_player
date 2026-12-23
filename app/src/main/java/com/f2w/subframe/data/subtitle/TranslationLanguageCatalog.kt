package com.f2w.subframe.data.subtitle

import androidx.compose.runtime.Immutable
import com.google.mlkit.nl.translate.TranslateLanguage

@Immutable
data class TranslationLanguage(
  val code: String,
  val mlKitCode: String,
  val displayName: String,
  val nativeName: String,
  val isRtl: Boolean = false,
  val approxSizeMb: Int = 30
) {
  val shortTag: String
    get() = code.uppercase()

  val archiveName: String
    get() = "mlkit-translate-$code.zip"

  val backupRelativePath: String
    get() = "${TranslationLanguageCatalog.SUBFRAME_TRANSLATIONS_ROOT}/$code"
}

object TranslationLanguageCatalog {
  const val SUBFRAME_TRANSLATIONS_ROOT = "Download/SubFrame/translations"

  val languages: List<TranslationLanguage> = listOf(
    TranslationLanguage("ar", TranslateLanguage.ARABIC, "Arabic", "العربية", isRtl = true),
    TranslationLanguage("en", TranslateLanguage.ENGLISH, "English", "English"),
    TranslationLanguage("fr", TranslateLanguage.FRENCH, "French", "Français"),
    TranslationLanguage("es", TranslateLanguage.SPANISH, "Spanish", "Español"),
    TranslationLanguage("de", TranslateLanguage.GERMAN, "German", "Deutsch"),
    TranslationLanguage("it", TranslateLanguage.ITALIAN, "Italian", "Italiano"),
    TranslationLanguage("pt", TranslateLanguage.PORTUGUESE, "Portuguese", "Português"),
    TranslationLanguage("ru", TranslateLanguage.RUSSIAN, "Russian", "Русский"),
    TranslationLanguage("tr", TranslateLanguage.TURKISH, "Turkish", "Türkçe"),
    TranslationLanguage("hi", TranslateLanguage.HINDI, "Hindi", "हिन्दी"),
    TranslationLanguage("zh", TranslateLanguage.CHINESE, "Chinese", "中文"),
    TranslationLanguage("ja", TranslateLanguage.JAPANESE, "Japanese", "日本語"),
    TranslationLanguage("ko", TranslateLanguage.KOREAN, "Korean", "한국어"),
    TranslationLanguage("nl", TranslateLanguage.DUTCH, "Dutch", "Nederlands"),
    TranslationLanguage("fa", TranslateLanguage.PERSIAN, "Persian", "فارسی", isRtl = true),
    TranslationLanguage("uk", TranslateLanguage.UKRAINIAN, "Ukrainian", "Українська"),
    TranslationLanguage("pl", TranslateLanguage.POLISH, "Polish", "Polski"),
    TranslationLanguage("sv", TranslateLanguage.SWEDISH, "Swedish", "Svenska"),
    TranslationLanguage("el", TranslateLanguage.GREEK, "Greek", "Ελληνικά"),
    TranslationLanguage("he", TranslateLanguage.HEBREW, "Hebrew", "עברית", isRtl = true),
    TranslationLanguage("ur", TranslateLanguage.URDU, "Urdu", "اردو", isRtl = true),
    TranslationLanguage("id", TranslateLanguage.INDONESIAN, "Indonesian", "Bahasa Indonesia"),
    TranslationLanguage("vi", TranslateLanguage.VIETNAMESE, "Vietnamese", "Tiếng Việt"),
    TranslationLanguage("th", TranslateLanguage.THAI, "Thai", "ไทย")
  )

  private val byCode: Map<String, TranslationLanguage> = languages.associateBy { it.code }
  private val byMlKit: Map<String, TranslationLanguage> = languages.associateBy { it.mlKitCode }

  fun findByCode(code: String): TranslationLanguage {
    val normalized = normalizeCode(code)
    return byCode[normalized] ?: byCode["ar"] ?: languages.first()
  }

  fun findByMlKitCode(mlKitCode: String): TranslationLanguage? = byMlKit[mlKitCode]

  fun normalizeCode(code: String): String {
    val lower = code.trim().lowercase()
    return when {
      lower.startsWith("ar") -> "ar"
      lower == "cn" -> "zh"
      lower.startsWith("zh") -> "zh"
      lower.startsWith("en") -> "en"
      lower.contains('-') -> lower.substringBefore('-')
      else -> lower
    }
  }
}

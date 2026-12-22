package com.f2w.subframe.data.subtitle

import androidx.compose.runtime.Immutable

@Immutable
data class SttLanguage(
  val code: String,
  val displayName: String,
  val nativeName: String,
  val isRtl: Boolean = false,
  val isBundled: Boolean = false,
  val modelDirName: String,
  val archiveName: String,
  val downloadUrl: String,
  val approxSizeMb: Int,
  val note: String = ""
) {
  val shortTag: String
    get() = code.uppercase()

  val backupRelativePath: String
    get() = "Download/SubFrame/$code"
}

object SttLanguageCatalog {
  private const val BASE_URL = "https://alphacephei.com/vosk/models/"
  const val SUBFRAME_DOWNLOADS_ROOT = "Download/SubFrame"

  val languages: List<SttLanguage> = listOf(
    SttLanguage(
      code = "en",
      displayName = "English (US)",
      nativeName = "English",
      isBundled = true,
      modelDirName = "vosk-model-en-us",
      archiveName = "vosk-model-small-en-us-0.15.zip",
      downloadUrl = "${BASE_URL}vosk-model-small-en-us-0.15.zip",
      approxSizeMb = 40,
      note = "Built in · Fast"
    ),
    SttLanguage(
      code = "en-hd",
      displayName = "English (HD Accurate)",
      nativeName = "English · HD",
      modelDirName = "vosk-model-en-us-0.22-lgraph",
      archiveName = "vosk-model-en-us-0.22-lgraph.zip",
      downloadUrl = "${BASE_URL}vosk-model-en-us-0.22-lgraph.zip",
      approxSizeMb = 128,
      note = "Higher accuracy"
    ),
    SttLanguage(
      code = "ar",
      displayName = "Arabic (MSA)",
      nativeName = "العربية",
      isRtl = true,
      modelDirName = "vosk-model-ar-mgb2-0.4",
      archiveName = "vosk-model-ar-mgb2-0.4.zip",
      downloadUrl = "${BASE_URL}vosk-model-ar-mgb2-0.4.zip",
      approxSizeMb = 318,
      note = "Modern Standard Arabic"
    ),
    SttLanguage(
      code = "ar-tn",
      displayName = "Arabic (Tunisian)",
      nativeName = "الدارجة التونسية",
      isRtl = true,
      modelDirName = "vosk-model-small-ar-tn-0.1-linto",
      archiveName = "vosk-model-small-ar-tn-0.1-linto.zip",
      downloadUrl = "${BASE_URL}vosk-model-small-ar-tn-0.1-linto.zip",
      approxSizeMb = 158,
      note = "Tunisian dialect"
    ),
    SttLanguage(
      code = "fr",
      displayName = "French",
      nativeName = "Français",
      modelDirName = "vosk-model-small-fr-0.22",
      archiveName = "vosk-model-small-fr-0.22.zip",
      downloadUrl = "${BASE_URL}vosk-model-small-fr-0.22.zip",
      approxSizeMb = 41
    ),
    SttLanguage(
      code = "es",
      displayName = "Spanish",
      nativeName = "Español",
      modelDirName = "vosk-model-small-es-0.42",
      archiveName = "vosk-model-small-es-0.42.zip",
      downloadUrl = "${BASE_URL}vosk-model-small-es-0.42.zip",
      approxSizeMb = 39
    ),
    SttLanguage(
      code = "de",
      displayName = "German",
      nativeName = "Deutsch",
      modelDirName = "vosk-model-small-de-0.15",
      archiveName = "vosk-model-small-de-0.15.zip",
      downloadUrl = "${BASE_URL}vosk-model-small-de-0.15.zip",
      approxSizeMb = 45
    ),
    SttLanguage(
      code = "it",
      displayName = "Italian",
      nativeName = "Italiano",
      modelDirName = "vosk-model-small-it-0.22",
      archiveName = "vosk-model-small-it-0.22.zip",
      downloadUrl = "${BASE_URL}vosk-model-small-it-0.22.zip",
      approxSizeMb = 48
    ),
    SttLanguage(
      code = "pt",
      displayName = "Portuguese",
      nativeName = "Português",
      modelDirName = "vosk-model-small-pt-0.3",
      archiveName = "vosk-model-small-pt-0.3.zip",
      downloadUrl = "${BASE_URL}vosk-model-small-pt-0.3.zip",
      approxSizeMb = 31
    ),
    SttLanguage(
      code = "ru",
      displayName = "Russian",
      nativeName = "Русский",
      modelDirName = "vosk-model-small-ru-0.22",
      archiveName = "vosk-model-small-ru-0.22.zip",
      downloadUrl = "${BASE_URL}vosk-model-small-ru-0.22.zip",
      approxSizeMb = 45
    ),
    SttLanguage(
      code = "tr",
      displayName = "Turkish",
      nativeName = "Türkçe",
      modelDirName = "vosk-model-small-tr-0.3",
      archiveName = "vosk-model-small-tr-0.3.zip",
      downloadUrl = "${BASE_URL}vosk-model-small-tr-0.3.zip",
      approxSizeMb = 35
    ),
    SttLanguage(
      code = "hi",
      displayName = "Hindi",
      nativeName = "हिन्दी",
      modelDirName = "vosk-model-small-hi-0.22",
      archiveName = "vosk-model-small-hi-0.22.zip",
      downloadUrl = "${BASE_URL}vosk-model-small-hi-0.22.zip",
      approxSizeMb = 42
    ),
    SttLanguage(
      code = "zh",
      displayName = "Chinese",
      nativeName = "中文",
      modelDirName = "vosk-model-small-cn-0.22",
      archiveName = "vosk-model-small-cn-0.22.zip",
      downloadUrl = "${BASE_URL}vosk-model-small-cn-0.22.zip",
      approxSizeMb = 42
    ),
    SttLanguage(
      code = "ja",
      displayName = "Japanese",
      nativeName = "日本語",
      modelDirName = "vosk-model-small-ja-0.22",
      archiveName = "vosk-model-small-ja-0.22.zip",
      downloadUrl = "${BASE_URL}vosk-model-small-ja-0.22.zip",
      approxSizeMb = 48
    ),
    SttLanguage(
      code = "ko",
      displayName = "Korean",
      nativeName = "한국어",
      modelDirName = "vosk-model-small-ko-0.22",
      archiveName = "vosk-model-small-ko-0.22.zip",
      downloadUrl = "${BASE_URL}vosk-model-small-ko-0.22.zip",
      approxSizeMb = 82
    ),
    SttLanguage(
      code = "nl",
      displayName = "Dutch",
      nativeName = "Nederlands",
      modelDirName = "vosk-model-small-nl-0.22",
      archiveName = "vosk-model-small-nl-0.22.zip",
      downloadUrl = "${BASE_URL}vosk-model-small-nl-0.22.zip",
      approxSizeMb = 39
    ),
    SttLanguage(
      code = "fa",
      displayName = "Persian",
      nativeName = "فارسی",
      isRtl = true,
      modelDirName = "vosk-model-small-fa-0.42",
      archiveName = "vosk-model-small-fa-0.42.zip",
      downloadUrl = "${BASE_URL}vosk-model-small-fa-0.42.zip",
      approxSizeMb = 53
    ),
    SttLanguage(
      code = "uk",
      displayName = "Ukrainian",
      nativeName = "Українська",
      modelDirName = "vosk-model-small-uk-v3-small",
      archiveName = "vosk-model-small-uk-v3-small.zip",
      downloadUrl = "${BASE_URL}vosk-model-small-uk-v3-small.zip",
      approxSizeMb = 133
    )
  )

  private val byCode: Map<String, SttLanguage> = languages.associateBy { it.code }

  fun findByCode(code: String): SttLanguage = byCode[code] ?: languages.first()

  fun findByArchiveName(fileName: String): SttLanguage? {
    val clean = fileName.trim().lowercase()
    return languages.firstOrNull { !it.isBundled && it.archiveName.lowercase() == clean }
      ?: languages.firstOrNull { !it.isBundled && clean.contains(it.modelDirName.lowercase()) }
  }

  fun isRtlLanguage(code: String): Boolean {
    val lower = code.lowercase()
    return lower == "ar" || lower.startsWith("ar-") || lower == "fa" || lower == "he" || lower == "ur"
  }
}

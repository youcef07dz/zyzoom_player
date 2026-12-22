package com.f2w.subframe.util

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

@Immutable
sealed interface UpdateCheckState {
  data object Idle : UpdateCheckState
  data object Checking : UpdateCheckState
  data class UpToDate(val currentVersion: String) : UpdateCheckState
  data class UpdateAvailable(
    val latestVersion: String,
    val releaseUrl: String,
    val notes: String
  ) : UpdateCheckState
  data class Error(val message: String) : UpdateCheckState
}

object AppUpdateChecker {
  private val REPO_SLUG_REGEX = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")

  fun normalizeRepoSlug(raw: String): String {
    return raw.trim()
      .removePrefix("https://github.com/")
      .removePrefix("http://github.com/")
      .removePrefix("github.com/")
      .trim('/')
  }

  suspend fun checkLatestRelease(rawRepo: String, currentVersion: String): UpdateCheckState =
    withContext(Dispatchers.IO) {
      val repo = normalizeRepoSlug(rawRepo)
      if (!REPO_SLUG_REGEX.matches(repo)) {
        return@withContext UpdateCheckState.Error("Enter your GitHub repo as owner/repo first")
      }
      var conn: HttpURLConnection? = null
      try {
        val url = URL("https://api.github.com/repos/$repo/releases/latest")
        conn = (url.openConnection() as HttpURLConnection).apply {
          requestMethod = "GET"
          connectTimeout = 8_000
          readTimeout = 8_000
          setRequestProperty("Accept", "application/vnd.github+json")
          setRequestProperty("User-Agent", "SubFrame-Android")
        }
        val code = conn.responseCode
        if (code == 404) {
          return@withContext UpdateCheckState.Error("No published releases found for $repo")
        }
        if (code !in 200..299) {
          return@withContext UpdateCheckState.Error("GitHub returned HTTP $code")
        }
        val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val json = JSONObject(body)
        val tagName = json.optString("tag_name").trim()
        val htmlUrl = json.optString("html_url").trim()
          .ifBlank { "https://github.com/$repo/releases/latest" }
        val notes = json.optString("body").trim().take(180)
        if (tagName.isBlank()) {
          return@withContext UpdateCheckState.Error("Release tag missing in response")
        }
        if (isNewerVersion(tagName, currentVersion)) {
          UpdateCheckState.UpdateAvailable(
            latestVersion = tagName,
            releaseUrl = htmlUrl,
            notes = notes
          )
        } else {
          UpdateCheckState.UpToDate(currentVersion)
        }
      } catch (_: Throwable) {
        UpdateCheckState.Error("Could not reach GitHub — check your connection")
      } finally {
        conn?.disconnect()
      }
    }

  internal fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
    val remoteParts = parseNumericParts(remoteTag)
    val localParts = parseNumericParts(currentVersion)
    val maxLen = maxOf(remoteParts.size, localParts.size)
    for (i in 0 until maxLen) {
      val r = remoteParts.getOrElse(i) { 0 }
      val l = localParts.getOrElse(i) { 0 }
      if (r != l) return r > l
    }
    return false
  }

  private fun parseNumericParts(version: String): List<Int> {
    val cleaned = version.trim().removePrefix("v").removePrefix("V")
    return cleaned.split('.', '-', '_')
      .mapNotNull { it.takeWhile(Char::isDigit).toIntOrNull() }
  }
}

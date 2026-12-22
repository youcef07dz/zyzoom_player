package com.f2w.subframe.data.subtitle

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext

@Immutable
sealed interface LanguageModelState {
  data object Bundled : LanguageModelState
  data object NotInstalled : LanguageModelState
  data class SavedInDownloads(val sizeBytes: Long) : LanguageModelState
  data class Downloading(
    val progress: Float,
    val bytesRead: Long,
    val totalBytes: Long
  ) : LanguageModelState
  data object Extracting : LanguageModelState
  data class Ready(val savedInDownloads: Boolean, val diskBytes: Long) : LanguageModelState
  data class Error(val message: String) : LanguageModelState
}

/**
 * Manages manual download, durable backup in Download/SubFrame/<language>/,
 * restore-after-reinstall via SAF, and local unpacked model caching for native Vosk loading.
 */
class VoskModelManager(private val context: Context) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val activeJobs = ConcurrentHashMap<String, Job>()

  private val _states = MutableStateFlow<Map<String, LanguageModelState>>(
    SttLanguageCatalog.languages.associate { lang ->
      lang.code to if (lang.isBundled) LanguageModelState.Bundled else LanguageModelState.NotInstalled
    }
  )
  val modelStates: StateFlow<Map<String, LanguageModelState>> = _states.asStateFlow()

  private val modelsCacheRoot: File
    get() = File(context.filesDir, "vosk-models").also { it.mkdirs() }

  init {
    refreshStates()
  }

  fun refreshStates() {
    scope.launch {
      val updated = LinkedHashMap<String, LanguageModelState>(SttLanguageCatalog.languages.size)
      for (lang in SttLanguageCatalog.languages) {
        // Keep active download/extract state untouched
        val current = _states.value[lang.code]
        if (current is LanguageModelState.Downloading || current is LanguageModelState.Extracting) {
          updated[lang.code] = current
          continue
        }
        updated[lang.code] = inspectLanguageState(lang)
      }
      _states.value = updated
    }
  }

  fun isLanguageReady(code: String): Boolean {
    val lang = SttLanguageCatalog.findByCode(code)
    if (lang.isBundled) return true
    return isValidModelDir(localModelDir(lang))
  }

  fun getState(code: String): LanguageModelState {
    return _states.value[code] ?: LanguageModelState.NotInstalled
  }

  /**
   * Returns a native filesystem directory path ready to pass into Vosk's Model(path).
   * Automatically unpacks bundled English or a durable backup archive found in Download/SubFrame/<lang>.
   */
  suspend fun resolveReadyModelDir(languageCode: String): File = withContext(Dispatchers.IO) {
    val lang = SttLanguageCatalog.findByCode(languageCode)
    if (lang.isBundled) {
      return@withContext VoskModelUnpacker.ensureModelReady(context)
    }

    val cachedDir = localModelDir(lang)
    if (isValidModelDir(cachedDir)) {
      return@withContext cachedDir
    }

    // Check if the durable zip already exists in Download/SubFrame/<lang> and unpack it offline
    val backup = findBackupArchive(lang)
    if (backup != null) {
      setState(lang.code, LanguageModelState.Extracting)
      try {
        backup.openInputStream().use { stream ->
          extractVoskZipToDir(stream, cachedDir)
        }
        setState(lang.code, LanguageModelState.Ready(savedInDownloads = true, diskBytes = backup.sizeBytes))
        return@withContext cachedDir
      } catch (e: CancellationException) {
        setState(lang.code, inspectLanguageState(lang))
        throw e
      } catch (t: Throwable) {
        setState(lang.code, LanguageModelState.Error(t.message ?: "Failed to unpack saved model."))
        throw t
      }
    }

    throw IOException(
      "${lang.displayName} model is not installed. Open Languages to download it to Download/SubFrame/${lang.code}."
    )
  }

  fun startManualDownload(languageCode: String, onFinished: ((Result<SttLanguage>) -> Unit)? = null) {
    val lang = SttLanguageCatalog.findByCode(languageCode)
    if (lang.isBundled) {
      onFinished?.invoke(Result.success(lang))
      return
    }
    if (activeJobs[lang.code]?.isActive == true) return

    var job: Job? = null
    job = scope.launch(start = CoroutineStart.LAZY) {
      var pendingMediaUri: Uri? = null
      var tempLegacyFile: File? = null
      try {
        val approxTotal = lang.approxSizeMb.toLong() * 1024L * 1024L
        setState(lang.code, LanguageModelState.Downloading(0f, 0L, approxTotal))

        val connection = openWithRedirects(lang.downloadUrl)
        try {
          val contentLength = connection.contentLengthLong.takeIf { it > 0L } ?: approxTotal
          val outputInfo = createBackupOutput(lang)
          pendingMediaUri = outputInfo.mediaStorePendingUri
          tempLegacyFile = outputInfo.legacyTempFile

          var totalRead = 0L
          var lastEmitMs = 0L
          BufferedInputStream(connection.inputStream, 32 * 1024).use { input ->
            BufferedOutputStream(outputInfo.outputStream, 32 * 1024).use { output ->
              val buffer = ByteArray(32 * 1024)
              var read: Int
              while (input.read(buffer).also { read = it } != -1) {
                coroutineContext.ensureActive()
                output.write(buffer, 0, read)
                totalRead += read
                val now = System.currentTimeMillis()
                if (now - lastEmitMs >= 120L) {
                  lastEmitMs = now
                  val pct = if (contentLength > 0) {
                    (totalRead.toFloat() / contentLength.toFloat()).coerceIn(0f, 0.99f)
                  } else 0f
                  setState(lang.code, LanguageModelState.Downloading(pct, totalRead, contentLength))
                }
              }
              output.flush()
            }
          }

          if (totalRead < 1024L * 1024L) {
            throw IOException("Downloaded file is too small or incomplete.")
          }

          // Finalize durable file in Download/SubFrame/<lang>/
          val finalSize = finalizeBackupOutput(outputInfo, totalRead)
          pendingMediaUri = null
          tempLegacyFile = null

          // Unpack to internal filesDir for native Vosk C++ execution
          setState(lang.code, LanguageModelState.Extracting)
          val backup = findBackupArchive(lang)
            ?: throw IOException("Saved model archive could not be reopened from Download/SubFrame/${lang.code}.")
          val targetDir = localModelDir(lang)
          backup.openInputStream().use { stream ->
            extractVoskZipToDir(stream, targetDir)
          }

          setState(
            lang.code,
            LanguageModelState.Ready(
              savedInDownloads = true,
              diskBytes = if (finalSize > 0L) finalSize else backup.sizeBytes
            )
          )
          onFinished?.invoke(Result.success(lang))
        } finally {
          connection.disconnect()
        }
      } catch (_: CancellationException) {
        cleanupIncompleteDownload(pendingMediaUri, tempLegacyFile)
        if (activeJobs[lang.code] === job) {
          setState(lang.code, inspectLanguageState(lang))
        }
      } catch (t: Throwable) {
        cleanupIncompleteDownload(pendingMediaUri, tempLegacyFile)
        val msg = when {
          t.message?.contains("404") == true -> "Model archive not found on server."
          t.message?.isNotBlank() == true -> t.message!!
          else -> "Download failed. Check internet connection and storage space."
        }
        if (activeJobs[lang.code] === job) {
          setState(lang.code, LanguageModelState.Error(msg))
          onFinished?.invoke(Result.failure(IOException(msg, t)))
        }
      } finally {
        job?.let { activeJobs.remove(lang.code, it) }
      }
    }
    activeJobs[lang.code] = job
    job.start()
  }

  fun cancelDownload(languageCode: String) {
    activeJobs.remove(languageCode)?.cancel()
  }

  /**
   * Unpacks an existing backup zip located in Download/SubFrame/<lang>/ without re-downloading.
   */
  fun unpackSavedBackup(languageCode: String, onFinished: ((Result<SttLanguage>) -> Unit)? = null) {
    val lang = SttLanguageCatalog.findByCode(languageCode)
    if (activeJobs[lang.code]?.isActive == true) return

    var job: Job? = null
    job = scope.launch(start = CoroutineStart.LAZY) {
      try {
        val backup = findBackupArchive(lang)
          ?: throw IOException("No saved archive found in Download/SubFrame/${lang.code}.")
        setState(lang.code, LanguageModelState.Extracting)
        backup.openInputStream().use { stream ->
          extractVoskZipToDir(stream, localModelDir(lang))
        }
        setState(lang.code, LanguageModelState.Ready(savedInDownloads = true, diskBytes = backup.sizeBytes))
        onFinished?.invoke(Result.success(lang))
      } catch (_: CancellationException) {
        if (activeJobs[lang.code] === job) {
          setState(lang.code, inspectLanguageState(lang))
        }
      } catch (t: Throwable) {
        val msg = t.message?.takeIf { it.isNotBlank() } ?: "Could not unpack saved model."
        if (activeJobs[lang.code] === job) {
          setState(lang.code, LanguageModelState.Error(msg))
          onFinished?.invoke(Result.failure(IOException(msg, t)))
        }
      } finally {
        job?.let { activeJobs.remove(lang.code, it) }
      }
    }
    activeJobs[lang.code] = job
    job.start()
  }

  /**
   * Restores a model archive selected by the user via SAF (e.g. from Download/SubFrame/<lang>/
   * after uninstalling and reinstalling the app).
   */
  suspend fun restoreFromZipUri(
    zipUri: Uri,
    explicitLanguageCode: String? = null
  ): Result<SttLanguage> = withContext(Dispatchers.IO) {
    val fileName = queryDisplayName(zipUri) ?: zipUri.lastPathSegment.orEmpty()
    val lang = explicitLanguageCode?.let { SttLanguageCatalog.findByCode(it) }
      ?: SttLanguageCatalog.findByArchiveName(fileName)
      ?: return@withContext Result.failure(
        IOException("Unrecognized model file \"$fileName\". Select a Vosk model zip from Download/SubFrame.")
      )

    if (lang.isBundled) {
      return@withContext Result.success(lang)
    }

    setState(lang.code, LanguageModelState.Extracting)
    try {
      val inputStream = context.contentResolver.openInputStream(zipUri)
        ?: throw IOException("Cannot read the selected archive.")
      inputStream.use { stream ->
        extractVoskZipToDir(stream, localModelDir(lang))
      }
      val size = queryFileSize(zipUri)
      setState(
        lang.code,
        LanguageModelState.Ready(
          savedInDownloads = findBackupArchive(lang) != null || zipUri.toString().contains("SubFrame", ignoreCase = true),
          diskBytes = size
        )
      )
      Result.success(lang)
    } catch (e: CancellationException) {
      setState(lang.code, inspectLanguageState(lang))
      throw e
    } catch (t: Throwable) {
      val msg = t.message?.takeIf { it.isNotBlank() } ?: "Failed to restore language model."
      setState(lang.code, LanguageModelState.Error(msg))
      Result.failure(IOException(msg, t))
    }
  }

  fun deleteModel(languageCode: String, deleteBackupInDownloads: Boolean, onDone: (() -> Unit)? = null) {
    val lang = SttLanguageCatalog.findByCode(languageCode)
    if (lang.isBundled) return
    cancelDownload(lang.code)
    scope.launch {
      runCatching {
        localModelDir(lang).deleteRecursively()
      }
      if (deleteBackupInDownloads) {
        deleteBackupArchive(lang)
      }
      setState(lang.code, inspectLanguageState(lang))
      onDone?.invoke()
    }
  }

  private fun setState(code: String, state: LanguageModelState) {
    _states.update { current ->
      current.toMutableMap().apply { this[code] = state }
    }
  }

  private fun inspectLanguageState(lang: SttLanguage): LanguageModelState {
    if (lang.isBundled) return LanguageModelState.Bundled
    val cachedDir = localModelDir(lang)
    val backup = findBackupArchive(lang)
    return if (isValidModelDir(cachedDir)) {
      LanguageModelState.Ready(
        savedInDownloads = backup != null,
        diskBytes = backup?.sizeBytes ?: dirSizeBytes(cachedDir)
      )
    } else if (backup != null) {
      LanguageModelState.SavedInDownloads(sizeBytes = backup.sizeBytes)
    } else {
      LanguageModelState.NotInstalled
    }
  }

  private fun localModelDir(lang: SttLanguage): File = File(modelsCacheRoot, lang.code)

  private fun isValidModelDir(dir: File): Boolean {
    if (!dir.exists() || !dir.isDirectory) return false
    val hasConf = File(dir, "conf").isDirectory
    val hasAmOrGraph = File(dir, "am").isDirectory || File(dir, "graph").isDirectory
    return hasConf && hasAmOrGraph
  }

  private fun dirSizeBytes(dir: File): Long {
    if (!dir.exists()) return 0L
    return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
  }

  private suspend fun extractVoskZipToDir(rawStream: InputStream, targetDir: File) {
    val tempExtractDir = File(modelsCacheRoot, "${targetDir.name}_tmp_${System.currentTimeMillis()}")
    if (tempExtractDir.exists()) tempExtractDir.deleteRecursively()
    tempExtractDir.mkdirs()

    try {
      val canonicalRoot = tempExtractDir.canonicalPath + File.separator
      var extractedFiles = 0

      ZipInputStream(BufferedInputStream(rawStream, 32 * 1024)).use { zis ->
        val buffer = ByteArray(32 * 1024)
        var entry = zis.nextEntry
        while (entry != null) {
          coroutineContext.ensureActive()
          val entryName = entry.name.replace('\\', '/')
          if (entryName.isNotBlank() && !entryName.contains("__MACOSX/")) {
            val outFile = File(tempExtractDir, entryName)
            val canonicalOut = outFile.canonicalPath
            // Zip-Slip path traversal protection
            if (!canonicalOut.startsWith(canonicalRoot) && canonicalOut != tempExtractDir.canonicalPath) {
              throw IOException("Unsafe archive path detected.")
            }
            if (entry.isDirectory) {
              outFile.mkdirs()
            } else {
              outFile.parentFile?.mkdirs()
              BufferedOutputStream(FileOutputStream(outFile), 32 * 1024).use { fos ->
                var read: Int
                while (zis.read(buffer).also { read = it } != -1) {
                  coroutineContext.ensureActive()
                  fos.write(buffer, 0, read)
                }
                fos.flush()
              }
              extractedFiles++
            }
          }
          zis.closeEntry()
          entry = zis.nextEntry
        }
      }

      if (extractedFiles == 0) {
        throw IOException("The downloaded archive was empty or corrupted.")
      }

      // Vosk zips typically wrap contents inside one top-level folder (e.g. vosk-model-small-fr-0.22/)
      val modelRoot = findExtractedModelRoot(tempExtractDir)
        ?: throw IOException("Archive does not look like a valid Vosk speech model.")

      if (targetDir.exists()) {
        targetDir.deleteRecursively()
      }
      if (!modelRoot.renameTo(targetDir)) {
        targetDir.mkdirs()
        modelRoot.copyRecursively(targetDir, overwrite = true)
      }
    } finally {
      if (tempExtractDir.exists()) {
        tempExtractDir.deleteRecursively()
      }
    }
  }

  private fun findExtractedModelRoot(root: File): File? {
    if (isValidModelDir(root)) return root
    val children = root.listFiles()?.filter { it.isDirectory } ?: return null
    for (child in children) {
      if (isValidModelDir(child)) return child
    }
    for (child in children) {
      val nested = findExtractedModelRoot(child)
      if (nested != null) return nested
    }
    return null
  }

  private fun openWithRedirects(initialUrl: String, maxRedirects: Int = 5): HttpURLConnection {
    var currentUrl = initialUrl
    var redirects = 0
    while (redirects <= maxRedirects) {
      val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = false
        connectTimeout = 20_000
        readTimeout = 30_000
        requestMethod = "GET"
        setRequestProperty("User-Agent", "SubFrame-Android/1.0")
      }
      val code = conn.responseCode
      if (code in 300..399) {
        val location = conn.getHeaderField("Location")
        conn.disconnect()
        if (location.isNullOrBlank()) {
          throw IOException("Invalid redirect from server (HTTP $code).")
        }
        currentUrl = URL(URL(currentUrl), location).toString()
        redirects++
        continue
      }
      if (code != HttpURLConnection.HTTP_OK) {
        conn.disconnect()
        throw IOException("Server returned HTTP $code.")
      }
      return conn
    }
    throw IOException("Too many redirects while downloading model.")
  }

  private data class BackupOutput(
    val outputStream: OutputStream,
    val mediaStorePendingUri: Uri? = null,
    val legacyTempFile: File? = null,
    val legacyFinalFile: File? = null
  )

  private fun createBackupOutput(lang: SttLanguage): BackupOutput {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      // Remove stale same-name entries we own before inserting
      deleteMediaStoreBackup(lang)
      val values = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, lang.archiveName)
        put(MediaStore.Downloads.MIME_TYPE, "application/zip")
        put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/SubFrame/${lang.code}")
        put(MediaStore.Downloads.IS_PENDING, 1)
      }
      val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        ?: throw IOException("Unable to create file in Download/SubFrame/${lang.code}.")
      val stream = context.contentResolver.openOutputStream(uri)
        ?: run {
          context.contentResolver.delete(uri, null, null)
          throw IOException("Unable to write to Download/SubFrame/${lang.code}.")
        }
      BackupOutput(outputStream = stream, mediaStorePendingUri = uri)
    } else {
      @Suppress("DEPRECATION")
      val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
      val langDir = File(downloadsDir, "SubFrame/${lang.code}")
      if (!langDir.exists() && !langDir.mkdirs()) {
        throw IOException("Storage permission required to save to Download/SubFrame/${lang.code}.")
      }
      val finalFile = File(langDir, lang.archiveName)
      val tempFile = File(langDir, "${lang.archiveName}.part")
      if (tempFile.exists()) tempFile.delete()
      BackupOutput(
        outputStream = FileOutputStream(tempFile),
        legacyTempFile = tempFile,
        legacyFinalFile = finalFile
      )
    }
  }

  private fun finalizeBackupOutput(output: BackupOutput, bytesWritten: Long): Long {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && output.mediaStorePendingUri != null) {
      val values = ContentValues().apply {
        put(MediaStore.Downloads.IS_PENDING, 0)
        put(MediaStore.Downloads.SIZE, bytesWritten)
      }
      context.contentResolver.update(output.mediaStorePendingUri, values, null, null)
      return bytesWritten
    }
    val tmp = output.legacyTempFile
    val dst = output.legacyFinalFile
    if (tmp != null && dst != null) {
      if (dst.exists()) dst.delete()
      if (!tmp.renameTo(dst)) {
        tmp.copyTo(dst, overwrite = true)
        tmp.delete()
      }
      return dst.length()
    }
    return bytesWritten
  }

  private fun cleanupIncompleteDownload(pendingUri: Uri?, tempFile: File?) {
    if (pendingUri != null) {
      runCatching { context.contentResolver.delete(pendingUri, null, null) }
    }
    if (tempFile != null && tempFile.exists()) {
      runCatching { tempFile.delete() }
    }
  }

  private data class BackupArchiveRef(
    val sizeBytes: Long,
    val openInputStream: () -> InputStream
  )

  private fun findBackupArchive(lang: SttLanguage): BackupArchiveRef? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val relPath = "${Environment.DIRECTORY_DOWNLOADS}/SubFrame/${lang.code}/"
      val relPathAlt = "${Environment.DIRECTORY_DOWNLOADS}/SubFrame/${lang.code}"
      val projection = arrayOf(
        MediaStore.Downloads._ID,
        MediaStore.Downloads.SIZE,
        MediaStore.Downloads.RELATIVE_PATH
      )
      val selection = "${MediaStore.Downloads.DISPLAY_NAME} = ? AND (${MediaStore.Downloads.RELATIVE_PATH} = ? OR ${MediaStore.Downloads.RELATIVE_PATH} = ?)"
      val args = arrayOf(lang.archiveName, relPath, relPathAlt)
      runCatching {
        context.contentResolver.query(
          MediaStore.Downloads.EXTERNAL_CONTENT_URI,
          projection,
          selection,
          args,
          "${MediaStore.Downloads.DATE_MODIFIED} DESC"
        )?.use { cursor ->
          if (cursor.moveToFirst()) {
            val id = cursor.getLong(0)
            val size = cursor.getLong(1)
            val uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id)
            // Verify stream is actually readable (may fail if created by a prior uninstalled build)
            val canOpen = runCatching {
              context.contentResolver.openInputStream(uri)?.use { true } ?: false
            }.getOrDefault(false)
            if (canOpen) {
              return BackupArchiveRef(sizeBytes = size) {
                context.contentResolver.openInputStream(uri)
                  ?: throw IOException("Unable to open backup archive.")
              }
            }
          }
        }
      }
    }

    // Fallback direct File check (works on API <=28 or devices allowing direct Downloads read)
    @Suppress("DEPRECATION")
    val legacyFile = File(
      Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
      "SubFrame/${lang.code}/${lang.archiveName}"
    )
    if (legacyFile.exists() && legacyFile.isFile && legacyFile.canRead() && legacyFile.length() > 1024L * 1024L) {
      return BackupArchiveRef(sizeBytes = legacyFile.length()) {
        FileInputStream(legacyFile)
      }
    }
    return null
  }

  private fun deleteBackupArchive(lang: SttLanguage) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      deleteMediaStoreBackup(lang)
    }
    @Suppress("DEPRECATION")
    val legacyFile = File(
      Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
      "SubFrame/${lang.code}/${lang.archiveName}"
    )
    if (legacyFile.exists()) {
      runCatching { legacyFile.delete() }
    }
  }

  private fun deleteMediaStoreBackup(lang: SttLanguage) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
    val relPath = "${Environment.DIRECTORY_DOWNLOADS}/SubFrame/${lang.code}/"
    val relPathAlt = "${Environment.DIRECTORY_DOWNLOADS}/SubFrame/${lang.code}"
    val selection = "${MediaStore.Downloads.DISPLAY_NAME} = ? AND (${MediaStore.Downloads.RELATIVE_PATH} = ? OR ${MediaStore.Downloads.RELATIVE_PATH} = ?)"
    val args = arrayOf(lang.archiveName, relPath, relPathAlt)
    runCatching {
      context.contentResolver.delete(MediaStore.Downloads.EXTERNAL_CONTENT_URI, selection, args)
    }
  }

  private fun queryDisplayName(uri: Uri): String? {
    return runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
      }
    }.getOrNull()
  }

  suspend fun getInternalStorageStats(): Pair<Int, Long> = withContext(Dispatchers.IO) {
    val dirs = modelsCacheRoot.listFiles()?.filter { it.isDirectory } ?: return@withContext (0 to 0L)
    var count = 0
    var bytes = 0L
    for (dir in dirs) {
      val dirSize = runCatching {
        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
      }.getOrDefault(0L)
      if (dirSize > 0L) {
        count++
        bytes += dirSize
      }
    }
    count to bytes
  }

  private fun queryFileSize(uri: Uri): Long {
    return runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getLong(0) else 0L
      } ?: 0L
    }.getOrDefault(0L)
  }
}

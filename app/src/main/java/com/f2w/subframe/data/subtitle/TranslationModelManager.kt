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
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateRemoteModel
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
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Immutable
sealed interface TranslationModelState {
  data object NotDownloaded : TranslationModelState
  data class SavedInDownloads(val sizeBytes: Long) : TranslationModelState
  data object Downloading : TranslationModelState
  data object BackingUp : TranslationModelState
  data class Downloaded(val savedInDownloads: Boolean = false, val backupBytes: Long = 0L) : TranslationModelState
  data class Error(val message: String) : TranslationModelState
}

/**
 * Manages manual download, durable backup in Download/SubFrame/translations/<language>/,
 * restore-after-reinstall via SAF, status inspection, and deletion of on-device ML Kit translation models.
 * Models are never downloaded automatically during playback or translation.
 */
class TranslationModelManager(private val context: Context) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val remoteModelManager: RemoteModelManager by lazy { RemoteModelManager.getInstance() }
  private val activeJobs = ConcurrentHashMap<String, Job>()

  private val _states = MutableStateFlow<Map<String, TranslationModelState>>(
    TranslationLanguageCatalog.languages.associate { it.code to TranslationModelState.NotDownloaded }
  )
  val modelStates: StateFlow<Map<String, TranslationModelState>> = _states.asStateFlow()

  init {
    refreshStates()
  }

  fun refreshStates() {
    scope.launch {
      val downloadedCodes = runCatching {
        remoteModelManager.getDownloadedModels(TranslateRemoteModel::class.java).awaitResult()
          .map { it.language }
          .toSet()
      }.getOrDefault(emptySet())

      val next = LinkedHashMap<String, TranslationModelState>(TranslationLanguageCatalog.languages.size)
      val current = _states.value
      for (lang in TranslationLanguageCatalog.languages) {
        val existing = current[lang.code]
        if (existing is TranslationModelState.Downloading || existing is TranslationModelState.BackingUp) {
          next[lang.code] = existing
          continue
        }
        val backupRef = findBackupArchive(lang)
        next[lang.code] = when {
          downloadedCodes.contains(lang.mlKitCode) -> {
            TranslationModelState.Downloaded(
              savedInDownloads = backupRef != null,
              backupBytes = backupRef?.sizeBytes ?: 0L
            )
          }
          backupRef != null -> {
            TranslationModelState.SavedInDownloads(sizeBytes = backupRef.sizeBytes)
          }
          else -> TranslationModelState.NotDownloaded
        }
      }
      _states.value = next
    }
  }

  suspend fun isModelDownloaded(languageCode: String): Boolean {
    val lang = TranslationLanguageCatalog.findByCode(languageCode)
    val model = TranslateRemoteModel.Builder(lang.mlKitCode).build()
    return runCatching {
      remoteModelManager.isModelDownloaded(model).awaitResult()
    }.getOrDefault(_states.value[lang.code] is TranslationModelState.Downloaded)
  }

  fun isCachedDownloaded(languageCode: String): Boolean {
    val lang = TranslationLanguageCatalog.findByCode(languageCode)
    return _states.value[lang.code] is TranslationModelState.Downloaded
  }

  fun startManualDownload(
    languageCode: String,
    onFinished: ((Result<TranslationLanguage>) -> Unit)? = null
  ) {
    val lang = TranslationLanguageCatalog.findByCode(languageCode)
    if (activeJobs[lang.code]?.isActive == true) return

    var job: Job? = null
    job = scope.launch(start = CoroutineStart.LAZY) {
      try {
        setState(lang.code, TranslationModelState.Downloading)
        val model = TranslateRemoteModel.Builder(lang.mlKitCode).build()
        val conditions = DownloadConditions.Builder().build()
        remoteModelManager.download(model, conditions).awaitResult()

        if (activeJobs[lang.code] !== job) return@launch

        setState(lang.code, TranslationModelState.BackingUp)
        val backupBytes = runCatching { backupModelToDownloads(lang) }.getOrDefault(0L)
        if (activeJobs[lang.code] === job) {
          setState(
            lang.code,
            TranslationModelState.Downloaded(
              savedInDownloads = backupBytes > 0L,
              backupBytes = backupBytes
            )
          )
          onFinished?.invoke(Result.success(lang))
        }
      } catch (_: CancellationException) {
        if (activeJobs[lang.code] === job) {
          refreshStates()
        }
      } catch (t: Throwable) {
        if (activeJobs[lang.code] === job) {
          val msg = t.message?.takeIf { it.isNotBlank() }
            ?: "Download failed. Check internet connection."
          setState(lang.code, TranslationModelState.Error(msg))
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
    val lang = TranslationLanguageCatalog.findByCode(languageCode)
    activeJobs.remove(lang.code)?.cancel()
    refreshStates()
  }

  fun backupDownloadedModel(
    languageCode: String,
    onDone: ((Result<TranslationLanguage>) -> Unit)? = null
  ) {
    val lang = TranslationLanguageCatalog.findByCode(languageCode)
    if (activeJobs[lang.code]?.isActive == true) return
    scope.launch {
      setState(lang.code, TranslationModelState.BackingUp)
      runCatching {
        backupModelToDownloads(lang)
      }.onSuccess { bytes ->
        if (bytes > 0L) {
          setState(lang.code, TranslationModelState.Downloaded(savedInDownloads = true, backupBytes = bytes))
          onDone?.invoke(Result.success(lang))
        } else {
          setState(lang.code, TranslationModelState.Downloaded(savedInDownloads = false, backupBytes = 0L))
          onDone?.invoke(Result.failure(IOException("ML Kit internal model files were not accessible to back up.")))
        }
      }.onFailure { err ->
        refreshStates()
        onDone?.invoke(Result.failure(err))
      }
    }
  }

  fun restoreSavedBackup(
    languageCode: String,
    onDone: ((Result<TranslationLanguage>) -> Unit)? = null
  ) {
    val lang = TranslationLanguageCatalog.findByCode(languageCode)
    scope.launch {
      val backup = findBackupArchive(lang)
      if (backup == null) {
        onDone?.invoke(Result.failure(IOException("No backup archive found in ${lang.backupRelativePath}.")))
        return@launch
      }
      setState(lang.code, TranslationModelState.BackingUp)
      runCatching {
        backup.openInputStream().use { stream ->
          extractTranslationBackupZip(stream, lang)
        }
        val ready = isModelDownloaded(lang.code)
        if (!ready) {
          throw IOException("Backup restored to cache. Tap download once to register it with ML Kit.")
        }
        backup.sizeBytes
      }.onSuccess { bytes ->
        setState(lang.code, TranslationModelState.Downloaded(savedInDownloads = true, backupBytes = bytes))
        onDone?.invoke(Result.success(lang))
      }.onFailure { err ->
        refreshStates()
        onDone?.invoke(Result.failure(err))
      }
    }
  }

  suspend fun restoreFromZipUri(uri: Uri): Result<TranslationLanguage> = withContext(Dispatchers.IO) {
    runCatching {
      val name = queryDisplayName(uri) ?: throw IOException("Could not read selected file name.")
      val lang = TranslationLanguageCatalog.languages.firstOrNull {
        name.contains("mlkit-translate-${it.code}", ignoreCase = true) ||
          name.equals(it.archiveName, ignoreCase = true)
      } ?: throw IOException("Unrecognized translation backup ZIP ($name). Expected mlkit-translate-<lang>.zip.")

      setState(lang.code, TranslationModelState.BackingUp)
      try {
        val output = createBackupOutput(lang)
        var bytesWritten = 0L
        try {
          context.contentResolver.openInputStream(uri)?.use { input ->
            BufferedOutputStream(output.outputStream, 64 * 1024).use { out ->
              val buffer = ByteArray(64 * 1024)
              while (true) {
                coroutineContext.ensureActive()
                val read = input.read(buffer)
                if (read <= 0) break
                out.write(buffer, 0, read)
                bytesWritten += read
              }
              out.flush()
            }
          } ?: throw IOException("Unable to open selected backup archive.")
          val finalBytes = finalizeBackupOutput(output, bytesWritten)

          val restoredStream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Unable to reopen selected backup archive.")
          restoredStream.use { extractTranslationBackupZip(it, lang) }

          val ready = isModelDownloaded(lang.code)
          setState(
            lang.code,
            if (ready) {
              TranslationModelState.Downloaded(savedInDownloads = true, backupBytes = finalBytes)
            } else {
              TranslationModelState.SavedInDownloads(sizeBytes = finalBytes)
            }
          )
          lang
        } catch (t: Throwable) {
          cleanupIncompleteBackup(output.mediaStorePendingUri, output.legacyTempFile)
          throw t
        }
      } catch (t: Throwable) {
        refreshStates()
        throw t
      }
    }
  }

  fun deleteModel(
    languageCode: String,
    deleteBackupInDownloads: Boolean = false,
    onDone: ((Result<TranslationLanguage>) -> Unit)? = null
  ) {
    val lang = TranslationLanguageCatalog.findByCode(languageCode)
    cancelDownload(lang.code)
    scope.launch {
      runCatching {
        val model = TranslateRemoteModel.Builder(lang.mlKitCode).build()
        remoteModelManager.deleteDownloadedModel(model).awaitResult()
        if (deleteBackupInDownloads) {
          deleteBackupArchive(lang)
        }
      }.onSuccess {
        val backupRef = if (deleteBackupInDownloads) null else findBackupArchive(lang)
        setState(
          lang.code,
          if (backupRef != null) {
            TranslationModelState.SavedInDownloads(backupRef.sizeBytes)
          } else {
            TranslationModelState.NotDownloaded
          }
        )
        onDone?.invoke(Result.success(lang))
      }.onFailure { err ->
        val msg = err.message ?: "Failed to remove model."
        setState(lang.code, TranslationModelState.Error(msg))
        onDone?.invoke(Result.failure(err))
      }
    }
  }

  fun getDownloadedCount(): Int {
    return _states.value.values.count { it is TranslationModelState.Downloaded }
  }

  suspend fun getBackupStorageStats(): Pair<Int, Long> = withContext(Dispatchers.IO) {
    var count = 0
    var bytes = 0L
    for (lang in TranslationLanguageCatalog.languages) {
      val ref = findBackupArchive(lang)
      if (ref != null && ref.sizeBytes > 0L) {
        count++
        bytes += ref.sizeBytes
      }
    }
    count to bytes
  }

  private fun setState(code: String, state: TranslationModelState) {
    _states.update { current ->
      current.toMutableMap().apply { this[code] = state }
    }
  }

  private fun locateMlKitModelsRoot(): File? {
    val candidates = buildList {
      add(File(context.noBackupFilesDir, "com.google.mlkit.translate.models"))
      add(File(context.filesDir, "com.google.mlkit.translate.models"))
      add(File(context.noBackupFilesDir, "com.google.firebase.ml.translate.models"))
      context.applicationInfo?.dataDir?.let { dataDir ->
        add(File(dataDir, "no_backup/com.google.mlkit.translate.models"))
        add(File(dataDir, "files/com.google.mlkit.translate.models"))
      }
    }
    return candidates.firstOrNull { it.exists() && it.isDirectory }
  }

  private fun locateModelEntriesForLanguage(lang: TranslationLanguage): Pair<File, List<File>>? {
    val root = locateMlKitModelsRoot() ?: return null
    val code = lang.mlKitCode.lowercase()
    val matching = root.listFiles()?.filter { entry ->
      val n = entry.name.lowercase()
      n == code ||
        n.endsWith("_$code") ||
        n.startsWith("${code}_") ||
        n.contains("translate_$code") ||
        n.contains("-$code-") ||
        n.contains("_${code}_")
    }.orEmpty()
    if (matching.isNotEmpty()) {
      return root to matching
    }
    // Check nested subdirectories one level deep (ML Kit organizes models under versioned subdirs)
    val nested = root.walkTopDown()
      .maxDepth(3)
      .filter { it.isFile }
      .filter { file ->
        val rel = file.relativeTo(root).path.lowercase()
        rel.contains("/$code/") ||
          rel.contains("_$code/") ||
          rel.contains("_${code}_") ||
          rel.contains("${code}_") ||
          rel.endsWith("_$code")
      }
      .toList()
    return if (nested.isNotEmpty()) root to nested else null
  }

  private suspend fun backupModelToDownloads(lang: TranslationLanguage): Long = withContext(Dispatchers.IO) {
    val (root, entries) = locateModelEntriesForLanguage(lang) ?: return@withContext 0L
    val output = createBackupOutput(lang)
    var totalUncompressedFiles = 0
    val countingStream = CountingOutputStream(output.outputStream)
    try {
      ZipOutputStream(BufferedOutputStream(countingStream, 64 * 1024)).use { zipOut ->
        val buffer = ByteArray(64 * 1024)
        for (entry in entries) {
          val files = if (entry.isDirectory) {
            entry.walkTopDown().filter { it.isFile }.toList()
          } else {
            listOf(entry)
          }
          for (file in files) {
            coroutineContext.ensureActive()
            val relName = file.relativeTo(root).invariantSeparatorsPath
            zipOut.putNextEntry(ZipEntry(relName))
            BufferedInputStream(FileInputStream(file), 64 * 1024).use { input ->
              while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                zipOut.write(buffer, 0, read)
              }
            }
            zipOut.closeEntry()
            totalUncompressedFiles++
          }
        }
        zipOut.finish()
      }
      if (totalUncompressedFiles == 0 || countingStream.bytesWritten <= 0L) {
        cleanupIncompleteBackup(output.mediaStorePendingUri, output.legacyTempFile)
        return@withContext 0L
      }
      finalizeBackupOutput(output, countingStream.bytesWritten)
    } catch (t: Throwable) {
      cleanupIncompleteBackup(output.mediaStorePendingUri, output.legacyTempFile)
      throw t
    }
  }

  private suspend fun extractTranslationBackupZip(stream: InputStream, lang: TranslationLanguage) {
    val root = locateMlKitModelsRoot()
      ?: File(context.noBackupFilesDir, "com.google.mlkit.translate.models").also { it.mkdirs() }
    val rootCanonical = root.canonicalPath + File.separator
    var extractedFiles = 0

    ZipInputStream(BufferedInputStream(stream, 64 * 1024)).use { zip ->
      val buffer = ByteArray(64 * 1024)
      while (true) {
        coroutineContext.ensureActive()
        val entry = zip.nextEntry ?: break
        val outFile = File(root, entry.name)
        val outCanonical = outFile.canonicalPath
        if (!outCanonical.startsWith(rootCanonical)) {
          throw SecurityException("Blocked unsafe ZIP path: ${entry.name}")
        }
        if (entry.isDirectory) {
          outFile.mkdirs()
        } else {
          outFile.parentFile?.mkdirs()
          BufferedOutputStream(FileOutputStream(outFile), 64 * 1024).use { out ->
            while (true) {
              val read = zip.read(buffer)
              if (read <= 0) break
              out.write(buffer, 0, read)
            }
            out.flush()
          }
          extractedFiles++
        }
        zip.closeEntry()
      }
    }
    if (extractedFiles == 0) {
      throw IOException("Backup archive for ${lang.displayName} was empty.")
    }
  }

  private data class BackupOutput(
    val outputStream: OutputStream,
    val mediaStorePendingUri: Uri? = null,
    val legacyTempFile: File? = null,
    val legacyFinalFile: File? = null
  )

  private class CountingOutputStream(private val delegate: OutputStream) : OutputStream() {
    var bytesWritten: Long = 0L
      private set

    override fun write(b: Int) {
      delegate.write(b)
      bytesWritten++
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
      delegate.write(b, off, len)
      bytesWritten += len
    }

    override fun flush() = delegate.flush()
    override fun close() = delegate.close()
  }

  private fun createBackupOutput(lang: TranslationLanguage): BackupOutput {
    val subDir = "${Environment.DIRECTORY_DOWNLOADS}/SubFrame/translations/${lang.code}"
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      deleteMediaStoreBackup(lang)
      val values = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, lang.archiveName)
        put(MediaStore.Downloads.MIME_TYPE, "application/zip")
        put(MediaStore.Downloads.RELATIVE_PATH, "$subDir/")
        put(MediaStore.Downloads.IS_PENDING, 1)
      }
      val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        ?: throw IOException("Could not create backup file in ${lang.backupRelativePath}.")
      val stream = context.contentResolver.openOutputStream(uri)
        ?: run {
          runCatching { context.contentResolver.delete(uri, null, null) }
          throw IOException("Could not open output stream for ${lang.backupRelativePath}.")
        }
      BackupOutput(outputStream = stream, mediaStorePendingUri = uri)
    } else {
      @Suppress("DEPRECATION")
      val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
      val langDir = File(downloadsDir, "SubFrame/translations/${lang.code}")
      if (!langDir.exists() && !langDir.mkdirs()) {
        throw IOException("Storage permission required to save to ${lang.backupRelativePath}.")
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

  private fun cleanupIncompleteBackup(pendingUri: Uri?, tempFile: File?) {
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

  private fun findBackupArchive(lang: TranslationLanguage): BackupArchiveRef? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val relPath = "${Environment.DIRECTORY_DOWNLOADS}/SubFrame/translations/${lang.code}/"
      val relPathAlt = "${Environment.DIRECTORY_DOWNLOADS}/SubFrame/translations/${lang.code}"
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
            val canOpen = runCatching {
              context.contentResolver.openInputStream(uri)?.use { true } ?: false
            }.getOrDefault(false)
            if (canOpen && size > 0L) {
              return BackupArchiveRef(sizeBytes = size) {
                context.contentResolver.openInputStream(uri)
                  ?: throw IOException("Unable to open translation backup archive.")
              }
            }
          }
        }
      }
    }

    @Suppress("DEPRECATION")
    val legacyFile = File(
      Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
      "SubFrame/translations/${lang.code}/${lang.archiveName}"
    )
    if (legacyFile.exists() && legacyFile.isFile && legacyFile.canRead() && legacyFile.length() > 0L) {
      return BackupArchiveRef(sizeBytes = legacyFile.length()) {
        FileInputStream(legacyFile)
      }
    }
    return null
  }

  private fun deleteBackupArchive(lang: TranslationLanguage) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      deleteMediaStoreBackup(lang)
    }
    @Suppress("DEPRECATION")
    val legacyFile = File(
      Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
      "SubFrame/translations/${lang.code}/${lang.archiveName}"
    )
    if (legacyFile.exists()) {
      runCatching { legacyFile.delete() }
    }
  }

  private fun deleteMediaStoreBackup(lang: TranslationLanguage) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
    val relPath = "${Environment.DIRECTORY_DOWNLOADS}/SubFrame/translations/${lang.code}/"
    val relPathAlt = "${Environment.DIRECTORY_DOWNLOADS}/SubFrame/translations/${lang.code}"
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

  private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
      if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { e ->
      if (cont.isActive) cont.resumeWithException(e)
    }
    addOnCanceledListener {
      if (cont.isActive) cont.cancel()
    }
  }
}

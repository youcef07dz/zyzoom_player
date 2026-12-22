package com.f2w.subframe.data.subtitle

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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Immutable
sealed interface TranslationModelState {
  data object NotDownloaded : TranslationModelState
  data object Downloading : TranslationModelState
  data object Downloaded : TranslationModelState
  data class Error(val message: String) : TranslationModelState
}

/**
 * Manages manual download, status inspection, and deletion of on-device ML Kit translation models.
 * Models are never downloaded automatically during playback or translation.
 */
class TranslationModelManager {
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
      runCatching {
        remoteModelManager.getDownloadedModels(TranslateRemoteModel::class.java).awaitResult()
      }.onSuccess { downloadedModels ->
        val downloadedCodes = downloadedModels.map { it.language }.toSet()
        _states.update { current ->
          TranslationLanguageCatalog.languages.associate { lang ->
            val existing = current[lang.code]
            val nextState = when {
              existing is TranslationModelState.Downloading -> existing
              downloadedCodes.contains(lang.mlKitCode) -> TranslationModelState.Downloaded
              else -> TranslationModelState.NotDownloaded
            }
            lang.code to nextState
          }
        }
      }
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
        if (activeJobs[lang.code] === job) {
          setState(lang.code, TranslationModelState.Downloaded)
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
    setState(lang.code, TranslationModelState.NotDownloaded)
  }

  fun deleteModel(languageCode: String, onDone: ((Result<TranslationLanguage>) -> Unit)? = null) {
    val lang = TranslationLanguageCatalog.findByCode(languageCode)
    cancelDownload(lang.code)
    scope.launch {
      runCatching {
        val model = TranslateRemoteModel.Builder(lang.mlKitCode).build()
        remoteModelManager.deleteDownloadedModel(model).awaitResult()
      }.onSuccess {
        setState(lang.code, TranslationModelState.NotDownloaded)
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

  private fun setState(code: String, state: TranslationModelState) {
    _states.update { current ->
      current.toMutableMap().apply { this[code] = state }
    }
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

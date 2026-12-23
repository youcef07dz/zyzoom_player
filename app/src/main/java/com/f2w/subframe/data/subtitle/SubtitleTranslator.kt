package com.f2w.subframe.data.subtitle

import com.f2w.subframe.data.db.SubtitleCueEntity
import com.f2w.subframe.data.db.SubtitleTrackEntity
import com.f2w.subframe.data.model.TimedCue
import com.f2w.subframe.data.repository.MediaLibraryRepository
import com.f2w.subframe.data.repository.SubtitleRepository
import com.google.android.gms.tasks.Task
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface TranslationState {
  data object Idle : TranslationState
  data class DownloadingModel(
    val videoUri: String,
    val targetLanguageCode: String = "ar",
    val targetLanguageLabel: String = "Arabic"
  ) : TranslationState
  data class Translating(
    val videoUri: String,
    val done: Int,
    val total: Int,
    val targetLanguageCode: String = "ar",
    val targetLanguageLabel: String = "Arabic"
  ) : TranslationState {
    val progress: Float get() = if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
  }
  data class Completed(
    val videoUri: String,
    val trackId: Long,
    val cueCount: Int,
    val targetLanguageCode: String = "ar",
    val targetLanguageLabel: String = "Arabic"
  ) : TranslationState
  data class Error(
    val videoUri: String,
    val message: String,
    val targetLanguageCode: String = "ar",
    val targetLanguageLabel: String = "Arabic"
  ) : TranslationState
}

class SubtitleTranslator(
  private val subtitleRepository: SubtitleRepository,
  private val mediaLibraryRepository: MediaLibraryRepository,
  private val translationModelManager: TranslationModelManager
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val _state = MutableStateFlow<TranslationState>(TranslationState.Idle)
  val state: StateFlow<TranslationState> = _state.asStateFlow()

  private var activeJob: Job? = null

  fun translateTrack(
    videoUri: String,
    sourceTrackId: Long,
    sourceLanguageCode: String,
    targetLanguageCode: String
  ) {
    activeJob?.cancel()
    val sourceLang = TranslationLanguageCatalog.findByCode(sourceLanguageCode)
    val targetLang = TranslationLanguageCatalog.findByCode(targetLanguageCode)

    var launchedJob: Job? = null
    launchedJob = scope.launch(start = CoroutineStart.LAZY) {
      if (sourceLang.code == targetLang.code) {
        if (activeJob === launchedJob) {
          _state.value = TranslationState.Error(
            videoUri = videoUri,
            message = "Source and target languages are both ${targetLang.displayName}. Choose another language.",
            targetLanguageCode = targetLang.code,
            targetLanguageLabel = targetLang.displayName
          )
          activeJob = null
        }
        return@launch
      }

      // Enforce manual model download: never auto-download during translation
      val hasSource = translationModelManager.isModelDownloaded(sourceLang.code)
      val hasTarget = translationModelManager.isModelDownloaded(targetLang.code)
      if (!hasSource || !hasTarget) {
        val missing = buildList {
          if (!hasSource) add(sourceLang.displayName)
          if (!hasTarget) add(targetLang.displayName)
        }.joinToString(" & ")
        if (activeJob === launchedJob) {
          _state.value = TranslationState.Error(
            videoUri = videoUri,
            message = "Download $missing in Languages → Translate first.",
            targetLanguageCode = targetLang.code,
            targetLanguageLabel = targetLang.displayName
          )
          activeJob = null
        }
        return@launch
      }

      val options = TranslatorOptions.Builder()
        .setSourceLanguage(sourceLang.mlKitCode)
        .setTargetLanguage(targetLang.mlKitCode)
        .build()
      val translator = Translation.getClient(options)

      try {
        val sourceCues = subtitleRepository.observeCues(sourceTrackId).first()
        if (sourceCues.isEmpty()) {
          throw IOException("No subtitle cues found to translate.")
        }

        val translatedEntities = ArrayList<SubtitleCueEntity>(sourceCues.size)
        val total = sourceCues.size
        if (activeJob === launchedJob) {
          _state.value = TranslationState.Translating(
            videoUri = videoUri,
            done = 0,
            total = total,
            targetLanguageCode = targetLang.code,
            targetLanguageLabel = targetLang.displayName
          )
        }

        for ((idx, cue: TimedCue) in sourceCues.withIndex()) {
          coroutineContext.ensureActive()
          val normalizedInput = cue.text.replace('\n', ' ').trim()
          val translatedText = if (normalizedInput.isEmpty()) {
            ""
          } else {
            translator.translate(normalizedInput).awaitResult().trim()
          }
          val finalCueText = if (translatedText.isNotBlank()) {
            CueSegmenter.wrapSubtitleText(translatedText)
          } else {
            cue.text
          }
          translatedEntities.add(
            SubtitleCueEntity(
              trackId = 0L,
              cueIndex = idx,
              startMs = cue.startMs,
              endMs = cue.endMs,
              text = finalCueText
            )
          )
          if ((idx % 3 == 0 || idx == total - 1) && activeJob === launchedJob) {
            _state.value = TranslationState.Translating(
              videoUri = videoUri,
              done = idx + 1,
              total = total,
              targetLanguageCode = targetLang.code,
              targetLanguageLabel = targetLang.displayName
            )
          }
        }

        val sample = translatedEntities.take(2).joinToString(" ") { it.text }.take(120)
        val newTrackId = subtitleRepository.saveGeneratedTrack(
          videoUri = videoUri,
          label = "${targetLang.displayName} (${targetLang.nativeName})",
          languageCode = targetLang.code,
          source = SubtitleTrackEntity.translatedSourceFor(targetLang.code),
          cues = translatedEntities,
          sampleText = sample,
          replaceSameSource = true
        )
        mediaLibraryRepository.setActiveSubtitleTrack(videoUri, newTrackId)

        if (activeJob === launchedJob) {
          _state.value = TranslationState.Completed(
            videoUri = videoUri,
            trackId = newTrackId,
            cueCount = translatedEntities.size,
            targetLanguageCode = targetLang.code,
            targetLanguageLabel = targetLang.displayName
          )
        }
      } catch (_: CancellationException) {
        if (activeJob === launchedJob) {
          _state.value = TranslationState.Idle
        }
      } catch (t: Throwable) {
        if (activeJob === launchedJob) {
          val msg = t.message?.takeIf { it.isNotBlank() }
            ?: "Unable to translate subtitles to ${targetLang.displayName}."
          _state.value = TranslationState.Error(
            videoUri = videoUri,
            message = msg,
            targetLanguageCode = targetLang.code,
            targetLanguageLabel = targetLang.displayName
          )
        }
      } finally {
        runCatching { translator.close() }
        if (activeJob === launchedJob) {
          activeJob = null
        }
      }
    }
    activeJob = launchedJob
    launchedJob.start()
  }

  fun cancel() {
    activeJob?.cancel()
    activeJob = null
    _state.value = TranslationState.Idle
  }

  fun clearTerminalState() {
    if (_state.value is TranslationState.Completed || _state.value is TranslationState.Error) {
      _state.value = TranslationState.Idle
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

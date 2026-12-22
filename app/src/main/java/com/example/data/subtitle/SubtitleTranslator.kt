package com.example.data.subtitle

import com.example.data.db.SubtitleCueEntity
import com.example.data.db.SubtitleTrackEntity
import com.example.data.model.TimedCue
import com.example.data.repository.MediaLibraryRepository
import com.example.data.repository.SubtitleRepository
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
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
  data class DownloadingModel(val videoUri: String) : TranslationState
  data class Translating(
    val videoUri: String,
    val done: Int,
    val total: Int
  ) : TranslationState {
    val progress: Float get() = if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
  }
  data class Completed(val videoUri: String, val trackId: Long, val cueCount: Int) : TranslationState
  data class Error(val videoUri: String, val message: String) : TranslationState
}

class SubtitleTranslator(
  private val subtitleRepository: SubtitleRepository,
  private val mediaLibraryRepository: MediaLibraryRepository
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val _state = MutableStateFlow<TranslationState>(TranslationState.Idle)
  val state: StateFlow<TranslationState> = _state.asStateFlow()

  private var activeJob: Job? = null

  fun translateTrackToArabic(videoUri: String, sourceTrackId: Long) {
    activeJob?.cancel()
    activeJob = scope.launch {
      val options = TranslatorOptions.Builder()
        .setSourceLanguage(TranslateLanguage.ENGLISH)
        .setTargetLanguage(TranslateLanguage.ARABIC)
        .build()
      val translator = Translation.getClient(options)

      try {
        val sourceCues = subtitleRepository.observeCues(sourceTrackId).first()
        if (sourceCues.isEmpty()) {
          throw IOException("No English subtitle cues found to translate.")
        }

        _state.value = TranslationState.DownloadingModel(videoUri)
        val conditions = DownloadConditions.Builder().build()
        translator.downloadModelIfNeeded(conditions).awaitResult()

        val translatedEntities = ArrayList<SubtitleCueEntity>(sourceCues.size)
        val total = sourceCues.size
        _state.value = TranslationState.Translating(videoUri, 0, total)

        for ((idx, cue: TimedCue) in sourceCues.withIndex()) {
          coroutineContext.ensureActive()
          val normalizedInput = cue.text.replace('\n', ' ').trim()
          val arabicText = if (normalizedInput.isEmpty()) {
            ""
          } else {
            translator.translate(normalizedInput).awaitResult().trim()
          }
          translatedEntities.add(
            SubtitleCueEntity(
              trackId = 0L,
              cueIndex = idx,
              startMs = cue.startMs,
              endMs = cue.endMs,
              text = arabicText.ifBlank { cue.text }
            )
          )
          if (idx % 3 == 0 || idx == total - 1) {
            _state.value = TranslationState.Translating(videoUri, idx + 1, total)
          }
        }

        val sample = translatedEntities.take(2).joinToString(" ") { it.text }.take(120)
        val newTrackId = subtitleRepository.saveGeneratedTrack(
          videoUri = videoUri,
          label = "Arabic (العربية)",
          languageCode = "ar",
          source = SubtitleTrackEntity.SOURCE_TRANSLATED_AR,
          cues = translatedEntities,
          sampleText = sample,
          replaceSameSource = true
        )
        mediaLibraryRepository.setActiveSubtitleTrack(videoUri, newTrackId)

        _state.value = TranslationState.Completed(
          videoUri = videoUri,
          trackId = newTrackId,
          cueCount = translatedEntities.size
        )
      } catch (_: CancellationException) {
        _state.value = TranslationState.Idle
      } catch (t: Throwable) {
        val msg = t.message?.takeIf { it.isNotBlank() }
          ?: "Unable to translate subtitles. Check internet for first-time Arabic model download."
        _state.value = TranslationState.Error(videoUri, msg)
      } finally {
        runCatching { translator.close() }
      }
    }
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

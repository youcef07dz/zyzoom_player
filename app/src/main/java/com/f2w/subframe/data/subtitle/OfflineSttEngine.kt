package com.f2w.subframe.data.subtitle

import android.content.Context
import android.net.Uri
import com.f2w.subframe.data.db.SubtitleCueEntity
import com.f2w.subframe.data.db.SubtitleTrackEntity
import com.f2w.subframe.data.model.TranscriptionMode
import com.f2w.subframe.data.model.TranscriptionState
import com.f2w.subframe.data.model.WordToken
import com.f2w.subframe.data.repository.MediaLibraryRepository
import com.f2w.subframe.data.repository.SubtitleRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.io.IOException

class OfflineSttEngine(
  private val context: Context,
  private val subtitleRepository: SubtitleRepository,
  private val mediaLibraryRepository: MediaLibraryRepository,
  private val modelManager: VoskModelManager
) {
  private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val _state = MutableStateFlow<TranscriptionState>(TranscriptionState.Idle)
  val state: StateFlow<TranscriptionState> = _state.asStateFlow()

  private var activeJob: Job? = null
  private val modelLock = Any()
  @Volatile
  private var cachedModel: Model? = null
  @Volatile
  private var cachedModelLang: String? = null

  fun startEnglishTranscription(
    videoUri: String,
    videoTitle: String,
    mode: TranscriptionMode = TranscriptionMode.ACCURATE
  ) {
    startTranscription(videoUri, videoTitle, "en", mode)
  }

  fun startTranscription(
    videoUri: String,
    videoTitle: String,
    languageCode: String,
    mode: TranscriptionMode = TranscriptionMode.ACCURATE
  ) {
    // Auto-upgrade English to downloaded HD model in Accurate mode when available
    val effectiveCode = if (mode == TranscriptionMode.ACCURATE &&
      languageCode == "en" &&
      modelManager.isLanguageReady("en-hd")
    ) {
      "en-hd"
    } else {
      languageCode
    }
    val lang = SttLanguageCatalog.findByCode(effectiveCode)
    val isFast = mode == TranscriptionMode.FAST
    val current = _state.value
    if ((current is TranscriptionState.PreparingModel || current is TranscriptionState.Transcribing) &&
      activeJob?.isActive == true
    ) {
      activeJob?.cancel()
    }

    var launchedJob: Job? = null
    launchedJob = engineScope.launch(start = CoroutineStart.LAZY) {
      var recognizer: Recognizer? = null
      try {
        runCatching { LibVosk.setLogLevel(LogLevel.WARNINGS) }

        _state.value = TranscriptionState.PreparingModel(
          videoUri = videoUri,
          videoTitle = videoTitle,
          languageCode = lang.code,
          languageLabel = lang.displayName
        )

        val model = loadOrReuseModel(lang.code)

        recognizer = Recognizer(model, 16_000.0f).apply {
          setWords(!isFast)
          setPartialWords(false)
        }

        val collectedWords = mutableListOf<WordToken>()
        val collectedSegments = mutableListOf<Triple<Long, Long, String>>()
        var lastSegmentEndMs = 0L
        var lastAudioTimeMs = 0L
        var lastPhrase = ""
        var lastEmitMs = 0L

        _state.value = TranscriptionState.Transcribing(
          videoUri = videoUri,
          videoTitle = videoTitle,
          progress = 0.02f,
          stageLabel = "${mode.label} · ${lang.shortTag}…",
          latestPhrase = "",
          languageCode = lang.code,
          languageLabel = lang.displayName
        )

        AudioPcmExtractor.streamAs16kMonoPcm(
          context = context,
          videoUri = Uri.parse(videoUri),
          chunkBytes = if (isFast) AudioPcmExtractor.FAST_CHUNK_BYTES else AudioPcmExtractor.DEFAULT_CHUNK_BYTES,
          enhanceAudio = !isFast
        ) { chunk, length, progress, endTimeSec ->
          val activeRecognizer = recognizer ?: return@streamAs16kMonoPcm
          val endMs = (endTimeSec * 1000.0).toLong().coerceAtLeast(lastAudioTimeMs)
          lastAudioTimeMs = endMs

          val isSegmentFinal = activeRecognizer.acceptWaveForm(chunk, length)
          if (isSegmentFinal) {
            if (isFast) {
              val segText = CueSegmenter.parseSegmentText(activeRecognizer.result)
              if (segText.isNotEmpty()) {
                collectedSegments.add(Triple(lastSegmentEndMs, endMs, segText))
                lastPhrase = segText.split(' ').takeLast(8).joinToString(" ")
              }
              lastSegmentEndMs = endMs
            } else {
              val words = CueSegmenter.parseVoskWords(activeRecognizer.result)
              if (words.isNotEmpty()) {
                collectedWords.addAll(words)
                lastPhrase = words.takeLast(8).joinToString(" ") { it.word }
              }
            }
          } else if (!isFast) {
            val partial = CueSegmenter.parsePartialText(activeRecognizer.partialResult)
            if (partial.isNotEmpty()) {
              lastPhrase = partial.split(' ').takeLast(8).joinToString(" ")
            }
          }

          val now = System.currentTimeMillis()
          val emitIntervalMs = if (isFast) 280L else 160L
          if (now - lastEmitMs >= emitIntervalMs || progress >= 0.99f) {
            lastEmitMs = now
            if (activeJob === launchedJob) {
              _state.value = TranscriptionState.Transcribing(
                videoUri = videoUri,
                videoTitle = videoTitle,
                progress = progress.coerceIn(0.02f, 0.97f),
                stageLabel = "${mode.label} · ${lang.displayName} (${(progress * 100).toInt()}%)",
                latestPhrase = lastPhrase,
                languageCode = lang.code,
                languageLabel = lang.displayName
              )
            }
          }
        }

        val cues = if (isFast) {
          val tailText = CueSegmenter.parseSegmentText(recognizer.finalResult)
          if (tailText.isNotEmpty()) {
            collectedSegments.add(Triple(lastSegmentEndMs, lastAudioTimeMs.coerceAtLeast(lastSegmentEndMs + 900L), tailText))
          }
          CueSegmenter.segmentTextChunksIntoCues(collectedSegments)
        } else {
          val finalWords = CueSegmenter.parseVoskWords(recognizer.finalResult)
          if (finalWords.isNotEmpty()) {
            collectedWords.addAll(finalWords)
          }
          CueSegmenter.segmentWordsIntoCues(collectedWords)
        }
        if (cues.isEmpty()) {
          throw IOException("No ${lang.displayName} speech was detected in this video's audio.")
        }

        val sampleText = cues.take(2).joinToString(" ") { it.text.replace('\n', ' ') }.take(120)
        val entities = cues.map { cue ->
          SubtitleCueEntity(
            trackId = 0L,
            cueIndex = cue.index,
            startMs = cue.startMs,
            endMs = cue.endMs,
            text = cue.text
          )
        }

        val trackId = subtitleRepository.saveGeneratedTrack(
          videoUri = videoUri,
          label = "${lang.displayName} (${mode.label})",
          languageCode = lang.code,
          source = SubtitleTrackEntity.voskSourceFor(lang.code),
          cues = entities,
          sampleText = sampleText,
          replaceSameSource = true
        )
        mediaLibraryRepository.setActiveSubtitleTrack(videoUri, trackId)

        if (activeJob === launchedJob) {
          _state.value = TranscriptionState.Completed(
            videoUri = videoUri,
            videoTitle = videoTitle,
            trackId = trackId,
            cueCount = cues.size,
            languageCode = lang.code,
            languageLabel = lang.displayName
          )
        }
      } catch (_: CancellationException) {
        if (activeJob === launchedJob) {
          _state.value = TranscriptionState.Idle
        }
      } catch (t: Throwable) {
        if (activeJob === launchedJob) {
          val message = t.message?.takeIf { it.isNotBlank() }
            ?: "Unable to generate ${lang.displayName} subtitles for this video."
          _state.value = TranscriptionState.Error(
            videoUri = videoUri,
            videoTitle = videoTitle,
            message = message,
            languageCode = lang.code,
            languageLabel = lang.displayName
          )
        }
      } finally {
        runCatching { recognizer?.close() }
        if (activeJob === launchedJob) {
          activeJob = null
        }
      }
    }
    activeJob = launchedJob
    launchedJob.start()
  }

  private suspend fun loadOrReuseModel(languageCode: String): Model {
    synchronized(modelLock) {
      val existing = cachedModel
      if (existing != null && cachedModelLang == languageCode) {
        return existing
      }
    }

    val modelDir = modelManager.resolveReadyModelDir(languageCode)
    return synchronized(modelLock) {
      val existing = cachedModel
      if (existing != null && cachedModelLang == languageCode) {
        existing
      } else {
        // Close previous native model before allocating the next one to avoid OOM
        runCatching { existing?.close() }
        cachedModel = null
        cachedModelLang = null
        Model(modelDir.absolutePath).also {
          cachedModel = it
          cachedModelLang = languageCode
        }
      }
    }
  }

  fun evictCachedModelIfIdle(onlyLanguageCode: String? = null) {
    if (activeJob?.isActive == true) return
    synchronized(modelLock) {
      if (onlyLanguageCode == null || cachedModelLang == onlyLanguageCode) {
        runCatching { cachedModel?.close() }
        cachedModel = null
        cachedModelLang = null
      }
    }
  }

  fun cancel() {
    activeJob?.cancel()
    activeJob = null
    _state.value = TranscriptionState.Idle
  }

  fun clearTerminalState() {
    if (_state.value is TranscriptionState.Completed || _state.value is TranscriptionState.Error) {
      _state.value = TranscriptionState.Idle
    }
  }
}

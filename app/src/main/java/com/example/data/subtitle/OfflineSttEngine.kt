package com.example.data.subtitle

import android.content.Context
import android.net.Uri
import com.example.data.db.SubtitleCueEntity
import com.example.data.db.SubtitleTrackEntity
import com.example.data.model.TranscriptionState
import com.example.data.model.WordToken
import com.example.data.repository.MediaLibraryRepository
import com.example.data.repository.SubtitleRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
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
  private val mediaLibraryRepository: MediaLibraryRepository
) {
  private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val _state = MutableStateFlow<TranscriptionState>(TranscriptionState.Idle)
  val state: StateFlow<TranscriptionState> = _state.asStateFlow()

  private var activeJob: Job? = null
  @Volatile
  private var cachedModel: Model? = null

  fun startEnglishTranscription(videoUri: String, videoTitle: String) {
    val current = _state.value
    if ((current is TranscriptionState.PreparingModel || current is TranscriptionState.Transcribing) &&
      activeJob?.isActive == true
    ) {
      activeJob?.cancel()
    }

    activeJob = engineScope.launch {
      var recognizer: Recognizer? = null
      try {
        runCatching { LibVosk.setLogLevel(LogLevel.WARNINGS) }

        _state.value = TranscriptionState.PreparingModel(videoUri, videoTitle)
        val model = cachedModel ?: run {
          val modelDir = VoskModelUnpacker.ensureModelReady(context)
          Model(modelDir.absolutePath).also { cachedModel = it }
        }

        recognizer = Recognizer(model, 16_000.0f).apply {
          setWords(true)
        }

        val collectedWords = mutableListOf<WordToken>()
        var lastPhrase = ""
        var lastEmitMs = 0L

        _state.value = TranscriptionState.Transcribing(
          videoUri = videoUri,
          videoTitle = videoTitle,
          progress = 0.02f,
          stageLabel = "Decoding & transcribing audio…",
          latestPhrase = ""
        )

        AudioPcmExtractor.streamAs16kMonoPcm(
          context = context,
          videoUri = Uri.parse(videoUri)
        ) { chunk, length, progress ->
          val activeRecognizer = recognizer ?: return@streamAs16kMonoPcm
          val isSegmentFinal = activeRecognizer.acceptWaveForm(chunk, length)
          if (isSegmentFinal) {
            val words = CueSegmenter.parseVoskWords(activeRecognizer.result)
            if (words.isNotEmpty()) {
              collectedWords.addAll(words)
              lastPhrase = words.takeLast(8).joinToString(" ") { it.word }
            }
          } else {
            val partial = CueSegmenter.parsePartialText(activeRecognizer.partialResult)
            if (partial.isNotEmpty()) {
              lastPhrase = partial.split(' ').takeLast(8).joinToString(" ")
            }
          }

          val now = System.currentTimeMillis()
          if (now - lastEmitMs >= 160L || progress >= 0.99f) {
            lastEmitMs = now
            _state.value = TranscriptionState.Transcribing(
              videoUri = videoUri,
              videoTitle = videoTitle,
              progress = progress.coerceIn(0.02f, 0.97f),
              stageLabel = "Transcribing English (${(progress * 100).toInt()}%)",
              latestPhrase = lastPhrase
            )
          }
        }

        val finalWords = CueSegmenter.parseVoskWords(recognizer.finalResult)
        if (finalWords.isNotEmpty()) {
          collectedWords.addAll(finalWords)
        }

        val cues = CueSegmenter.segmentWordsIntoCues(collectedWords)
        if (cues.isEmpty()) {
          throw IOException("No English speech was detected in this video's audio.")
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
          label = "English (Offline Vosk)",
          languageCode = "en",
          source = SubtitleTrackEntity.SOURCE_VOSK_EN,
          cues = entities,
          sampleText = sampleText,
          replaceSameSource = true
        )
        mediaLibraryRepository.setActiveSubtitleTrack(videoUri, trackId)

        _state.value = TranscriptionState.Completed(
          videoUri = videoUri,
          videoTitle = videoTitle,
          trackId = trackId,
          cueCount = cues.size
        )
      } catch (_: CancellationException) {
        _state.value = TranscriptionState.Idle
      } catch (t: Throwable) {
        val message = t.message?.takeIf { it.isNotBlank() }
          ?: "Unable to generate subtitles for this video."
        _state.value = TranscriptionState.Error(
          videoUri = videoUri,
          videoTitle = videoTitle,
          message = message
        )
      } finally {
        runCatching { recognizer?.close() }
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

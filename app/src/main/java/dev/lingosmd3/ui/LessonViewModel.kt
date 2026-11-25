package dev.lingosmd3.ui

import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.lingosmd3.data.ChangeWordsetStep
import dev.lingosmd3.data.ExerciseStep
import dev.lingosmd3.data.Feedback
import dev.lingosmd3.data.FinishedStep
import dev.lingosmd3.data.LessonBrowse
import dev.lingosmd3.data.LessonDenied
import dev.lingosmd3.data.LessonReady
import dev.lingosmd3.data.LingosApi
import dev.lingosmd3.data.LingosException
import dev.lingosmd3.data.NetworkException
import dev.lingosmd3.data.NotAuthenticatedException
import dev.lingosmd3.data.SelectLevelStep
import dev.lingosmd3.data.StaleLessonException
import dev.lingosmd3.data.Step
import dev.lingosmd3.data.UnknownStep
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LessonStats(val correct: Int = 0, val wrong: Int = 0) {
    val attempts get() = correct + wrong
    val accuracy: Int get() = if (attempts == 0) 100 else (correct * 100) / attempts
}

enum class Notice { NETWORK, SERVER }

sealed interface LessonState {
    data object Loading : LessonState

    /** Trwa lekcja. [feedback] != null → pokazujemy wynik i czekamy na „Dalej”. */
    data class Active(
        val lessonId: Long,
        val step: Step,
        val feedback: Feedback? = null,
        val nextStep: Step? = null,
        val submitting: Boolean = false,
        val notice: Notice? = null,
        val stats: LessonStats = LessonStats(),
    ) : LessonState

    data class Finished(val stats: LessonStats) : LessonState

    /** Serwer odmówił startu (limit, brak słówek, premium…). */
    data class Denied(val reason: String, val ctaUrl: String) : LessonState

    /** Stan niewspierany w apce (zmiana zestawu, wybór poziomu, premium) – kontynuacja w przeglądarce. */
    data class Unsupported(val openUrl: String?) : LessonState

    data object Stale : LessonState
    data object NeedLogin : LessonState
    data class Failed(val notice: Notice) : LessonState
}

class LessonViewModel(
    private val api: LingosApi,
    private val groupIdProvider: suspend () -> Int,
    private val unitId: Int?,
    private val autoPlay: () -> Boolean,
) : ViewModel() {

    private val _state = MutableStateFlow<LessonState>(LessonState.Loading)
    val state: StateFlow<LessonState> = _state.asStateFlow()

    private var player: MediaPlayer? = null
    private var carriedStats = LessonStats()

    init { start() }

    fun start() {
        _state.value = LessonState.Loading
        viewModelScope.launch {
            try {
                when (val s = api.startLesson(groupIdProvider(), unitId)) {
                    is LessonReady -> {
                        if (s.premium != null) _state.value = LessonState.Unsupported(api.baseUrl.resolve("/student/dashboard").toString())
                        else apply(s.lessonId, s.step, LessonStats())
                    }
                    is LessonBrowse -> _state.value = LessonState.Unsupported(api.baseUrl.resolve("/student/wordsets").toString())
                    is LessonDenied -> _state.value = LessonState.Denied(s.reason, s.ctaUrl)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: LingosException) {
                _state.value = failure(e)
            }
        }
    }

    private fun failure(e: LingosException): LessonState = when (e) {
        is NotAuthenticatedException -> LessonState.NeedLogin
        is StaleLessonException -> LessonState.Stale
        is NetworkException -> LessonState.Failed(Notice.NETWORK)
        else -> LessonState.Failed(Notice.SERVER)
    }

    private fun apply(lessonId: Long, step: Step, stats: LessonStats) {
        _state.value = when (step) {
            is ExerciseStep -> LessonState.Active(lessonId, step, stats = stats)
            is FinishedStep -> LessonState.Finished(stats)
            is ChangeWordsetStep -> LessonState.Unsupported(api.baseUrl.resolve(step.continueUrl)?.toString())
            is SelectLevelStep, is UnknownStep -> LessonState.Unsupported(api.baseUrl.resolve("/student/dashboard").toString())
        }
    }

    fun submit(answer: String) = send(answer, skip = false)
    fun skip() = send("", skip = true)

    /** „Dalej” na slajdzie nowego słowa. */
    fun acknowledgeNewWord() = send("", skip = false)

    private fun send(answer: String, skip: Boolean) {
        val a = _state.value as? LessonState.Active ?: return
        if (a.submitting || a.feedback != null) return
        val exercise = (a.step as? ExerciseStep)?.exercise ?: return
        _state.value = a.copy(submitting = true, notice = null)
        viewModelScope.launch {
            try {
                val r = api.answer(a.lessonId, exercise.identifier, answer, skip)
                val fb = r.feedback
                if (fb == null) {
                    apply(a.lessonId, r.step, a.stats)
                } else {
                    val stats = if (fb.isCorrect) a.stats.copy(correct = a.stats.correct + 1) else a.stats.copy(wrong = a.stats.wrong + 1)
                    _state.value = a.copy(submitting = false, feedback = fb, nextStep = r.step, stats = stats)
                    if (autoPlay()) play(fb.audioUrl)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: LingosException) {
                _state.value = when (e) {
                    is NetworkException -> a.copy(submitting = false, notice = Notice.NETWORK)
                    is NotAuthenticatedException, is StaleLessonException -> failure(e)
                    else -> a.copy(submitting = false, notice = Notice.SERVER)
                }
            }
        }
    }

    fun continueAfterFeedback() {
        val a = _state.value as? LessonState.Active ?: return
        val next = a.nextStep ?: return
        stopAudio()
        apply(a.lessonId, next, a.stats)
    }

    fun replayAudio() {
        ((_state.value as? LessonState.Active)?.feedback)?.audioUrl?.let(::play)
    }

    fun dismissNotice() = _state.update { if (it is LessonState.Active) it.copy(notice = null) else it }

    private fun play(url: String) {
        if (url.isBlank() || !url.startsWith("https://")) return
        stopAudio()
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
                )
                setDataSource(url)
                setOnPreparedListener { it.start() }
                setOnCompletionListener { stopAudio() }
                setOnErrorListener { _, _, _ -> stopAudio(); true }
                prepareAsync()
            }
        } catch (_: Exception) {
            stopAudio()
        }
    }

    private fun stopAudio() {
        player?.let { runCatching { it.release() } }
        player = null
    }

    override fun onCleared() {
        stopAudio()
        super.onCleared()
    }
}

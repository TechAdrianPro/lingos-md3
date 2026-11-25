package dev.lingosmd3.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/** Postęp lekcji (`current` z `total`). */
data class Progress(val current: Int, val total: Int) {
    val fraction: Float get() = if (total <= 0) 0f else (current.toFloat() / total).coerceIn(0f, 1f)
}

sealed interface Exercise {
    val identifier: Long
}

/** Fiszka: użytkownik wpisuje tłumaczenie (`main` to wyrażenie po polsku). */
data class FlashcardExercise(
    override val identifier: Long,
    val main: String,
    val additional: String,
    val specialCharacters: List<String>,
) : Exercise

/** Slajd „Nowe słowo” (`new_teacher` / `new_premium`) – prezentacja, bez pytania. */
data class NewWordExercise(
    override val identifier: Long,
    val premium: Boolean,
    val word: String,
    val translation: String,
    val contextHtml: String,
) : Exercise

data class UnknownExercise(override val identifier: Long, val type: String) : Exercise

data class WordsetOption(val id: Int, val name: String, val url: String)

sealed interface Step {
    val progress: Progress
}

data class ExerciseStep(override val progress: Progress, val exercise: Exercise) : Step
data class FinishedStep(override val progress: Progress, val url: String) : Step
data class ChangeWordsetStep(
    override val progress: Progress,
    val continueUrl: String,
    val options: List<WordsetOption>,
) : Step
data class SelectLevelStep(override val progress: Progress) : Step
data class UnknownStep(override val progress: Progress, val state: String) : Step

data class Feedback(
    val result: Int,
    val correct: String,
    val additionalAnswers: List<String>,
    val audioUrl: String,
    val sentence: String,
) {
    val isCorrect: Boolean get() = result > 0
}

data class AnswerResult(val step: Step, val feedback: Feedback?)

data class PremiumUrls(val answerUrl: String, val nextUrl: String)

sealed interface LessonStart
data class LessonReady(
    val lessonId: Long,
    val leaveUrl: String,
    val step: Step,
    val premium: PremiumUrls?,
) : LessonStart
data class LessonBrowse(val cards: List<Pair<String, String>>) : LessonStart
data class LessonDenied(val reason: String, val ctaUrl: String) : LessonStart

/** Parsowanie JSON-a lekcji. Ręczne, aby tolerować nieznane warianty bez wywalania aplikacji. */
object LessonParser {

    fun parseStart(o: JsonObject): LessonStart = when (val status = o.str("status")) {
        "ok" -> LessonReady(
            lessonId = o.long("lessonId") ?: throw ParseException("brak lessonId"),
            leaveUrl = o.str("leaveUrl"),
            step = parseStep(o.obj("step") ?: throw ParseException("brak step")),
            premium = o.obj("premium")?.let { PremiumUrls(it.str("answerUrl"), it.str("nextUrl")) },
        )
        "browse" -> LessonBrowse(
            (o["cards"] as? JsonArray).orEmpty().mapNotNull { c ->
                (c as? JsonObject)?.let { it.str("word") to it.str("translation") }
            },
        )
        "error" -> LessonDenied(o.str("reason"), o.str("ctaUrl"))
        else -> throw ParseException("nieznany status lekcji: $status")
    }

    fun parseAnswer(o: JsonObject): AnswerResult = AnswerResult(
        step = parseStep(o.obj("step") ?: throw ParseException("brak step")),
        feedback = o.obj("feedback")?.let(::parseFeedback),
    )

    fun parseFeedback(o: JsonObject) = Feedback(
        result = o.int("result") ?: 0,
        correct = o.str("correct"),
        additionalAnswers = (o["additionalAnswers"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
        audioUrl = o.str("audioUrl"),
        sentence = o.str("sentence"),
    )

    fun parseStep(o: JsonObject): Step {
        val progress = o.obj("progress")?.let { Progress(it.int("current") ?: 0, it.int("total") ?: 0) } ?: Progress(0, 0)
        return when (val state = o.str("state")) {
            "exercise" -> ExerciseStep(progress, parseExercise(o.obj("exercise") ?: throw ParseException("brak exercise")))
            "finished" -> FinishedStep(progress, o.str("url"))
            "change_wordset" -> ChangeWordsetStep(
                progress,
                o.str("continueUrl"),
                (o["options"] as? JsonArray).orEmpty().mapNotNull { e ->
                    (e as? JsonObject)?.let { WordsetOption(it.int("id") ?: 0, it.str("name"), it.str("url")) }
                },
            )
            "select_level" -> SelectLevelStep(progress)
            else -> UnknownStep(progress, state)
        }
    }

    private fun parseExercise(o: JsonObject): Exercise {
        val id = o.long("identifier") ?: throw ParseException("brak identifier")
        return when (val type = o.str("type")) {
            "flashcard" -> FlashcardExercise(
                id,
                main = o.str("main"),
                additional = o.str("additional"),
                specialCharacters = (o["specialCharacterList"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
            )
            "new_teacher", "new_premium" -> NewWordExercise(
                id,
                premium = type == "new_premium",
                word = o.str("word"),
                translation = o.str("translation"),
                contextHtml = o.str("context"),
            )
            else -> UnknownExercise(id, type)
        }
    }

    private fun JsonObject.str(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull
    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
    @Suppress("unused") private fun JsonElement?.bool(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull
}

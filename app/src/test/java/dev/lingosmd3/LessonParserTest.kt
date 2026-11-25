package dev.lingosmd3

import dev.lingosmd3.data.ChangeWordsetStep
import dev.lingosmd3.data.ExerciseStep
import dev.lingosmd3.data.FinishedStep
import dev.lingosmd3.data.FlashcardExercise
import dev.lingosmd3.data.LessonBrowse
import dev.lingosmd3.data.LessonDenied
import dev.lingosmd3.data.LessonParser
import dev.lingosmd3.data.LessonReady
import dev.lingosmd3.data.NewWordExercise
import dev.lingosmd3.data.ParseException
import dev.lingosmd3.data.SelectLevelStep
import dev.lingosmd3.data.UnknownExercise
import dev.lingosmd3.data.UnknownStep
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class LessonParserTest {
    private fun obj(s: String) = Json.parseToJsonElement(s) as JsonObject
    private fun fixture(n: String) = obj(Fixtures.text(n))

    @Test fun `start ok z prawdziwej odpowiedzi - fiszka`() {
        val s = LessonParser.parseStart(fixture("lesson_start.json")) as LessonReady
        assertEquals(17837639L, s.lessonId)
        assertEquals("/learning/leave/dashboard", s.leaveUrl)
        assertNull(s.premium)
        val step = s.step as ExerciseStep
        assertEquals(0, step.progress.current); assertEquals(20, step.progress.total)
        val ex = step.exercise as FlashcardExercise
        assertEquals(340104505L, ex.identifier)
        assertEquals("naleśnik", ex.main)
        assertEquals(listOf("ä", "ö", "ü", "ß"), ex.specialCharacters)
    }

    @Test fun `odpowiedz poprawna`() {
        val r = LessonParser.parseAnswer(fixture("answer_correct.json"))
        assertTrue(r.feedback!!.isCorrect)
        assertTrue(r.feedback!!.correct.isNotBlank())
        assertTrue(r.step is ExerciseStep)
    }

    @Test fun `odpowiedz bledna - result 0 i to samo cwiczenie`() {
        val r = LessonParser.parseAnswer(fixture("answer_wrong.json"))
        assertEquals(0, r.feedback!!.result)
        assertFalse(r.feedback!!.isCorrect)
        assertTrue(r.step is ExerciseStep)
    }

    @Test fun `po poprawnej odpowiedzi nastepuje slajd nowego slowa`() {
        val r = LessonParser.parseAnswer(fixture("answer_to_slide.json"))
        val ex = (r.step as ExerciseStep).exercise as NewWordExercise
        assertEquals("die Pizza", ex.word); assertEquals("pizza", ex.translation)
        assertFalse(ex.premium); assertEquals("", ex.contextHtml)
    }

    @Test fun `Dalej na slajdzie - feedback null i fiszka tego samego slowa`() {
        val r = LessonParser.parseAnswer(fixture("answer_after_slide.json"))
        assertNull(r.feedback)
        assertEquals("pizza", ((r.step as ExerciseStep).exercise as FlashcardExercise).main)
    }

    @Test fun `koniec lekcji`() {
        val r = LessonParser.parseAnswer(fixture("answer_finished.json"))
        val step = r.step as FinishedStep
        assertEquals("/student-confirmed/group/finished", step.url)
        assertEquals(step.progress.total, step.progress.current)
        assertEquals(1f, step.progress.fraction, 0f)
    }

    @Test fun `tryb browse i odmowa startu`() {
        val b = LessonParser.parseStart(obj("""{"status":"browse","leaveUrl":"/x","cards":[{"word":"der Hund","translation":"pies"}]}""")) as LessonBrowse
        assertEquals(listOf("der Hund" to "pies"), b.cards)
        val d = LessonParser.parseStart(obj("""{"status":"error","reason":"limit-exceeded","ctaUrl":"/student/premium"}""")) as LessonDenied
        assertEquals("limit-exceeded", d.reason)
    }

    @Test fun `premium url sa zachowane`() {
        val s = LessonParser.parseStart(obj("""{"status":"ok","lessonId":5,"leaveUrl":"/l","premium":{"answerUrl":"/a","nextUrl":"/n"},
            "step":{"state":"exercise","progress":{"current":0,"total":3},"exercise":{"type":"new_premium","identifier":7,"word":"w","translation":"t","context":"<b>x</b>"}}}""")) as LessonReady
        assertEquals("/a", s.premium!!.answerUrl)
        assertTrue(((s.step as ExerciseStep).exercise as NewWordExercise).premium)
    }

    @Test fun `nieznane stany nie wywalaja parsera`() {
        assertTrue(LessonParser.parseStep(obj("""{"state":"select_level","progress":{"current":1,"total":2}}""")) is SelectLevelStep)
        assertTrue(LessonParser.parseStep(obj("""{"state":"cos_nowego","progress":{"current":1,"total":2}}""")) is UnknownStep)
        val cw = LessonParser.parseStep(obj("""{"state":"change_wordset","progress":{"current":1,"total":2},"continueUrl":"/c","options":[{"id":3,"name":"Zestaw","url":"/z"}]}""")) as ChangeWordsetStep
        assertEquals("/z", cw.options.single().url)
        val ex = (LessonParser.parseStep(obj("""{"state":"exercise","progress":{"current":0,"total":1},"exercise":{"type":"audio","identifier":9}}""")) as ExerciseStep).exercise
        assertTrue(ex is UnknownExercise)
    }

    @Test fun `brak wymaganych pol to ParseException`() {
        try { LessonParser.parseStart(obj("""{"status":"ok","leaveUrl":"/l"}""")); fail() } catch (_: ParseException) {}
        try { LessonParser.parseStart(obj("""{"status":"wat"}""")); fail() } catch (_: ParseException) {}
        try { LessonParser.parseStep(obj("""{"state":"exercise","exercise":{"type":"flashcard"}}""")); fail() } catch (_: ParseException) {}
    }
}

package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.quiz.*
import com.nibrascode.mathphysics.ui.i18n.L10n
import org.junit.Assert.*
import org.junit.Test

class QuizTest {
    @Test fun everyTopicMakesTenValidDistinctQuestions() {
        for (t in QuizTopic.entries) for (seed in 1L..60L) {
            val qs = QuizBank.quiz(t, 10, seed)
            assertEquals("$t/$seed", 10, qs.size)
            qs.forEach { q ->
                assertEquals(4, q.options.size); assertTrue(q.correct in 0..3); assertEquals(4, q.options.toSet().size)
                if (t != QuizTopic.MIXED) assertEquals(t, q.topic)
            }
        }
    }

    @Test fun generatedAnswersAreRight() {
        for (seed in 1L..200L) {
            for (q in QuizBank.quiz(QuizTopic.MATH, 10, seed)) when (q.kind) {
                QKind.LINEAR -> {
                    // "ax ± b = c"
                    val m = Regex("""(\d+)x ([+−]) (\d+) = (-?\d+)""").find(q.math)!!.groupValues
                    val a = m[1].toInt(); val b = m[3].toInt() * if (m[2] == "−") -1 else 1; val c = m[4].toInt()
                    assertEquals(q.math, ((c - b) / a).toString(), q.options[q.correct])
                    assertEquals(0, (c - b) % a)
                }
                QKind.QUADRATIC -> {
                    val x = q.options[q.correct].toDouble()
                    val p = com.nibrascode.mathphysics.engine.solve.EquationSolver.solveText(q.math.replace("²", "^2").replace("−", "-"), "x")
                    assertEquals(q.math, p.solutions.maxOf { it.value.re }, x, 1e-9)
                }
                else -> {}
            }
        }
        // physics answers: the correct option is the formula evaluated, the others are off by 2× or 10×
        for (f in QuizBank.physicsFormulas) {
            val q = QuizBank.generateFormula(f, kotlin.random.Random(7))!!
            assertTrue(f.id, q.explanation.startsWith(q.arg!!))
        }
        assertTrue("pool ${QuizBank.physicsFormulas.size}", QuizBank.physicsFormulas.size >= 60)
    }

    @Test fun curatedQuestionsHaveTextAndUniqueOptions() {
        assertTrue(QuizBank.curated.size >= 18)
        assertEquals(QuizBank.curated.size, QuizBank.curated.map { it.id }.toSet().size)
        QuizBank.curated.forEach { q ->
            assertNotNull(q.id, L10n.quizQuestion(q.id))
            assertEquals(4, (listOf(q.answer) + q.wrong).toSet().size)
        }
    }

    @Test fun xpStreaksAndBadges() {
        var p = QuizProgress()
        p = Gamification.answer(p, QuizTopic.MATH, true, 100)
        assertEquals(10, p.xp); assertEquals(1, p.dayStreak); assertTrue(Badge.FIRST_CORRECT in p.badges)
        p = Gamification.answer(p, QuizTopic.MATH, true, 100)
        assertEquals(22, p.xp); assertEquals(2, p.run)
        p = Gamification.answer(p, QuizTopic.MATH, false, 100)
        assertEquals(22, p.xp); assertEquals(0, p.run); assertEquals(2, p.bestRun)
        // next day continues the day streak, a gap resets it
        p = Gamification.answer(p, QuizTopic.PHYSICS, true, 101); assertEquals(2, p.dayStreak)
        p = Gamification.answer(p, QuizTopic.CHEMISTRY, true, 102); assertEquals(3, p.dayStreak); assertTrue(Badge.DAYS_3 in p.badges)
        p = Gamification.answer(p, QuizTopic.GEOMETRY, true, 105); assertEquals(1, p.dayStreak); assertEquals(3, p.bestDayStreak)
        assertTrue(Badge.ALL_TOPICS in p.badges)
        repeat(5) { p = Gamification.answer(p, QuizTopic.MIXED, true, 105) }
        assertTrue(Badge.RUN_5 in p.badges)
        val xp = p.xp
        assertEquals(xp, Gamification.finish(p, 9, 10).xp)
        p = Gamification.finish(p, 10, 10)
        assertEquals(xp + Gamification.PERFECT_BONUS, p.xp); assertTrue(Badge.PERFECT in p.badges)
        // run bonus is capped
        assertEquals(20, Gamification.xpFor(true, 50))
        // levels
        assertEquals(1, Gamification.level(0)); assertEquals(2, Gamification.level(50)); assertEquals(3, Gamification.level(200)); assertEquals(2, Gamification.level(199))
        // storage round trip and corrupt input
        assertEquals(p, Gamification.decode(Gamification.encode(p)))
        assertEquals(QuizProgress(), Gamification.decode("garbage"))
        assertEquals(QuizProgress(), Gamification.decode(null))
    }
}

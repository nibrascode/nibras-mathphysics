package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.quiz.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamTest {
    @Test fun buildRespectsCountDifficultyAndSeed() {
        for (t in QuizTopic.entries) for (d in Difficulty.entries) {
            val cfg = ExamConfig(t, d, 12, 10, 42)
            val qs = Exams.build(cfg)
            assertEquals("$t $d", 12, qs.size)
            assertEquals(qs, Exams.build(cfg))
            assertEquals(qs.size, qs.distinct().size)
            if (t != QuizTopic.MIXED) assertTrue(qs.all { it.topic == t })
        }
        // math has questions of every level, so the chosen level dominates
        val hard = Exams.build(ExamConfig(QuizTopic.MATH, Difficulty.HARD, 10, 5, 7))
        assertTrue(hard.count { Exams.difficultyOf(it) == Difficulty.HARD } >= 5)
        val easy = Exams.build(ExamConfig(QuizTopic.GEOMETRY, Difficulty.EASY, 6, 5, 7))
        assertTrue(easy.all { Exams.difficultyOf(it) == Difficulty.EASY })
    }

    @Test fun gradingAndPerTopicBreakdown() {
        val cfg = ExamConfig(QuizTopic.MIXED, Difficulty.MEDIUM, 10, 5, 3)
        val qs = Exams.build(cfg)
        val answers = qs.mapIndexed { i, q -> when { i < 6 -> q.correct; i < 8 -> (q.correct + 1) % q.options.size; else -> -1 } }
        val r = Exams.grade(cfg, qs, answers, 400, timedOut = true, now = 1000L)
        assertEquals(6, r.correct); assertEquals(2, r.unanswered); assertEquals(60, r.percent)
        assertEquals(300, r.secondsUsed) // capped at the limit
        assertEquals(10, r.perTopic.values.sumOf { it.total }); assertEquals(6, r.perTopic.values.sumOf { it.correct })
        val back = Exams.decode(Exams.encode(listOf(r)))
        assertEquals(listOf(r), back)
        var h = emptyList<ExamResult>(); repeat(60) { h = Exams.add(h, r.copy(time = it.toLong())) }
        assertEquals(Exams.HISTORY_MAX, h.size); assertEquals(59L, h.first().time)
        assertEquals("1:05", Exams.clock(65)); assertEquals("0:00", Exams.clock(-3))
        assertTrue(Exams.decode("garbage\n").isEmpty())
    }
}

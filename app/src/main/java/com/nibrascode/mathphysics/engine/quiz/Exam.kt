package com.nibrascode.mathphysics.engine.quiz

import com.nibrascode.mathphysics.engine.physics.FormulaLibrary
import kotlin.math.abs
import kotlin.math.roundToInt

enum class Difficulty { EASY, MEDIUM, HARD }

/** A timed exam: [count] questions on [topic] at [difficulty] within [minutes]. */
data class ExamConfig(val topic: QuizTopic, val difficulty: Difficulty, val count: Int, val minutes: Int, val seed: Long) {
    init { require(count in COUNTS && minutes in MINUTES) }
    companion object {
        val COUNTS = 5..40
        val MINUTES = 1..120
    }
}

/** Topic → (correct, total) for the per-topic breakdown. */
data class TopicScore(val correct: Int, val total: Int) { val percent get() = if (total == 0) 0 else (100.0 * correct / total).roundToInt() }

data class ExamResult(
    val time: Long, val topic: QuizTopic, val difficulty: Difficulty, val total: Int, val correct: Int, val unanswered: Int,
    val secondsUsed: Int, val minutes: Int, val perTopic: Map<QuizTopic, TopicScore>, val timedOut: Boolean
) {
    val percent get() = if (total == 0) 0 else (100.0 * correct / total).roundToInt()
}

object Exams {
    /** How hard a generated question is, from its kind (and, for formulas, how many quantities it involves). */
    fun difficultyOf(q: QuizQuestion): Difficulty = when (q.kind) {
        QKind.CURATED, QKind.SHAPE, QKind.PYTHAGORAS, QKind.LINEAR -> Difficulty.EASY
        QKind.QUADRATIC, QKind.MOLAR_MASS, QKind.VOLUME, QKind.BOND_ANGLE -> Difficulty.MEDIUM
        QKind.DERIVATIVE -> Difficulty.HARD
        QKind.FORMULA -> if ((FormulaLibrary.byId[q.ref]?.vars?.size ?: 3) <= 3) Difficulty.MEDIUM else Difficulty.HARD
    }

    /**
     * [ExamConfig.count] different questions from the quiz bank, reproducible from the seed. Questions of the chosen
     * difficulty come first; when a topic has too few of them the nearest difficulty fills the rest.
     */
    fun build(cfg: ExamConfig): List<QuizQuestion> {
        val pool = QuizBank.quiz(cfg.topic, cfg.count * 6, cfg.seed)
        val ranked = pool.sortedBy { abs(difficultyOf(it).ordinal - cfg.difficulty.ordinal) }
        val picked = ranked.take(cfg.count)
        // keep the generator's (shuffled) order instead of grouping by difficulty
        return pool.filter { it in picked }
    }

    fun grade(cfg: ExamConfig, questions: List<QuizQuestion>, answers: List<Int>, secondsUsed: Int, timedOut: Boolean, now: Long): ExamResult {
        val per = LinkedHashMap<QuizTopic, TopicScore>()
        var correct = 0; var blank = 0
        questions.forEachIndexed { i, q ->
            val a = answers.getOrElse(i) { -1 }
            val ok = a == q.correct
            if (ok) correct++; if (a < 0) blank++
            val t = per[q.topic] ?: TopicScore(0, 0)
            per[q.topic] = TopicScore(t.correct + if (ok) 1 else 0, t.total + 1)
        }
        return ExamResult(now, cfg.topic, cfg.difficulty, questions.size, correct, blank, secondsUsed.coerceIn(0, cfg.minutes * 60), cfg.minutes, per, timedOut)
    }

    const val HISTORY_MAX = 50

    fun encode(history: List<ExamResult>): String = history.take(HISTORY_MAX).joinToString("\n") { r ->
        listOf(r.time, r.topic.name, r.difficulty.name, r.total, r.correct, r.unanswered, r.secondsUsed, r.minutes, if (r.timedOut) 1 else 0,
            r.perTopic.entries.joinToString(",") { "${it.key.name}:${it.value.correct}:${it.value.total}" }).joinToString(";")
    }

    fun decode(s: String?): List<ExamResult> = s.orEmpty().lines().mapNotNull { line ->
        runCatching {
            val p = line.split(";")
            ExamResult(p[0].toLong(), QuizTopic.valueOf(p[1]), Difficulty.valueOf(p[2]), p[3].toInt(), p[4].toInt(), p[5].toInt(), p[6].toInt(), p[7].toInt(),
                p[9].split(",").filter { it.isNotBlank() }.associate { e -> val (t, c, n) = e.split(":"); QuizTopic.valueOf(t) to TopicScore(c.toInt(), n.toInt()) }, p[8] == "1")
        }.getOrNull()
    }

    /** Newest first, at most [HISTORY_MAX]. */
    fun add(history: List<ExamResult>, r: ExamResult): List<ExamResult> = (listOf(r) + history).take(HISTORY_MAX)

    /** "mm:ss" for the countdown. */
    fun clock(seconds: Int): String { val s = seconds.coerceAtLeast(0); return String.format(java.util.Locale.ROOT, "%d:%02d", s / 60, s % 60) }
}

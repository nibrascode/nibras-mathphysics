package com.nibrascode.mathphysics.engine.quiz

import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sqrt

enum class Badge { FIRST_CORRECT, TEN_CORRECT, FIFTY_CORRECT, RUN_5, RUN_10, PERFECT, DAYS_3, DAYS_7, XP_500, XP_2000, ALL_TOPICS }

/** Everything the quizzes remember, stored locally (DataStore) as one string. */
data class QuizProgress(
    val xp: Int = 0, val answered: Int = 0, val correct: Int = 0,
    val run: Int = 0, val bestRun: Int = 0,
    /** Epoch day of the last answer, or −1. */
    val lastDay: Long = -1, val dayStreak: Int = 0, val bestDayStreak: Int = 0,
    val perfect: Int = 0, val topics: Set<QuizTopic> = emptySet(), val badges: Set<Badge> = emptySet()
) {
    val level: Int get() = Gamification.level(xp)
    val accuracy: Int get() = if (answered == 0) 0 else Math.round(100.0 * correct / answered).toInt()
}

object Gamification {
    const val PERFECT_BONUS = 50

    /** 10 XP per correct answer plus 2 XP for every answer of the current run (up to +10). */
    fun xpFor(correct: Boolean, runBefore: Int): Int = if (correct) 10 + 2 * min(runBefore, 5) else 0

    /** Level n starts at 50·(n−1)² XP: 0, 50, 200, 450, 800, … */
    fun level(xp: Int): Int = floor(sqrt(xp / 50.0)).toInt() + 1
    fun levelStart(level: Int): Int = 50 * (level - 1) * (level - 1)

    fun earned(p: QuizProgress): Set<Badge> = buildSet {
        if (p.correct >= 1) add(Badge.FIRST_CORRECT)
        if (p.correct >= 10) add(Badge.TEN_CORRECT)
        if (p.correct >= 50) add(Badge.FIFTY_CORRECT)
        if (p.bestRun >= 5) add(Badge.RUN_5)
        if (p.bestRun >= 10) add(Badge.RUN_10)
        if (p.perfect >= 1) add(Badge.PERFECT)
        if (p.bestDayStreak >= 3) add(Badge.DAYS_3)
        if (p.bestDayStreak >= 7) add(Badge.DAYS_7)
        if (p.xp >= 500) add(Badge.XP_500)
        if (p.xp >= 2000) add(Badge.XP_2000)
        if (p.topics.containsAll(QuizTopic.entries - QuizTopic.MIXED)) add(Badge.ALL_TOPICS)
    }

    /** Records one answer on [day] (epoch day). Topic MIXED questions count for their own topic. */
    fun answer(p: QuizProgress, topic: QuizTopic, correct: Boolean, day: Long): QuizProgress {
        val streak = when {
            p.lastDay == day -> p.dayStreak
            p.lastDay == day - 1 -> p.dayStreak + 1
            else -> 1
        }
        val run = if (correct) p.run + 1 else 0
        val n = p.copy(
            xp = p.xp + xpFor(correct, p.run), answered = p.answered + 1, correct = p.correct + if (correct) 1 else 0,
            run = run, bestRun = maxOf(p.bestRun, run), lastDay = day, dayStreak = streak, bestDayStreak = maxOf(p.bestDayStreak, streak),
            topics = if (correct && topic != QuizTopic.MIXED) p.topics + topic else p.topics
        )
        return n.copy(badges = n.badges + earned(n))
    }

    /** Closes a quiz: a perfect score (at least 5 questions) earns a bonus. */
    fun finish(p: QuizProgress, score: Int, total: Int): QuizProgress {
        if (total < 5 || score < total) return p
        val n = p.copy(xp = p.xp + PERFECT_BONUS, perfect = p.perfect + 1)
        return n.copy(badges = n.badges + earned(n))
    }

    fun encode(p: QuizProgress): String = listOf(
        "v1", p.xp, p.answered, p.correct, p.run, p.bestRun, p.lastDay, p.dayStreak, p.bestDayStreak, p.perfect,
        p.topics.joinToString(",") { it.name }, p.badges.joinToString(",") { it.name }
    ).joinToString(";")

    fun decode(s: String?): QuizProgress {
        val f = s?.split(';') ?: return QuizProgress()
        if (f.size != 12 || f[0] != "v1") return QuizProgress()
        return runCatching {
            QuizProgress(
                f[1].toInt(), f[2].toInt(), f[3].toInt(), f[4].toInt(), f[5].toInt(), f[6].toLong(), f[7].toInt(), f[8].toInt(), f[9].toInt(),
                f[10].split(',').mapNotNull { n -> QuizTopic.entries.firstOrNull { it.name == n } }.toSet(),
                f[11].split(',').mapNotNull { n -> Badge.entries.firstOrNull { it.name == n } }.toSet()
            )
        }.getOrDefault(QuizProgress())
    }
}

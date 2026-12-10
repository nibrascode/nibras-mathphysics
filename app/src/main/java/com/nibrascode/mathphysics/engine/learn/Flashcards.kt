package com.nibrascode.mathphysics.engine.learn

import com.nibrascode.mathphysics.engine.physics.ConstantsCatalog
import com.nibrascode.mathphysics.engine.physics.FormulaLibrary
import kotlin.math.max
import kotlin.math.roundToInt

/** A flashcard: "f:<formula id>" (name → equation) or "c:<constant symbol>" (name → value). */
data class Flashcard(val id: String) {
    val isFormula get() = id.startsWith("f:")
    val ref get() = id.substringAfter(':')
}

/** SM-2 scheduling state of one card; [due] is an epoch day. */
data class CardState(val ef: Double = 2.5, val reps: Int = 0, val interval: Int = 0, val due: Long = 0, val lapses: Int = 0)

enum class Grade(val q: Int) { AGAIN(1), HARD(3), GOOD(4), EASY(5) }

/**
 * Spaced repetition after SuperMemo-2 (P. Woźniak, 1990): the interval grows 1 → 6 → interval·EF days, the
 * easiness factor EF moves with every answer (never below 1.3), and a failed card starts over and comes back the
 * same session and the next day.
 */
object Sm2 {
    const val MIN_EF = 1.3

    fun review(s: CardState, g: Grade, today: Long): CardState {
        val q = g.q
        val ef = max(MIN_EF, s.ef + (0.1 - (5 - q) * (0.08 + (5 - q) * 0.02)))
        if (q < 3) return CardState(ef, 0, 1, today + 1, s.lapses + 1)
        val reps = s.reps + 1
        val interval = when (reps) {
            1 -> 1
            2 -> if (g == Grade.EASY) 7 else 6
            else -> max(s.interval + 1, (s.interval * ef * if (g == Grade.HARD) 0.8 else if (g == Grade.EASY) 1.3 else 1.0).roundToInt())
        }
        return CardState(ef, reps, interval, today + interval, s.lapses)
    }

    /** Days until the card would come back for each grade (shown on the buttons). */
    fun preview(s: CardState, today: Long): Map<Grade, Int> = Grade.entries.associateWith { g -> if (g == Grade.AGAIN) 0 else (review(s, g, today).due - today).toInt() }
}

/** The deck, the stored progress and today's review queue. */
data class FlashProgress(val states: Map<String, CardState> = emptyMap(), val newDay: Long = -1, val newToday: Int = 0)

object Flashcards {
    const val NEW_PER_DAY = 15

    /** All free formulas and all constants of the catalogue, in a stable order. */
    val deck: List<Flashcard> by lazy {
        FormulaLibrary.all.filter { !it.premium }.map { Flashcard("f:" + it.id) } + ConstantsCatalog.all.map { Flashcard("c:" + it.info.symbol) }
    }

    fun dueCards(p: FlashProgress, today: Long): List<Flashcard> = deck.filter { c -> p.states[c.id]?.let { it.due <= today } == true }
        .sortedBy { p.states.getValue(it.id).due }

    fun newAllowance(p: FlashProgress, today: Long) = NEW_PER_DAY - if (p.newDay == today) p.newToday else 0

    fun newCards(p: FlashProgress, today: Long): List<Flashcard> = deck.filter { it.id !in p.states }.take(newAllowance(p, today).coerceAtLeast(0))

    /** Cards to review today: everything due, then today's share of new cards. */
    fun queue(p: FlashProgress, today: Long): List<Flashcard> = dueCards(p, today) + newCards(p, today)

    fun dailyCount(p: FlashProgress, today: Long) = queue(p, today).size

    /** Records an answer. A card answered AGAIN is returned so the session can show it again before it ends. */
    fun answer(p: FlashProgress, card: Flashcard, g: Grade, today: Long): FlashProgress {
        val old = p.states[card.id]
        val isNew = old == null
        val next = Sm2.review(old ?: CardState(), g, today)
        val newToday = if (!isNew) (if (p.newDay == today) p.newToday else 0) else (if (p.newDay == today) p.newToday + 1 else 1)
        return FlashProgress(p.states + (card.id to next), today, newToday)
    }

    fun encode(p: FlashProgress): String = buildString {
        append("v1;${p.newDay};${p.newToday}\n")
        p.states.forEach { (id, s) -> append("$id;${s.ef};${s.reps};${s.interval};${s.due};${s.lapses}\n") }
    }

    fun decode(text: String?): FlashProgress {
        val lines = text.orEmpty().lines().filter { it.isNotBlank() }
        val head = lines.firstOrNull()?.split(";")
        if (head == null || head[0] != "v1") return FlashProgress()
        val states = lines.drop(1).mapNotNull { l ->
            runCatching { val p = l.split(";"); p[0] to CardState(p[1].toDouble(), p[2].toInt(), p[3].toInt(), p[4].toLong(), p[5].toInt()) }.getOrNull()
        }.toMap()
        return FlashProgress(states, head.getOrNull(1)?.toLongOrNull() ?: -1, head.getOrNull(2)?.toIntOrNull() ?: 0)
    }
}

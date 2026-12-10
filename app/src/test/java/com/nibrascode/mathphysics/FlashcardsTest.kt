package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.learn.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FlashcardsTest {
    @Test fun sm2Intervals() {
        var s = CardState()
        s = Sm2.review(s, Grade.GOOD, 100); assertEquals(1, s.interval); assertEquals(101, s.due)
        s = Sm2.review(s, Grade.GOOD, 101); assertEquals(6, s.interval)
        s = Sm2.review(s, Grade.GOOD, 107); assertEquals(15, s.interval) // 6 · 2.5
        assertEquals(2.5, s.ef, 1e-9)
        val easy = Sm2.review(s, Grade.EASY, 122); assertTrue(easy.interval > Sm2.review(s, Grade.GOOD, 122).interval)
        val hard = Sm2.review(s, Grade.HARD, 122); assertTrue(hard.interval < Sm2.review(s, Grade.GOOD, 122).interval && hard.ef < s.ef)
        // a miss starts over and comes back sooner (tomorrow); EF never drops below 1.3
        val miss = Sm2.review(s, Grade.AGAIN, 122); assertEquals(0, miss.reps); assertEquals(123, miss.due); assertEquals(1, miss.lapses)
        var low = CardState(); repeat(20) { low = Sm2.review(low, Grade.AGAIN, 1) }; assertEquals(Sm2.MIN_EF, low.ef, 1e-9)
        assertEquals(0, Sm2.preview(s, 0).getValue(Grade.AGAIN))
    }

    @Test fun deckAndDailyQueue() {
        val deck = Flashcards.deck
        assertTrue(deck.any { it.isFormula } && deck.any { !it.isFormula })
        assertEquals(deck.size, deck.map { it.id }.toSet().size)
        var p = FlashProgress()
        assertEquals(Flashcards.NEW_PER_DAY, Flashcards.dailyCount(p, 10))
        val first = Flashcards.queue(p, 10)
        first.forEachIndexed { i, c -> p = Flashcards.answer(p, c, if (i == 0) Grade.AGAIN else Grade.GOOD, 10) }
        assertEquals(0, Flashcards.dailyCount(p, 10)) // daily new-card allowance used up
        // next day: all 15 are due (interval 1), plus 15 new ones
        assertEquals(Flashcards.NEW_PER_DAY * 2, Flashcards.dailyCount(p, 11))
        assertEquals(first[0].id, Flashcards.dueCards(p, 11).size.let { Flashcards.dueCards(p, 11).first { it.id == first[0].id }.id })
        val back = Flashcards.decode(Flashcards.encode(p)); assertEquals(p, back)
        assertEquals(FlashProgress(), Flashcards.decode("junk"))
    }
}

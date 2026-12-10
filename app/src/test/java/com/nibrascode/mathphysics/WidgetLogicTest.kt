package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.physics.FormulaLibrary
import com.nibrascode.mathphysics.engine.widget.FormulaOfTheDay
import com.nibrascode.mathphysics.engine.widget.QuickCalc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetLogicTest {
    private fun type(keys: String, s: QuickCalc.State = QuickCalc.State()) = keys.split(' ').fold(s) { st, k -> QuickCalc.press(st, k) }

    @Test fun formulaOfTheDayCyclesThroughFreeFormulas() {
        val c = FormulaOfTheDay.cycle
        assertEquals(FormulaLibrary.all.count { !it.premium }, c.size)
        assertEquals(c.size, c.map { it.id }.toSet().size)
        assertTrue(c.none { it.premium })
        val today = 20_000L
        assertEquals(FormulaOfTheDay.forEpochDay(today), FormulaOfTheDay.forEpochDay(today))          // stable within a day
        assertNotEquals(FormulaOfTheDay.forEpochDay(today).id, FormulaOfTheDay.forEpochDay(today + 1).id)
        assertEquals(c.size, (0 until c.size).map { FormulaOfTheDay.forEpochDay(today + it).id }.toSet().size) // no repeats in a cycle
        assertEquals(FormulaOfTheDay.forEpochDay(-1), c.last())
        for (f in c) assertTrue(f.id, FormulaOfTheDay.equationText(f).contains("="))
        for (f in c) assertTrue(f.id, MainActivity.safeRoute("formula/${f.id}") != null)
    }

    @Test fun routesFromWidgetsAreValidated() {
        assertEquals("calc", MainActivity.safeRoute("calc"))
        assertNull(MainActivity.safeRoute("formula/nope")); assertNull(MainActivity.safeRoute("settings")); assertNull(MainActivity.safeRoute(null))
    }

    @Test fun calculatorKeys() {
        assertEquals("7", type("12 ÷ 3 + 3 =".replace("12", "1 2")).result)
        assertEquals("1 2 ÷ 3 + 3".replace(" ", ""), type("1 2 ÷ 3 + 3 =").expr)
        assertEquals("14", type("2 × ( 3 + 4 ) =").result)
        assertEquals("-5", type("− 5 =").result)
        assertEquals("0.5", type("1 ÷ 2 =").result)
        // continue from the result with an operator; a digit starts over
        assertEquals("21", type("1 4 + 7 =").let { type("=", it) }.result)
        assertEquals("28", type("1 4 = × 2 =").result)
        assertEquals("9", type("1 4 = 9").display)
        // operator replaces the previous operator, double dots are ignored, backspace
        assertEquals("3+", type("3 × +").expr)
        assertEquals("1.5", type("1 . 5 .").expr)
        assertEquals("12", type("1 2 3 ⌫").expr)
        assertEquals("0", type("1 2 C").display)
        // errors
        assertTrue(type("1 ÷ 0 =").error); assertTrue(type("( 2 + =").error)
        assertEquals("4", type("( 2 + = 4").expr)
        assertFalse(type("=").error)
        assertEquals(QuickCalc.MAX_LENGTH, type(List(60) { "9" }.joinToString(" ")).expr.length)
        assertEquals(20, QuickCalc.KEYS.size)
    }
}

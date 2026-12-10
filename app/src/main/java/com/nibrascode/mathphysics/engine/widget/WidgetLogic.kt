package com.nibrascode.mathphysics.engine.widget

import com.nibrascode.mathphysics.engine.core.Evaluator
import com.nibrascode.mathphysics.engine.core.NumberFormatter
import com.nibrascode.mathphysics.engine.core.Parser
import com.nibrascode.mathphysics.engine.core.Printer
import com.nibrascode.mathphysics.engine.physics.Formula
import com.nibrascode.mathphysics.engine.physics.FormulaLibrary
import com.nibrascode.mathphysics.engine.physics.FormulaSolver

/** "Formula of the day": the same free formula for everyone on a given day, cycling through the library without repeats. */
object FormulaOfTheDay {
    /** Free formulas in a fixed shuffled order (seeded, so it is stable across installs and app updates that keep the ids). */
    val cycle: List<Formula> by lazy { FormulaLibrary.all.filter { !it.premium }.sortedBy { it.id }.shuffled(kotlin.random.Random(20261210)) }

    fun forEpochDay(day: Long): Formula = cycle[Math.floorMod(day, cycle.size.toLong()).toInt()]

    /** Pretty "lhs = rhs" (same printer as the formula screen), falling back to the raw equation. */
    fun equationText(f: Formula): String = runCatching { val (l, r) = FormulaSolver.equation(f); Printer.pretty(l) + " = " + Printer.pretty(r) }.getOrDefault(f.equation)
}

/**
 * Key handling of the home-screen quick calculator. The state is the expression being typed and, after "=", the
 * result (which the next operator continues from, and the next digit replaces).
 */
object QuickCalc {
    data class State(val expr: String = "", val result: String? = null, val error: Boolean = false) {
        /** What the big display line shows. */
        val display: String get() = when { error -> "!"; result != null -> result; expr.isEmpty() -> "0"; else -> expr }
    }

    val KEYS = listOf("C", "(", ")", "⌫", "7", "8", "9", "÷", "4", "5", "6", "×", "1", "2", "3", "−", "0", ".", "=", "+")
    private val OPS = setOf("÷", "×", "−", "+")
    const val MAX_LENGTH = 40

    fun press(s: State, key: String): State {
        val done = s.result != null && !s.error
        return when (key) {
            "C" -> State()
            "⌫" -> if (done || s.error) State() else State(s.expr.dropLast(1))
            "=" -> evaluate(s.expr)?.let { State(s.expr, it) } ?: if (s.expr.isEmpty()) s else State(s.expr, null, error = true)
            in OPS -> {
                val base = if (done) s.result!! else s.expr
                val trimmed = if (base.isNotEmpty() && base.last().toString() in OPS) base.dropLast(1) else base
                if (trimmed.isEmpty() && key != "−") State(trimmed) else State((trimmed + key).take(MAX_LENGTH))
            }
            else -> {
                val base = if (done || s.error) "" else s.expr
                if (key == "." && base.takeLastWhile { it.isDigit() || it == '.' }.contains('.')) State(base) else State((base + key).take(MAX_LENGTH))
            }
        }
    }

    /** Result text, or null when the expression is incomplete or invalid. */
    fun evaluate(expr: String): String? {
        if (expr.isBlank()) return null
        val ascii = expr.replace('÷', '/').replace('×', '*').replace('−', '-')
        val v = runCatching { Evaluator.eval(Parser.parseExpr(ascii)) }.getOrNull() ?: return null
        if (!v.isFinite()) return null
        return NumberFormatter.format(v, 10, pretty = false)
    }
}

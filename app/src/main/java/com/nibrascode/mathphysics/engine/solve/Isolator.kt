package com.nibrascode.mathphysics.engine.solve

import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.core.Expr.*
import com.nibrascode.mathphysics.engine.core.Expr.Companion.ZERO
import com.nibrascode.mathphysics.engine.core.Expr.Companion.ONE
import com.nibrascode.mathphysics.engine.core.Expr.Companion.MINUS_ONE
import com.nibrascode.mathphysics.engine.core.Expr.Companion.PI
import com.nibrascode.mathphysics.engine.core.Expr.Companion.E
import com.nibrascode.mathphysics.engine.symbolic.Simplifier

/**
 * Symbolic isolation of a variable that occurs exactly once: the outermost operation is inverted
 * repeatedly (x + a = b → x = b − a, x² = b → x = ±√b, sin x = b → x = asin b or π − asin b, …).
 */
object Isolator {

    data class Branch(val solution: Expr, val periodic: Boolean = false)

    data class Outcome(
        val branches: List<Branch>,
        val steps: List<Step>,
        /** Branches discarded because a numeric condition failed (e.g. √(...) = −2). */
        val impossible: List<Step>
    )

    private class State(val l: Expr, val r: Expr, val periodic: Boolean)

    fun isolate(lhs: Expr, rhs: Expr, x: String, angle: AngleMode = AngleMode.RAD): Outcome? {
        var f = Simplifier.simplify(lhs - rhs)
        if (f.occurrences(x) != 1) return null
        // start from (term with x) = (everything else moved to the right)
        var states = listOf(State(f, ZERO, false))
        val steps = ArrayList<Step>()
        val impossible = ArrayList<Step>()
        var guard = 0
        while (states.any { !(it.l is Var && (it.l as Var).name == x) }) {
            if (++guard > 40) return null
            val next = ArrayList<State>()
            for (st in states) {
                if (st.l is Var && (st.l as Var).name == x) { next.add(st); continue }
                val res = invert(st, x, angle, impossible) ?: return null
                for (n in res) {
                    steps.add(Step(StepKind.ISOLATE, Printer.pretty(n.l) + " = " + Printer.pretty(n.r)))
                }
                next.addAll(res)
            }
            states = next
            if (states.size > 16) return null
        }
        return Outcome(states.map { Branch(Simplifier.simplify(it.r), it.periodic) }, steps.distinct(), impossible)
    }

    private fun s(e: Expr) = Simplifier.simplify(e)
    private fun numeric(e: Expr): Double? = if (e.variables().isEmpty()) try { Evaluator.eval(e) } catch (_: MathException) { null } else null

    private fun halfTurn(angle: AngleMode): Expr = when (angle) { AngleMode.RAD -> PI; AngleMode.DEG -> Expr.num(180); AngleMode.GRAD -> Expr.num(200) }

    private fun invert(st: State, x: String, angle: AngleMode, impossible: MutableList<Step>): List<State>? {
        val l = st.l; val r = st.r; val per = st.periodic
        fun reject(math: String): List<State> { impossible.add(Step(StepKind.REJECT_CONSTRAINT, math)); return emptyList() }
        when (l) {
            is Sum -> {
                val withX = l.terms.first { it.contains(x) }
                val others = l.terms.filter { it !== withX }
                return listOf(State(withX, s(r - Simplifier.sum(others)), per))
            }
            is Prod -> {
                val withX = l.factors.first { it.contains(x) }
                val others = Simplifier.prod(l.factors.filter { it !== withX })
                return listOf(State(withX, s(r / others), per))
            }
            is Pow -> {
                if (l.base.contains(x)) {
                    val n = l.exp
                    if (n is Num) {
                        val q = n.value
                        if (q.signum < 0) {
                            if (r == ZERO) return reject("${Printer.pretty(l)} ≠ 0")
                            return listOf(State(s(Pow(l.base, Num(-q))), s(Pow(r, MINUS_ONE)), per))
                        }
                        if (q.isInteger) {
                            val k = q.num.toInt()
                            val root = s(Pow(r, Num(Rational.of(1, k.toLong()))))
                            if (k % 2 == 0) {
                                val rv = numeric(r)
                                if (rv != null && rv < 0) return reject("${Printer.pretty(l)} = ${Printer.pretty(r)} < 0")
                                if (rv == 0.0) return listOf(State(l.base, ZERO, per))
                                return listOf(State(l.base, root, per), State(l.base, s(-root), per))
                            }
                            return listOf(State(l.base, root, per))
                        }
                        // decimal exponents (b^9.4521 = r) give huge numerators/denominators: invert in one
                        // step, b = r^(1/q), instead of splitting into a root and a power (which overflows)
                        if (q.num.abs() > java.math.BigInteger.valueOf(12) || q.den > java.math.BigInteger.valueOf(12)) {
                            val rv = numeric(r)
                            if (q.den.testBit(0).not() && rv != null && rv < 0) return reject("${Printer.pretty(l)} = ${Printer.pretty(r)} < 0")
                            return listOf(State(l.base, s(Pow(r, Num(Rational.ONE / q))), per))
                        }
                        val num = q.num.toInt(); val den = q.den.toInt()
                        if (num != 1) return listOf(State(Pow(Pow(l.base, Num(Rational.of(1, den.toLong()))), Num(Rational.of(num.toLong()))), r, per))
                        // b^(1/k) = r → b = r^k (for even k we need r ≥ 0)
                        if (den % 2 == 0) {
                            val rv = numeric(r)
                            if (rv != null && rv < 0) return reject("√… = ${Printer.pretty(r)} < 0")
                        }
                        return listOf(State(l.base, s(Pow(r, Expr.num(den.toLong()))), per))
                    }
                    if (n.contains(x)) return null
                    return listOf(State(l.base, s(Pow(r, Pow(n, MINUS_ONE))), per))
                } else {
                    // exponent contains x: b^u = r → u = ln r / ln b
                    val rv = numeric(r)
                    if (rv != null && rv <= 0) return reject("${Printer.pretty(l)} = ${Printer.pretty(r)} ≤ 0")
                    val sol = if (l.base == E) Fn("ln", listOf(r)) else Prod(listOf(Fn("ln", listOf(r)), Pow(Fn("ln", listOf(l.base)), MINUS_ONE)))
                    return listOf(State(l.exp, s(sol), per))
                }
            }
            is Fn -> {
                if (l.args.size != 1) return null
                val u = l.args[0]
                val rv = numeric(r)
                val half = halfTurn(angle)
                return when (l.name) {
                    "sin" -> {
                        if (rv != null && Math.abs(rv) > 1) return reject("sin(…) = ${Printer.pretty(r)}, |…| > 1")
                        val a = Fn("asin", listOf(r))
                        val sols = listOf(s(a), s(half - a)).distinctBy { it.key() }
                        sols.map { State(u, it, true) }
                    }
                    "cos" -> {
                        if (rv != null && Math.abs(rv) > 1) return reject("cos(…) = ${Printer.pretty(r)}, |…| > 1")
                        val a = s(Fn("acos", listOf(r)))
                        listOf(a, s(-a)).distinctBy { it.key() }.map { State(u, it, true) }
                    }
                    "tan" -> listOf(State(u, s(Fn("atan", listOf(r))), true))
                    "cot" -> listOf(State(u, s(Fn("atan", listOf(Pow(r, MINUS_ONE)))), true))
                    "asin" -> { val lim = Evaluator.eval(half) / 2; if (rv != null && Math.abs(rv) > lim + 1e-12) reject("asin(…) = ${Printer.pretty(r)}") else listOf(State(u, s(Fn("sin", listOf(r))), per)) }
                    "acos" -> { val lim = Evaluator.eval(half); if (rv != null && (rv < 0 || rv > lim + 1e-12)) reject("acos(…) = ${Printer.pretty(r)}") else listOf(State(u, s(Fn("cos", listOf(r))), per)) }
                    "atan" -> { val lim = Evaluator.eval(half) / 2; if (rv != null && Math.abs(rv) >= lim) reject("atan(…) = ${Printer.pretty(r)}") else listOf(State(u, s(Fn("tan", listOf(r))), per)) }
                    "ln" -> listOf(State(u, s(Pow(E, r)), per))
                    "log10" -> listOf(State(u, s(Pow(Expr.num(10), r)), per))
                    "log2" -> listOf(State(u, s(Pow(Expr.num(2), r)), per))
                    "exp" -> if (rv != null && rv <= 0) reject("e^… = ${Printer.pretty(r)} ≤ 0") else listOf(State(u, s(Fn("ln", listOf(r))), per))
                    "abs" -> when {
                        rv != null && rv < 0 -> reject("|…| = ${Printer.pretty(r)} < 0")
                        rv == 0.0 -> listOf(State(u, ZERO, per))
                        else -> listOf(State(u, r, per), State(u, s(-r), per))
                    }
                    "sinh" -> listOf(State(u, s(Fn("asinh", listOf(r))), per))
                    "asinh" -> listOf(State(u, s(Fn("sinh", listOf(r))), per))
                    "cosh" -> if (rv != null && rv < 1) reject("cosh(…) = ${Printer.pretty(r)} < 1") else {
                        val a = s(Fn("acosh", listOf(r))); listOf(State(u, a, per), State(u, s(-a), per))
                    }
                    "tanh" -> if (rv != null && Math.abs(rv) >= 1) reject("tanh(…) = ${Printer.pretty(r)}") else listOf(State(u, s(Fn("atanh", listOf(r))), per))
                    "atanh" -> listOf(State(u, s(Fn("tanh", listOf(r))), per))
                    "cbrt" -> listOf(State(u, s(Pow(r, Expr.num(3))), per))
                    "sqrt" -> if (rv != null && rv < 0) reject("√… = ${Printer.pretty(r)} < 0") else listOf(State(u, s(Pow(r, Expr.num(2))), per))
                    else -> null
                }
            }
            else -> return null
        }
    }
}

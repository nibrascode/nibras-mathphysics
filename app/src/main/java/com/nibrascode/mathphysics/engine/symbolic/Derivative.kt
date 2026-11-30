package com.nibrascode.mathphysics.engine.symbolic

import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.core.Expr.*
import com.nibrascode.mathphysics.engine.core.Expr.Companion.ZERO
import com.nibrascode.mathphysics.engine.core.Expr.Companion.ONE
import com.nibrascode.mathphysics.engine.core.Expr.Companion.TWO
import com.nibrascode.mathphysics.engine.core.Expr.Companion.HALF
import com.nibrascode.mathphysics.engine.core.Expr.Companion.MINUS_ONE
import com.nibrascode.mathphysics.engine.core.Expr.Companion.PI
import com.nibrascode.mathphysics.engine.core.Expr.Companion.E
import com.nibrascode.mathphysics.engine.core.Expr.Companion.num
import com.nibrascode.mathphysics.engine.core.Expr.Companion.fn
import com.nibrascode.mathphysics.engine.core.Expr.Companion.sqrt

object Derivative {
    /** Rule names used, in order of first use, for the step-by-step display. */
    class Trace { val rules = LinkedHashSet<String>() }

    fun derive(e: Expr, x: String, trace: Trace? = null): Expr = Simplifier.simplify(d(Simplifier.simplify(e), x, trace))

    fun nth(e: Expr, x: String, n: Int, trace: Trace? = null): Expr {
        var cur = e
        repeat(n) { cur = derive(cur, x, trace) }
        return cur
    }

    private fun d(e: Expr, x: String, t: Trace?): Expr {
        if (!e.contains(x)) { if (e !is Num) t?.rules?.add("constant"); return ZERO }
        return when (e) {
            is Var -> ONE.also { t?.rules?.add("identity") }
            is Sum -> { t?.rules?.add("sum"); Sum(e.terms.map { d(it, x, t) }) }
            is Prod -> {
                val dep = e.factors.filter { it.contains(x) }
                val const = e.factors.filter { !it.contains(x) }
                if (const.isNotEmpty()) t?.rules?.add("constant_multiple")
                val inner = if (dep.size == 1) d(dep[0], x, t) else {
                    t?.rules?.add("product")
                    Sum(dep.indices.map { i -> Prod(dep.mapIndexed { j, f -> if (i == j) d(f, x, t) else f }) })
                }
                Prod(const + inner)
            }
            is Pow -> {
                val b = e.base; val n = e.exp
                when {
                    !n.contains(x) -> {
                        t?.rules?.add("power")
                        if (b !is Var) t?.rules?.add("chain")
                        Prod(listOf(n, Pow(b, Sum(listOf(n, MINUS_ONE))), d(b, x, t)))
                    }
                    !b.contains(x) -> {
                        t?.rules?.add("exponential")
                        if (n !is Var) t?.rules?.add("chain")
                        Prod(listOf(e, Fn("ln", listOf(b)), d(n, x, t)))
                    }
                    else -> {
                        t?.rules?.add("logarithmic")
                        // d(b^n) = b^n (n' ln b + n b'/b)
                        Prod(listOf(e, Sum(listOf(Prod(listOf(d(n, x, t), Fn("ln", listOf(b)))), Prod(listOf(n, d(b, x, t), Pow(b, MINUS_ONE)))))))
                    }
                }
            }
            is Fn -> {
                val u = e.args[0]
                if (e.args.size > 1) throw MathException(ErrorCode.UNSUPPORTED, e.name)
                val du = d(u, x, t)
                if (u !is Var) t?.rules?.add("chain")
                t?.rules?.add(e.name)
                val outer: Expr = when (e.name) {
                    "sin" -> Fn("cos", listOf(u))
                    "cos" -> -Fn("sin", listOf(u))
                    "tan" -> Pow(Fn("cos", listOf(u)), num(-2))
                    "cot" -> -Pow(Fn("sin", listOf(u)), num(-2))
                    "sec" -> Prod(listOf(Fn("sin", listOf(u)), Pow(Fn("cos", listOf(u)), num(-2))))
                    "csc" -> -Prod(listOf(Fn("cos", listOf(u)), Pow(Fn("sin", listOf(u)), num(-2))))
                    "asin" -> Pow(ONE - Pow(u, TWO), Num(Rational.of(-1, 2)))
                    "acos" -> -Pow(ONE - Pow(u, TWO), Num(Rational.of(-1, 2)))
                    "atan" -> Pow(ONE + Pow(u, TWO), MINUS_ONE)
                    "acot" -> -Pow(ONE + Pow(u, TWO), MINUS_ONE)
                    "sinh" -> Fn("cosh", listOf(u))
                    "cosh" -> Fn("sinh", listOf(u))
                    "tanh" -> Pow(Fn("cosh", listOf(u)), num(-2))
                    "asinh" -> Pow(Pow(u, TWO) + ONE, Num(Rational.of(-1, 2)))
                    "acosh" -> Pow(Pow(u, TWO) - ONE, Num(Rational.of(-1, 2)))
                    "atanh" -> Pow(ONE - Pow(u, TWO), MINUS_ONE)
                    "exp" -> Pow(E, u)
                    "ln" -> Pow(u, MINUS_ONE)
                    "log10" -> Pow(Prod(listOf(u, Fn("ln", listOf(num(10))))), MINUS_ONE)
                    "log2" -> Pow(Prod(listOf(u, Fn("ln", listOf(TWO)))), MINUS_ONE)
                    "sqrt" -> Prod(listOf(HALF, Pow(u, Num(Rational.of(-1, 2)))))
                    "cbrt" -> Prod(listOf(Num(Rational.of(1, 3)), Pow(u, Num(Rational.of(-2, 3)))))
                    "abs" -> Prod(listOf(u, Pow(Fn("abs", listOf(u)), MINUS_ONE)))
                    "erf" -> Prod(listOf(TWO, Pow(PI, Num(Rational.of(-1, 2))), Pow(E, -Pow(u, TWO))))
                    "floor", "ceil", "round", "sign" -> ZERO
                    else -> throw MathException(ErrorCode.UNSUPPORTED, e.name)
                }
                Prod(listOf(outer, du))
            }
            else -> ZERO
        }
    }
}

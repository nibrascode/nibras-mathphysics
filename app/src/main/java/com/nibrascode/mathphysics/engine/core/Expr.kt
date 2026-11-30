package com.nibrascode.mathphysics.engine.core

/**
 * Expression tree. Subtraction is represented as a sum with a (-1)·term, division as a product
 * with a power of -1. This canonical form keeps simplification and differentiation compact.
 */
sealed class Expr {
    data class Num(val value: Rational) : Expr()
    /** Inexact floating-point number (results of numerical steps). */
    data class Real(val value: Double) : Expr()
    data class Const(val name: String) : Expr()
    data class Var(val name: String) : Expr()
    data class Sum(val terms: List<Expr>) : Expr()
    data class Prod(val factors: List<Expr>) : Expr()
    data class Pow(val base: Expr, val exp: Expr) : Expr()
    data class Fn(val name: String, val args: List<Expr>) : Expr()

    operator fun plus(o: Expr): Expr = Sum(listOf(this, o))
    operator fun minus(o: Expr): Expr = Sum(listOf(this, Prod(listOf(MINUS_ONE, o))))
    operator fun times(o: Expr): Expr = Prod(listOf(this, o))
    operator fun div(o: Expr): Expr = Prod(listOf(this, Pow(o, MINUS_ONE)))
    operator fun unaryMinus(): Expr = Prod(listOf(MINUS_ONE, this))
    fun pow(o: Expr): Expr = Pow(this, o)

    companion object {
        val ZERO = Num(Rational.ZERO)
        val ONE = Num(Rational.ONE)
        val TWO = Num(Rational.TWO)
        val HALF = Num(Rational.HALF)
        val MINUS_ONE = Num(Rational.MINUS_ONE)
        val PI = Const("pi")
        val E = Const("e")
        fun num(n: Long) = Num(Rational.of(n))
        fun num(r: Rational) = Num(r)
        fun fn(name: String, vararg a: Expr) = Fn(name, a.toList())
        fun sqrt(a: Expr) = Pow(a, HALF)
    }
}

val Expr.isNumber get() = this is Expr.Num || this is Expr.Real
fun Expr.numericValueOrNull(): Double? = when (this) {
    is Expr.Num -> value.toDouble(); is Expr.Real -> value; else -> null
}

fun Expr.contains(name: String): Boolean = when (this) {
    is Expr.Var -> this.name == name
    is Expr.Num, is Expr.Real, is Expr.Const -> false
    is Expr.Sum -> terms.any { it.contains(name) }
    is Expr.Prod -> factors.any { it.contains(name) }
    is Expr.Pow -> base.contains(name) || exp.contains(name)
    is Expr.Fn -> args.any { it.contains(name) }
}

fun Expr.occurrences(name: String): Int = when (this) {
    is Expr.Var -> if (this.name == name) 1 else 0
    is Expr.Num, is Expr.Real, is Expr.Const -> 0
    is Expr.Sum -> terms.sumOf { it.occurrences(name) }
    is Expr.Prod -> factors.sumOf { it.occurrences(name) }
    is Expr.Pow -> base.occurrences(name) + exp.occurrences(name)
    is Expr.Fn -> args.sumOf { it.occurrences(name) }
}

fun Expr.variables(out: MutableSet<String> = linkedSetOf()): Set<String> {
    when (this) {
        is Expr.Var -> out.add(name)
        is Expr.Sum -> terms.forEach { it.variables(out) }
        is Expr.Prod -> factors.forEach { it.variables(out) }
        is Expr.Pow -> { base.variables(out); exp.variables(out) }
        is Expr.Fn -> args.forEach { it.variables(out) }
        else -> {}
    }
    return out
}

fun Expr.substitute(map: Map<String, Expr>): Expr = when (this) {
    is Expr.Var -> map[name] ?: this
    is Expr.Num, is Expr.Real, is Expr.Const -> this
    is Expr.Sum -> Expr.Sum(terms.map { it.substitute(map) })
    is Expr.Prod -> Expr.Prod(factors.map { it.substitute(map) })
    is Expr.Pow -> Expr.Pow(base.substitute(map), exp.substitute(map))
    is Expr.Fn -> Expr.Fn(name, args.map { it.substitute(map) })
}

fun Expr.size(): Int = when (this) {
    is Expr.Sum -> 1 + terms.sumOf { it.size() }
    is Expr.Prod -> 1 + factors.sumOf { it.size() }
    is Expr.Pow -> 1 + base.size() + exp.size()
    is Expr.Fn -> 1 + args.sumOf { it.size() }
    else -> 1
}

/** Deterministic structural key used for sorting and like-term detection. */
fun Expr.key(): String = when (this) {
    is Expr.Num -> "#${value}"
    is Expr.Real -> "#r${value}"
    is Expr.Const -> "c:$name"
    is Expr.Var -> "v:$name"
    is Expr.Sum -> terms.joinToString(",", "S(", ")") { it.key() }
    is Expr.Prod -> factors.joinToString(",", "P(", ")") { it.key() }
    is Expr.Pow -> "W(${base.key()},${exp.key()})"
    is Expr.Fn -> args.joinToString(",", "F:$name(", ")") { it.key() }
}

/** Sorting rank so that numbers come first, then constants, variables, powers, functions. */
fun Expr.rank(): Int = when (this) {
    is Expr.Num, is Expr.Real -> 0
    is Expr.Const -> 1
    is Expr.Var -> 2
    is Expr.Pow -> if (base is Expr.Var) 2 else 4
    is Expr.Prod -> 3
    is Expr.Fn -> 5
    is Expr.Sum -> 6
}

/** Name used for ordering terms: x², x, then constants (descending degree in polynomials). */
fun Expr.sortName(): String = when (this) {
    is Expr.Var -> name
    is Expr.Pow -> base.sortName()
    is Expr.Prod -> factors.firstOrNull { it !is Expr.Num }?.sortName() ?: ""
    is Expr.Fn -> name
    is Expr.Const -> name
    else -> ""
}

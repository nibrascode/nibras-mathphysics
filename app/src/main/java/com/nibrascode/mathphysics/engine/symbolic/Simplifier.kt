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
import java.math.BigInteger

object Simplifier {

    private val mode = ThreadLocal.withInitial { AngleMode.RAD }

    /** Runs [block] with the given angle unit; exact trig values are only used in radians. */
    fun <T> withAngle(angle: AngleMode, block: () -> T): T {
        val prev = mode.get()
        mode.set(angle)
        try { return block() } finally { mode.set(prev) }
    }

    fun simplify(e: Expr): Expr {
        var cur = e
        repeat(4) {
            val next = s(cur)
            if (next == cur) return next
            cur = next
        }
        return cur
    }

    private fun s(e: Expr): Expr = when (e) {
        is Num, is Const, is Var -> e
        is Real -> e
        is Fn -> fn(e.name, e.args.map(::s))
        is Pow -> pow(s(e.base), s(e.exp))
        is Prod -> prod(e.factors.map(::s))
        is Sum -> sum(e.terms.map(::s))
    }

    // ------------------------------------------------------------------ functions

    fun fn(name: String, args: List<Expr>): Expr {
        val a = args[0]
        when (name) {
            "sqrt" -> return pow(a, HALF)
            "cbrt" -> return pow(a, Num(Rational.of(1, 3)))
            "root" -> { val n = args[1]; if (n is Num && n.value.isInteger && n.value.signum != 0) return pow(a, Num(n.value.inverse())) }
            "exp" -> return pow(E, a)
            "ln" -> {
                if (a is Num && a.value.isOne) return ZERO
                if (a == E) return ONE
                if (a is Pow && a.base == E) return a.exp
                if (a is Num && a.value.signum <= 0) throw MathException(ErrorCode.DOMAIN, "ln")
            }
            "log10", "log2" -> {
                if (a is Num) {
                    if (a.value.signum <= 0) throw MathException(ErrorCode.DOMAIN, "log")
                    Evaluator.evalExact(Fn(name, args))?.let { return Num(it) }
                }
            }
            "abs" -> {
                if (a is Num) return Num(a.value.abs())
                if (a is Const && (a.name == "pi" || a.name == "e")) return a
                if (a is Prod && a.factors.first() is Num) {
                    val c = (a.factors.first() as Num).value.abs()
                    return prod(listOf(Num(c), fn("abs", listOf(prod(a.factors.drop(1))))))
                }
                if (a is Pow && a.exp is Num && (a.exp as Num).value.isInteger && !(a.exp as Num).value.num.testBit(0)) return a
            }
            "sin", "cos", "tan" -> if (mode.get() == AngleMode.RAD) specialTrig(name, a)?.let { return it }
            "asin", "acos", "atan" -> if (mode.get() == AngleMode.RAD) specialInverseTrig(name, a)?.let { return it }
            "sinh", "tanh", "asinh", "atanh" -> if (a == ZERO) return ZERO
            "cosh" -> if (a == ZERO) return ONE
        }
        if (args.all { it is Num }) {
            try { Evaluator.evalExact(Fn(name, args))?.let { return Num(it) } } catch (ex: MathException) { if (ex.code == ErrorCode.DIVISION_BY_ZERO) throw ex }
        }
        if (args.all { it is Num || it is Real } && args.any { it is Real }) {
            return Real(Evaluator.eval(Fn(name, args), EvalContext(angle = mode.get())))
        }
        return Fn(name, args)
    }

    /** Coefficient r if [e] is r·π (r rational), else null. */
    private fun piMultiple(e: Expr): Rational? = when {
        e == ZERO -> Rational.ZERO
        e == PI -> Rational.ONE
        e is Prod && e.factors.size == 2 && e.factors[0] is Num && e.factors[1] == PI -> (e.factors[0] as Num).value
        else -> null
    }

    private val sqrt2over2 get() = prod(listOf(HALF, pow(TWO, HALF)))
    private val sqrt3over2 get() = prod(listOf(HALF, pow(num(3), HALF)))

    private fun sinOfPiMultiple(r0: Rational): Expr? {
        // reduce r to [0, 2)
        val two = Rational.TWO
        var r = r0 - two * Rational.of((r0 / two).floor())
        var sign = 1
        if (r >= Rational.ONE) { r -= Rational.ONE; sign = -1 }
        // r in [0,1): sin(rπ) = sin((1-r)π)
        if (r > Rational.HALF) r = Rational.ONE - r
        val v: Expr = when (r) {
            Rational.ZERO -> ZERO
            Rational.of(1, 6) -> HALF
            Rational.of(1, 4) -> sqrt2over2
            Rational.of(1, 3) -> sqrt3over2
            Rational.HALF -> ONE
            else -> return null
        }
        return if (sign < 0) prod(listOf(MINUS_ONE, v)) else v
    }

    private fun specialTrig(name: String, a: Expr): Expr? {
        val r = piMultiple(a) ?: return null
        return when (name) {
            "sin" -> sinOfPiMultiple(r)
            "cos" -> sinOfPiMultiple(r + Rational.HALF)
            else -> {
                val sn = sinOfPiMultiple(r) ?: return null
                val cs = sinOfPiMultiple(r + Rational.HALF) ?: return null
                if (cs == ZERO) throw MathException(ErrorCode.DOMAIN, "tan")
                simplify(prod(listOf(sn, pow(cs, MINUS_ONE))))
            }
        }
    }

    private fun specialInverseTrig(name: String, a: Expr): Expr? {
        val key = Printer.plain(a)
        fun pi(n: Long, d: Long) = if (n == 0L) ZERO else prod(listOf(Num(Rational.of(n, d)), PI))
        return when (name) {
            "asin" -> when (key) { "0" -> ZERO; "1" -> pi(1, 2); "-1" -> pi(-1, 2); "1/2" -> pi(1, 6); "-1/2" -> pi(-1, 6); else -> null }
            "acos" -> when (key) { "1" -> ZERO; "0" -> pi(1, 2); "-1" -> PI; "1/2" -> pi(1, 3); "-1/2" -> pi(2, 3); else -> null }
            else -> when (key) { "0" -> ZERO; "1" -> pi(1, 4); "-1" -> pi(-1, 4); else -> null }
        }
    }

    // ------------------------------------------------------------------ powers

    fun pow(b: Expr, x: Expr): Expr {
        if (x is Num) {
            val r = x.value
            if (r.isZero) {
                if (b == ZERO) throw MathException(ErrorCode.DOMAIN, "0^0")
                return ONE
            }
            if (r.isOne) return b
        }
        if (b is Num && b.value.isOne) return ONE
        if (b == ZERO && x is Num) {
            if (x.value.signum > 0) return ZERO
            throw MathException(ErrorCode.DIVISION_BY_ZERO)
        }
        if (b is Num && x is Num) return numPow(b.value, x.value)
        if ((b is Real || b is Num) && (x is Real || x is Num)) {
            return try { Real(Evaluator.eval(Pow(b, x))) } catch (_: MathException) { Pow(b, x) }
        }
        if (b is Pow) {
            val y = b.exp
            if (x is Num && x.value.isInteger) return pow(b.base, prod(listOf(y, x)))
            val c = b.base
            if ((c is Num && c.value.signum > 0) || c == E || c == PI) return pow(c, prod(listOf(y, x)))
            if (y is Num && x is Num) {
                val p = y.value * x.value
                if (y.value.isInteger && !y.value.num.testBit(0) && p.isInteger && p.num.testBit(0)) return pow(fn("abs", listOf(c)), Num(p))
                if (!y.value.isInteger && y.value.den.testBit(0) && p.den.testBit(0) && y.value.num.testBit(0)) return pow(c, Num(p))
            }
        }
        if (b is Prod) {
            if (x is Num && x.value.isInteger) return prod(b.factors.map { pow(it, x) })
            val pos = b.factors.filter { (it is Num && it.value.signum > 0) || it == PI || it == E }
            if (pos.isNotEmpty() && pos.size < b.factors.size) {
                val rest = b.factors.filter { it !in pos }
                return prod(pos.map { pow(it, x) } + pow(prod(rest), x))
            }
        }
        if (b == E && x is Fn && x.name == "ln") return x.args[0]
        return Pow(b, x)
    }

    private fun numPow(b: Rational, r: Rational): Expr {
        if (r.isInteger) {
            if (r.num.bitLength() > 16) return Pow(Num(b), Num(r))
            return try { Num(b.pow(r.num.toInt())) } catch (e: MathException) {
                if (e.code == ErrorCode.NUMBER_TOO_LARGE) Pow(Num(b), Num(r)) else throw e
            }
        }
        if (r.den.bitLength() > 16 || r.num.bitLength() > 16) return Pow(Num(b), Num(r))
        val q = r.den.toInt()
        var p = r.num.toInt()
        // b^(p/q) = b^k · b^(m/q) with 0 < m < q
        val k = Math.floorDiv(p, q); val m = p - k * q
        var coef = try { b.pow(k) } catch (e: MathException) { return Pow(Num(b), Num(r)) }
        if (b.signum < 0) {
            if (q % 2 == 0) return Pow(Num(b), Num(r)) // not real; keep symbolic
            if (m % 2 != 0) coef = -coef
        }
        val absB = b.abs()
        // absB^(m/q) = N^(m/q) · D^((q-m)/q) / D
        val nPart = radical(absB.num, m, q)
        val dPart = radical(absB.den, q - m, q)
        coef = coef * nPart.first * dPart.first / Rational.of(absB.den)
        val inner = nPart.second * dPart.second // both have form (int, exponent) normalized to same q
        val parts = ArrayList<Expr>()
        if (!coef.isOne) parts.add(Num(coef))
        for ((base, e) in inner.list) if (base != BigInteger.ONE) parts.add(Pow(Num(Rational.of(base)), Num(e)))
        return when (parts.size) { 0 -> ONE; 1 -> parts[0]; else -> Prod(parts) }
    }

    private class Inner(val list: List<Pair<BigInteger, Rational>>) {
        operator fun times(o: Inner): Inner {
            // merge factors with same exponent: a^(1/q)·b^(1/q) = (ab)^(1/q)
            val map = LinkedHashMap<Rational, BigInteger>()
            for ((b, e) in list + o.list) if (b != BigInteger.ONE) map[e] = (map[e] ?: BigInteger.ONE) * b
            return Inner(map.map { it.value to it.key })
        }
    }

    /** n^(m/q) = out · inner, with inner = remaining^(e) (exponent reduced). */
    private fun radical(n: BigInteger, m: Int, q: Int): Pair<Rational, Inner> {
        if (m == 0 || n == BigInteger.ONE) return Rational.ONE to Inner(emptyList())
        val f = NumberTheory.factorize(n) ?: return Rational.ONE to Inner(listOf(n to Rational.of(m.toLong(), q.toLong())))
        var out = BigInteger.ONE
        val residual = HashMap<BigInteger, Int>()
        for ((prime, a) in f) {
            val t = a * m
            out *= prime.pow(t / q)
            if (t % q != 0) residual[prime] = t % q
        }
        if (residual.isEmpty()) return Rational.of(out) to Inner(emptyList())
        var g = q
        for (v in residual.values) g = gcd(g, v)
        val qq = q / g
        // inner = Π p^(v/g) under qq-th root; group into one integer when all exponents equal 1 after reduction
        val byExp = HashMap<Int, BigInteger>()
        for ((prime, v) in residual) { val ve = v / g; byExp[ve] = (byExp[ve] ?: BigInteger.ONE) * prime }
        val list = byExp.map { (ve, prod) -> prod to Rational.of(ve.toLong(), qq.toLong()) }
        return Rational.of(out) to Inner(list)
    }

    private fun gcd(a: Int, b: Int): Int = if (b == 0) Math.abs(a) else gcd(b, a % b)

    // ------------------------------------------------------------------ products

    fun prod(factors: List<Expr>, depth: Int = 0): Expr {
        val flat = ArrayList<Expr>()
        for (f in factors) if (f is Prod) flat.addAll(f.factors) else flat.add(f)
        var coef = Rational.ONE
        var real: Double? = null
        val groups = LinkedHashMap<String, Pair<Expr, MutableList<Expr>>>()
        for (f in flat) {
            when (f) {
                is Num -> { if (f.value.isZero) return ZERO; coef *= f.value }
                is Real -> real = (real ?: 1.0) * f.value
                else -> {
                    val (base, ex) = if (f is Pow) f.base to f.exp else f to ONE
                    val k = base.key()
                    groups.getOrPut(k) { base to ArrayList() }.second.add(ex)
                }
            }
        }
        val rest = ArrayList<Expr>()
        var changed = false
        for ((_, pair) in groups) {
            val (base, exps) = pair
            val ex = if (exps.size == 1) exps[0] else { changed = true; sum(exps) }
            val p = pow(base, ex)
            when (p) {
                is Num -> { coef *= p.value; changed = true }
                is Real -> { real = (real ?: 1.0) * p.value; changed = true }
                is Prod -> { rest.addAll(p.factors); changed = true }
                else -> rest.add(p)
            }
        }
        if (changed && depth < 4) {
            val again = ArrayList<Expr>()
            again.add(Num(coef)); real?.let { again.add(Real(it)) }; again.addAll(rest)
            return prod(again, depth + 1)
        }
        // merge numeric radicals with equal exponent: √2·√3 = √6
        val merged = mergeRadicals(rest)
        merged.sortWith(compareBy<Expr>({ it.rank() }, { it.key() }))
        if (real != null) {
            val total = real!! * coef.toDouble()
            if (total == 0.0) return Real(0.0)
            if (merged.isEmpty()) return Real(total)
            return Prod(listOf(Real(total)) + merged)
        }
        if (merged.isEmpty()) return Num(coef)
        if (coef.isOne) return if (merged.size == 1) merged[0] else Prod(merged)
        return Prod(listOf(Num(coef)) + merged)
    }

    private fun mergeRadicals(list: List<Expr>): ArrayList<Expr> {
        val out = ArrayList<Expr>()
        val byExp = LinkedHashMap<Rational, BigInteger>()
        for (f in list) {
            if (f is Pow && f.base is Num && f.exp is Num && (f.base as Num).value.isInteger && (f.base as Num).value.signum > 0 && !(f.exp as Num).value.isInteger) {
                val e = (f.exp as Num).value
                byExp[e] = (byExp[e] ?: BigInteger.ONE) * (f.base as Num).value.num
            } else out.add(f)
        }
        for ((e, b) in byExp) {
            val p = numPow(Rational.of(b), e)
            if (p is Prod) out.addAll(p.factors) else out.add(p)
        }
        return out
    }

    // ------------------------------------------------------------------ sums

    /** Splits a term into numeric coefficient and the remaining symbolic part. */
    fun splitCoef(t: Expr): Pair<Rational, Expr> = when {
        t is Num -> t.value to ONE
        t is Prod && t.factors.first() is Num -> {
            val rest = t.factors.drop(1)
            (t.factors.first() as Num).value to (if (rest.size == 1) rest[0] else Prod(rest))
        }
        else -> Rational.ONE to t
    }

    fun sum(terms: List<Expr>): Expr {
        val flat = ArrayList<Expr>()
        for (t in terms) if (t is Sum) flat.addAll(t.terms) else flat.add(t)
        var constant = Rational.ZERO
        var real: Double? = null
        val groups = LinkedHashMap<String, Pair<Expr, Any>>() // rest -> coef (Rational or Double)
        for (t in flat) {
            when {
                t is Num -> constant += t.value
                t is Real -> real = (real ?: 0.0) + t.value
                t is Prod && t.factors.first() is Real -> {
                    val c = (t.factors.first() as Real).value
                    val rest = t.factors.drop(1).let { if (it.size == 1) it[0] else Prod(it) }
                    val k = rest.key()
                    val prev = groups[k]?.second
                    groups[k] = rest to ((when (prev) { is Rational -> prev.toDouble(); is Double -> prev; else -> 0.0 }) + c)
                }
                else -> {
                    val (c, rest) = splitCoef(t)
                    val k = rest.key()
                    val prev = groups[k]?.second
                    groups[k] = rest to when (prev) {
                        null -> c
                        is Rational -> prev + c
                        is Double -> prev + c.toDouble()
                        else -> c
                    }
                }
            }
        }
        val out = ArrayList<Expr>()
        for ((_, pair) in groups) {
            val (rest, c) = pair
            when (c) {
                is Rational -> if (!c.isZero) out.add(prod(listOf(Num(c), rest)))
                is Double -> if (c != 0.0) out.add(prod(listOf(Real(c), rest)))
            }
        }
        out.sortWith(termComparator)
        if (real != null) {
            val total = real!! + constant.toDouble()
            if (total != 0.0 || out.isEmpty()) out.add(Real(total))
        } else if (!constant.isZero) out.add(Num(constant))
        return when (out.size) { 0 -> ZERO; 1 -> out[0]; else -> Sum(out) }
    }

    private fun degreeOf(e: Expr): Double = when (e) {
        is Var -> 1.0
        is Pow -> (e.exp.numericValueOrNull() ?: 0.5) * degreeOf(e.base).coerceAtLeast(1.0)
        is Prod -> e.factors.sumOf { if (it is Num || it is Real) 0.0 else degreeOf(it) }
        is Num, is Real -> 0.0
        else -> 0.5
    }

    private val termComparator = Comparator<Expr> { a, b ->
        val na = a.sortName(); val nb = b.sortName()
        if (na != nb) return@Comparator if (na.isEmpty()) 1 else if (nb.isEmpty()) -1 else na.compareTo(nb)
        val da = degreeOf(a); val db = degreeOf(b)
        if (da != db) return@Comparator db.compareTo(da)
        a.key().compareTo(b.key())
    }

    // ------------------------------------------------------------------ expansion

    fun expand(e: Expr): Expr = simplify(ex(simplify(e)))

    private const val MAX_TERMS = 4000

    private fun ex(e: Expr): Expr = when (e) {
        is Sum -> sum(e.terms.map(::ex))
        is Prod -> {
            var acc: List<Expr> = listOf(ONE)
            for (f in e.factors.map(::ex)) {
                val fTerms = if (f is Sum) f.terms else listOf(f)
                if (acc.size * fTerms.size > MAX_TERMS) throw MathException(ErrorCode.NUMBER_TOO_LARGE, "expand")
                val next = ArrayList<Expr>(acc.size * fTerms.size)
                for (a in acc) for (t in fTerms) next.add(prod(listOf(a, t)))
                acc = next
            }
            sum(acc)
        }
        is Pow -> {
            val b = ex(e.base)
            val x = e.exp
            if (b is Sum && x is Num && x.value.isInteger && x.value.num.bitLength() <= 5) {
                val n = x.value.num.toInt()
                if (n in 2..20) ex(Prod(List(n) { b }))
                else if (n in -20..-1) pow(ex(Prod(List(-n) { b })), MINUS_ONE)
                else pow(b, x)
            } else pow(b, ex(x))
        }
        is Fn -> fn(e.name, e.args.map(::ex))
        else -> e
    }

    /** True if [e] is identically zero (symbolically after expansion, confirmed numerically). */
    fun isZero(e: Expr): Boolean {
        val s = try { expand(e) } catch (_: MathException) { e }
        if (s == ZERO || (s is Real && s.value == 0.0)) return true
        if (s is Num || s is Real) return false
        // numeric probe at a few points
        val vars = s.variables().toList()
        val rnd = java.util.Random(7)
        var tested = 0
        repeat(12) {
            val map = vars.associateWith { 0.3 + rnd.nextDouble() * 2.1 }
            val ctx = EvalContext(vars = map, strict = false)
            val v = Evaluator.eval(s, ctx)
            if (v.isFinite()) { tested++; if (!vanishes(s, v, ctx)) return false }
        }
        return tested >= 3
    }

    /**
     * Whether [e] (value [v] at the probe point) is zero up to rounding. The tolerance is relative to
     * the size of the terms, so equations with tiny coefficients such as 4.1e-11 = 6.67e-11·x are
     * not mistaken for identities.
     */
    private fun vanishes(e: Expr, v: Double, ctx: EvalContext): Boolean = when (e) {
        is Sum -> {
            val scale = e.terms.sumOf { t -> Math.abs(Evaluator.eval(t, ctx)) }
            if (!scale.isFinite()) Math.abs(v) <= 1e-9 else Math.abs(v) <= 1e-9 * scale
        }
        is Prod -> e.factors.any { f -> val fv = Evaluator.eval(f, ctx); fv.isFinite() && vanishes(f, fv, ctx) }
        is Pow -> { val bv = Evaluator.eval(e.base, ctx); bv.isFinite() && vanishes(e.base, bv, ctx) }
        else -> Math.abs(v) <= 1e-12
    }
}

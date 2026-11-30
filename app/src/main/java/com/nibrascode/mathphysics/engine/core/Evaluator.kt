package com.nibrascode.mathphysics.engine.core

import java.math.BigInteger
import kotlin.math.*

enum class AngleMode { RAD, DEG, GRAD;
    fun toRad(x: Double) = when (this) { RAD -> x; DEG -> x * PI / 180; GRAD -> x * PI / 200 }
    fun fromRad(x: Double) = when (this) { RAD -> x; DEG -> x * 180 / PI; GRAD -> x * 200 / PI }
    /** Angle of a full turn in this unit. */
    val fullTurn get() = when (this) { RAD -> 2 * PI; DEG -> 360.0; GRAD -> 400.0 }
}

data class EvalContext(
    val angle: AngleMode = AngleMode.RAD,
    val vars: Map<String, Double> = emptyMap(),
    /** strict = throw descriptive errors; otherwise undefined points become NaN (used for graphing). */
    val strict: Boolean = true
)

object Evaluator {

    fun constValue(name: String): Double = when (name) {
        "pi" -> PI; "e" -> E; "phi" -> (1 + sqrt(5.0)) / 2; "inf" -> Double.POSITIVE_INFINITY
        else -> throw MathException(ErrorCode.UNKNOWN_VARIABLE, name)
    }

    private fun fail(ctx: EvalContext, code: ErrorCode, d: String = ""): Double =
        if (ctx.strict) throw MathException(code, d) else Double.NaN

    fun eval(e: Expr, ctx: EvalContext = EvalContext()): Double {
        val v = ev(e, ctx)
        if (ctx.strict) {
            if (v.isNaN()) throw MathException(ErrorCode.DOMAIN)
            if (v.isInfinite() && !containsInf(e)) throw MathException(ErrorCode.OVERFLOW)
        }
        return v
    }

    private fun containsInf(e: Expr): Boolean = when (e) {
        is Expr.Const -> e.name == "inf"
        is Expr.Sum -> e.terms.any(::containsInf)
        is Expr.Prod -> e.factors.any(::containsInf)
        is Expr.Pow -> containsInf(e.base) || containsInf(e.exp)
        is Expr.Fn -> e.args.any(::containsInf)
        else -> false
    }

    private fun ev(e: Expr, ctx: EvalContext): Double = when (e) {
        is Expr.Num -> e.value.toDouble()
        is Expr.Real -> e.value
        is Expr.Const -> if (e.name == "i") fail(ctx, ErrorCode.COMPLEX_RESULT) else constValue(e.name)
        is Expr.Var -> ctx.vars[e.name] ?: if (ctx.strict) throw MathException(ErrorCode.UNKNOWN_VARIABLE, e.name) else Double.NaN
        is Expr.Sum -> { var s = 0.0; for (t in e.terms) s += ev(t, ctx); s }
        is Expr.Prod -> {
            var r = 1.0
            for (f in e.factors) {
                // x / 0 detection: a factor b^-1 with b = 0
                r *= ev(f, ctx)
            }
            r
        }
        is Expr.Pow -> pow(e, ctx)
        is Expr.Fn -> fn(e.name, e.args, ctx)
    }

    private fun pow(e: Expr.Pow, ctx: EvalContext): Double {
        val b = ev(e.base, ctx)
        val ex = e.exp
        val rex: Rational? = (ex as? Expr.Num)?.value
            ?: if (ex is Expr.Prod || ex is Expr.Pow || ex is Expr.Sum) (if (ex.variables().isEmpty()) try { evalExact(ex) } catch (_: MathException) { null } else null) else null
        if (rex != null) {
            val r = rex
            if (b == 0.0 && r.signum < 0) return fail(ctx, ErrorCode.DIVISION_BY_ZERO)
            if (r.isInteger) return intPow(b, r.num)
            // real odd root of a negative number: (-8)^(1/3) = -2
            if (b < 0) {
                if (r.den.testBit(0)) {
                    val m = abs(b).pow(r.toDouble())
                    return if (r.num.testBit(0)) -m else m
                }
                return fail(ctx, ErrorCode.COMPLEX_RESULT, "√(<0)")
            }
            return b.pow(r.toDouble())
        }
        val x = ev(ex, ctx)
        if (b == 0.0 && x < 0) return fail(ctx, ErrorCode.DIVISION_BY_ZERO)
        if (b < 0 && x != Math.rint(x)) return fail(ctx, ErrorCode.COMPLEX_RESULT)
        return b.pow(x)
    }

    private fun intPow(b: Double, n: BigInteger): Double {
        if (n.bitLength() < 31) {
            val k = n.toInt()
            if (abs(k) <= 64) {
                var res = 1.0; var base = b; var m = abs(k)
                while (m > 0) { if (m and 1 == 1) res *= base; base *= base; m = m shr 1 }
                return if (k < 0) 1 / res else res
            }
        }
        return b.pow(n.toDouble())
    }

    /** Removes round-off residue such as sin(π) = 1.2e-16 (only when the argument is not itself tiny). */
    private fun trigClean(v: Double, rad: Double) = if (abs(rad) > 0.5 && abs(v) < 1e-15 * abs(rad)) 0.0 else v

    private fun fn(name: String, a: List<Expr>, ctx: EvalContext): Double {
        val x = ev(a[0], ctx)
        val ang = ctx.angle
        return when (name) {
            "sin" -> sinA(x, ang)
            "cos" -> cosA(x, ang)
            "tan" -> { val c = cosA(x, ang); if (c == 0.0) fail(ctx, ErrorCode.DOMAIN, "tan") else sinA(x, ang) / c }
            "cot" -> { val s = sinA(x, ang); if (s == 0.0) fail(ctx, ErrorCode.DOMAIN, "cot") else cosA(x, ang) / s }
            "sec" -> { val c = cosA(x, ang); if (c == 0.0) fail(ctx, ErrorCode.DOMAIN, "sec") else 1 / c }
            "csc" -> { val s = sinA(x, ang); if (s == 0.0) fail(ctx, ErrorCode.DOMAIN, "csc") else 1 / s }
            "asin" -> if (abs(x) > 1) fail(ctx, ErrorCode.DOMAIN, "asin") else ang.fromRad(asin(x))
            "acos" -> if (abs(x) > 1) fail(ctx, ErrorCode.DOMAIN, "acos") else ang.fromRad(acos(x))
            "atan" -> ang.fromRad(atan(x))
            "acot" -> ang.fromRad(if (x == 0.0) PI / 2 else atan(1 / x))
            "atan2" -> ang.fromRad(atan2(x, ev(a[1], ctx)))
            "sinh" -> sinh(x); "cosh" -> cosh(x); "tanh" -> tanh(x)
            "asinh" -> asinh(x)
            "acosh" -> if (x < 1) fail(ctx, ErrorCode.DOMAIN, "acosh") else acosh(x)
            "atanh" -> if (abs(x) >= 1) fail(ctx, ErrorCode.DOMAIN, "atanh") else atanh(x)
            "exp" -> exp(x)
            "ln" -> if (x <= 0) fail(ctx, ErrorCode.DOMAIN, "ln") else ln(x)
            "log10" -> if (x <= 0) fail(ctx, ErrorCode.DOMAIN, "log") else log10(x)
            "log2" -> if (x <= 0) fail(ctx, ErrorCode.DOMAIN, "log2") else log2(x)
            "sqrt" -> if (x < 0) fail(ctx, ErrorCode.COMPLEX_RESULT, "√") else sqrt(x)
            "cbrt" -> cbrt(x)
            "root" -> {
                val n = ev(a[1], ctx)
                if (n == 0.0) fail(ctx, ErrorCode.DIVISION_BY_ZERO)
                else if (x < 0) {
                    if (n == Math.rint(n) && n.toLong() % 2L != 0L) -(-x).pow(1 / n) else fail(ctx, ErrorCode.COMPLEX_RESULT)
                } else x.pow(1 / n)
            }
            "abs" -> abs(x)
            "sign" -> sign(x)
            "floor" -> floor(x); "ceil" -> ceil(x)
            "round" -> Math.round(x).toDouble()
            "fact" -> {
                if (x < 0 && x == Math.rint(x)) fail(ctx, ErrorCode.DOMAIN, "n!")
                else if (x == Math.rint(x)) SpecialFunctions.factorial(x.toInt()).let { if (it.isInfinite()) fail(ctx, ErrorCode.OVERFLOW) else it }
                else SpecialFunctions.gamma(x + 1)
            }
            "gamma" -> SpecialFunctions.gamma(x).let { if (it.isNaN()) fail(ctx, ErrorCode.DOMAIN, "Γ") else it }
            "erf" -> SpecialFunctions.erf(x)
            "gcd", "lcm" -> {
                val vals = a.map { requireInt(ev(it, ctx), ctx) ?: return Double.NaN }
                var acc = BigInteger.valueOf(vals[0])
                for (v in vals.drop(1)) {
                    val b = BigInteger.valueOf(v)
                    acc = if (name == "gcd") acc.gcd(b) else if (acc.signum() == 0 || b.signum() == 0) BigInteger.ZERO else (acc * b).abs() / acc.gcd(b)
                }
                acc.toDouble()
            }
            "ncr", "npr" -> {
                val n = requireInt(x, ctx) ?: return Double.NaN
                val k = requireInt(ev(a[1], ctx), ctx) ?: return Double.NaN
                if (n < 0 || k < 0 || k > n) fail(ctx, ErrorCode.DOMAIN, name)
                else Combinatorics.choose(n, k, name == "npr").toDouble()
            }
            "mod" -> {
                val m = ev(a[1], ctx)
                if (m == 0.0) fail(ctx, ErrorCode.DIVISION_BY_ZERO) else x - m * floor(x / m)
            }
            "min" -> a.minOf { ev(it, ctx) }
            "max" -> a.maxOf { ev(it, ctx) }
            "re" -> x; "im" -> 0.0; "conj" -> x; "arg" -> ang.fromRad(if (x >= 0) 0.0 else PI)
            "deg" -> x * 180 / PI   // radians -> degrees
            "rad" -> x * PI / 180   // degrees -> radians
            else -> throw MathException(ErrorCode.UNKNOWN_FUNCTION, name)
        }
    }

    private fun requireInt(v: Double, ctx: EvalContext): Long? {
        if (v != Math.rint(v) || abs(v) > 9.0e15) { if (ctx.strict) throw MathException(ErrorCode.NOT_INTEGER) else return null }
        return v.toLong()
    }

    /** Sine with exact zeros at multiples of a half turn in DEG/GRAD and tiny residues removed in RAD. */
    fun sinA(x: Double, ang: AngleMode): Double {
        if (ang != AngleMode.RAD) {
            val q = ang.fullTurn / 4
            val k = x / q
            if (k == Math.rint(k)) return when (Math.floorMod(k.toLong(), 4L)) { 0L -> 0.0; 1L -> 1.0; 2L -> 0.0; else -> -1.0 }
            val r = x / ang.fullTurn * 12
            if (r == Math.rint(r)) { // multiples of 30°
                val m = Math.floorMod(r.toLong(), 12L)
                if (m == 1L || m == 5L) return 0.5
                if (m == 7L || m == 11L) return -0.5
            }
        }
        val rad = ang.toRad(x)
        return trigClean(sin(rad), rad)
    }

    fun cosA(x: Double, ang: AngleMode): Double {
        if (ang != AngleMode.RAD) {
            val q = ang.fullTurn / 4
            val k = x / q
            if (k == Math.rint(k)) return when (Math.floorMod(k.toLong(), 4L)) { 0L -> 1.0; 1L -> 0.0; 2L -> -1.0; else -> 0.0 }
            val r = x / ang.fullTurn * 12
            if (r == Math.rint(r)) {
                val m = Math.floorMod(r.toLong(), 12L)
                if (m == 2L || m == 10L) return 0.5
                if (m == 4L || m == 8L) return -0.5
            }
        }
        val rad = ang.toRad(x)
        return trigClean(cos(rad), rad)
    }

    // ---------------------------------------------------------------- complex

    fun evalComplex(e: Expr, ctx: EvalContext = EvalContext(), cvars: Map<String, Complex> = emptyMap()): Complex {
        val r = evC(e, ctx, cvars)
        if (!r.isFinite) throw MathException(ErrorCode.OVERFLOW)
        return r.cleaned()
    }

    private fun evC(e: Expr, ctx: EvalContext, cv: Map<String, Complex>): Complex = when (e) {
        is Expr.Num -> Complex(e.value.toDouble())
        is Expr.Real -> Complex(e.value)
        is Expr.Const -> if (e.name == "i") Complex.I else Complex(constValue(e.name))
        is Expr.Var -> cv[e.name] ?: ctx.vars[e.name]?.let { Complex(it) } ?: throw MathException(ErrorCode.UNKNOWN_VARIABLE, e.name)
        is Expr.Sum -> e.terms.fold(Complex.ZERO) { acc, t -> acc + evC(t, ctx, cv) }
        is Expr.Prod -> e.factors.fold(Complex.ONE) { acc, f -> acc * evC(f, ctx, cv) }
        is Expr.Pow -> {
            val b = evC(e.base, ctx, cv); val x = evC(e.exp, ctx, cv)
            if (b == Complex.ZERO && x.re < 0) throw MathException(ErrorCode.DIVISION_BY_ZERO)
            b.pow(x)
        }
        is Expr.Fn -> {
            val z = evC(e.args[0], ctx, cv)
            val ang = ctx.angle
            fun inA(c: Complex) = if (ang == AngleMode.RAD) c else c * ang.toRad(1.0)
            fun outA(c: Complex) = if (ang == AngleMode.RAD) c else c * ang.fromRad(1.0)
            when (e.name) {
                "sin" -> inA(z).sin(); "cos" -> inA(z).cos(); "tan" -> inA(z).tan()
                "cot" -> Complex.ONE / inA(z).tan(); "sec" -> Complex.ONE / inA(z).cos(); "csc" -> Complex.ONE / inA(z).sin()
                "asin" -> outA(z.asin()); "acos" -> outA(z.acos()); "atan" -> outA(z.atan())
                "sinh" -> z.sinh(); "cosh" -> z.cosh(); "tanh" -> z.tanh()
                "exp" -> z.exp(); "ln" -> z.ln()
                "log10" -> z.ln() / Complex(ln(10.0)); "log2" -> z.ln() / Complex(ln(2.0))
                "sqrt" -> z.sqrt()
                "cbrt" -> if (z.isReal) Complex(cbrt(z.re)) else z.pow(Complex(1.0 / 3))
                "abs" -> Complex(z.abs)
                "re" -> Complex(z.re); "im" -> Complex(z.im); "conj" -> z.conj()
                "arg" -> Complex(ang.fromRad(z.arg))
                else -> {
                    if (!z.isReal) throw MathException(ErrorCode.UNSUPPORTED, e.name)
                    val args = e.args.map { a -> val c = evC(a, ctx, cv); if (!c.isReal) throw MathException(ErrorCode.UNSUPPORTED, e.name); Expr.Real(c.re) }
                    Complex(fn(e.name, args, ctx))
                }
            }
        }
    }

    // ---------------------------------------------------------------- exact

    /** Exact rational value, or null when the result is not a rational number (or not computable exactly). */
    fun evalExact(e: Expr, vars: Map<String, Rational> = emptyMap()): Rational? = try { exact(e, vars) } catch (ex: MathException) {
        if (ex.code == ErrorCode.DIVISION_BY_ZERO) throw ex else null
    }

    private fun exact(e: Expr, vars: Map<String, Rational>): Rational? = when (e) {
        is Expr.Num -> e.value
        is Expr.Real, is Expr.Const -> null
        is Expr.Var -> vars[e.name]
        is Expr.Sum -> { var s = Rational.ZERO; for (t in e.terms) s += exact(t, vars) ?: return null; s }
        is Expr.Prod -> { var s = Rational.ONE; for (t in e.factors) s *= exact(t, vars) ?: return null; s }
        is Expr.Pow -> {
            val b = exact(e.base, vars) ?: return null
            val x = exact(e.exp, vars) ?: return null
            if (x.isInteger) {
                if (x.num.bitLength() > 20) null else b.pow(x.num.toInt())
            } else if (x.den.bitLength() < 16 && x.num.bitLength() < 16) {
                val q = x.den.toInt()
                if (b.signum < 0 && q % 2 == 0) null
                else b.root(q)?.pow(x.num.toInt())
            } else null
        }
        is Expr.Fn -> {
            val a = e.args.map { exact(it, vars) ?: return null }
            val x = a[0]
            when (e.name) {
                "abs" -> x.abs()
                "sign" -> Rational.of(x.signum.toLong())
                "floor" -> Rational.of(x.floor())
                "ceil" -> Rational.of(-((-x).floor()))
                "round" -> Rational.of((x + Rational.HALF).floor())
                "sqrt" -> if (x.signum < 0) null else x.root(2)
                "cbrt" -> x.root(3)
                "root" -> if (a[1].isInteger && a[1].num.bitLength() < 16) x.root(a[1].num.toInt()) else null
                "fact" -> if (x.isInteger && x.signum >= 0 && x.num.bitLength() < 14) Rational.of(SpecialFunctions.bigFactorial(x.num.toInt())) else null
                "gcd", "lcm" -> {
                    if (a.any { !it.isInteger }) null else {
                        var acc = a[0].num
                        for (b in a.drop(1)) acc = if (e.name == "gcd") acc.gcd(b.num) else if (acc.signum() == 0 || b.num.signum() == 0) BigInteger.ZERO else (acc * b.num).abs() / acc.gcd(b.num)
                        Rational.of(acc)
                    }
                }
                "ncr", "npr" -> if (x.isInteger && a[1].isInteger && x.signum >= 0 && a[1].signum >= 0 && a[1] <= x && x.num.bitLength() < 20)
                    Rational.of(Combinatorics.choose(x.num.toLong(), a[1].num.toLong(), e.name == "npr")) else null
                "mod" -> { val m = a[1]; if (m.isZero) throw MathException(ErrorCode.DIVISION_BY_ZERO); x - m * Rational.of((x / m).floor()) }
                "min" -> a.min(); "max" -> a.max()
                "re", "conj" -> x; "im" -> Rational.ZERO
                "ln" -> if (x.isOne) Rational.ZERO else null
                "log10" -> exactLog(x, 10); "log2" -> exactLog(x, 2)
                "exp" -> if (x.isZero) Rational.ONE else null
                "sin", "tan", "asin", "atan", "sinh", "tanh", "asinh", "atanh" -> if (x.isZero) Rational.ZERO else null
                "cos", "cosh" -> if (x.isZero) Rational.ONE else null
                else -> null
            }
        }
    }

    private fun exactLog(x: Rational, base: Int): Rational? {
        if (x.signum <= 0) return null
        val b = BigInteger.valueOf(base.toLong())
        var n = 0
        if (x.isInteger) { var v = x.num; while (v > BigInteger.ONE && v.mod(b).signum() == 0) { v /= b; n++ }; return if (v == BigInteger.ONE) Rational.of(n.toLong()) else null }
        if (x.num == BigInteger.ONE) { var v = x.den; while (v > BigInteger.ONE && v.mod(b).signum() == 0) { v /= b; n++ }; return if (v == BigInteger.ONE) Rational.of(-n.toLong()) else null }
        return null
    }
}

object Combinatorics {
    fun choose(n: Long, k: Long, permutation: Boolean): BigInteger {
        if (k < 0 || k > n) return BigInteger.ZERO
        if (n > 100_000) throw MathException(ErrorCode.NUMBER_TOO_LARGE)
        var r = BigInteger.ONE
        if (permutation) { for (i in 0 until k) r = r.multiply(BigInteger.valueOf(n - i)); return r }
        val kk = minOf(k, n - k)
        for (i in 1..kk) r = r.multiply(BigInteger.valueOf(n - kk + i)).divide(BigInteger.valueOf(i))
        return r
    }
}

/** Compiles an expression into a tree of closures for fast repeated evaluation (graphing, simulation). */
object Compiler {
    fun compile(e: Expr, varNames: List<String>, angle: AngleMode = AngleMode.RAD): (DoubleArray) -> Double {
        val ctxBase = EvalContext(angle = angle, strict = false)
        fun c(x: Expr): (DoubleArray) -> Double = when (x) {
            is Expr.Num -> { val v = x.value.toDouble(); { v } }
            is Expr.Real -> { val v = x.value; { v } }
            is Expr.Const -> { val v = if (x.name == "i") Double.NaN else Evaluator.constValue(x.name); { v } }
            is Expr.Var -> { val i = varNames.indexOf(x.name); val f: (DoubleArray) -> Double = if (i < 0) { _ -> Double.NaN } else { a -> a[i] }; f }
            is Expr.Sum -> { val ts = x.terms.map(::c).toTypedArray(); { a -> var s = 0.0; for (t in ts) s += t(a); s } }
            is Expr.Prod -> { val fs = x.factors.map(::c).toTypedArray(); { a -> var s = 1.0; for (f in fs) s *= f(a); s } }
            is Expr.Pow -> {
                val b = c(x.base)
                val ex = x.exp
                val f: (DoubleArray) -> Double
                if (ex is Expr.Num && ex.value.isInteger && ex.value.num.bitLength() < 7) {
                    val n = ex.value.num.toInt()
                    f = when (n) {
                        2 -> { a -> val v = b(a); v * v }
                        -1 -> { a -> val v = b(a); if (v == 0.0) Double.NaN else 1 / v }
                        else -> { a -> val v = b(a); if (v == 0.0 && n < 0) Double.NaN else v.pow(n) }
                    }
                } else if (ex is Expr.Num && !ex.value.isInteger) {
                    val r = ex.value
                    val rd = r.toDouble()
                    val oddDen = r.den.testBit(0)
                    val oddNum = r.num.testBit(0)
                    f = { a -> val v = b(a); if (v < 0) { if (oddDen) { val m = (-v).pow(rd); if (oddNum) -m else m } else Double.NaN } else v.pow(rd) }
                } else {
                    val p = c(ex)
                    f = { a -> val v = b(a); val q = p(a); if (v < 0 && q != Math.rint(q)) Double.NaN else v.pow(q) }
                }
                f
            }
            is Expr.Fn -> {
                val args = x.args.map(::c).toTypedArray()
                val name = x.name
                when (name) {
                    "sin" -> { a -> Evaluator.sinA(args[0](a), angle) }
                    "cos" -> { a -> Evaluator.cosA(args[0](a), angle) }
                    "exp" -> { a -> exp(args[0](a)) }
                    "ln" -> { a -> val v = args[0](a); if (v <= 0) Double.NaN else ln(v) }
                    "sqrt" -> { a -> val v = args[0](a); if (v < 0) Double.NaN else sqrt(v) }
                    "abs" -> { a -> abs(args[0](a)) }
                    else -> { a ->
                        try { Evaluator.eval(Expr.Fn(name, args.map { Expr.Real(it(a)) }), ctxBase) } catch (_: MathException) { Double.NaN }
                    }
                }
            }
        }
        return c(e)
    }
}

package com.nibrascode.mathphysics.engine.core

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs

object NumberFormatter {
    /**
     * Formats a double with [sig] significant digits; scientific notation outside 1e-6..1e12
     * (or always when [forceSci]). Trailing zeros are stripped.
     */
    fun format(x: Double, sig: Int = 12, forceSci: Boolean = false, pretty: Boolean = true): String {
        if (x.isNaN()) return "NaN"
        if (x.isInfinite()) return if (x > 0) "∞" else "−∞".let { if (pretty) it else "-inf" }
        if (x == 0.0) return "0"
        val bd = BigDecimal(x).round(MathContext(sig, RoundingMode.HALF_EVEN)).stripTrailingZeros()
        val ax = abs(bd.toDouble())
        val minus = if (pretty) "−" else "-"
        return if (forceSci || ax >= 1e12 || ax < 1e-6) {
            val exp = bd.precision() - bd.scale() - 1
            val mant = bd.movePointLeft(exp).stripTrailingZeros().toPlainString()
            val m = mant.replace("-", minus)
            if (pretty) "$m × 10${superscript(exp)}" else "${mant}e$exp"
        } else bd.toPlainString().replace("-", minus)
    }

    fun superscript(n: Int): String {
        val sup = "⁰¹²³⁴⁵⁶⁷⁸⁹"
        return n.toString().map { if (it == '-') '⁻' else sup[it - '0'] }.joinToString("")
    }

    fun formatRational(r: Rational, pretty: Boolean = true): String {
        val s = r.toString()
        return if (pretty) s.replace("-", "−") else s
    }

    fun formatComplex(z: Complex, sig: Int = 10, pretty: Boolean = true): String {
        val c = z.cleaned()
        if (c.im == 0.0) return format(c.re, sig, pretty = pretty)
        val imAbs = abs(c.im)
        val imStr = if (imAbs == 1.0) "i" else format(imAbs, sig, pretty = pretty) + "i"
        if (c.re == 0.0) return (if (c.im < 0) (if (pretty) "−" else "-") else "") + imStr
        val sign = if (c.im < 0) (if (pretty) " − " else " - ") else " + "
        return format(c.re, sig, pretty = pretty) + sign + imStr
    }
}

object Printer {
    private const val P_SUM = 1
    private const val P_PROD = 2
    private const val P_NEG = 3
    private const val P_POW = 4
    private const val P_ATOM = 5

    fun plain(e: Expr): String = Ctx(false).str(e)
    /** Plain text with decimal numbers printed to [sig] significant digits (input for another solver). */
    fun plain(e: Expr, sig: Int): String = Ctx(false, sig).str(e)
    fun pretty(e: Expr): String = Ctx(true).str(e)

    private val prettyNames = mapOf(
        "pi" to "π", "phi" to "φ", "inf" to "∞", "theta" to "θ", "alpha" to "α", "beta" to "β", "lambda" to "λ",
        "mu" to "μ", "omega" to "ω", "rho" to "ρ", "sigma" to "σ", "tau" to "τ", "delta" to "δ", "epsilon" to "ε",
        "eta" to "η", "kappa" to "κ", "nu" to "ν", "xi" to "ξ", "zeta" to "ζ", "chi" to "χ", "psi" to "ψ", "gamma_" to "γ"
    )

    fun prettyName(name: String): String {
        prettyNames[name]?.let { return it }
        val idx = name.indexOf('_')
        if (idx > 0) return prettyName(name.substring(0, idx)) + subscript(name.substring(idx + 1))
        // trailing digits become subscripts: v0 -> v₀
        val m = Regex("^([A-Za-z]+)(\\d+)$").find(name)
        if (m != null) return prettyName(m.groupValues[1]) + subscript(m.groupValues[2])
        return name
    }

    private fun subscript(s: String): String {
        val sub = "₀₁₂₃₄₅₆₇₈₉"
        return if (s.all { it.isDigit() }) s.map { sub[it - '0'] }.joinToString("") else prettyNames[s]?.let { "_$it" } ?: "_$s"
    }

    private class Ctx(val pretty: Boolean, val sig: Int = 10) {
        val minus = if (pretty) "−" else "-"
        val times = if (pretty) "·" else "*"

        fun str(e: Expr): String = s(e, 0)

        private fun wrap(text: String, myPrec: Int, ctxPrec: Int) = if (myPrec < ctxPrec) "($text)" else text

        fun s(e: Expr, ctxPrec: Int): String = when (e) {
            is Expr.Num -> {
                val r = e.value
                if (r.isInteger) wrap(if (r.signum < 0) minus + r.num.abs() else r.num.toString(), if (r.signum < 0) P_NEG else P_ATOM, ctxPrec)
                else wrap((if (r.signum < 0) minus else "") + "${r.num.abs()}/${r.den}", if (r.signum < 0) P_NEG else P_PROD, ctxPrec)
            }
            is Expr.Real -> {
                val t = NumberFormatter.format(e.value, sig, pretty = pretty)
                wrap(t, if (e.value < 0 || t.contains('×') || t.contains('e')) P_NEG else P_ATOM, ctxPrec)
            }
            is Expr.Const -> if (pretty) prettyNames[e.name] ?: e.name else e.name
            is Expr.Var -> if (pretty) prettyName(e.name) else e.name
            is Expr.Sum -> sum(e, ctxPrec)
            is Expr.Prod -> prod(e, ctxPrec)
            is Expr.Pow -> pow(e, ctxPrec)
            is Expr.Fn -> fn(e)
        }

        private fun isNegative(e: Expr): Boolean = when (e) {
            is Expr.Num -> e.value.signum < 0
            is Expr.Real -> e.value < 0
            is Expr.Prod -> e.factors.firstOrNull()?.let { isNegative(it) } ?: false
            else -> false
        }

        private fun negate(e: Expr): Expr = when (e) {
            is Expr.Num -> Expr.Num(-e.value)
            is Expr.Real -> Expr.Real(-e.value)
            is Expr.Prod -> {
                val first = negate(e.factors[0])
                val rest = e.factors.drop(1)
                if (first is Expr.Num && first.value.isOne && rest.isNotEmpty()) (if (rest.size == 1) rest[0] else Expr.Prod(rest))
                else Expr.Prod(listOf(first) + rest)
            }
            else -> Expr.Prod(listOf(Expr.MINUS_ONE, e))
        }

        private fun sum(e: Expr.Sum, ctxPrec: Int): String {
            if (e.terms.isEmpty()) return "0"
            val sb = StringBuilder()
            e.terms.forEachIndexed { i, t ->
                if (i == 0) sb.append(s(t, P_SUM))
                else if (isNegative(t)) sb.append(" $minus ").append(s(negate(t), P_SUM + 1))
                else sb.append(" + ").append(s(t, P_SUM + 1))
            }
            return wrap(sb.toString(), P_SUM, ctxPrec)
        }

        private fun prod(e: Expr.Prod, ctxPrec: Int): String {
            if (e.factors.isEmpty()) return "1"
            var neg = false
            val numer = ArrayList<Expr>(); val denom = ArrayList<Expr>()
            for (f in e.factors) {
                when {
                    f is Expr.Num -> {
                        var r = f.value
                        if (r.signum < 0) { neg = !neg; r = -r }
                        if (r.num != java.math.BigInteger.ONE) numer.add(0, Expr.Num(Rational.of(r.num)))
                        if (r.den != java.math.BigInteger.ONE) denom.add(Expr.Num(Rational.of(r.den)))
                    }
                    f is Expr.Real && f.value < 0 -> { neg = !neg; numer.add(0, Expr.Real(-f.value)) }
                    f is Expr.Pow && f.exp is Expr.Num && (f.exp as Expr.Num).value.signum < 0 -> {
                        val ne = -(f.exp as Expr.Num).value
                        denom.add(if (ne.isOne) f.base else Expr.Pow(f.base, Expr.Num(ne)))
                    }
                    else -> numer.add(f)
                }
            }
            val num = if (numer.isEmpty()) "1" else joinFactors(numer)
            val text = if (denom.isEmpty()) num else {
                val dtext = if (denom.size == 1) s(denom[0], P_POW) else "(" + joinFactors(denom) + ")"
                val ntext = if (numer.size == 1 && numer[0] is Expr.Sum) "(" + num + ")" else num
                "$ntext/$dtext"
            }
            return if (neg) wrap(minus + text, P_NEG, ctxPrec) else wrap(text, if (denom.isEmpty() && numer.size == 1) P_POW.coerceAtMost(precOf(numer[0])) else P_PROD, ctxPrec)
        }

        private fun precOf(e: Expr): Int = when (e) { is Expr.Sum -> P_SUM; is Expr.Prod -> P_PROD; is Expr.Pow -> P_POW; else -> P_ATOM }

        private fun joinFactors(fs: List<Expr>): String {
            val sb = StringBuilder()
            fs.forEachIndexed { i, f ->
                val t = s(f, P_PROD + 1)
                if (i > 0) {
                    val prev = fs[i - 1]
                    // implicit multiplication "2x", "3π", "2√x" in pretty mode
                    val implicit = pretty && (prev is Expr.Num || prev is Expr.Real && !t.first().isDigit()) &&
                        (f is Expr.Var || f is Expr.Const || (f is Expr.Pow && (f.base is Expr.Var || f.base is Expr.Const)) || f is Expr.Fn) &&
                        !s(prev, P_PROD + 1).contains('×')
                    sb.append(if (implicit) "" else times)
                }
                sb.append(t)
            }
            return sb.toString()
        }

        private fun pow(e: Expr.Pow, ctxPrec: Int): String {
            val ex = e.exp
            if (ex is Expr.Num) {
                val r = ex.value
                if (r == Rational.HALF) return if (pretty) "√" + sqrtArg(e.base) else "sqrt(${s(e.base, 0)})"
                if (r.signum < 0) return s(Expr.Prod(listOf(Expr.ONE, e)), ctxPrec)
                if (pretty && r.isInteger && r.num.bitLength() < 8) return wrap(s(e.base, P_POW + 1) + NumberFormatter.superscript(r.num.toInt()), P_POW, ctxPrec)
            }
            val exText = s(ex, P_POW)
            return wrap(s(e.base, P_POW + 1) + "^" + exText, P_POW, ctxPrec)
        }

        private fun sqrtArg(b: Expr): String {
            val t = s(b, 0)
            return if (b is Expr.Var || b is Expr.Const || (b is Expr.Num && b.value.isInteger && b.value.signum > 0)) t else "($t)"
        }

        private fun fn(e: Expr.Fn): String {
            val name = when {
                !pretty -> e.name
                e.name == "log10" -> "log"
                e.name == "fact" -> return s(e.args[0], P_ATOM) + "!"
                e.name == "abs" -> return "|" + s(e.args[0], 0) + "|"
                e.name == "sqrt" -> return "√" + sqrtArg(e.args[0])
                e.name == "cbrt" -> return "∛" + sqrtArg(e.args[0])
                e.name == "ncr" -> "C"
                e.name == "npr" -> "P"
                else -> e.name
            }
            return name + e.args.joinToString(", ", "(", ")") { s(it, 0) }
        }
    }
}

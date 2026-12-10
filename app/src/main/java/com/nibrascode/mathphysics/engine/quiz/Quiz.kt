package com.nibrascode.mathphysics.engine.quiz

import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.physics.*
import com.nibrascode.mathphysics.engine.science.MoleculeShape
import com.nibrascode.mathphysics.engine.science.Molecules
import com.nibrascode.mathphysics.engine.three.SolidKind
import com.nibrascode.mathphysics.engine.three.Solids
import com.nibrascode.mathphysics.engine.units.Quantity
import kotlin.math.abs
import kotlin.random.Random

enum class QuizTopic { MATH, PHYSICS, CHEMISTRY, GEOMETRY, MIXED }

/** How the UI phrases a question; the numbers and symbols are in [QuizQuestion.math]. */
enum class QKind { LINEAR, QUADRATIC, DERIVATIVE, FORMULA, MOLAR_MASS, BOND_ANGLE, SHAPE, VOLUME, PYTHAGORAS, CURATED }

/**
 * A multiple-choice question. Everything is language-neutral: [math] and [options] are formulas or
 * numbers; [ref] names the formula id, molecule id, solid kind or curated question id the UI
 * translates; [arg] is an extra symbol (the unknown of a formula, the x of f′(x), a bond pattern).
 */
data class QuizQuestion(
    val topic: QuizTopic, val kind: QKind, val math: String, val options: List<String>, val correct: Int,
    val ref: String? = null, val arg: String? = null, val shapeOptions: Boolean = false, val explanation: String = ""
) {
    init { require(correct in options.indices && options.toSet().size == options.size) { "bad question $kind $math $options" } }
}

/** A hand-written question; the text is the string `quizq_<id>`, options are language-neutral. */
data class CuratedQuestion(val id: String, val topic: QuizTopic, val answer: String, val wrong: List<String>)

object QuizBank {
    val curated = listOf(
        CuratedQuestion("unit_force", QuizTopic.PHYSICS, "N", listOf("J", "W", "Pa")),
        CuratedQuestion("unit_power", QuizTopic.PHYSICS, "W", listOf("J", "N", "V")),
        CuratedQuestion("unit_resistance", QuizTopic.PHYSICS, "Ω", listOf("A", "V", "C")),
        CuratedQuestion("light_speed", QuizTopic.PHYSICS, "3.00 × 10⁸ m/s", listOf("3.00 × 10⁶ m/s", "3.43 × 10² m/s", "9.81 m/s")),
        CuratedQuestion("earth_g", QuizTopic.PHYSICS, "9.81 m/s²", listOf("1.62 m/s²", "24.8 m/s²", "3.71 m/s²")),
        CuratedQuestion("wave_speed", QuizTopic.PHYSICS, "v = f·λ", listOf("v = f/λ", "v = λ/T²", "v = f²·λ")),
        CuratedQuestion("newton_law", QuizTopic.PHYSICS, "2", listOf("1", "3", "0")),
        CuratedQuestion("deriv_sin", QuizTopic.MATH, "cos x", listOf("−cos x", "sin x", "−sin x")),
        CuratedQuestion("int_inv", QuizTopic.MATH, "ln|x| + C", listOf("−1/x² + C", "x⁻² + C", "eˣ + C")),
        CuratedQuestion("pi_digits", QuizTopic.MATH, "3.142", listOf("3.141", "3.146", "3.124")),
        CuratedQuestion("log_rule", QuizTopic.MATH, "log a + log b", listOf("log a · log b", "log(a + b)", "(log a)/(log b)")),
        CuratedQuestion("triangle_sum", QuizTopic.GEOMETRY, "180°", listOf("360°", "90°", "270°")),
        CuratedQuestion("circle_area", QuizTopic.GEOMETRY, "πr²", listOf("2πr", "πr²/2", "4πr²")),
        CuratedQuestion("sphere_volume", QuizTopic.GEOMETRY, "4πr³/3", listOf("4πr²", "πr³", "2πr³/3")),
        CuratedQuestion("pythagoras", QuizTopic.GEOMETRY, "a² + b² = c²", listOf("a + b = c", "a² − b² = c", "2a + 2b = c")),
        CuratedQuestion("avogadro", QuizTopic.CHEMISTRY, "6.022 × 10²³ mol⁻¹", listOf("6.626 × 10⁻³⁴ mol⁻¹", "1.381 × 10⁻²³ mol⁻¹", "9.109 × 10²³ mol⁻¹")),
        CuratedQuestion("electronegative", QuizTopic.CHEMISTRY, "F", listOf("O", "Cl", "N")),
        CuratedQuestion("ph_water", QuizTopic.CHEMISTRY, "7", listOf("0", "14", "1")),
        CuratedQuestion("noble_gas", QuizTopic.CHEMISTRY, "Ar", listOf("N", "Cl", "Na")),
    )

    /** Formulas whose left side is a single variable, evaluated directly (generated physics questions). */
    val physicsFormulas: List<Formula> by lazy {
        FormulaLibrary.all.filter { f ->
            !f.premium && f.topic.module != Module.MATHEMATICS && f.vars.none { it.quantity == Quantity.TEMPERATURE || it.quantity == Quantity.ANGLE } &&
                runCatching { (FormulaSolver.equation(f).first as? Expr.Var)?.name == f.vars.first().symbol }.getOrDefault(false) &&
                generateFormula(f, Random(1)) != null
        }
    }

    private fun fmt(x: Double, sig: Int = 3) = NumberFormatter.format(x, sig)

    /** Correct value plus three wrong ones that look plausible; null if they do not format distinctly. */
    private fun numericOptions(r: Random, value: Double, wrong: List<Double>, sig: Int = 3, unit: String = ""): Pair<List<String>, Int>? {
        val texts = (listOf(value) + wrong).map { fmt(it, sig) + if (unit.isNotEmpty()) " $unit" else "" }
        if (texts.toSet().size < 4 || (listOf(value) + wrong).any { !it.isFinite() }) return null
        val order = texts.take(4).shuffled(r)
        return order to order.indexOf(texts[0])
    }

    fun generateFormula(f: Formula, r: Random): QuizQuestion? {
        val (lhs, rhs) = runCatching { FormulaSolver.equation(f) }.getOrNull() ?: return null
        val target = (lhs as? Expr.Var)?.name ?: return null
        val known = f.vars.filter { it.symbol != target }.associate { v -> v.symbol to (v.default ?: (1 + r.nextInt(12)).toDouble()) }
        val env = known + PhysConstants.all.associate { it.symbol to it.value }
        val value = try { Evaluator.eval(rhs, EvalContext(AngleMode.RAD, env)) } catch (_: MathException) { return null }
        if (!value.isFinite() || value == 0.0) return null
        val tv = f.variable(target)
        val unit = tv.quantity.siUnit.symbol
        val (opts, idx) = numericOptions(r, value, listOf(value * 2, value / 2, value * 10), 3, unit) ?: return null
        val givens = f.vars.filter { it.symbol != target }.joinToString(",  ") { v ->
            val u = v.quantity.siUnit.symbol
            "${Printer.prettyName(v.symbol)} = ${fmt(known[v.symbol]!!, 6)}" + if (u.isNotEmpty()) " $u" else ""
        }
        return QuizQuestion(QuizTopic.PHYSICS, QKind.FORMULA, givens, opts, idx, ref = f.id, arg = Printer.prettyName(target),
            explanation = "${Printer.prettyName(target)} = ${Printer.pretty(rhs)} = ${fmt(value, 4)} $unit".trim())
    }

    private fun signed(c: Int, first: Boolean = false): String = when {
        first -> if (c < 0) "−${-c}" else "$c"
        c < 0 -> " − ${-c}"
        else -> " + $c"
    }

    private fun linear(r: Random): QuizQuestion {
        val x = r.nextInt(-9, 10); val a = r.nextInt(2, 10); val b = r.nextInt(-20, 21).let { if (it == 0) 5 else it }
        val c = a * x + b
        val opts = listOf(x, x + 1, -x, x - 2).distinct().let { if (it.size < 4) listOf(x, x + 1, x + 3, x - 2) else it }.map { it.toString() }
        val sh = opts.shuffled(r)
        return QuizQuestion(QuizTopic.MATH, QKind.LINEAR, "${a}x${signed(b)} = $c", sh, sh.indexOf(x.toString()), explanation = "x = ($c${signed(-b)})/$a = $x")
    }

    private fun quadratic(r: Random): QuizQuestion {
        var r1 = r.nextInt(-6, 7); var r2 = r.nextInt(-6, 7)
        while (r2 == r1) r2 = r.nextInt(-6, 7)
        if (r1 > r2) { val t = r1; r1 = r2; r2 = t }
        val b = -(r1 + r2); val c = r1 * r2
        val eq = "x²" + (if (b == 0) "" else if (b == 1) " + x" else if (b == -1) " − x" else signed(b) + "x") + (if (c == 0) "" else signed(c)) + " = 0"
        val set = linkedSetOf(r2, r1, -r2, r1 + r2, r2 + 1, -r1)
        var k = 2; while (set.size < 4) set.add(r2 + k++)
        val cand = set.map { it.toString() }.take(4)
        val sh = cand.shuffled(r)
        return QuizQuestion(QuizTopic.MATH, QKind.QUADRATIC, eq, sh, sh.indexOf(r2.toString()), explanation = "(x${signed(-r1)})(x${signed(-r2)}) = 0 → x = $r1, x = $r2")
    }

    private fun derivative(r: Random): QuizQuestion {
        val a = r.nextInt(1, 6); val n = r.nextInt(2, 5); val b = r.nextInt(-5, 6).let { if (it == 0) 2 else it }; val x0 = r.nextInt(1, 4)
        val sup = mapOf(2 to "²", 3 to "³", 4 to "⁴")[n]!!
        val v = a * n * Math.pow(x0.toDouble(), (n - 1).toDouble()).toInt() + b
        val wrong = listOf(a * Math.pow(x0.toDouble(), n.toDouble()).toInt() + b * x0, v + a * n, a * n * x0 + b)
        val all = (listOf(v) + wrong).distinct().toMutableList()
        var k = 1; while (all.size < 4) { if (v + 2 * k !in all) all.add(v + 2 * k); k++ }
        val sh = all.take(4).map { it.toString() }.shuffled(r)
        val ax = if (a == 1) "x$sup" else "${a}x$sup"
        return QuizQuestion(QuizTopic.MATH, QKind.DERIVATIVE, "f(x) = $ax${signed(b)}x", sh, sh.indexOf(v.toString()), arg = x0.toString(),
            explanation = "f′(x) = ${a * n}x${if (n - 1 > 1) mapOf(2 to "²", 3 to "³")[n - 1] else ""}${signed(b)} → f′($x0) = $v")
    }

    private fun molarMass(r: Random): QuizQuestion {
        val all = Molecules.all
        val m = all[r.nextInt(all.size)]
        val others = all.filter { abs(it.molarMass - m.molarMass) > 0.5 }.shuffled(r).take(3).map { it.molarMass }
        val texts = (listOf(m.molarMass) + others).map { NumberFormatter.format(it, 4) + " g/mol" }
        val sh = texts.shuffled(r)
        return QuizQuestion(QuizTopic.CHEMISTRY, QKind.MOLAR_MASS, m.formula, sh, sh.indexOf(texts[0]), ref = m.id, explanation = "M(${m.formula}) = ${texts[0]}")
    }

    private fun bondAngle(r: Random): QuizQuestion? {
        val pool = Molecules.all.filter { it.angleSummary().isNotEmpty() }
        val m = pool[r.nextInt(pool.size)]
        val (pattern, angle) = m.angleSummary().first()
        val choices = listOf(104.5, 107.0, 109.5, 120.0, 180.0, 90.0, 60.0).filter { abs(it - angle) > 2 }
        val texts = (listOf(angle) + choices.shuffled(r).take(3)).map { NumberFormatter.format(Math.round(it * 10) / 10.0, 4) + "°" }
        if (texts.toSet().size < 4) return null
        val sh = texts.shuffled(r)
        return QuizQuestion(QuizTopic.CHEMISTRY, QKind.BOND_ANGLE, m.formula, sh, sh.indexOf(texts[0]), ref = m.id, arg = pattern, explanation = "$pattern ≈ ${texts[0]}")
    }

    private fun shape(r: Random): QuizQuestion {
        val m = Molecules.all[r.nextInt(Molecules.all.size)]
        val opts = (listOf(m.shape) + MoleculeShape.entries.filter { it != m.shape }.shuffled(r).take(3)).map { it.name }
        val sh = opts.shuffled(r)
        return QuizQuestion(QuizTopic.CHEMISTRY, QKind.SHAPE, m.formula, sh, sh.indexOf(m.shape.name), ref = m.id, shapeOptions = true)
    }

    private fun volume(r: Random): QuizQuestion? {
        val kinds = listOf(SolidKind.CUBE, SolidKind.CUBOID, SolidKind.SPHERE, SolidKind.CYLINDER, SolidKind.CONE)
        val k = kinds[r.nextInt(kinds.size)]
        val p = k.params.associateWith { (1 + r.nextInt(6)).toDouble() }
        val v = Solids.measures(k, p).volume
        val wrong = when (k) {
            SolidKind.CONE -> listOf(v * 3, v / 2, v * 2)
            SolidKind.SPHERE -> listOf(v * 0.75, v * 3, v / 2)
            SolidKind.CYLINDER -> listOf(v / 3, v * 2, v / 2)
            else -> listOf(v * 2, v / 2, v + 6)
        }
        val (opts, idx) = numericOptions(r, v, wrong, 4) ?: return null
        val math = p.entries.joinToString(",  ") { (s, x) -> "$s = ${x.toInt()}" }
        return QuizQuestion(QuizTopic.GEOMETRY, QKind.VOLUME, math, opts, idx, ref = k.name, explanation = "V = ${fmt(v, 6)}")
    }

    private val triples = listOf(Triple(3, 4, 5), Triple(5, 12, 13), Triple(8, 15, 17), Triple(6, 8, 10), Triple(7, 24, 25), Triple(9, 12, 15), Triple(20, 21, 29), Triple(12, 16, 20))

    private fun pythagoras(r: Random): QuizQuestion {
        val (a, b, c) = triples[r.nextInt(triples.size)]
        val opts = listOf(c, a + b, c + 1, c - 1).map { it.toString() }
        val sh = opts.shuffled(r)
        return QuizQuestion(QuizTopic.GEOMETRY, QKind.PYTHAGORAS, "a = $a,  b = $b", sh, sh.indexOf(c.toString()), explanation = "c = √($a² + $b²) = $c")
    }

    private fun curatedQuestion(q: CuratedQuestion, r: Random): QuizQuestion {
        val opts = (listOf(q.answer) + q.wrong).shuffled(r)
        return QuizQuestion(q.topic, QKind.CURATED, "", opts, opts.indexOf(q.answer), ref = q.id)
    }

    private fun one(topic: QuizTopic, r: Random): QuizQuestion? {
        val curated = curated.filter { it.topic == topic }
        // about a third of the questions come from the curated bank
        if (curated.isNotEmpty() && r.nextInt(3) == 0) return curatedQuestion(curated[r.nextInt(curated.size)], r)
        return when (topic) {
            QuizTopic.MATH -> when (r.nextInt(3)) { 0 -> linear(r); 1 -> quadratic(r); else -> derivative(r) }
            QuizTopic.PHYSICS -> generateFormula(physicsFormulas[r.nextInt(physicsFormulas.size)], r)
            QuizTopic.CHEMISTRY -> when (r.nextInt(3)) { 0 -> molarMass(r); 1 -> bondAngle(r); else -> shape(r) }
            QuizTopic.GEOMETRY -> if (r.nextInt(3) == 0) pythagoras(r) else volume(r)
            QuizTopic.MIXED -> one(QuizTopic.entries[r.nextInt(4)], r)
        }
    }

    /** [n] questions on [topic], all different, reproducible from [seed]. */
    fun quiz(topic: QuizTopic, n: Int = 10, seed: Long = System.nanoTime()): List<QuizQuestion> {
        val r = Random(seed)
        val out = ArrayList<QuizQuestion>()
        var guard = 0
        while (out.size < n && guard++ < n * 40) {
            val q = one(topic, r) ?: continue
            if (out.none { it.kind == q.kind && it.math == q.math && it.ref == q.ref }) out.add(q)
        }
        return out
    }
}

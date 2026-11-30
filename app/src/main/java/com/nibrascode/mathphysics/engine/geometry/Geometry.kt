package com.nibrascode.mathphysics.engine.geometry

import com.nibrascode.mathphysics.engine.core.*
import kotlin.math.*

data class Triangle(val a: Double, val b: Double, val c: Double, val alpha: Double, val beta: Double, val gamma: Double) {
    val perimeter get() = a + b + c
    val area: Double get() { val s = perimeter / 2; return sqrt(max(0.0, s * (s - a) * (s - b) * (s - c))) }
    val inradius get() = area / (perimeter / 2)
    val circumradius get() = a / (2 * sin(alpha))
}

/** Solves a triangle from three known parts (angles in radians). Handles the ambiguous SSA case. */
object TriangleSolver {
    data class Result(val triangles: List<Triangle>, val steps: List<Step>)

    fun solve(a: Double?, b: Double?, c: Double?, alpha: Double?, beta: Double?, gamma: Double?): Result {
        val sides = listOf(a, b, c); val angles = listOf(alpha, beta, gamma)
        if (sides.count { it != null } + angles.count { it != null } != 3) throw MathException(ErrorCode.INVALID_INPUT)
        if (sides.all { it == null }) throw MathException(ErrorCode.TRIANGLE_IMPOSSIBLE, "AAA")
        sides.forEach { if (it != null && it <= 0) throw MathException(ErrorCode.TRIANGLE_IMPOSSIBLE) }
        angles.forEach { if (it != null && (it <= 0 || it >= PI)) throw MathException(ErrorCode.TRIANGLE_IMPOSSIBLE) }
        val steps = ArrayList<Step>()
        val S = sides.toMutableList(); val A = angles.toMutableList()
        if (A.count { it != null } == 2) {
            val i = A.indexOfFirst { it == null }
            A[i] = PI - A.filterNotNull().sum()
            if (A[i]!! <= 0) throw MathException(ErrorCode.TRIANGLE_IMPOSSIBLE)
            steps.add(Step(StepKind.ANGLE_SUM, "${name(i)} = 180° − … = ${deg(A[i]!!)}"))
        }
        // SSS
        if (S.all { it != null }) {
            val (x, y, z) = S.map { it!! }
            if (x + y <= z || x + z <= y || y + z <= x) throw MathException(ErrorCode.TRIANGLE_IMPOSSIBLE)
            val al = acos(((y * y + z * z - x * x) / (2 * y * z)).coerceIn(-1.0, 1.0))
            val be = acos(((x * x + z * z - y * y) / (2 * x * z)).coerceIn(-1.0, 1.0))
            steps.add(Step(StepKind.LAW_OF_COSINES, "cos α = (b² + c² − a²)/(2bc) → α = ${deg(al)}"))
            steps.add(Step(StepKind.LAW_OF_COSINES, "cos β = (a² + c² − b²)/(2ac) → β = ${deg(be)}"))
            return Result(listOf(Triangle(x, y, z, al, be, PI - al - be)), steps)
        }
        // all angles known (ASA / AAS): law of sines
        if (A.all { it != null }) {
            val k = S.indices.first { S[it] != null }
            val ratio = S[k]!! / sin(A[k]!!)
            steps.add(Step(StepKind.LAW_OF_SINES, "a/sin α = b/sin β = c/sin γ = ${NumberFormatter.format(ratio, 10)}"))
            val s = A.map { ratio * sin(it!!) }
            return Result(listOf(Triangle(s[0], s[1], s[2], A[0]!!, A[1]!!, A[2]!!)), steps)
        }
        // two sides, one angle
        val angIdx = A.indexOfFirst { it != null }
        val ang = A[angIdx]!!
        if (S[angIdx] == null) {
            // SAS: included angle
            val (i, j) = S.indices.filter { it != angIdx }
            val p = S[i]!!; val q = S[j]!!
            val opp = sqrt(p * p + q * q - 2 * p * q * cos(ang))
            steps.add(Step(StepKind.LAW_OF_COSINES, "${"abc"[angIdx]}² = ${"abc"[i]}² + ${"abc"[j]}² − 2·${"abc"[i]}·${"abc"[j]}·cos ${name(angIdx)} → ${NumberFormatter.format(opp, 10)}"))
            val full = S.toMutableList(); full[angIdx] = opp
            return solve(full[0], full[1], full[2], null, null, null).let { Result(it.triangles, steps + it.steps) }
        }
        // SSA: ambiguous case
        val oppSide = S[angIdx]!!
        val otherIdx = S.indices.first { it != angIdx && S[it] != null }
        val other = S[otherIdx]!!
        val sinOther = other * sin(ang) / oppSide
        steps.add(Step(StepKind.LAW_OF_SINES, "sin ${name(otherIdx)} = ${"abc"[otherIdx]}·sin ${name(angIdx)} / ${"abc"[angIdx]} = ${NumberFormatter.format(sinOther, 10)}"))
        if (sinOther > 1 + 1e-12) throw MathException(ErrorCode.TRIANGLE_IMPOSSIBLE)
        val cand = listOf(asin(sinOther.coerceAtMost(1.0)), PI - asin(sinOther.coerceAtMost(1.0))).distinctBy { (it * 1e12).roundToLong() }
        val out = ArrayList<Triangle>()
        for (o in cand) {
            val third = PI - ang - o
            if (third <= 1e-12) continue
            val angs = MutableList<Double?>(3) { null }; angs[angIdx] = ang; angs[otherIdx] = o
            val thirdIdx = 3 - angIdx - otherIdx; angs[thirdIdx] = third
            val ratio = oppSide / sin(ang)
            val sd = angs.map { ratio * sin(it!!) }
            out.add(Triangle(sd[0], sd[1], sd[2], angs[0]!!, angs[1]!!, angs[2]!!))
        }
        if (out.isEmpty()) throw MathException(ErrorCode.TRIANGLE_IMPOSSIBLE)
        if (out.size == 2) steps.add(Step(StepKind.AMBIGUOUS_CASE))
        return Result(out, steps)
    }

    private fun name(i: Int) = listOf("α", "β", "γ")[i]
    private fun deg(r: Double) = NumberFormatter.format(r * 180 / PI, 10) + "°"
}

/** Coordinate geometry with exact rational arithmetic where the input is rational. */
object Coordinate {
    data class Line(val a: Rational, val b: Rational, val c: Rational) { // a x + b y = c
        fun format(): String {
            if (b.isZero) return "x = ${NumberFormatter.formatRational(c / a)}"
            val m = -a / b; val k = c / b
            val mx = when { m.isZero -> ""; m.isOne -> "x"; m == Rational.MINUS_ONE -> "−x"; else -> NumberFormatter.formatRational(m) + "x" }
            val kk = when { k.isZero -> if (mx.isEmpty()) "0" else ""; mx.isEmpty() -> NumberFormatter.formatRational(k); k.signum > 0 -> " + " + NumberFormatter.formatRational(k); else -> " − " + NumberFormatter.formatRational(-k) }
            return "y = $mx$kk"
        }
    }

    fun lineThrough(x1: Rational, y1: Rational, x2: Rational, y2: Rational): Line {
        if (x1 == x2 && y1 == y2) throw MathException(ErrorCode.INVALID_INPUT)
        val a = y2 - y1; val b = x1 - x2
        return Line(a, b, a * x1 + b * y1)
    }

    fun slope(x1: Rational, y1: Rational, x2: Rational, y2: Rational): Rational? = if (x1 == x2) null else (y2 - y1) / (x2 - x1)
    fun midpoint(x1: Rational, y1: Rational, x2: Rational, y2: Rational) = (x1 + x2) / Rational.TWO to (y1 + y2) / Rational.TWO
    fun distanceSquared(x1: Rational, y1: Rational, x2: Rational, y2: Rational): Rational { val dx = x2 - x1; val dy = y2 - y1; return dx * dx + dy * dy }

    fun intersect(l1: Line, l2: Line): Pair<Rational, Rational>? {
        val det = l1.a * l2.b - l2.a * l1.b
        if (det.isZero) return null
        return (l1.c * l2.b - l2.c * l1.b) / det to (l1.a * l2.c - l2.a * l1.c) / det
    }

    fun pointLineDistance(x: Double, y: Double, l: Line): Double = abs(l.a.toDouble() * x + l.b.toDouble() * y - l.c.toDouble()) / hypot(l.a.toDouble(), l.b.toDouble())

    /** Signed shoelace area of a polygon. */
    fun polygonArea(xs: List<Rational>, ys: List<Rational>): Rational {
        var s = Rational.ZERO
        for (i in xs.indices) { val j = (i + 1) % xs.size; s += xs[i] * ys[j] - xs[j] * ys[i] }
        return (s / Rational.TWO).abs()
    }

    /** Circle through three points: center and radius². */
    fun circleThrough(p: List<Pair<Rational, Rational>>): Triple<Rational, Rational, Rational> {
        val (x1, y1) = p[0]; val (x2, y2) = p[1]; val (x3, y3) = p[2]
        val l1 = Line(Rational.TWO * (x2 - x1), Rational.TWO * (y2 - y1), x2 * x2 - x1 * x1 + y2 * y2 - y1 * y1)
        val l2 = Line(Rational.TWO * (x3 - x1), Rational.TWO * (y3 - y1), x3 * x3 - x1 * x1 + y3 * y3 - y1 * y1)
        val (cx, cy) = intersect(l1, l2) ?: throw MathException(ErrorCode.INVALID_INPUT, "collinear")
        return Triple(cx, cy, distanceSquared(cx, cy, x1, y1))
    }
}

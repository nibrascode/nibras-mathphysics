package com.nibrascode.mathphysics.engine.linalg

import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.symbolic.Polynomials
import com.nibrascode.mathphysics.engine.symbolic.RPoly
import kotlin.math.abs
import kotlin.math.sqrt

/** Exact matrix over the rationals. */
class RMatrix(val rows: Int, val cols: Int, init: (Int, Int) -> Rational) {
    val a: Array<Array<Rational>> = Array(rows) { i -> Array(cols) { j -> init(i, j) } }
    operator fun get(i: Int, j: Int) = a[i][j]

    companion object {
        fun identity(n: Int) = RMatrix(n, n) { i, j -> if (i == j) Rational.ONE else Rational.ZERO }
        fun of(rows: List<List<Rational>>): RMatrix {
            if (rows.isEmpty() || rows.any { it.size != rows[0].size }) throw MathException(ErrorCode.MATRIX_SIZE)
            return RMatrix(rows.size, rows[0].size) { i, j -> rows[i][j] }
        }
    }

    operator fun plus(o: RMatrix): RMatrix { sameSize(o); return RMatrix(rows, cols) { i, j -> a[i][j] + o.a[i][j] } }
    operator fun minus(o: RMatrix): RMatrix { sameSize(o); return RMatrix(rows, cols) { i, j -> a[i][j] - o.a[i][j] } }
    operator fun times(k: Rational) = RMatrix(rows, cols) { i, j -> a[i][j] * k }
    operator fun times(o: RMatrix): RMatrix {
        if (cols != o.rows) throw MathException(ErrorCode.MATRIX_SIZE)
        return RMatrix(rows, o.cols) { i, j -> var s = Rational.ZERO; for (k in 0 until cols) s += a[i][k] * o.a[k][j]; s }
    }
    private fun sameSize(o: RMatrix) { if (rows != o.rows || cols != o.cols) throw MathException(ErrorCode.MATRIX_SIZE) }
    fun transpose() = RMatrix(cols, rows) { i, j -> a[j][i] }
    fun trace(): Rational { square(); var s = Rational.ZERO; for (i in 0 until rows) s += a[i][i]; return s }
    private fun square() { if (rows != cols) throw MathException(ErrorCode.MATRIX_SIZE) }

    fun pow(n: Int): RMatrix {
        square()
        if (n < 0) return inverse().pow(-n)
        var r = identity(rows); var b = this; var e = n
        while (e > 0) { if (e and 1 == 1) r = r * b; b = b * b; e = e shr 1 }
        return r
    }

    data class RrefResult(val matrix: RMatrix, val rank: Int, val pivots: List<Int>, val ops: List<String>, val det: Rational)

    /** Reduced row echelon form with exact arithmetic; records row operations. */
    fun rref(augmentedCols: Int = cols, recordOps: Boolean = true): RrefResult {
        val m = Array(rows) { i -> a[i].copyOf() }
        val ops = ArrayList<String>()
        var det = Rational.ONE
        var r = 0
        val pivots = ArrayList<Int>()
        for (c in 0 until augmentedCols) {
            if (r >= rows) break
            val piv = (r until rows).firstOrNull { !m[it][c].isZero } ?: continue
            if (piv != r) { val t = m[piv]; m[piv] = m[r]; m[r] = t; det = -det; if (recordOps) ops.add("R${r + 1} ↔ R${piv + 1}") }
            val pv = m[r][c]
            det *= pv
            if (!pv.isOne) {
                for (j in 0 until cols) m[r][j] = m[r][j] / pv
                if (recordOps) ops.add("R${r + 1} → R${r + 1} / ${NumberFormatter.formatRational(pv)}")
            }
            for (i in 0 until rows) if (i != r && !m[i][c].isZero) {
                val f = m[i][c]
                for (j in 0 until cols) m[i][j] = m[i][j] - f * m[r][j]
                if (recordOps) ops.add("R${i + 1} → R${i + 1} − (${NumberFormatter.formatRational(f)})·R${r + 1}")
            }
            pivots.add(c); r++
        }
        if (r < rows || rows != augmentedCols) det = Rational.ZERO
        return RrefResult(RMatrix(rows, cols) { i, j -> m[i][j] }, r, pivots, ops, det)
    }

    fun determinant(): Rational {
        square()
        // fraction-free Bareiss would be faster; Gaussian elimination is fine for UI sizes (≤ 10)
        val m = Array(rows) { i -> a[i].copyOf() }
        var det = Rational.ONE
        for (c in 0 until rows) {
            val piv = (c until rows).firstOrNull { !m[it][c].isZero } ?: return Rational.ZERO
            if (piv != c) { val t = m[piv]; m[piv] = m[c]; m[c] = t; det = -det }
            det *= m[c][c]
            for (i in c + 1 until rows) {
                val f = m[i][c] / m[c][c]
                if (!f.isZero) for (j in c until rows) m[i][j] = m[i][j] - f * m[c][j]
            }
        }
        return det
    }

    fun rank() = rref(cols, false).rank

    fun inverse(): RMatrix {
        square()
        val aug = RMatrix(rows, 2 * cols) { i, j -> if (j < cols) a[i][j] else if (j - cols == i) Rational.ONE else Rational.ZERO }
        val r = aug.rref(cols, false)
        if (r.rank < rows) throw MathException(ErrorCode.SINGULAR_MATRIX)
        return RMatrix(rows, cols) { i, j -> r.matrix[i, j + cols] }
    }

    /** Characteristic polynomial det(λI − A) via the Faddeev–LeVerrier algorithm (exact). */
    fun characteristicPolynomial(): RPoly {
        square()
        val n = rows
        val c = MutableList(n + 1) { Rational.ZERO }
        c[n] = Rational.ONE
        var mk = RMatrix(n, n) { _, _ -> Rational.ZERO }
        val ident = identity(n)
        for (k in 1..n) {
            mk = this * mk + ident * c[n - k + 1]
            c[n - k] = -(this * mk).trace() / Rational.of(k.toLong())
        }
        return RPoly(c)
    }

    fun toDouble() = DMatrix(rows, cols) { i, j -> a[i][j].toDouble() }
    fun toStrings(): List<List<String>> = a.map { row -> row.map { NumberFormatter.formatRational(it) } }

    /** Basis of the null space (exact). */
    fun nullSpace(): List<List<Rational>> {
        val r = rref(cols, false)
        val free = (0 until cols).filter { it !in r.pivots }
        return free.map { fcol ->
            val v = MutableList(cols) { Rational.ZERO }
            v[fcol] = Rational.ONE
            r.pivots.forEachIndexed { row, pc -> v[pc] = -r.matrix[row, fcol] }
            v
        }
    }
}

/** Floating-point matrix for entries that are not rational (π, √2, decimals from measurements…). */
class DMatrix(val rows: Int, val cols: Int, init: (Int, Int) -> Double) {
    val a: Array<DoubleArray> = Array(rows) { i -> DoubleArray(cols) { j -> init(i, j) } }
    operator fun get(i: Int, j: Int) = a[i][j]
    operator fun times(o: DMatrix): DMatrix {
        if (cols != o.rows) throw MathException(ErrorCode.MATRIX_SIZE)
        return DMatrix(rows, o.cols) { i, j -> var s = 0.0; for (k in 0 until cols) s += a[i][k] * o.a[k][j]; s }
    }

    /** LU decomposition with partial pivoting: returns determinant. */
    fun determinant(): Double {
        if (rows != cols) throw MathException(ErrorCode.MATRIX_SIZE)
        val m = Array(rows) { a[it].copyOf() }
        var det = 1.0
        for (c in 0 until rows) {
            var piv = c
            for (i in c + 1 until rows) if (abs(m[i][c]) > abs(m[piv][c])) piv = i
            if (m[piv][c] == 0.0) return 0.0
            if (piv != c) { val t = m[piv]; m[piv] = m[c]; m[c] = t; det = -det }
            det *= m[c][c]
            for (i in c + 1 until rows) { val f = m[i][c] / m[c][c]; for (j in c until rows) m[i][j] -= f * m[c][j] }
        }
        return det
    }

    fun solve(b: DoubleArray): DoubleArray {
        val n = rows
        if (rows != cols || b.size != n) throw MathException(ErrorCode.MATRIX_SIZE)
        val m = Array(n) { i -> DoubleArray(n + 1) { j -> if (j < n) a[i][j] else b[i] } }
        val scale = a.maxOf { r -> r.maxOf { abs(it) } }.coerceAtLeast(1e-300)
        for (c in 0 until n) {
            var piv = c
            for (i in c + 1 until n) if (abs(m[i][c]) > abs(m[piv][c])) piv = i
            if (abs(m[piv][c]) < 1e-13 * scale) throw MathException(ErrorCode.SINGULAR_MATRIX)
            val t = m[piv]; m[piv] = m[c]; m[c] = t
            for (i in 0 until n) if (i != c) { val f = m[i][c] / m[c][c]; for (j in c..n) m[i][j] -= f * m[c][j] }
        }
        return DoubleArray(n) { m[it][n] / m[it][it] }
    }

    fun inverse(): DMatrix {
        val n = rows
        val cols = (0 until n).map { j -> solve(DoubleArray(n) { if (it == j) 1.0 else 0.0 }) }
        return DMatrix(n, n) { i, j -> cols[j][i] }
    }

    fun rank(tol: Double = 1e-10): Int {
        val m = Array(rows) { a[it].copyOf() }
        var r = 0
        val scale = a.maxOfOrNull { row -> row.maxOfOrNull { abs(it) } ?: 0.0 }?.coerceAtLeast(1e-300) ?: 1.0
        for (c in 0 until cols) {
            if (r >= rows) break
            var piv = r
            for (i in r + 1 until rows) if (abs(m[i][c]) > abs(m[piv][c])) piv = i
            if (abs(m[piv][c]) < tol * scale) continue
            val t = m[piv]; m[piv] = m[r]; m[r] = t
            for (i in r + 1 until rows) { val f = m[i][c] / m[r][c]; for (j in c until cols) m[i][j] -= f * m[r][j] }
            r++
        }
        return r
    }

    /** Eigenvalues via the characteristic polynomial computed in floating point (Faddeev–LeVerrier). */
    fun eigenvalues(): List<Complex> {
        if (rows != cols) throw MathException(ErrorCode.MATRIX_SIZE)
        val n = rows
        // Hessenberg QR would be more robust for large n; UI limits n ≤ 8 where this is accurate enough.
        val c = DoubleArray(n + 1); c[n] = 1.0
        var mk = DMatrix(n, n) { _, _ -> 0.0 }
        for (k in 1..n) {
            val prev = mk
            mk = DMatrix(n, n) { i, j -> var s = 0.0; for (t in 0 until n) s += a[i][t] * prev.a[t][j]; s + if (i == j) c[n - k + 1] else 0.0 }
            val am = this * mk
            var tr = 0.0; for (i in 0 until n) tr += am.a[i][i]
            c[n - k] = -tr / k
        }
        return Polynomials.numericRoots(c)
    }

    fun transpose() = DMatrix(cols, rows) { i, j -> a[j][i] }
    fun frobenius() = sqrt(a.sumOf { r -> r.sumOf { it * it } })
}

object Vectors {
    fun dot(a: DoubleArray, b: DoubleArray): Double { check(a, b); return a.indices.sumOf { a[it] * b[it] } }
    fun norm(a: DoubleArray) = sqrt(a.sumOf { it * it })
    fun cross(a: DoubleArray, b: DoubleArray): DoubleArray {
        if (a.size != 3 || b.size != 3) throw MathException(ErrorCode.MATRIX_SIZE)
        return doubleArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
    }
    fun angle(a: DoubleArray, b: DoubleArray): Double {
        val d = norm(a) * norm(b)
        if (d == 0.0) throw MathException(ErrorCode.DIVISION_BY_ZERO)
        return Math.acos((dot(a, b) / d).coerceIn(-1.0, 1.0))
    }
    fun projection(a: DoubleArray, onto: DoubleArray): DoubleArray {
        val nn = dot(onto, onto)
        if (nn == 0.0) throw MathException(ErrorCode.DIVISION_BY_ZERO)
        val k = dot(a, onto) / nn
        return DoubleArray(onto.size) { onto[it] * k }
    }
    fun unit(a: DoubleArray): DoubleArray { val n = norm(a); if (n == 0.0) throw MathException(ErrorCode.DIVISION_BY_ZERO); return DoubleArray(a.size) { a[it] / n } }
    fun tripleProduct(a: DoubleArray, b: DoubleArray, c: DoubleArray) = dot(a, cross(b, c))
    private fun check(a: DoubleArray, b: DoubleArray) { if (a.size != b.size) throw MathException(ErrorCode.MATRIX_SIZE) }
}

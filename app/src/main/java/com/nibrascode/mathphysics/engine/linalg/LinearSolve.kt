package com.nibrascode.mathphysics.engine.linalg

import com.nibrascode.mathphysics.engine.core.ErrorCode
import com.nibrascode.mathphysics.engine.core.MathException
import com.nibrascode.mathphysics.engine.core.Rational

/** Exact solution of A·x = b by Gauss–Jordan elimination on [A | b]. */
sealed class LinearSolution {
    abstract val ops: List<String>
    data class Unique(val x: List<Rational>, override val ops: List<String>) : LinearSolution()
    /** x = particular + Σ tᵢ·basisᵢ for any real tᵢ. */
    data class Infinite(val particular: List<Rational>, val basis: List<List<Rational>>, override val ops: List<String>) : LinearSolution()
    data class None(override val ops: List<String>) : LinearSolution()
}

object LinearAlgebra {
    /** The matrix calculator accepts up to 6 × 6. */
    const val MAX = 6

    fun checkSize(m: RMatrix) { if (m.rows > MAX || m.cols > MAX) throw MathException(ErrorCode.MATRIX_SIZE) }

    fun solve(a: RMatrix, b: List<Rational>): LinearSolution {
        if (b.size != a.rows) throw MathException(ErrorCode.MATRIX_SIZE)
        val aug = RMatrix(a.rows, a.cols + 1) { i, j -> if (j < a.cols) a[i, j] else b[i] }
        val r = aug.rref(a.cols, true)
        val m = r.matrix
        // a row 0 … 0 | c with c ≠ 0 means the system is inconsistent
        for (i in r.rank until a.rows) if (!m[i, a.cols].isZero) return LinearSolution.None(r.ops)
        val particular = MutableList(a.cols) { Rational.ZERO }
        r.pivots.forEachIndexed { row, pc -> particular[pc] = m[row, a.cols] }
        if (r.rank == a.cols) return LinearSolution.Unique(particular, r.ops)
        return LinearSolution.Infinite(particular, a.nullSpace(), r.ops)
    }

    /** Grid text (rows of cells) → "a b\nc d" for [com.nibrascode.mathphysics.ui.math.parseMatrix]. */
    fun gridText(cells: List<List<String>>): String = cells.joinToString("\n") { row -> row.joinToString(" ") { it.trim().ifEmpty { "0" } } }

    /** "a b\nc d" → cells resized to [rows] × [cols] (new cells are "0"). */
    fun cells(text: String, rows: Int, cols: Int): List<List<String>> {
        val src = text.lines().map { l -> l.trim().split(Regex("[\\s,;]+")).filter { it.isNotEmpty() } }.filter { it.isNotEmpty() }
        return List(rows) { i -> List(cols) { j -> src.getOrNull(i)?.getOrNull(j) ?: "0" } }
    }
}

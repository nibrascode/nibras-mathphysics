package com.nibrascode.mathphysics.ui.math

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.core.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.nibrascode.mathphysics.engine.linalg.DMatrix
import com.nibrascode.mathphysics.engine.linalg.LinearAlgebra
import com.nibrascode.mathphysics.engine.linalg.LinearSolution
import com.nibrascode.mathphysics.engine.linalg.RMatrix
import com.nibrascode.mathphysics.engine.linalg.Vectors
import com.nibrascode.mathphysics.ui.common.*

/** Parses "3", "-1.25", "2/3", "sqrt(2)"… exactly when possible. */
fun parseRational(t: String): Rational? {
    val s = t.trim(); if (s.isEmpty()) return null
    return runCatching { Rational.parseDecimal(s) }.getOrNull() ?: runCatching { Evaluator.evalExact(Parser.parseExpr(s)) }.getOrNull()
}

fun parseMatrix(text: String): RMatrix {
    val rows = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
        line.split(Regex("[\\s,;]+")).filter { it.isNotEmpty() }.map { parseRational(it) ?: throw MathException(ErrorCode.INVALID_INPUT, it) }
    }
    if (rows.isEmpty()) throw MathException(ErrorCode.EMPTY_INPUT)
    if (rows.any { it.size != rows[0].size }) throw MathException(ErrorCode.MATRIX_SIZE)
    return RMatrix.of(rows).also { com.nibrascode.mathphysics.engine.linalg.LinearAlgebra.checkSize(it) }
}

fun parseVector(text: String): DoubleArray = text.split(Regex("[\\s,;]+")).filter { it.isNotEmpty() }.map { parseNumber(it) ?: throw MathException(ErrorCode.INVALID_INPUT, it) }.toDoubleArray()
    .also { if (it.isEmpty()) throw MathException(ErrorCode.EMPTY_INPUT) }

@Composable
fun MatrixView(m: List<List<String>>) {
    Ltr {
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            Text("[", style = MaterialTheme.typography.headlineMedium)
            m.firstOrNull()?.indices?.forEach { j ->
                Column(Modifier.padding(horizontal = 6.dp)) { m.forEach { row -> Text(row[j], fontFamily = FontFamily.Monospace) } }
            }
            Text("]", style = MaterialTheme.typography.headlineMedium)
        }
    }
}

/** A rows × cols grid of cells (1…6 each) with − / + steppers; [text] is "a b\nc d". */
@Composable
fun MatrixGrid(label: String, text: String, onChange: (String) -> Unit, fixedCols: Int? = null) {
    val src = text.lines().map { l -> l.trim().split(Regex("[\\s,;]+")).filter { it.isNotEmpty() } }.filter { it.isNotEmpty() }
    val rows = src.size.coerceIn(1, LinearAlgebra.MAX)
    val cols = (fixedCols ?: (src.maxOfOrNull { it.size } ?: 1)).coerceIn(1, LinearAlgebra.MAX)
    val cells = LinearAlgebra.cells(text, rows, cols)
    fun resize(r: Int, c: Int) = onChange(LinearAlgebra.gridText(LinearAlgebra.cells(text, r.coerceIn(1, LinearAlgebra.MAX), c.coerceIn(1, LinearAlgebra.MAX))))
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Stepper(stringResource(R.string.mat_rows), rows) { resize(it, cols) }
            if (fixedCols == null) Stepper(stringResource(R.string.mat_cols), cols) { resize(rows, it) }
        }
        Ltr {
            Column(Modifier.horizontalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                cells.forEachIndexed { i, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEachIndexed { j, v ->
                            OutlinedTextField(v, { nv -> onChange(LinearAlgebra.gridText(cells.mapIndexed { a, r -> r.mapIndexed { b, x -> if (a == i && b == j) nv.replace(" ", "") else x } })) },
                                Modifier.width(72.dp).semantics { contentDescription = "$label ${i + 1},${j + 1}" }, singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Stepper(label: String, value: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        IconButton(onClick = { onChange(value - 1) }, enabled = value > 1) { Icon(Icons.Default.Remove, "$label −") }
        Text("$value", modifier = Modifier.semantics { contentDescription = "$label $value" })
        IconButton(onClick = { onChange(value + 1) }, enabled = value < LinearAlgebra.MAX) { Icon(Icons.Default.Add, "$label +") }
    }
}

private enum class MatOp(val label: Int) { SOLVE(R.string.mat_solve), DET(R.string.mat_det), INV(R.string.mat_inverse), TRANSPOSE(R.string.mat_transpose), RANK(R.string.mat_rank), RREF(R.string.mat_rref),
    EIGEN(R.string.mat_eigen), CHARPOLY(R.string.mat_charpoly), TRACE(R.string.mat_trace), NULL(R.string.mat_nullspace), ADD(R.string.mat_add), SUB(R.string.mat_sub), MUL(R.string.mat_mul) }

@Composable
fun MatrixScreen() {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    var a by rememberSaveable { mutableStateOf("2 1\n1 3") }
    var b by rememberSaveable { mutableStateOf("1 0\n0 1") }
    var op by rememberSaveable { mutableStateOf(MatOp.DET) }
    var bv by rememberSaveable { mutableStateOf("1\n2") }
    data class Out(val matrix: List<List<String>>? = null, val text: String? = null, val steps: List<Step> = emptyList(), val exact: Boolean = true)
    var res by remember { mutableStateOf<Result<Out>?>(null) }
    ToolScaffold(stringResource(R.string.math_matrix)) {
        Text(stringResource(R.string.mat_grid_hint), style = MaterialTheme.typography.bodySmall)
        ChipRow(MatOp.entries, op, { stringResource(it.label) }) { op = it }
        MatrixGrid(stringResource(R.string.mat_a), a, { a = it })
        if (op in setOf(MatOp.ADD, MatOp.SUB, MatOp.MUL)) MatrixGrid(stringResource(R.string.mat_b), b, { b = it })
        if (op == MatOp.SOLVE) MatrixGrid("b", bv, { bv = it }, fixedCols = 1)
        SolveButton(stringResource(R.string.action_calculate)) {
            scope.compute({
                val m = parseMatrix(a)
                when (op) {
                    MatOp.SOLVE -> {
                        val bb = parseMatrix(bv).let { v -> List(v.rows) { v[it, 0] } }
                        fun vec(v: List<Rational>) = "(" + v.joinToString(", ") { NumberFormatter.formatRational(it) } + ")"
                        val steps = listOf(Step(StepKind.GAUSS_ELIMINATION))
                        when (val s = LinearAlgebra.solve(m, bb)) {
                            is LinearSolution.Unique -> Out(text = s.x.indices.joinToString("\n") { "x${it + 1} = " + NumberFormatter.formatRational(s.x[it]) }, steps = steps + s.ops.take(60).map { Step(StepKind.ROW_OPERATION, it) })
                            is LinearSolution.Infinite -> Out(text = "x = " + vec(s.particular) + s.basis.indices.joinToString("") { " + t${it + 1}·" + vec(s.basis[it]) }, steps = steps + s.ops.take(60).map { Step(StepKind.ROW_OPERATION, it) })
                            is LinearSolution.None -> throw MathException(ErrorCode.NO_SOLUTION)
                        }
                    }
                    MatOp.DET -> { val r = m.rref(m.cols, true); Out(text = NumberFormatter.formatRational(m.determinant()), steps = listOf(Step(StepKind.GAUSS_ELIMINATION)) + r.ops.take(40).map { Step(StepKind.ROW_OPERATION, it) }) }
                    MatOp.INV -> Out(m.inverse().toStrings())
                    MatOp.TRANSPOSE -> Out(m.transpose().toStrings())
                    MatOp.RANK -> Out(text = m.rank().toString())
                    MatOp.RREF -> { val r = m.rref(m.cols, true); Out(r.matrix.toStrings(), steps = r.ops.take(60).map { Step(StepKind.ROW_OPERATION, it) }) }
                    MatOp.EIGEN -> Out(text = m.toDouble().eigenvalues().joinToString("\n") { "λ = " + NumberFormatter.formatComplex(it.cleaned(), env.settings.precision) }, exact = false,
                        steps = listOf(Step(StepKind.CHARACTERISTIC_EQUATION, Printer.pretty(m.characteristicPolynomial().toExpr("λ")) + " = 0")))
                    MatOp.CHARPOLY -> Out(text = "p(λ) = " + Printer.pretty(m.characteristicPolynomial().toExpr("λ")))
                    MatOp.TRACE -> Out(text = NumberFormatter.formatRational(m.trace()))
                    MatOp.NULL -> Out(text = m.nullSpace().joinToString("\n") { v -> "(" + v.joinToString(", ") { NumberFormatter.formatRational(it) } + ")" }.ifEmpty { "{0}" })
                    MatOp.ADD, MatOp.SUB, MatOp.MUL -> {
                        val n = parseMatrix(b)
                        val r = when (op) { MatOp.ADD -> m + n; MatOp.SUB -> m - n; else -> m * n }
                        Out(r.toStrings())
                    }
                }
            }) { res = it }
        }
        res?.onFailure { ErrorCard(it) }?.onSuccess { o ->
            ResultCard(stringResource(op.label), if (o.exact) Exactness.EXACT else Exactness.APPROXIMATE) {
                o.matrix?.let { MatrixView(it) }
                o.text?.let { MathText(it, big = true) }
                ShareBar("matrix", stringResource(op.label), a.replace("\n", "; "), o.text ?: o.matrix!!.joinToString("; ") { it.joinToString(" ") }, o.steps)
            }
            StepsCard(o.steps, initiallyOpen = false)
        }
    }
}

@Composable
fun VectorScreen() {
    val env = LocalEnv.current
    var a by rememberSaveable { mutableStateOf("1, 2, 3") }
    var b by rememberSaveable { mutableStateOf("4, -1, 2") }
    var c by rememberSaveable { mutableStateOf("0, 1, 1") }
    val f = env::fmt
    fun vs(v: DoubleArray) = "(" + v.joinToString(", ") { f(it) } + ")"
    ToolScaffold(stringResource(R.string.math_vector)) {
        Text(stringResource(R.string.vec_hint), style = MaterialTheme.typography.bodySmall)
        ExprField(a, { a = it }, stringResource(R.string.vec_a)); ExprField(b, { b = it }, stringResource(R.string.vec_b)); ExprField(c, { c = it }, stringResource(R.string.vec_c))
        val r = remember(a, b, c, env.settings) {
            attempt {
                val va = parseVector(a); val vb = parseVector(b)
                val rows = ArrayList<Pair<Int, String>>()
                rows += R.string.vec_norm to "|a| = ${f(Vectors.norm(va))},  |b| = ${f(Vectors.norm(vb))}"
                rows += R.string.vec_dot to f(Vectors.dot(va, vb))
                if (va.size == 3 && vb.size == 3) rows += R.string.vec_cross to vs(Vectors.cross(va, vb))
                val ang = Vectors.angle(va, vb)
                rows += R.string.vec_angle to "${f(ang)} rad = ${f(Math.toDegrees(ang))}°"
                rows += R.string.vec_projection to vs(Vectors.projection(va, vb))
                rows += R.string.vec_unit to vs(Vectors.unit(va))
                runCatching { val vc = parseVector(c); if (va.size == 3 && vc.size == 3) rows += R.string.vec_triple to f(Vectors.tripleProduct(va, vb, vc)) }
                rows
            }
        }
        r.onFailure { ErrorCard(it) }.onSuccess { rows ->
            ResultCard(exactness = Exactness.APPROXIMATE) { rows.forEach { (l, v) -> ValueRow(stringResource(l), v) } }
            if (env.premium || true) { // basic 3D vector view is free
                val va = runCatching { parseVector(a) }.getOrNull(); val vb = runCatching { parseVector(b) }.getOrNull()
                if (va != null && vb != null && va.size == 3 && vb.size == 3) com.nibrascode.mathphysics.ui.three.VectorsView(listOf(va, vb, Vectors.cross(va, vb)), listOf("a", "b", "a×b"))
            }
        }
    }
}

@Composable
fun ComplexScreen() {
    val env = LocalEnv.current
    var text by rememberSaveable { mutableStateOf("(3+4i)/(1-2i)") }
    var n by rememberSaveable { mutableStateOf("3") }
    ToolScaffold(stringResource(R.string.math_complex)) {
        ExprField(text, { text = it }, stringResource(R.string.cx_hint))
        NumField(n, { n = it }, stringResource(R.string.cx_roots) + " (n)", Modifier.fillMaxWidth())
        val sig = env.settings.precision
        val r = remember(text, n, env.settings) { attempt { Evaluator.evalComplex(Parser.parseExpr(text, ParseOptions(imaginaryUnit = true)), EvalContext(env.settings.angle)).cleaned() } }
        r.onFailure { if (text.isNotBlank()) ErrorCard(it) }.onSuccess { z ->
            ResultCard(exactness = Exactness.APPROXIMATE) {
                MathText("z = " + NumberFormatter.formatComplex(z, sig), big = true)
                ValueRow(stringResource(R.string.cx_modulus), NumberFormatter.format(z.abs, sig))
                ValueRow(stringResource(R.string.cx_argument), "${NumberFormatter.format(z.arg, sig)} rad = ${NumberFormatter.format(Math.toDegrees(z.arg), sig)}°")
                ValueRow(stringResource(R.string.calc_polar), "${NumberFormatter.format(z.abs, 8)}·e^(${NumberFormatter.format(z.arg, 8)}i)")
                ValueRow(stringResource(R.string.cx_conjugate), NumberFormatter.formatComplex(z.conj(), sig))
                n.toIntOrNull()?.takeIf { it in 2..24 }?.let { k -> ValueRow(stringResource(R.string.cx_roots) + " (n = $k)", z.roots(k).joinToString("\n") { NumberFormatter.formatComplex(it.cleaned(), 8) }) }
                ShareBar("complex", stringResource(R.string.math_complex), text, NumberFormatter.formatComplex(z, sig))
            }
            ArgandPlot(z, n.toIntOrNull()?.takeIf { it in 2..24 }?.let { z.roots(it) } ?: emptyList())
        }
    }
}

@Composable
private fun ArgandPlot(z: Complex, roots: List<Complex>) {
    val pts = listOf(z.re to z.im) + roots.map { it.re to it.im }
    LinePlot(listOf(listOf(0.0 to 0.0, z.re to z.im)) + if (roots.isNotEmpty()) listOf(roots.map { it.re to it.im } + (roots[0].re to roots[0].im)) else emptyList(), points = pts, height = 240.dp)
}

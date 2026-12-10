package com.nibrascode.mathphysics.engine.physics

import com.nibrascode.mathphysics.engine.core.ErrorCode
import com.nibrascode.mathphysics.engine.core.Expr
import com.nibrascode.mathphysics.engine.core.Printer
import com.nibrascode.mathphysics.engine.core.substitute

/** Helpers around [FormulaSolver] for the formula calculator screen. */
object FormulaTools {

    /**
     * Validates one known input already converted to SI ([si] null = empty or not a number).
     * Returns the problem to show under the field, or null when the value is usable.
     */
    fun check(v: FVar, si: Double?): ErrorCode? = when {
        si == null -> ErrorCode.MISSING_VALUE
        !si.isFinite() -> ErrorCode.NOT_A_NUMBER
        v.constraint == Constraint.POSITIVE && si == 0.0 -> ErrorCode.ZERO_NOT_ALLOWED
        v.constraint == Constraint.POSITIVE && si < 0 -> ErrorCode.NEGATIVE_NOT_ALLOWED
        v.constraint == Constraint.NON_NEGATIVE && si < 0 -> ErrorCode.NEGATIVE_NOT_ALLOWED
        v.constraint == Constraint.ACUTE && (si < 0 || si > Math.PI / 2 + 1e-12) -> ErrorCode.INVALID_INPUT
        else -> null
    }

    /** Name of the unknown in [asEquation]. */
    const val UNKNOWN = "x"

    /**
     * The formula as a one-variable equation for the general equation solver: every known value (SI)
     * and every constant is substituted and the unknown [target] is renamed [UNKNOWN]. Angles are in
     * radians, so the equation must be solved in radian mode.
     */
    fun asEquation(f: Formula, target: String, knownSI: Map<String, Double>): String {
        val (lhs, rhs) = FormulaSolver.equation(f)
        val map = HashMap<String, Expr>()
        f.vars.forEach { v -> if (v.symbol != target) map[v.symbol] = Expr.Real(knownSI[v.symbol] ?: error("missing ${v.symbol}")) }
        PhysConstants.all.forEach { map[it.symbol] = Expr.Real(it.value) }
        map[target] = Expr.Var(UNKNOWN)
        return Printer.plain(lhs.substitute(map), 15) + " = " + Printer.plain(rhs.substitute(map), 15)
    }
}

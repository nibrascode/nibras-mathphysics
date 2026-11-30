package com.nibrascode.mathphysics.engine.core

/** Every engine error is a code so the UI can show a localized explanation. */
enum class ErrorCode {
    SYNTAX, UNEXPECTED_TOKEN, UNBALANCED_PARENS, UNKNOWN_FUNCTION, UNKNOWN_VARIABLE, WRONG_ARG_COUNT,
    DIVISION_BY_ZERO, DOMAIN, OVERFLOW, NUMBER_TOO_LARGE, NOT_INTEGER, NOT_A_NUMBER, EMPTY_INPUT,
    NOT_AN_EQUATION, NO_SOLUTION, NOT_CONVERGED, DIMENSION_MISMATCH, MATRIX_SIZE, SINGULAR_MATRIX,
    INVALID_INPUT, UNSUPPORTED, TOO_MANY_VARIABLES, NEGATIVE_NOT_ALLOWED, ZERO_NOT_ALLOWED,
    MISSING_VALUE, COMPLEX_RESULT, TRIANGLE_IMPOSSIBLE
}

class MathException(val code: ErrorCode, val detail: String = "") :
    RuntimeException(if (detail.isEmpty()) code.name else "${code.name}: $detail")

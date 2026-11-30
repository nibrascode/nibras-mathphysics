package com.nibrascode.mathphysics.engine.programmer

import com.nibrascode.mathphysics.engine.core.ErrorCode
import com.nibrascode.mathphysics.engine.core.MathException

enum class Radix(val base: Int) { BIN(2), OCT(8), DEC(10), HEX(16) }
enum class WordSize(val bits: Int) { BYTE(8), WORD(16), DWORD(32), QWORD(64) }

/**
 * Integer expression evaluator for programmer mode. Values are two's-complement integers of the
 * selected word size. Operators (low → high precedence): | ^(xor) & << >> + - * / % unary ~ -
 */
class ProgrammerCalc(val radix: Radix = Radix.DEC, val word: WordSize = WordSize.QWORD) {
    private lateinit var s: String
    private var i = 0

    fun mask(v: Long): Long = if (word.bits == 64) v else {
        val m = (1L shl word.bits) - 1
        val u = v and m
        // sign-extend
        if (u and (1L shl (word.bits - 1)) != 0L) u or m.inv() else u
    }

    fun eval(text: String): Long {
        s = text.replace(" ", "").replace("×", "*").replace("÷", "/").replace("−", "-")
            .replace("AND", "&", true).replace("XOR", "^", true).replace("OR", "|", true).replace("NOT", "~", true)
            .replace("MOD", "%", true).replace("LSH", "<<", true).replace("RSH", ">>", true)
        if (s.isEmpty()) throw MathException(ErrorCode.EMPTY_INPUT)
        i = 0
        val v = or()
        if (i != s.length) throw MathException(ErrorCode.UNEXPECTED_TOKEN, s.substring(i))
        return mask(v)
    }

    private fun peek(t: String) = s.startsWith(t, i)
    private fun or(): Long { var v = xor(); while (peek("|")) { i++; v = mask(v or xor()) }; return v }
    private fun xor(): Long { var v = and(); while (peek("^")) { i++; v = mask(v xor and()) }; return v }
    private fun and(): Long { var v = shift(); while (peek("&")) { i++; v = mask(v and shift()) }; return v }
    private fun shift(): Long {
        var v = add()
        while (true) {
            v = when {
                peek("<<") -> { i += 2; val n = add(); mask(v shl n.toInt().coerceIn(0, 63)) }
                peek(">>") -> { i += 2; val n = add(); mask(v shr n.toInt().coerceIn(0, 63)) }
                else -> return v
            }
        }
    }
    private fun add(): Long {
        var v = mul()
        while (true) {
            v = when {
                peek("+") -> { i++; mask(Math.addExact(v, mul())) }
                peek("-") -> { i++; mask(Math.subtractExact(v, mul())) }
                else -> return v
            }
        }
    }
    private fun mul(): Long {
        var v = unary()
        while (true) {
            v = when {
                peek("*") -> { i++; mask(Math.multiplyExact(v, unary())) }
                peek("/") -> { i++; val d = unary(); if (d == 0L) throw MathException(ErrorCode.DIVISION_BY_ZERO); mask(v / d) }
                peek("%") -> { i++; val d = unary(); if (d == 0L) throw MathException(ErrorCode.DIVISION_BY_ZERO); mask(v % d) }
                else -> return v
            }
        }
    }
    private fun unary(): Long = when {
        peek("~") -> { i++; mask(unary().inv()) }
        peek("-") -> { i++; mask(-unary()) }
        peek("(") -> { i++; val v = or(); if (!peek(")")) throw MathException(ErrorCode.UNBALANCED_PARENS); i++; v }
        else -> number()
    }
    private fun number(): Long {
        val st = i
        while (i < s.length && Character.digit(s[i], radix.base) >= 0) i++
        if (st == i) throw MathException(ErrorCode.SYNTAX, if (i < s.length) s[i].toString() else "")
        return try { java.lang.Long.parseUnsignedLong(s.substring(st, i), radix.base) } catch (e: NumberFormatException) { throw MathException(ErrorCode.OVERFLOW) }
    }

    fun format(v: Long, r: Radix): String {
        val m = mask(v)
        return when (r) {
            Radix.DEC -> m.toString()
            else -> {
                val u = if (word.bits == 64) m else m and ((1L shl word.bits) - 1)
                java.lang.Long.toUnsignedString(u, r.base).uppercase()
            }
        }
    }
}

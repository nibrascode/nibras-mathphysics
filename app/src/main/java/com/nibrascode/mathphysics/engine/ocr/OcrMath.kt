package com.nibrascode.mathphysics.engine.ocr

import com.nibrascode.mathphysics.engine.core.Parser
import com.nibrascode.mathphysics.engine.core.Relation
import com.nibrascode.mathphysics.engine.core.variables

/**
 * Turns raw on-device OCR text into input the solver understands, and picks the most likely
 * equation(s). Pure Kotlin so it can be unit-tested without Android.
 */
object OcrMath {

    enum class Kind { EQUATION, EXPRESSION, OTHER }

    data class Candidate(val text: String, val kind: Kind, val parses: Boolean)

    data class Analysis(
        val lines: List<Candidate>,
        /** Index into [lines] of the best single line to solve or evaluate, or -1. */
        val best: Int,
        /** Two or more parseable equations: probably a system of equations. */
        val system: List<String>
    )

    private val superDigits = "⁰¹²³⁴⁵⁶⁷⁸⁹"
    private val subDigits = "₀₁₂₃₄₅₆₇₈₉"

    /** Clean-up of a single OCR line. */
    fun normalizeLine(raw: String): String {
        var l = raw.trim()
        // exercise labels: "1) ", "2. ", "a) ", "Solve: "
        l = l.replace(Regex("^(\\(?\\d{1,2}\\)|\\d{1,2}\\.\\s|\\(?[a-hA-H]\\)|[^\\d=+\\-*/()^]{2,30}:)\\s*"), "")
        // superscripts: x²³ → x^23, x⁻¹ → x^(-1)
        l = Regex("[⁻⁺]?[⁰¹²³⁴⁵⁶⁷⁸⁹]+").replace(l) { m ->
            val v = m.value
            val sign = if (v.startsWith("⁻")) "-" else ""
            val digits = v.trimStart('⁻', '⁺').map { superDigits.indexOf(it) }.joinToString("")
            if (sign.isEmpty()) "^$digits" else "^($sign$digits)"
        }
        l = l.map { c -> val i = subDigits.indexOf(c); if (i >= 0) ('0' + i) else c }.joinToString("")
        l = l.replace('×', '*').replace('·', '*').replace('•', '*').replace('∙', '*').replace('÷', '/')
            .replace('−', '-').replace('–', '-').replace('—', '-').replace('‐', '-').replace('﹣', '-').replace('＋', '+')
            .replace('＝', '=').replace('≡', '=').replace("==", "=")
            .replace('（', '(').replace('）', ')').replace('[', '(').replace(']', ')').replace('{', '(').replace('}', ')')
            .replace('½', '#').replace("#", "(1/2)")
        l = Regex("(?<=[\\d)])\\s*:\\s*(?=[\\d(])").replace(l, "/")
        // √ forms
        l = l.replace("√(", "sqrt(").replace(Regex("√\\s*([0-9A-Za-z.]+)"), "sqrt($1)")
        // letters that OCR confuses with digits, only when surrounded by digits: 1O5 → 105, 2l → 21
        repeat(2) { l = Regex("(?<=\\d)[Oo](?=\\d)|(?<=\\d)[Oo](?=\\s*[=+\\-*/)^]|$)").replace(l, "0") }
        repeat(2) { l = Regex("(?<=\\d)[lI|](?=\\d)|(?<=[=+\\-*/(^]\\s?)[lI|](?=\\d)").replace(l, "1") }
        // decimal comma between digits: 3,5 → 3.5
        l = Regex("(?<=\\d),(?=\\d)").replace(l, ".")
        // a times sign written as x between two numbers with spaces: 3 x 4 → 3 * 4
        l = Regex("(?<=\\d)\\s+[xX]\\s+(?=\\d)").replace(l, " * ")
        // stray trailing punctuation and doubled spaces
        l = l.trimEnd('.', ',', ';', '?', '!').replace(Regex("\\s+"), " ").trim()
        return l
    }

    fun normalize(raw: String): String = raw.lines().map(::normalizeLine).filter { it.isNotEmpty() }.joinToString("\n")

    fun classify(line: String): Kind {
        val hasMath = line.any { it.isDigit() } || Regex("[a-zA-Z]\\s*[\\^=+\\-*/]|[\\^=+\\-*/]\\s*[a-zA-Z]").containsMatchIn(line)
        return when {
            !hasMath -> Kind.OTHER
            line.count { it == '=' } == 1 && line.substringBefore('=').isNotBlank() && line.substringAfter('=').isNotBlank() -> Kind.EQUATION
            line.contains('=') -> Kind.OTHER
            else -> Kind.EXPRESSION
        }
    }

    private fun parses(line: String, kind: Kind): Boolean = try {
        val p = Parser.parse(line)
        if (kind == Kind.EQUATION) p.relation == Relation.EQ else p.rhs == null
    } catch (_: Exception) { false }

    private fun variables(line: String): Set<String> = try {
        val p = Parser.parse(line); (p.lhs.variables() + (p.rhs?.variables() ?: emptySet()))
    } catch (_: Exception) { emptySet() }

    fun analyze(raw: String): Analysis {
        val lines = normalize(raw).lines().filter { it.isNotBlank() }.map { l -> val k = classify(l); Candidate(l, k, k != Kind.OTHER && parses(l, k)) }
        fun score(c: Candidate) = (if (c.parses) 100 else 0) + when (c.kind) { Kind.EQUATION -> 20; Kind.EXPRESSION -> 10; Kind.OTHER -> 0 } + minOf(c.text.length, 40) / 8
        val best = lines.indices.maxByOrNull { score(lines[it]) }?.takeIf { lines[it].kind != Kind.OTHER } ?: -1
        val eqs = lines.filter { it.kind == Kind.EQUATION && it.parses }.map { it.text }
        val system = if (eqs.size in 2..6 && eqs.flatMap(::variables).toSet().size >= 2) eqs else emptyList()
        return Analysis(lines, best, system)
    }
}

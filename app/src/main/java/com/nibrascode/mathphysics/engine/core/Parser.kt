package com.nibrascode.mathphysics.engine.core

/** Known functions with allowed argument counts. */
object Functions {
    val arity: Map<String, IntRange> = mapOf(
        "sin" to 1..1, "cos" to 1..1, "tan" to 1..1, "cot" to 1..1, "sec" to 1..1, "csc" to 1..1,
        "asin" to 1..1, "acos" to 1..1, "atan" to 1..1, "acot" to 1..1, "atan2" to 2..2,
        "sinh" to 1..1, "cosh" to 1..1, "tanh" to 1..1, "asinh" to 1..1, "acosh" to 1..1, "atanh" to 1..1,
        "exp" to 1..1, "ln" to 1..1, "log" to 1..2, "log2" to 1..1, "log10" to 1..1,
        "sqrt" to 1..1, "cbrt" to 1..1, "root" to 2..2, "abs" to 1..1, "sign" to 1..1,
        "floor" to 1..1, "ceil" to 1..1, "round" to 1..1, "fact" to 1..1, "gamma" to 1..1,
        "gcd" to 2..20, "lcm" to 2..20, "ncr" to 2..2, "npr" to 2..2, "mod" to 2..2,
        "min" to 1..50, "max" to 1..50, "re" to 1..1, "im" to 1..1, "arg" to 1..1, "conj" to 1..1,
        "deg" to 1..1, "rad" to 1..1, "erf" to 1..1
    )
    private val aliases = mapOf(
        "arcsin" to "asin", "arccos" to "acos", "arctan" to "atan", "sen" to "sin", "tg" to "tan",
        "ctg" to "cot", "cotg" to "cot", "lg" to "log10", "nCr" to "ncr", "nPr" to "npr", "C" to "ncr",
        "arsinh" to "asinh", "arcosh" to "acosh", "artanh" to "atanh", "√" to "sqrt", "∛" to "cbrt"
    )
    fun canonical(name: String): String? {
        aliases[name]?.let { return it }
        val lower = name.lowercase()
        if (lower in arity) return lower
        return aliases[lower]
    }
}

object Constants {
    val math = setOf("pi", "e", "phi", "inf")
    private val aliases = mapOf("π" to "pi", "φ" to "phi", "∞" to "inf", "ℯ" to "e", "infinity" to "inf")
    fun canonical(name: String): String? = aliases[name] ?: name.takeIf { it in math }
}

enum class Relation(val symbol: String) { EQ("="), LT("<"), LE("≤"), GT(">"), GE("≥"), NE("≠") }

data class Parsed(val lhs: Expr, val relation: Relation? = null, val rhs: Expr? = null)

data class ParseOptions(
    /** Names treated as variables even when they are several letters long. */
    val knownVariables: Set<String> = emptySet(),
    /** Split unknown multi-letter identifiers into single-letter variables ("xy" → x·y). */
    val splitIdentifiers: Boolean = true,
    /** Treat "i" as the imaginary unit. */
    val imaginaryUnit: Boolean = false
)

private enum class T { NUM, ID, OP, LP, RP, COMMA, BAR, REL, END }
private data class Tok(val t: T, val s: String, val pos: Int)

private val GREEK = setOf(
    "alpha", "beta", "gamma_", "delta", "epsilon", "theta", "lambda", "mu", "nu", "rho", "sigma", "tau",
    "omega", "eta", "kappa", "xi", "zeta", "chi", "psi"
)

class Parser(private val input: String, private val opts: ParseOptions = ParseOptions()) {
    private val toks = ArrayList<Tok>()
    private var p = 0
    private var absDepth = 0

    companion object {
        fun parse(text: String, opts: ParseOptions = ParseOptions()): Parsed = Parser(text, opts).parseTop()
        fun parseExpr(text: String, opts: ParseOptions = ParseOptions()): Expr {
            val r = parse(text, opts)
            if (r.relation != null) throw MathException(ErrorCode.SYNTAX, "relation not allowed")
            return r.lhs
        }

        /** Normalizes unicode math notation into plain ASCII-ish syntax. */
        fun normalize(s: String): String {
            val sb = StringBuilder()
            val sup = "⁰¹²³⁴⁵⁶⁷⁸⁹"
            var i = 0
            while (i < s.length) {
                val c = s[i]
                val si = sup.indexOf(c)
                if (si >= 0 || c == '⁻') {
                    sb.append("^(")
                    while (i < s.length && (sup.indexOf(s[i]) >= 0 || s[i] == '⁻')) {
                        sb.append(if (s[i] == '⁻') '-' else ('0' + sup.indexOf(s[i])))
                        i++
                    }
                    sb.append(')'); continue
                }
                when (c) {
                    '×', '·', '⋅', '∙', '✕' -> sb.append('*')
                    '÷', '∕' -> sb.append('/')
                    '−', '–', '—' -> sb.append('-')
                    '≤' -> sb.append("<=")
                    '≥' -> sb.append(">=")
                    '≠' -> sb.append("!=")
                    '，' -> sb.append(',')
                    '\u00A0', '\t', '\n', '\r' -> sb.append(' ')
                    '[', '{' -> sb.append('(')
                    ']', '}' -> sb.append(')')
                    else -> sb.append(c)
                }
                i++
            }
            return sb.toString()
        }
    }

    private fun lex() {
        val s = normalize(input)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == ' ' -> i++
                c.isDigit() || (c == '.' && i + 1 < s.length && s[i + 1].isDigit()) -> {
                    val st = i
                    while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
                    if (s.substring(st, i).count { it == '.' } > 1) throw MathException(ErrorCode.SYNTAX, s.substring(st, i))
                    if (i < s.length && (s[i] == 'e' || s[i] == 'E')) {
                        var j = i + 1
                        if (j < s.length && (s[j] == '+' || s[j] == '-')) j++
                        if (j < s.length && s[j].isDigit()) {
                            while (j < s.length && s[j].isDigit()) j++
                            i = j
                        }
                    }
                    toks.add(Tok(T.NUM, s.substring(st, i), st))
                }
                c.isLetter() || c == '_' || c == 'π' || c == '∞' -> {
                    val st = i
                    if (c == 'π' || c == '∞') { i++ } else {
                        while (i < s.length && (s[i].isLetterOrDigit() || s[i] == '_' || s[i] == '\'')) i++
                    }
                    toks.add(Tok(T.ID, s.substring(st, i), st))
                }
                c == '√' || c == '∛' -> { toks.add(Tok(T.ID, c.toString(), i)); i++ }
                c == '(' -> { toks.add(Tok(T.LP, "(", i)); i++ }
                c == ')' -> { toks.add(Tok(T.RP, ")", i)); i++ }
                c == ',' || c == ';' -> { toks.add(Tok(T.COMMA, ",", i)); i++ }
                c == '|' -> { toks.add(Tok(T.BAR, "|", i)); i++ }
                c == '<' || c == '>' || c == '=' || (c == '!' && i + 1 < s.length && s[i + 1] == '=') -> {
                    val two = if (i + 1 < s.length) s.substring(i, i + 2) else ""
                    if (two == "<=" || two == ">=" || two == "!=" || two == "==") { toks.add(Tok(T.REL, two, i)); i += 2 }
                    else { toks.add(Tok(T.REL, c.toString(), i)); i++ }
                }
                c in "+-*/^!%" -> { toks.add(Tok(T.OP, c.toString(), i)); i++ }
                else -> throw MathException(ErrorCode.UNEXPECTED_TOKEN, c.toString())
            }
        }
        toks.add(Tok(T.END, "", s.length))
    }

    private fun peek() = toks[p]
    private fun next() = toks[p++]
    private fun isOp(s: String) = peek().t == T.OP && peek().s == s

    fun parseTop(): Parsed {
        lex()
        if (toks.size == 1) throw MathException(ErrorCode.EMPTY_INPUT)
        val lhs = parseSum()
        if (peek().t == T.REL) {
            val r = when (next().s) {
                "=", "==" -> Relation.EQ; "<" -> Relation.LT; "<=" -> Relation.LE
                ">" -> Relation.GT; ">=" -> Relation.GE; else -> Relation.NE
            }
            val rhs = parseSum()
            expectEnd()
            return Parsed(lhs, r, rhs)
        }
        expectEnd()
        return Parsed(lhs)
    }

    private fun expectEnd() {
        val t = peek()
        if (t.t == T.RP) throw MathException(ErrorCode.UNBALANCED_PARENS)
        if (t.t != T.END) throw MathException(ErrorCode.UNEXPECTED_TOKEN, t.s)
    }

    private fun parseSum(): Expr {
        var left = parseProduct()
        while (true) {
            left = when {
                isOp("+") -> { next(); Expr.Sum(listOf(left, parseProduct())) }
                isOp("-") -> { next(); Expr.Sum(listOf(left, Expr.Prod(listOf(Expr.MINUS_ONE, parseProduct())))) }
                else -> return left
            }
        }
    }

    private fun startsPrimary(): Boolean {
        val t = peek()
        return t.t == T.NUM || t.t == T.ID || t.t == T.LP || (t.t == T.BAR && absDepth == 0)
    }

    private fun parseProduct(): Expr {
        var left = parseUnary()
        while (true) {
            left = when {
                isOp("*") -> { next(); Expr.Prod(listOf(left, parseUnary())) }
                isOp("/") -> { next(); Expr.Prod(listOf(left, Expr.Pow(parseUnary(), Expr.MINUS_ONE))) }
                startsPrimary() -> Expr.Prod(listOf(left, parsePower()))  // implicit multiplication
                else -> return left
            }
        }
    }

    private fun parseUnary(): Expr {
        if (isOp("-")) { next(); val e = parseUnary(); return if (e is Expr.Num) Expr.Num(-e.value) else Expr.Prod(listOf(Expr.MINUS_ONE, e)) }
        if (isOp("+")) { next(); return parseUnary() }
        return parsePower()
    }

    private fun parsePower(): Expr {
        val base = parsePostfix()
        if (isOp("^")) {
            next()
            val exp = parseUnary() // right associative, allows 2^-3
            return Expr.Pow(base, exp)
        }
        return base
    }

    private fun parsePostfix(): Expr {
        var e = parsePrimary()
        while (true) {
            e = when {
                isOp("!") -> { next(); Expr.Fn("fact", listOf(e)) }
                isOp("%") -> { next(); Expr.Prod(listOf(e, Expr.Num(Rational.of(1, 100)))) }
                else -> return e
            }
        }
    }

    private fun parsePrimary(): Expr {
        val t = next()
        return when (t.t) {
            T.NUM -> try { Expr.Num(Rational.parseDecimal(t.s)) } catch (e: NumberFormatException) {
                throw MathException(ErrorCode.SYNTAX, t.s)
            }
            T.LP -> {
                val e = parseSum()
                if (peek().t != T.RP) throw MathException(ErrorCode.UNBALANCED_PARENS)
                next(); e
            }
            T.BAR -> {
                absDepth++
                val e = parseSum()
                if (peek().t != T.BAR) throw MathException(ErrorCode.UNBALANCED_PARENS, "|")
                next(); absDepth--
                Expr.Fn("abs", listOf(e))
            }
            T.ID -> identifier(t.s)
            T.END -> throw MathException(ErrorCode.SYNTAX, "end")
            else -> throw MathException(ErrorCode.UNEXPECTED_TOKEN, t.s)
        }
    }

    private fun identifier(name: String): Expr {
        val fname = Functions.canonical(name)
        if (fname != null && name !in opts.knownVariables) return functionCall(fname)
        if (name in opts.knownVariables) return Expr.Var(name)
        if (opts.imaginaryUnit && name == "i") return Expr.Const("i")
        Constants.canonical(name)?.let { return Expr.Const(it) }
        if (name.length == 1 || !opts.splitIdentifiers || name.contains('_') || name.any { it.isDigit() } ||
            name in GREEK || name.endsWith("'")) return Expr.Var(name)
        // Split e.g. "xy" -> x*y, "sinx" -> sin(x), "pir" -> pi*r, "2pix" handled by lexer + here.
        val parts = splitName(name)
        return buildFromParts(parts)
    }

    private fun splitName(name: String): List<String> {
        val out = ArrayList<String>()
        var i = 0
        while (i < name.length) {
            var matched: String? = null
            for (len in minOf(6, name.length - i) downTo 2) {
                val sub = name.substring(i, i + len)
                if (Functions.canonical(sub) != null || Constants.canonical(sub) != null || sub in GREEK || sub in opts.knownVariables) { matched = sub; break }
            }
            val part = matched ?: name.substring(i, i + 1)
            out.add(part); i += part.length
        }
        return out
    }

    private fun buildFromParts(parts: List<String>): Expr {
        // Rebuild as a product; a function name consumes the rest as its argument (sinx -> sin(x)).
        val factors = ArrayList<Expr>()
        for ((idx, part) in parts.withIndex()) {
            val f = Functions.canonical(part)
            if (f != null && part !in opts.knownVariables) {
                val rest = parts.subList(idx + 1, parts.size)
                val arg = if (rest.isEmpty()) functionCall(f).also { return product(factors + it) } else buildFromParts(rest)
                if ((Functions.arity[f]?.first ?: 1) != 1) throw MathException(ErrorCode.WRONG_ARG_COUNT, f)
                factors.add(Expr.Fn(f, listOf(arg)))
                return product(factors)
            }
            factors.add(Constants.canonical(part)?.let { Expr.Const(it) } ?: Expr.Var(part))
        }
        return product(factors)
    }

    private fun product(f: List<Expr>) = if (f.size == 1) f[0] else Expr.Prod(f)

    private fun functionCall(fname: String): Expr {
        // sin^2(x) style
        var powExp: Expr? = null
        if (isOp("^")) { next(); powExp = parsePostfixNoImplicit() }
        val args: List<Expr>
        if (peek().t == T.LP) {
            next()
            val list = ArrayList<Expr>()
            if (peek().t != T.RP) {
                list.add(parseSum())
                while (peek().t == T.COMMA) { next(); list.add(parseSum()) }
            }
            if (peek().t != T.RP) throw MathException(ErrorCode.UNBALANCED_PARENS)
            next()
            args = list
        } else {
            if (!startsPrimary() && !isOp("-")) throw MathException(ErrorCode.SYNTAX, fname)
            args = listOf(if (isOp("-")) parseUnary() else parsePower())
        }
        val range = Functions.arity[fname]!!
        if (args.size !in range) throw MathException(ErrorCode.WRONG_ARG_COUNT, fname)
        val call = normalizeCall(fname, args)
        return if (powExp != null) Expr.Pow(call, powExp) else call
    }

    private fun parsePostfixNoImplicit(): Expr {
        if (isOp("-")) { next(); return Expr.Prod(listOf(Expr.MINUS_ONE, parsePostfix())) }
        return parsePostfix()
    }

    private fun normalizeCall(f: String, a: List<Expr>): Expr = when (f) {
        "sqrt" -> Expr.Fn("sqrt", a)
        "log" -> if (a.size == 2) Expr.Prod(listOf(Expr.Fn("ln", listOf(a[1])), Expr.Pow(Expr.Fn("ln", listOf(a[0])), Expr.MINUS_ONE))) else Expr.Fn("log10", a)
        else -> Expr.Fn(f, a)
    }
}

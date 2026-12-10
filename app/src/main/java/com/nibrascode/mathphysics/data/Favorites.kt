package com.nibrascode.mathphysics.data

/**
 * Starred screens. An id is "<kind>:<key>", e.g. "formula:ohm", "math:equation", "science:molecules",
 * "three:solids", "sim:projectile" or "screen:converter". Stored in DataStore as one line per id so the
 * order the user starred them in is kept. Pure Kotlin for unit tests.
 */
object Favorites {
    const val MAX = 40
    private val KINDS = setOf("formula", "math", "science", "three", "sim", "screen")

    fun isValid(id: String) = id.substringBefore(':', "") in KINDS && id.substringAfter(':', "").let { it.isNotBlank() && '\n' !in it }

    fun decode(raw: String?): List<String> = raw?.lines()?.map { it.trim() }?.filter(::isValid)?.distinct().orEmpty()
    fun encode(ids: List<String>): String = ids.filter(::isValid).distinct().joinToString("\n")

    /** Adds [id] at the end, or removes it when it is already starred. */
    fun toggle(ids: List<String>, id: String): List<String> = when {
        !isValid(id) -> ids
        id in ids -> ids - id
        else -> (ids + id).takeLast(MAX)
    }

    fun route(id: String): String? {
        if (!isValid(id)) return null
        val key = id.substringAfter(':')
        return when (id.substringBefore(':')) {
            "formula" -> "formula/$key"; "math" -> "math/$key"; "science" -> "science/$key"
            "three" -> "three/$key"; "sim" -> "sim/$key"; else -> key
        }
    }
}

/** Grouping and re-opening of history entries ([HistoryEntry.tool] ids). */
object HistoryLinks {
    enum class Category { ALL, CALC, ALGEBRA, CALCULUS, PHYSICS, OTHER }

    private val algebra = setOf("equation", "system", "inequality", "simplify", "matrix", "complex")
    private val calculus = setOf("derivative", "integral", "limit", "ode", "numeric", "series")
    private val mathTools = algebra + calculus + setOf("stats", "probability", "number", "combinatorics", "triangle", "coordinate", "vector")
    /** Tools whose screen accepts the input as `?q=`. */
    private val withQuery = setOf("equation", "system", "simplify")

    fun category(tool: String): Category = when {
        tool == "calc" -> Category.CALC
        tool in algebra -> Category.ALGEBRA
        tool in calculus -> Category.CALCULUS
        tool == "formula" || tool.startsWith("formula:") -> Category.PHYSICS
        else -> Category.OTHER
    }

    /** Navigation route that re-opens the entry, or null when it cannot be re-opened. */
    fun route(tool: String, input: String, encode: (String) -> String): String? = when {
        tool == "calc" -> "calc"
        tool in withQuery -> "math/$tool?q=" + encode(if (tool == "system") input.replace("; ", "\n") else input)
        tool in mathTools -> "math/$tool"
        tool.startsWith("formula:") -> "formula/" + tool.substringAfter(':')
        tool == "convert" -> "converter"
        tool == "3d" -> "three/solids"
        else -> null
    }

    fun filter(entries: List<HistoryEntry>, category: Category, query: String): List<HistoryEntry> {
        val q = query.trim().lowercase()
        return entries.filter { e ->
            (category == Category.ALL || category(e.tool) == category) &&
                (q.isEmpty() || e.input.lowercase().contains(q) || e.result.lowercase().contains(q))
        }
    }
}

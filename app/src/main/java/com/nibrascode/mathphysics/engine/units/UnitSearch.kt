package com.nibrascode.mathphysics.engine.units

import java.math.BigDecimal

/**
 * Search for the unit converter. A query is either a unit (symbol, id or a common name such as "foot" or
 * "fahrenheit"), or a full conversion such as "5 ft to m", "100 °F in °C" or "3,5 kg lb".
 */
object UnitSearch {
    data class Hit(val category: ConverterCategory, val unit: UnitDef)
    data class Quick(val value: BigDecimal, val category: ConverterCategory, val from: UnitDef, val to: UnitDef) {
        val result: BigDecimal get() = Units.convert(value, from, to)
    }

    /** English (and symbol-like) aliases; localized category names are matched by the UI. */
    private val ALIASES = mapOf(
        "meter" to "m", "metre" to "m", "kilometer" to "km", "kilometre" to "km", "centimeter" to "cm", "millimeter" to "mm",
        "mile" to "mi", "yard" to "yd", "foot" to "ft", "feet" to "ft", "inch" to "in", "inches" to "in", "nautical mile" to "nmi", "light year" to "ly", "parsec" to "pc",
        "gram" to "g", "kilogram" to "kg", "kilo" to "kg", "tonne" to "t", "pound" to "lb", "lbs" to "lb", "ounce" to "oz", "stone" to "st",
        "second" to "s", "sec" to "s", "minute" to "min", "hour" to "h", "hr" to "h", "day" to "d", "week" to "wk", "year" to "yr",
        "hectare" to "ha", "acre" to "acre", "liter" to "L", "litre" to "L", "l" to "L", "ml" to "mL", "gallon" to "galUS", "gal" to "galUS", "pint" to "ptUS", "cup" to "cupUS", "quart" to "qtUS",
        "kph" to "kmh", "kmh" to "kmh", "km/h" to "kmh", "knot" to "kn", "knots" to "kn", "m/s" to "mps",
        "joule" to "J", "calorie" to "cal", "kilocalorie" to "kcal", "electronvolt" to "eV", "kwh" to "kWh", "btu" to "BTU",
        "watt" to "W", "kilowatt" to "kW", "horsepower" to "hp",
        "pascal" to "Pa", "atmosphere" to "atm", "torr" to "torr", "psi" to "psi", "bar" to "bar",
        "kelvin" to "K", "celsius" to "degC", "c" to "degC", "°c" to "degC", "fahrenheit" to "degF", "f" to "degF", "°f" to "degF", "rankine" to "degR",
        "newton" to "N", "dyne" to "dyn", "pound force" to "lbf",
        "radian" to "rad", "degree" to "deg", "degrees" to "deg", "deg" to "deg", "°" to "deg", "gon" to "grad", "gradian" to "grad", "arcminute" to "arcmin", "arcsecond" to "arcsec", "turn" to "rev",
        "byte" to "B", "bytes" to "B", "kilobyte" to "kB", "megabyte" to "MB", "gigabyte" to "GB", "terabyte" to "TB", "kibibyte" to "KiB", "mebibyte" to "MiB", "gibibyte" to "GiB",
    )

    private fun norm(s: String) = s.trim().lowercase().removeSuffix(".")

    /** Converter units matching [query], best first: exact symbol/id/alias, then prefix, then substring. */
    fun search(query: String, categoryName: (ConverterCategory) -> String = { it.name }): List<Hit> {
        val q = norm(query); if (q.isEmpty()) return emptyList()
        val alias = ALIASES[q] ?: ALIASES[q.removeSuffix("s")]
        val scored = ArrayList<Pair<Int, Hit>>()
        for (c in ConverterCategory.entries) for (u in c.quantity.units) {
            val sym = norm(u.symbol); val id = u.id.lowercase(); val cat = norm(categoryName(c))
            val score = when {
                u.id == alias -> 0
                sym == q || id == q -> 1
                sym.startsWith(q) || id.startsWith(q) -> 3
                ALIASES.any { (k, v) -> v == u.id && k.startsWith(q) } -> 4
                cat.startsWith(q) -> 5
                q.length >= 2 && (sym.contains(q) || cat.contains(q)) -> 6
                else -> continue
            }
            scored += score to Hit(c, u)
        }
        return scored.sortedBy { it.first }.map { it.second }.distinctBy { it.category to it.unit.id }.take(40)
    }

    /** Resolves one unit token, preferring [inCategory] (a unit can belong to two categories). */
    fun unit(token: String, inCategory: ConverterCategory? = null): Hit? {
        val q = norm(token); if (q.isEmpty()) return null
        val hits = ConverterCategory.entries.flatMap { c -> c.quantity.units.map { Hit(c, it) } }
        val id = ALIASES[q] ?: ALIASES[q.removeSuffix("s")]
        val t = token.trim()
        // a common name first ("C" means Celsius, not coulomb), then the case-sensitive symbol (mW ≠ MW), then any case
        for (pick in listOf<(Hit) -> Boolean>({ id != null && it.unit.id == id }, { it.unit.symbol == t || it.unit.id == t }, { norm(it.unit.symbol) == q || it.unit.id.lowercase() == q })) {
            val found = hits.filter(pick)
            if (found.isNotEmpty()) return found.firstOrNull { it.category == inCategory } ?: found.first()
        }
        return null
    }

    private val QUICK = Regex("""^\s*([-+]?\d+(?:[.,]\d+)?(?:[eE][-+]?\d+)?)\s*(.+?)\s+(?:to|in|->|→|=)\s+(.+?)\s*$""")
    private val QUICK2 = Regex("""^\s*([-+]?\d+(?:[.,]\d+)?(?:[eE][-+]?\d+)?)\s*(\S+)\s+(\S+)\s*$""")

    /** Parses "5 ft to m" (also "5ft m", "→", "in"); null when it is not a conversion between compatible units. */
    fun quick(query: String): Quick? {
        val m = QUICK.find(query) ?: QUICK2.find(query) ?: return null
        val v = runCatching { BigDecimal(m.groupValues[1].replace(',', '.')) }.getOrNull() ?: return null
        val from = unit(m.groupValues[2]) ?: return null
        val to = unit(m.groupValues[3], from.category) ?: return null
        if (from.unit.dim != to.unit.dim) return null
        val cat = if (to.unit.id in from.category.quantity.unitIds) from.category else return null
        return Quick(v, cat, from.unit, to.unit)
    }
}

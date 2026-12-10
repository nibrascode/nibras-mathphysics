package com.nibrascode.mathphysics.engine.science

/** Category colouring of the periodic table (PubChem "group block"). */
enum class ElementCategory(val pubchem: String) {
    ALKALI_METAL("Alkali metal"), ALKALINE_EARTH("Alkaline earth metal"), TRANSITION_METAL("Transition metal"),
    POST_TRANSITION("Post-transition metal"), METALLOID("Metalloid"), NONMETAL("Nonmetal"), HALOGEN("Halogen"),
    NOBLE_GAS("Noble gas"), LANTHANIDE("Lanthanide"), ACTINIDE("Actinide");
    companion object { fun of(s: String) = entries.first { it.pubchem == s } }
}

enum class MatterState { SOLID, LIQUID, GAS }

enum class Block { S, P, D, F }

/** One orbital subshell of a configuration, e.g. 3d⁵ = (3, 'd', 5). */
data class Subshell(val n: Int, val l: Char, val electrons: Int) {
    override fun toString() = "$n$l${superscript(electrons)}"
}

/**
 * A chemical element. Data from the PubChem periodic table (see [ElementData]); [period], [group],
 * [block] and the Bohr [shells] are derived here. [group] is null for the lanthanides and actinides
 * (La–Lu, Ac–Lr), which are drawn in the separate f-block rows.
 */
data class ChemElement(
    val z: Int, val symbol: String, val atomicWeight: Double, val cpk: Long?, val configuration: String, val predictedConfiguration: Boolean,
    val electronegativity: Double?, val atomicRadiusPm: Double?, val ionizationEv: Double?, val electronAffinityEv: Double?,
    val oxidationStates: String, val state: MatterState, val predictedState: Boolean,
    val meltingK: Double?, val boilingK: Double?, val densityGcm3: Double?, val category: ElementCategory, val discovered: Int?,
) {
    val period: Int get() = PeriodicTable.periodOf(z)
    val group: Int? get() = PeriodicTable.groupOf(z)
    val block: Block get() = PeriodicTable.blockOf(z)
    /** Full subshell list with the noble-gas core expanded, in the order written. */
    val subshells: List<Subshell> get() = PeriodicTable.expand(configuration)
    /** Electrons per Bohr shell K, L, M, … (sum over each principal quantum number n). */
    val shells: List<Int> get() = PeriodicTable.shellsOf(subshells)
    val valenceElectrons: Int get() = shells.last()
    /** Mass number of the most common/stable isotope as a rough nucleon count for the model: round(atomic weight). */
    val massNumber: Int get() = Math.round(atomicWeight).toInt()
    val neutrons: Int get() = massNumber - z
    /** Configuration with superscripts, e.g. [Ar] 3d⁵ 4s¹. */
    val prettyConfiguration: String get() = PeriodicTable.stripNote(configuration).replace("]", "] ").split(Regex("\\s+")).joinToString(" ") { part ->
        Regex("""^(\d)([spdf])(\d+)$""").find(part)?.let { m -> m.groupValues[1] + m.groupValues[2] + superscript(m.groupValues[3].toInt()) } ?: part
    }
}

private fun superscript(n: Int): String = n.toString().map { "⁰¹²³⁴⁵⁶⁷⁸⁹"[it - '0'] }.joinToString("")

object PeriodicTable {
    private val PERIOD_END = intArrayOf(2, 10, 18, 36, 54, 86, 118)
    private val CORES = mapOf("He" to 2, "Ne" to 10, "Ar" to 18, "Kr" to 36, "Xe" to 54, "Rn" to 86)

    val elements: List<ChemElement> by lazy {
        ElementData.CSV.trim().lines().map { line ->
            val p = line.split('|')
            fun d(i: Int) = p[i].trim().toDoubleOrNull()
            val stateText = p[10]
            ChemElement(
                z = p[0].toInt(), symbol = p[1], atomicWeight = p[2].toDouble(), cpk = p[3].takeIf { it.isNotBlank() }?.let { 0xFF000000L or it.toLong(16) },
                configuration = p[4], predictedConfiguration = p[4].contains("(predicted)") || p[4].contains("(calculated)"),
                electronegativity = d(5), atomicRadiusPm = d(6), ionizationEv = d(7), electronAffinityEv = d(8), oxidationStates = p[9],
                state = when { stateText.endsWith("Gas") -> MatterState.GAS; stateText.endsWith("Liquid") -> MatterState.LIQUID; else -> MatterState.SOLID },
                predictedState = stateText.startsWith("Expected"), meltingK = d(11), boilingK = d(12), densityGcm3 = d(13),
                category = ElementCategory.of(p[14]), discovered = p[15].toIntOrNull(),
            )
        }
    }

    fun byZ(z: Int): ChemElement = elements[z - 1]
    fun bySymbol(s: String): ChemElement? = elements.firstOrNull { it.symbol.equals(s, ignoreCase = true) }

    fun periodOf(z: Int): Int { require(z in 1..118); return PERIOD_END.indexOfFirst { z <= it } + 1 }

    fun isFRow(z: Int) = z in 57..71 || z in 89..103

    fun groupOf(z: Int): Int? {
        val p = periodOf(z); val start = if (p == 1) 1 else PERIOD_END[p - 2] + 1; val i = z - start // 0-based position in the period
        return when (p) {
            1 -> if (z == 1) 1 else 18
            2, 3 -> if (i < 2) i + 1 else i + 11
            4, 5 -> i + 1
            else -> when { i < 2 -> i + 1; isFRow(z) -> null; else -> i - 14 + 1 }
        }
    }

    fun blockOf(z: Int): Block {
        if (isFRow(z)) return Block.F
        val g = groupOf(z)!!
        return when { z == 2 -> Block.S; g <= 2 -> Block.S; g <= 12 -> Block.D; else -> Block.P }
    }

    /** Row/column of an element in the 18-column display (rows 8 and 9 are the lanthanide and actinide rows; columns 3…17). */
    fun gridPosition(z: Int): Pair<Int, Int> = when {
        z in 57..71 -> 8 to (z - 57 + 3)
        z in 89..103 -> 9 to (z - 89 + 3)
        else -> periodOf(z) to groupOf(z)!!
    }

    fun expand(config: String): List<Subshell> {
        val out = ArrayList<Subshell>()
        for (part in stripNote(config).split(Regex("\\s+"))) {
            if (part.isEmpty()) continue
            val core = Regex("""^\[(\w+)]""").find(part)
            if (core != null) {
                out += expand(byZ(CORES.getValue(core.groupValues[1])).configuration)
                val rest = part.substring(core.range.last + 1)
                if (rest.isNotEmpty()) out += expand(rest)
                continue
            }
            val m = Regex("""^(\d)([spdf])(\d+)$""").find(part) ?: error("bad subshell '$part' in '$config'")
            out += Subshell(m.groupValues[1].toInt(), m.groupValues[2][0], m.groupValues[3].toInt())
        }
        return out
    }

    /** Configuration without PubChem's "(predicted)" / "(calculated)" note. */
    fun stripNote(config: String) = config.replace(Regex("""\s*\((predicted|calculated)\)"""), "").trim()

    fun shellsOf(subs: List<Subshell>): List<Int> {
        val maxN = subs.maxOf { it.n }
        return (1..maxN).map { n -> subs.filter { it.n == n }.sumOf { it.electrons } }
    }

    /** Elements whose symbol, number or (localised) name contains [query]. */
    fun search(query: String, name: (ChemElement) -> String): List<ChemElement> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return elements
        return elements.filter { e -> e.symbol.lowercase() == q || e.z.toString() == q || name(e).lowercase().contains(q) || (q.length > 1 && e.symbol.lowercase().startsWith(q)) }
    }
}

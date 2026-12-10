package com.nibrascode.mathphysics.engine.physics

import com.nibrascode.mathphysics.engine.units.Dim
import com.nibrascode.mathphysics.engine.units.Quantity

/** The reference tables a formula input can take a value from. */
enum class RefTable(val quantity: Quantity) {
    CONSTANTS(Quantity.DIMENSIONLESS), DENSITY(Quantity.DENSITY), SPECIFIC_HEAT(Quantity.SPECIFIC_HEAT), LATENT_HEAT(Quantity.LATENT_HEAT),
    RESISTIVITY(Quantity.RESISTIVITY), THERMAL_CONDUCTIVITY(Quantity.THERMAL_CONDUCTIVITY), THERMAL_EXPANSION(Quantity.THERMAL_EXPANSION),
    REFRACTIVE_INDEX(Quantity.DIMENSIONLESS), FRICTION(Quantity.DIMENSIONLESS), SOUND_SPEED(Quantity.SPEED), GRAVITY(Quantity.ACCELERATION)
}

/** Which qualifier the row needs next to its name (e.g. melting vs boiling for latent heat). */
enum class RefNote { NONE, FUSION, VAPORIZATION, STATIC, KINETIC }

/**
 * One tabulated value. [item] is a language-neutral key: a material ("water"), a pair of materials
 * ("rubber+concrete"), a planet ("planet_mars") or a constant symbol ("c_0"); the UI resolves it to a name.
 */
data class RefValue(val table: RefTable, val item: String, val valueSI: Double, val dim: Dim, val note: RefNote = RefNote.NONE, val display: String? = null) {
    val id: String get() = "${table.name}:$item:${note.name}"
}

/**
 * Reference data for formula inputs.
 *
 * Constants: CODATA 2022 (NIST, see [PhysConstants]); extra rows below are from the same NIST table.
 * Material data: typical values near 20 °C and 1 atm, rounded to the precision usually quoted in
 * physics textbooks (CRC Handbook of Chemistry and Physics; Kaye & Laby). Real materials vary
 * (alloys, wood, glass, concrete); these are for exercises, not engineering design.
 * Surface gravity: NASA planetary fact sheets (equatorial, rounded); Earth uses standard gravity gₙ.
 */
object ReferenceData {
    private val D = Dim.of(L = -3, M = 1)
    private val C = Dim.of(L = 2, T = -2, K = -1)
    private val LH = Dim.of(L = 2, T = -2)
    private val RHO = Dim.of(L = 3, M = 1, T = -3, I = -2)
    private val K = Dim.of(L = 1, M = 1, T = -3, K = -1)
    private val A = Dim.of(K = -1)
    private val V = Dim.of(L = 1, T = -1)
    private val G = Dim.of(L = 1, T = -2)

    /**
     * Extra CODATA 2022 constants (NIST, https://physics.nist.gov/cuu/Constants/Table/allascii.txt) shown in the tables
     * but not usable as symbols inside formulas. Exact values ending in "..." in the NIST table are truncated to 10 digits.
     * Uncertainties and the NIST names are in [ConstantsCatalog].
     */
    private val extraConstants = listOf(
        RefValue(RefTable.CONSTANTS, "m_n", 1.67492750056e-27, Dim.of(M = 1), display = "mₙ"),
        RefValue(RefTable.CONSTANTS, "m_u", 1.66053906892e-27, Dim.of(M = 1), display = "u"),
        RefValue(RefTable.CONSTANTS, "F_far", 96485.33212, Dim.of(T = 1, I = 1, mol = -1), display = "F"),
        RefValue(RefTable.CONSTANTS, "m_mu", 1.883531627e-28, Dim.of(M = 1), display = "m_μ"),
        RefValue(RefTable.CONSTANTS, "m_tau", 3.16754e-27, Dim.of(M = 1), display = "m_τ"),
        RefValue(RefTable.CONSTANTS, "m_d", 3.3435837768e-27, Dim.of(M = 1), display = "m_d"),
        RefValue(RefTable.CONSTANTS, "m_alpha", 6.6446573450e-27, Dim.of(M = 1), display = "m_α"),
        RefValue(RefTable.CONSTANTS, "alpha_fs", 7.2973525643e-3, Dim.NONE, display = "α"),
        RefValue(RefTable.CONSTANTS, "mp_me", 1836.152673426, Dim.NONE, display = "mₚ/mₑ"),
        RefValue(RefTable.CONSTANTS, "e_me", 1.75882000838e11, Dim.of(M = -1, T = 1, I = 1), display = "e/mₑ"),  // magnitude; NIST lists −e/mₑ
        RefValue(RefTable.CONSTANTS, "Z_0", 376.730313412, Dim.of(L = 2, M = 1, T = -3, I = -2), display = "Z₀"),
        RefValue(RefTable.CONSTANTS, "Phi_0", 2.067833848e-15, Dim.of(L = 2, M = 1, T = -2, I = -1), display = "Φ₀"),
        RefValue(RefTable.CONSTANTS, "K_J", 483597.8484e9, Dim.of(L = -2, M = -1, T = 2, I = 1), display = "K_J"),
        RefValue(RefTable.CONSTANTS, "R_K", 25812.80745, Dim.of(L = 2, M = 1, T = -3, I = -2), display = "R_K"),
        RefValue(RefTable.CONSTANTS, "G_0", 7.748091729e-5, Dim.of(L = -2, M = -1, T = 3, I = 2), display = "G₀"),
        RefValue(RefTable.CONSTANTS, "mu_B", 9.2740100657e-24, Dim.of(L = 2, I = 1), display = "μ_B"),
        RefValue(RefTable.CONSTANTS, "mu_N", 5.0507837393e-27, Dim.of(L = 2, I = 1), display = "μ_N"),
        RefValue(RefTable.CONSTANTS, "lambda_C", 2.42631023538e-12, Dim.of(L = 1), display = "λ_C"),
        RefValue(RefTable.CONSTANTS, "r_e", 2.8179403205e-15, Dim.of(L = 1), display = "rₑ"),
        RefValue(RefTable.CONSTANTS, "sigma_e", 6.6524587051e-29, Dim.of(L = 2), display = "σₑ"),
        RefValue(RefTable.CONSTANTS, "E_h", 4.3597447222060e-18, Dim.of(L = 2, M = 1, T = -2), display = "E_h"),
        RefValue(RefTable.CONSTANTS, "eV", 1.602176634e-19, Dim.of(L = 2, M = 1, T = -2), display = "eV"),
        RefValue(RefTable.CONSTANTS, "c_1", 3.741771852e-16, Dim.of(L = 4, M = 1, T = -3), display = "c₁"),
        RefValue(RefTable.CONSTANTS, "c_2", 1.438776877e-2, Dim.of(L = 1, K = 1), display = "c₂"),
        RefValue(RefTable.CONSTANTS, "V_m", 22.41396954e-3, Dim.of(L = 3, mol = -1), display = "V_m"),
        RefValue(RefTable.CONSTANTS, "n_0", 2.686780111e25, Dim.of(L = -3), display = "n₀"),
        RefValue(RefTable.CONSTANTS, "M_u", 1.00000000105e-3, Dim.of(M = 1, mol = -1), display = "M_u"),
        RefValue(RefTable.CONSTANTS, "atm", 101325.0, Dim.of(L = -1, M = 1, T = -2), display = "atm"),
    )

    private fun t(table: RefTable, dim: Dim, vararg rows: Pair<String, Double>, note: RefNote = RefNote.NONE) = rows.map { (k, v) -> RefValue(table, k, v, dim, note) }

    val all: List<RefValue> = buildList {
        PhysConstants.all.forEach { add(RefValue(RefTable.CONSTANTS, it.symbol, it.value, it.dim, display = it.display)) }
        addAll(extraConstants)
        addAll(t(RefTable.DENSITY, D,
            "water" to 998.0, "seawater" to 1025.0, "ice" to 917.0, "air" to 1.204, "helium" to 0.1664, "ethanol" to 789.0, "mercury" to 13534.0,
            "aluminium" to 2700.0, "iron" to 7874.0, "steel" to 7850.0, "copper" to 8960.0, "silver" to 10490.0, "gold" to 19300.0,
            "lead" to 11340.0, "tungsten" to 19250.0, "glass" to 2500.0, "wood" to 750.0, "concrete" to 2400.0, "diamond" to 3515.0, "rubber" to 1100.0))
        addAll(t(RefTable.SPECIFIC_HEAT, C,
            "water" to 4182.0, "ice" to 2090.0, "seawater" to 3990.0, "air" to 1005.0, "helium" to 5193.0, "ethanol" to 2440.0, "mercury" to 140.0,
            "aluminium" to 897.0, "iron" to 449.0, "steel" to 490.0, "copper" to 385.0, "silver" to 235.0, "gold" to 129.0, "lead" to 129.0,
            "tungsten" to 134.0, "glass" to 840.0, "wood" to 1700.0, "concrete" to 880.0, "diamond" to 509.0))
        addAll(t(RefTable.LATENT_HEAT, LH, "water" to 334e3, "aluminium" to 397e3, "iron" to 247e3, "copper" to 209e3, "gold" to 64e3, "lead" to 23e3, note = RefNote.FUSION))
        addAll(t(RefTable.LATENT_HEAT, LH, "water" to 2257e3, "ethanol" to 841e3, "mercury" to 295e3, note = RefNote.VAPORIZATION))
        addAll(t(RefTable.RESISTIVITY, RHO,
            "silver" to 1.59e-8, "copper" to 1.68e-8, "gold" to 2.44e-8, "aluminium" to 2.65e-8, "tungsten" to 5.60e-8, "iron" to 9.71e-8,
            "lead" to 2.2e-7, "steel" to 6.9e-7, "mercury" to 9.8e-7, "nichrome" to 1.10e-6, "seawater" to 0.2))
        addAll(t(RefTable.THERMAL_CONDUCTIVITY, K,
            "silver" to 429.0, "copper" to 401.0, "gold" to 318.0, "aluminium" to 237.0, "iron" to 80.0, "steel" to 50.0, "diamond" to 2200.0,
            "ice" to 2.2, "glass" to 1.0, "concrete" to 1.0, "water" to 0.6, "wood" to 0.15, "air" to 0.026))
        addAll(t(RefTable.THERMAL_EXPANSION, A,
            "aluminium" to 23.1e-6, "lead" to 28.9e-6, "silver" to 18.9e-6, "copper" to 16.5e-6, "gold" to 14.2e-6, "steel" to 12e-6,
            "iron" to 11.8e-6, "concrete" to 12e-6, "glass" to 8.5e-6, "tungsten" to 4.5e-6, "diamond" to 1.0e-6))
        addAll(t(RefTable.REFRACTIVE_INDEX, Dim.NONE,
            "air" to 1.000293, "water" to 1.333, "ice" to 1.309, "ethanol" to 1.361, "glass" to 1.52, "diamond" to 2.417))
        addAll(t(RefTable.FRICTION, Dim.NONE, "rubber+concrete" to 1.0, "steel+steel" to 0.74, "aluminium+steel" to 0.61, "copper+steel" to 0.53,
            "glass+glass" to 0.94, "wood+wood" to 0.5, "ice+ice" to 0.1, "teflon+teflon" to 0.04, note = RefNote.STATIC))
        addAll(t(RefTable.FRICTION, Dim.NONE, "rubber+concrete" to 0.8, "steel+steel" to 0.57, "aluminium+steel" to 0.47, "copper+steel" to 0.36,
            "glass+glass" to 0.4, "wood+wood" to 0.3, "ice+ice" to 0.03, "teflon+teflon" to 0.04, note = RefNote.KINETIC))
        addAll(t(RefTable.SOUND_SPEED, V,
            "air" to 343.0, "helium" to 1007.0, "water" to 1482.0, "seawater" to 1522.0, "ethanol" to 1162.0, "aluminium" to 6420.0,
            "steel" to 5960.0, "iron" to 5120.0, "copper" to 4760.0, "glass" to 5640.0, "concrete" to 3200.0))
        addAll(t(RefTable.GRAVITY, G,
            "planet_earth" to 9.80665, "planet_moon" to 1.62, "planet_mercury" to 3.70, "planet_venus" to 8.87, "planet_mars" to 3.71,
            "planet_jupiter" to 24.79, "planet_saturn" to 10.44, "planet_uranus" to 8.69, "planet_neptune" to 11.15, "planet_sun" to 274.0))
    }

    val byId: Map<String, RefValue> = all.associateBy { it.id }

    /** Every language-neutral item key (materials, planets, constants) that needs a display name. */
    val itemKeys: Set<String> get() = all.filter { it.table != RefTable.CONSTANTS }.flatMap { it.item.split('+') }.toSet()

    /**
     * Values that can be inserted into the input of formula variable [symbol] of quantity [q]: rows with
     * the same physical dimension. Dimensionless inputs only match by meaning (μ → friction
     * coefficients, n in optics → refractive indices), and angles never match.
     */
    fun forVariable(symbol: String, q: Quantity, topic: Topic? = null): List<RefValue> {
        if (q == Quantity.ANGLE || q == Quantity.SOUND_LEVEL || q == Quantity.MONEY || q == Quantity.RATE) return emptyList()
        if (q.dim == Dim.NONE) return when {
            symbol.startsWith("mu") -> table(RefTable.FRICTION)
            topic == Topic.OPTICS && (symbol == "n" || symbol.matches(Regex("n_?[0-9a-z]?"))) -> table(RefTable.REFRACTIVE_INDEX)
            else -> emptyList()
        }
        return all.filter { it.dim == q.dim }
    }

    /** The rows of one table, e.g. for the reference-tables screen. */
    fun table(t: RefTable): List<RefValue> = all.filter { it.table == t }
}

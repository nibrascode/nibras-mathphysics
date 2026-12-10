package com.nibrascode.mathphysics.engine.physics

import kotlin.math.abs

/** Grouping used by the physical-constants screen (follows the NIST "frequently used constants" groups). */
enum class ConstCategory { UNIVERSAL, ELECTROMAGNETIC, ATOMIC_NUCLEAR, PHYSICO_CHEMICAL, ADOPTED }

/**
 * Metadata for one row of [RefTable.CONSTANTS]. The value itself lives in [PhysConstants] / [ReferenceData] (single
 * source); this adds what a constants table needs: the NIST quantity name, the standard uncertainty and the unit.
 *
 * @property nistName exact quantity name in the CODATA 2022 listing, or null for values that are not CODATA constants
 * @property uncertainty absolute standard uncertainty in SI units; null = exact (by the 2019 SI definitions or by convention)
 */
data class ConstantInfo(val symbol: String, val nistName: String?, val uncertainty: Double?, val unit: String, val category: ConstCategory, val derived: Boolean = false) {
    /** The table stores magnitudes (all reference values are positive); NIST lists these with a minus sign. */
    val nistNegative: Boolean get() = symbol == "e_me"
}

data class PhysicalConstant(val ref: RefValue, val info: ConstantInfo) {
    val value get() = ref.valueSI
    val exact get() = info.uncertainty == null
    /** Relative standard uncertainty u/|value|, 0 for exact constants. */
    val relativeUncertainty: Double get() = info.uncertainty?.let { it / abs(ref.valueSI) } ?: 0.0
    val display: String get() = ref.display ?: info.symbol
}

/**
 * Physical constants table. Source: CODATA 2022 recommended values, NIST
 * (https://physics.nist.gov/cuu/Constants/Table/allascii.txt, "2022 CODATA adjustment", published May 2024).
 * Values and uncertainties are checked against that file in ConstantsCatalogTest.
 */
object ConstantsCatalog {
    private val U = ConstCategory.UNIVERSAL; private val EM = ConstCategory.ELECTROMAGNETIC; private val AN = ConstCategory.ATOMIC_NUCLEAR
    private val PC = ConstCategory.PHYSICO_CHEMICAL; private val AD = ConstCategory.ADOPTED
    private fun c(sym: String, nist: String?, u: Double?, unit: String, cat: ConstCategory, derived: Boolean = false) = ConstantInfo(sym, nist, u, unit, cat, derived)

    val infos: List<ConstantInfo> = listOf(
        c("c_0", "speed of light in vacuum", null, "m s⁻¹", U),
        c("G_N", "Newtonian constant of gravitation", 0.00015e-11, "m³ kg⁻¹ s⁻²", U),
        c("h_P", "Planck constant", null, "J s", U),
        c("hbar", "reduced Planck constant", null, "J s", U),
        c("eps_0", "vacuum electric permittivity", 0.0000000014e-12, "F m⁻¹", U),
        c("mu_0", "vacuum mag. permeability", 0.00000000020e-6, "N A⁻²", U),
        c("Z_0", "characteristic impedance of vacuum", 0.000000059, "Ω", U),
        c("q_e", "elementary charge", null, "C", EM),
        c("k_e", null, 0.0000000014e9, "N m² C⁻²", EM, derived = true),
        c("Phi_0", "mag. flux quantum", null, "Wb", EM),
        c("K_J", "Josephson constant", null, "Hz V⁻¹", EM),
        c("R_K", "von Klitzing constant", null, "Ω", EM),
        c("G_0", "conductance quantum", null, "S", EM),
        c("mu_B", "Bohr magneton", 0.0000000029e-24, "J T⁻¹", EM),
        c("mu_N", "nuclear magneton", 0.0000000016e-27, "J T⁻¹", EM),
        c("alpha_fs", "fine-structure constant", 0.0000000011e-3, "", AN),
        c("R_inf", "Rydberg constant", 0.000012, "m⁻¹", AN),
        c("E_R", "Rydberg constant times hc in J", 0.0000000000024e-18, "J", AN),
        c("a_0", "Bohr radius", 0.00000000082e-11, "m", AN),
        c("E_h", "Hartree energy", 0.0000000000048e-18, "J", AN),
        c("m_e", "electron mass", 0.0000000028e-31, "kg", AN),
        c("m_p", "proton mass", 0.00000000052e-27, "kg", AN),
        c("m_n", "neutron mass", 0.00000000085e-27, "kg", AN),
        c("m_mu", "muon mass", 0.000000042e-28, "kg", AN),
        c("m_tau", "tau mass", 0.00021e-27, "kg", AN),
        c("m_d", "deuteron mass", 0.0000000010e-27, "kg", AN),
        c("m_alpha", "alpha particle mass", 0.0000000021e-27, "kg", AN),
        c("mp_me", "proton-electron mass ratio", 0.000000032, "", AN),
        c("e_me", "electron charge to mass quotient", 0.00000000055e11, "C kg⁻¹", AN),
        c("lambda_C", "Compton wavelength", 0.00000000076e-12, "m", AN),
        c("r_e", "classical electron radius", 0.0000000013e-15, "m", AN),
        c("sigma_e", "Thomson cross section", 0.0000000062e-29, "m²", AN),
        c("N_A", "Avogadro constant", null, "mol⁻¹", PC),
        c("k_B", "Boltzmann constant", null, "J K⁻¹", PC),
        c("R_gas", "molar gas constant", null, "J mol⁻¹ K⁻¹", PC),
        c("F_far", "Faraday constant", null, "C mol⁻¹", PC),
        c("m_u", "atomic mass constant", 0.00000000052e-27, "kg", PC),
        c("M_u", "molar mass constant", 0.00000000031e-3, "kg mol⁻¹", PC),
        c("sigma_SB", "Stefan-Boltzmann constant", null, "W m⁻² K⁻⁴", PC),
        c("b_W", "Wien wavelength displacement law constant", null, "m K", PC),
        c("c_1", "first radiation constant", null, "W m²", PC),
        c("c_2", "second radiation constant", null, "m K", PC),
        c("V_m", "molar volume of ideal gas (273.15 K, 101.325 kPa)", null, "m³ mol⁻¹", PC),
        c("n_0", "Loschmidt constant (273.15 K, 101.325 kPa)", null, "m⁻³", PC),
        c("eV", "electron volt", null, "J", PC),
        c("g_n", "standard acceleration of gravity", null, "m s⁻²", AD),
        c("atm", "standard atmosphere", null, "Pa", AD),
        c("T_ref", null, null, "K", AD),
        c("v_s0", null, null, "m s⁻¹", AD),
        c("I_0", null, null, "W m⁻²", AD),
    )

    private val bySymbol = infos.associateBy { it.symbol }

    /** Every constant of the reference table with its metadata, in table order. */
    val all: List<PhysicalConstant> by lazy {
        ReferenceData.table(RefTable.CONSTANTS).map { r -> PhysicalConstant(r, bySymbol[r.item] ?: error("no ConstantInfo for ${r.item}")) }
    }

    fun bySymbol(symbol: String): PhysicalConstant? = all.firstOrNull { it.info.symbol == symbol }

    /** Case-insensitive search in the localised [name], the symbol, the NIST name and the unit. */
    fun search(query: String, category: ConstCategory? = null, name: (PhysicalConstant) -> String): List<PhysicalConstant> {
        val q = query.trim().lowercase()
        return all.filter { k ->
            (category == null || k.info.category == category) && (q.isEmpty() || name(k).lowercase().contains(q) || k.display.lowercase() == q ||
                k.display.lowercase().startsWith(q) || k.info.symbol.lowercase().contains(q) || k.info.nistName?.lowercase()?.contains(q) == true)
        }
    }
}

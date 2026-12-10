package com.nibrascode.mathphysics.engine.units

import com.nibrascode.mathphysics.engine.core.ErrorCode
import com.nibrascode.mathphysics.engine.core.MathException
import com.nibrascode.mathphysics.engine.core.Rational
import java.math.BigDecimal
import java.math.MathContext

/** Physical dimension as rational exponents of the SI base quantities (+ information for data units). */
data class Dim(val e: List<Rational>) {
    init { require(e.size == N) }
    companion object {
        const val N = 8
        val NAMES = listOf("L", "M", "T", "I", "Θ", "N", "J", "bit")
        val NONE = Dim(List(N) { Rational.ZERO })
        fun of(L: Int = 0, M: Int = 0, T: Int = 0, I: Int = 0, K: Int = 0, mol: Int = 0, cd: Int = 0, bit: Int = 0) =
            Dim(listOf(L, M, T, I, K, mol, cd, bit).map { Rational.of(it.toLong()) })
    }
    operator fun times(o: Dim) = Dim(e.indices.map { e[it] + o.e[it] })
    operator fun div(o: Dim) = Dim(e.indices.map { e[it] - o.e[it] })
    fun pow(r: Rational) = Dim(e.map { it * r })
    val isNone get() = e.all { it.isZero }
    override fun toString(): String = if (isNone) "1" else e.indices.filter { !e[it].isZero }.joinToString("·") { NAMES[it] + if (e[it].isOne) "" else "^" + e[it] }
}

/** A unit: value_SI = value · factor + offset. Factors are exact decimal strings for high precision. */
data class UnitDef(val id: String, val symbol: String, val dim: Dim, val factorText: String, val offsetText: String = "0") {
    val factor: BigDecimal = evalFactor(factorText)
    val offset: BigDecimal = evalFactor(offsetText)
    val factorD = factor.toDouble()
    val offsetD = offset.toDouble()
    fun toSI(v: Double) = v * factorD + offsetD
    fun fromSI(v: Double) = (v - offsetD) / factorD
    fun toSI(v: BigDecimal): BigDecimal = v.multiply(factor, MC).add(offset, MC)
    fun fromSI(v: BigDecimal): BigDecimal = v.subtract(offset, MC).divide(factor, MC)
    /** True when the SI factor is an exact terminating decimal by definition (not rounded π or a measured value). */
    val exact: Boolean get() = id !in INEXACT && exactFactor(factorText) != null && exactFactor(offsetText) != null

    companion object {
        val MC = MathContext(34)
        /** Units whose SI factor involves π or a measurement, so the stored decimal is rounded. */
        val INEXACT = setOf("deg", "grad", "arcmin", "arcsec", "rev", "pc", "u", "degs", "rpm", "rps", "degs2", "rpm_f", "c_frac", "ly_au")
        /** The factor with unlimited precision, or null when a division does not terminate. */
        fun exactFactor(t: String): BigDecimal? = runCatching {
            var result = BigDecimal.ONE; var op = '*'
            for (tok in Regex("[*/]|[^*/]+").findAll(t.replace(" ", "")).map { it.value }) {
                if (tok == "*" || tok == "/") { op = tok[0]; continue }
                val v = BigDecimal(tok)
                result = if (op == '*') result.multiply(v) else result.divide(v)
            }
            result
        }.getOrNull()
        /** Factors may be written as products/quotients such as "0.3048*0.3048" or "1/3600". */
        fun evalFactor(t: String): BigDecimal {
            var result = BigDecimal.ONE
            var op = '*'
            val tokens = Regex("[*/]|[^*/]+").findAll(t.replace(" ", "")).map { it.value }.toList()
            for (tok in tokens) {
                if (tok == "*" || tok == "/") { op = tok[0]; continue }
                val v = BigDecimal(tok)
                result = if (op == '*') result.multiply(v, MC) else result.divide(v, MC)
            }
            return result
        }
    }
}

enum class Quantity(val dim: Dim, val unitIds: List<String>) {
    DIMENSIONLESS(Dim.NONE, listOf("one", "percent")),
    LENGTH(Dim.of(L = 1), listOf("m", "km", "cm", "mm", "um", "nm", "pm", "angstrom", "mi", "yd", "ft", "in", "nmi", "au", "ly", "pc")),
    AREA(Dim.of(L = 2), listOf("m2", "km2", "cm2", "mm2", "ha", "are", "acre", "mi2", "yd2", "ft2", "in2")),
    VOLUME(Dim.of(L = 3), listOf("m3", "L", "mL", "cm3", "dm3", "mm3", "galUS", "galUK", "qtUS", "ptUS", "cupUS", "flozUS", "ft3", "in3")),
    MASS(Dim.of(M = 1), listOf("kg", "g", "mg", "ug", "t", "lb", "oz", "st", "ton_us", "u")),
    TIME(Dim.of(T = 1), listOf("s", "ms", "us", "ns", "min", "h", "d", "wk", "yr")),
    SPEED(Dim.of(L = 1, T = -1), listOf("mps", "kmh", "mph", "kn", "fps", "cps", "c_frac")),
    ACCELERATION(Dim.of(L = 1, T = -2), listOf("mps2", "g0", "fps2", "gal_acc", "kmhs")),
    FORCE(Dim.of(L = 1, M = 1, T = -2), listOf("N", "kN", "MN", "mN", "dyn", "lbf", "kgf")),
    ENERGY(Dim.of(L = 2, M = 1, T = -2), listOf("J", "kJ", "MJ", "GJ", "mJ", "cal", "kcal", "Wh", "kWh", "eV", "keV", "MeV", "GeV", "BTU", "erg", "ftlbf")),
    POWER(Dim.of(L = 2, M = 1, T = -3), listOf("W", "mW", "kW", "MW", "GW", "hp", "PS", "BTUh", "ergs")),
    PRESSURE(Dim.of(L = -1, M = 1, T = -2), listOf("Pa", "hPa", "kPa", "MPa", "GPa", "bar", "mbar", "atm", "mmHg", "torr", "psi", "inHg")),
    TEMPERATURE(Dim.of(K = 1), listOf("K", "degC", "degF", "degR")),
    TEMPERATURE_DIFF(Dim.of(K = 1), listOf("dK", "ddegC", "ddegF")),
    FREQUENCY(Dim.of(T = -1), listOf("Hz", "kHz", "MHz", "GHz", "THz", "rpm_f", "per_min")),
    CURRENT(Dim.of(I = 1), listOf("A", "mA", "uA", "nA", "kA")),
    VOLTAGE(Dim.of(L = 2, M = 1, T = -3, I = -1), listOf("V", "mV", "uV", "kV", "MV")),
    RESISTANCE(Dim.of(L = 2, M = 1, T = -3, I = -2), listOf("ohm", "mohm", "kohm", "Mohm")),
    DENSITY(Dim.of(L = -3, M = 1), listOf("kgm3", "gcm3", "gL", "gmL", "lbft3", "lbin3")),
    DATA(Dim.of(bit = 1), listOf("bit", "B", "kbit", "Mbit", "Gbit", "kB", "MB", "GB", "TB", "PB", "KiB", "MiB", "GiB", "TiB")),
    ANGLE(Dim.NONE, listOf("rad", "deg", "grad", "arcmin", "arcsec", "rev")),
    CHARGE(Dim.of(T = 1, I = 1), listOf("C", "mC", "uC", "nC", "pC", "Ah", "mAh", "e_charge")),
    CAPACITANCE(Dim.of(L = -2, M = -1, T = 4, I = 2), listOf("F", "mF", "uF", "nF", "pF")),
    INDUCTANCE(Dim.of(L = 2, M = 1, T = -2, I = -2), listOf("H", "mH", "uH")),
    MAGNETIC_FIELD(Dim.of(M = 1, T = -2, I = -1), listOf("T", "mT", "uT", "gauss")),
    MAGNETIC_FLUX(Dim.of(L = 2, M = 1, T = -2, I = -1), listOf("Wb", "mWb", "Mx")),
    ELECTRIC_FIELD(Dim.of(L = 1, M = 1, T = -3, I = -1), listOf("Vm", "kVm", "NC")),
    MOMENTUM(Dim.of(L = 1, M = 1, T = -1), listOf("kgms", "Ns", "gcms")),
    ANGULAR_VELOCITY(Dim.of(T = -1), listOf("rads", "degs", "rpm", "rps")),
    ANGULAR_ACCELERATION(Dim.of(T = -2), listOf("rads2", "degs2")),
    TORQUE(Dim.of(L = 2, M = 1, T = -2), listOf("Nm", "kNm", "lbfft")),
    MOMENT_OF_INERTIA(Dim.of(L = 2, M = 1), listOf("kgm2", "gcm2")),
    ANGULAR_MOMENTUM(Dim.of(L = 2, M = 1, T = -1), listOf("kgm2s", "Js")),
    SPRING_CONSTANT(Dim.of(M = 1, T = -2), listOf("Nm_k", "kNm_k", "Ncm")),
    SPECIFIC_HEAT(Dim.of(L = 2, T = -2, K = -1), listOf("JkgK", "kJkgK", "calgC")),
    LATENT_HEAT(Dim.of(L = 2, T = -2), listOf("Jkg", "kJkg", "MJkg")),
    AMOUNT(Dim.of(mol = 1), listOf("mol", "mmol", "kmol")),
    MOLAR_MASS(Dim.of(M = 1, mol = -1), listOf("kgmol", "gmol")),
    INTENSITY(Dim.of(M = 1, T = -3), listOf("Wm2", "mWm2", "Wcm2")),
    SOUND_LEVEL(Dim.NONE, listOf("dB")),
    ACTIVITY(Dim.of(T = -1), listOf("Bq", "kBq", "MBq", "Ci", "mCi")),
    DECAY_CONSTANT(Dim.of(T = -1), listOf("per_s", "per_min", "per_h", "per_d", "per_yr")),
    THERMAL_EXPANSION(Dim.of(K = -1), listOf("perK")),
    THERMAL_CONDUCTIVITY(Dim.of(L = 1, M = 1, T = -3, K = -1), listOf("WmK")),
    HEAT_FLOW(Dim.of(L = 2, M = 1, T = -3), listOf("W", "kW")),
    OPTICAL_POWER(Dim.of(L = -1), listOf("dpt")),
    LINEAR_DENSITY(Dim.of(L = -1, M = 1), listOf("kgm", "gm")),
    RESISTIVITY(Dim.of(L = 3, M = 1, T = -3, I = -2), listOf("ohmm", "ohmcm", "ohmmm2m")),
    FLOW_RATE(Dim.of(L = 3, T = -1), listOf("m3s", "Ls", "Lmin")),
    PER_LENGTH(Dim.of(L = -1), listOf("perm", "percm")),
    ENERGY_DENSITY(Dim.of(L = -1, M = 1, T = -2), listOf("Jm3")),
    MONEY(Dim.NONE, listOf("money")),
    RATE(Dim.NONE, listOf("percent", "one"));

    val siUnit: UnitDef get() = Units.get(unitIds.first())
    val units: List<UnitDef> get() = unitIds.map { Units.get(it) }
}

object Units {
    private val all = LinkedHashMap<String, UnitDef>()
    private fun u(id: String, symbol: String, dim: Dim, factor: String, offset: String = "0") { all[id] = UnitDef(id, symbol, dim, factor, offset) }

    fun get(id: String): UnitDef = all[id] ?: throw MathException(ErrorCode.INVALID_INPUT, "unit $id")
    fun find(id: String): UnitDef? = all[id]
    val allUnits: Collection<UnitDef> get() = all.values

    init {
        val one = Dim.NONE
        u("one", "", one, "1"); u("percent", "%", one, "0.01"); u("money", "", one, "1")
        val L = Dim.of(L = 1)
        u("m", "m", L, "1"); u("km", "km", L, "1000"); u("cm", "cm", L, "0.01"); u("mm", "mm", L, "0.001"); u("um", "µm", L, "1e-6")
        u("nm", "nm", L, "1e-9"); u("pm", "pm", L, "1e-12"); u("angstrom", "Å", L, "1e-10"); u("mi", "mi", L, "1609.344"); u("yd", "yd", L, "0.9144")
        u("ft", "ft", L, "0.3048"); u("in", "in", L, "0.0254"); u("nmi", "nmi", L, "1852"); u("au", "au", L, "149597870700")
        u("ly", "ly", L, "9460730472580800"); u("pc", "pc", L, "30856775814913673")
        val A = Dim.of(L = 2)
        u("m2", "m²", A, "1"); u("km2", "km²", A, "1e6"); u("cm2", "cm²", A, "1e-4"); u("mm2", "mm²", A, "1e-6"); u("ha", "ha", A, "1e4")
        u("are", "a", A, "100"); u("acre", "ac", A, "4046.8564224"); u("mi2", "mi²", A, "2589988.110336"); u("yd2", "yd²", A, "0.83612736")
        u("ft2", "ft²", A, "0.09290304"); u("in2", "in²", A, "0.00064516")
        val V = Dim.of(L = 3)
        u("m3", "m³", V, "1"); u("L", "L", V, "0.001"); u("mL", "mL", V, "1e-6"); u("cm3", "cm³", V, "1e-6"); u("dm3", "dm³", V, "0.001"); u("mm3", "mm³", V, "1e-9")
        u("galUS", "gal (US)", V, "0.003785411784"); u("galUK", "gal (UK)", V, "0.00454609"); u("qtUS", "qt (US)", V, "0.000946352946")
        u("ptUS", "pt (US)", V, "0.000473176473"); u("cupUS", "cup (US)", V, "0.0002365882365"); u("flozUS", "fl oz (US)", V, "0.0000295735295625")
        u("ft3", "ft³", V, "0.028316846592"); u("in3", "in³", V, "0.000016387064")
        val M = Dim.of(M = 1)
        u("kg", "kg", M, "1"); u("g", "g", M, "0.001"); u("mg", "mg", M, "1e-6"); u("ug", "µg", M, "1e-9"); u("t", "t", M, "1000")
        u("lb", "lb", M, "0.45359237"); u("oz", "oz", M, "0.028349523125"); u("st", "st", M, "6.35029318"); u("ton_us", "ton (US)", M, "907.18474")
        u("u", "u", M, "1.66053906892e-27")
        val T = Dim.of(T = 1)
        u("s", "s", T, "1"); u("ms", "ms", T, "0.001"); u("us", "µs", T, "1e-6"); u("ns", "ns", T, "1e-9"); u("min", "min", T, "60")
        u("h", "h", T, "3600"); u("d", "d", T, "86400"); u("wk", "wk", T, "604800"); u("yr", "yr", T, "31557600")
        val v = Dim.of(L = 1, T = -1)
        u("mps", "m/s", v, "1"); u("kmh", "km/h", v, "1000/3600"); u("mph", "mph", v, "0.44704"); u("kn", "kn", v, "1852/3600")
        u("fps", "ft/s", v, "0.3048"); u("cps", "cm/s", v, "0.01"); u("c_frac", "c", v, "299792458")
        val a = Dim.of(L = 1, T = -2)
        u("mps2", "m/s²", a, "1"); u("g0", "g₀", a, "9.80665"); u("fps2", "ft/s²", a, "0.3048"); u("gal_acc", "Gal", a, "0.01"); u("kmhs", "km/h/s", a, "1000/3600")
        val F = Dim.of(L = 1, M = 1, T = -2)
        u("N", "N", F, "1"); u("kN", "kN", F, "1000"); u("MN", "MN", F, "1e6"); u("mN", "mN", F, "0.001"); u("dyn", "dyn", F, "1e-5")
        u("lbf", "lbf", F, "4.4482216152605"); u("kgf", "kgf", F, "9.80665")
        val E = Dim.of(L = 2, M = 1, T = -2)
        u("J", "J", E, "1"); u("kJ", "kJ", E, "1000"); u("MJ", "MJ", E, "1e6"); u("GJ", "GJ", E, "1e9"); u("mJ", "mJ", E, "0.001")
        u("cal", "cal", E, "4.184"); u("kcal", "kcal", E, "4184"); u("Wh", "Wh", E, "3600"); u("kWh", "kWh", E, "3.6e6")
        u("eV", "eV", E, "1.602176634e-19"); u("keV", "keV", E, "1.602176634e-16"); u("MeV", "MeV", E, "1.602176634e-13"); u("GeV", "GeV", E, "1.602176634e-10")
        u("BTU", "BTU", E, "1055.05585262"); u("erg", "erg", E, "1e-7"); u("ftlbf", "ft·lbf", E, "1.3558179483314004")
        u("Nm", "N·m", E, "1"); u("kNm", "kN·m", E, "1000"); u("lbfft", "lbf·ft", E, "1.3558179483314004")
        val P = Dim.of(L = 2, M = 1, T = -3)
        u("W", "W", P, "1"); u("mW", "mW", P, "0.001"); u("kW", "kW", P, "1000"); u("MW", "MW", P, "1e6"); u("GW", "GW", P, "1e9")
        u("hp", "hp", P, "745.69987158227022"); u("PS", "PS", P, "735.49875"); u("BTUh", "BTU/h", P, "1055.05585262/3600"); u("ergs", "erg/s", P, "1e-7")
        val pr = Dim.of(L = -1, M = 1, T = -2)
        u("Pa", "Pa", pr, "1"); u("hPa", "hPa", pr, "100"); u("kPa", "kPa", pr, "1000"); u("MPa", "MPa", pr, "1e6"); u("GPa", "GPa", pr, "1e9")
        u("bar", "bar", pr, "1e5"); u("mbar", "mbar", pr, "100"); u("atm", "atm", pr, "101325"); u("mmHg", "mmHg", pr, "133.322387415")
        u("torr", "Torr", pr, "101325/760"); u("psi", "psi", pr, "4.4482216152605/0.00064516"); u("inHg", "inHg", pr, "13595.1*9.80665*0.0254")
        u("Jm3", "J/m³", pr, "1")
        val K = Dim.of(K = 1)
        u("K", "K", K, "1"); u("degC", "°C", K, "1", "273.15"); u("degF", "°F", K, "5/9", "459.67*5/9"); u("degR", "°R", K, "5/9")
        u("dK", "K", K, "1"); u("ddegC", "°C", K, "1"); u("ddegF", "°F", K, "5/9")
        val f = Dim.of(T = -1)
        u("Hz", "Hz", f, "1"); u("kHz", "kHz", f, "1000"); u("MHz", "MHz", f, "1e6"); u("GHz", "GHz", f, "1e9"); u("THz", "THz", f, "1e12")
        u("rpm_f", "rpm", f, "1/60"); u("per_min", "1/min", f, "1/60"); u("per_s", "1/s", f, "1"); u("per_h", "1/h", f, "1/3600")
        u("per_d", "1/d", f, "1/86400"); u("per_yr", "1/yr", f, "1/31557600")
        u("Bq", "Bq", f, "1"); u("kBq", "kBq", f, "1000"); u("MBq", "MBq", f, "1e6"); u("Ci", "Ci", f, "3.7e10"); u("mCi", "mCi", f, "3.7e7")
        u("rads", "rad/s", f, "1"); u("degs", "°/s", f, "0.017453292519943295769236907684886"); u("rpm", "rpm", f, "0.10471975511965977461542144610932")
        u("rps", "rev/s", f, "6.2831853071795864769252867665590")
        val f2 = Dim.of(T = -2)
        u("rads2", "rad/s²", f2, "1"); u("degs2", "°/s²", f2, "0.017453292519943295769236907684886")
        val I = Dim.of(I = 1)
        u("A", "A", I, "1"); u("mA", "mA", I, "0.001"); u("uA", "µA", I, "1e-6"); u("nA", "nA", I, "1e-9"); u("kA", "kA", I, "1000")
        val U = Dim.of(L = 2, M = 1, T = -3, I = -1)
        u("V", "V", U, "1"); u("mV", "mV", U, "0.001"); u("uV", "µV", U, "1e-6"); u("kV", "kV", U, "1000"); u("MV", "MV", U, "1e6")
        val R = Dim.of(L = 2, M = 1, T = -3, I = -2)
        u("ohm", "Ω", R, "1"); u("mohm", "mΩ", R, "0.001"); u("kohm", "kΩ", R, "1000"); u("Mohm", "MΩ", R, "1e6")
        val rho = Dim.of(L = -3, M = 1)
        u("kgm3", "kg/m³", rho, "1"); u("gcm3", "g/cm³", rho, "1000"); u("gL", "g/L", rho, "1"); u("gmL", "g/mL", rho, "1000")
        u("lbft3", "lb/ft³", rho, "0.45359237/0.028316846592"); u("lbin3", "lb/in³", rho, "0.45359237/0.000016387064")
        val bit = Dim.of(bit = 1)
        u("bit", "bit", bit, "1"); u("B", "B", bit, "8"); u("kbit", "kbit", bit, "1000"); u("Mbit", "Mbit", bit, "1e6"); u("Gbit", "Gbit", bit, "1e9")
        u("kB", "kB", bit, "8000"); u("MB", "MB", bit, "8e6"); u("GB", "GB", bit, "8e9"); u("TB", "TB", bit, "8e12"); u("PB", "PB", bit, "8e15")
        u("KiB", "KiB", bit, "8192"); u("MiB", "MiB", bit, "8388608"); u("GiB", "GiB", bit, "8589934592"); u("TiB", "TiB", bit, "8796093022208")
        u("rad", "rad", one, "1"); u("deg", "°", one, "0.017453292519943295769236907684886"); u("grad", "gon", one, "0.015707963267948966192313216916398")
        u("arcmin", "′", one, "0.00029088820866572159615394846141477"); u("arcsec", "″", one, "0.0000048481368110953599358991410235795")
        u("rev", "rev", one, "6.2831853071795864769252867665590")
        val Q = Dim.of(T = 1, I = 1)
        u("C", "C", Q, "1"); u("mC", "mC", Q, "0.001"); u("uC", "µC", Q, "1e-6"); u("nC", "nC", Q, "1e-9"); u("pC", "pC", Q, "1e-12")
        u("Ah", "Ah", Q, "3600"); u("mAh", "mAh", Q, "3.6"); u("e_charge", "e", Q, "1.602176634e-19")
        val C = Dim.of(L = -2, M = -1, T = 4, I = 2)
        u("F", "F", C, "1"); u("mF", "mF", C, "0.001"); u("uF", "µF", C, "1e-6"); u("nF", "nF", C, "1e-9"); u("pF", "pF", C, "1e-12")
        val H = Dim.of(L = 2, M = 1, T = -2, I = -2)
        u("H", "H", H, "1"); u("mH", "mH", H, "0.001"); u("uH", "µH", H, "1e-6")
        val B = Dim.of(M = 1, T = -2, I = -1)
        u("T", "T", B, "1"); u("mT", "mT", B, "0.001"); u("uT", "µT", B, "1e-6"); u("gauss", "G", B, "1e-4")
        val phi = Dim.of(L = 2, M = 1, T = -2, I = -1)
        u("Wb", "Wb", phi, "1"); u("mWb", "mWb", phi, "0.001"); u("Mx", "Mx", phi, "1e-8")
        val Ef = Dim.of(L = 1, M = 1, T = -3, I = -1)
        u("Vm", "V/m", Ef, "1"); u("kVm", "kV/m", Ef, "1000"); u("NC", "N/C", Ef, "1")
        val p = Dim.of(L = 1, M = 1, T = -1)
        u("kgms", "kg·m/s", p, "1"); u("Ns", "N·s", p, "1"); u("gcms", "g·cm/s", p, "1e-5")
        u("kgm2", "kg·m²", Dim.of(L = 2, M = 1), "1"); u("gcm2", "g·cm²", Dim.of(L = 2, M = 1), "1e-7")
        u("kgm2s", "kg·m²/s", Dim.of(L = 2, M = 1, T = -1), "1"); u("Js", "J·s", Dim.of(L = 2, M = 1, T = -1), "1")
        val k = Dim.of(M = 1, T = -2)
        u("Nm_k", "N/m", k, "1"); u("kNm_k", "kN/m", k, "1000"); u("Ncm", "N/cm", k, "100")
        val c = Dim.of(L = 2, T = -2, K = -1)
        u("JkgK", "J/(kg·K)", c, "1"); u("kJkgK", "kJ/(kg·K)", c, "1000"); u("calgC", "cal/(g·°C)", c, "4184")
        val lh = Dim.of(L = 2, T = -2)
        u("Jkg", "J/kg", lh, "1"); u("kJkg", "kJ/kg", lh, "1000"); u("MJkg", "MJ/kg", lh, "1e6")
        val n = Dim.of(mol = 1)
        u("mol", "mol", n, "1"); u("mmol", "mmol", n, "0.001"); u("kmol", "kmol", n, "1000")
        u("kgmol", "kg/mol", Dim.of(M = 1, mol = -1), "1"); u("gmol", "g/mol", Dim.of(M = 1, mol = -1), "0.001")
        val inten = Dim.of(M = 1, T = -3)
        u("Wm2", "W/m²", inten, "1"); u("mWm2", "mW/m²", inten, "0.001"); u("Wcm2", "W/cm²", inten, "1e4")
        u("dB", "dB", one, "1")
        u("perK", "1/K", Dim.of(K = -1), "1")
        u("WmK", "W/(m·K)", Dim.of(L = 1, M = 1, T = -3, K = -1), "1")
        u("dpt", "dpt", Dim.of(L = -1), "1"); u("perm", "1/m", Dim.of(L = -1), "1"); u("percm", "1/cm", Dim.of(L = -1), "100")
        u("kgm", "kg/m", Dim.of(L = -1, M = 1), "1"); u("gm", "g/m", Dim.of(L = -1, M = 1), "0.001")
        val rr = Dim.of(L = 3, M = 1, T = -3, I = -2)
        u("ohmm", "Ω·m", rr, "1"); u("ohmcm", "Ω·cm", rr, "0.01"); u("ohmmm2m", "Ω·mm²/m", rr, "1e-6")
        val fr = Dim.of(L = 3, T = -1)
        u("m3s", "m³/s", fr, "1"); u("Ls", "L/s", fr, "0.001"); u("Lmin", "L/min", fr, "0.001/60")
    }

    /**
     * How many [to] in one [from] for linear units (no offset), exact when both factors are exact and the
     * quotient terminates; null for affine scales such as °C → °F.
     */
    data class Factor(val value: BigDecimal, val exact: Boolean)
    fun factor(from: UnitDef, to: UnitDef): Factor? {
        if (from.dim != to.dim || from.offset.signum() != 0 || to.offset.signum() != 0) return null
        if (from.exact && to.exact) {
            val a = UnitDef.exactFactor(from.factorText)!!; val b = UnitDef.exactFactor(to.factorText)!!
            runCatching { a.divide(b) }.getOrNull()?.let { return Factor(it.stripTrailingZeros(), true) }
        }
        return Factor(from.factor.divide(to.factor, UnitDef.MC), false)
    }

    /** Converts a value between two units of the same dimension with 34-digit precision. */
    fun convert(value: BigDecimal, from: UnitDef, to: UnitDef): BigDecimal {
        if (from.dim != to.dim) throw MathException(ErrorCode.DIMENSION_MISMATCH)
        return to.fromSI(from.toSI(value))
    }
}

/** Converter categories shown in the unit converter (all 18 required categories plus extras). */
enum class ConverterCategory(val quantity: Quantity) {
    LENGTH(Quantity.LENGTH), AREA(Quantity.AREA), VOLUME(Quantity.VOLUME), MASS(Quantity.MASS), TIME(Quantity.TIME),
    SPEED(Quantity.SPEED), ACCELERATION(Quantity.ACCELERATION), FORCE(Quantity.FORCE), ENERGY(Quantity.ENERGY),
    POWER(Quantity.POWER), PRESSURE(Quantity.PRESSURE), TEMPERATURE(Quantity.TEMPERATURE), FREQUENCY(Quantity.FREQUENCY),
    CURRENT(Quantity.CURRENT), VOLTAGE(Quantity.VOLTAGE), RESISTANCE(Quantity.RESISTANCE), DENSITY(Quantity.DENSITY),
    DATA(Quantity.DATA), ANGLE(Quantity.ANGLE), CHARGE(Quantity.CHARGE), CAPACITANCE(Quantity.CAPACITANCE),
    MAGNETIC_FIELD(Quantity.MAGNETIC_FIELD), TORQUE(Quantity.TORQUE), ANGULAR_VELOCITY(Quantity.ANGULAR_VELOCITY)
}

package com.nibrascode.mathphysics.engine.physics

import com.nibrascode.mathphysics.engine.units.Dim
import com.nibrascode.mathphysics.engine.units.Quantity
import com.nibrascode.mathphysics.engine.units.Quantity.*

enum class Module { MECHANICS, ELECTROMAGNETISM, THERMODYNAMICS, WAVES_OPTICS, MODERN, MATHEMATICS }

enum class Topic(val module: Module) {
    KINEMATICS(Module.MECHANICS), DYNAMICS(Module.MECHANICS), FRICTION(Module.MECHANICS), WORK_ENERGY(Module.MECHANICS),
    MOMENTUM(Module.MECHANICS), CIRCULAR(Module.MECHANICS), GRAVITATION(Module.MECHANICS), PROJECTILE(Module.MECHANICS),
    ROTATION(Module.MECHANICS), OSCILLATIONS(Module.MECHANICS), FLUIDS(Module.MECHANICS),
    CIRCUITS(Module.ELECTROMAGNETISM), ELECTROSTATICS(Module.ELECTROMAGNETISM), CAPACITANCE(Module.ELECTROMAGNETISM),
    MAGNETISM(Module.ELECTROMAGNETISM), INDUCTION(Module.ELECTROMAGNETISM),
    HEAT(Module.THERMODYNAMICS), GAS_LAWS(Module.THERMODYNAMICS), THERMO_LAWS(Module.THERMODYNAMICS),
    WAVES(Module.WAVES_OPTICS), SOUND(Module.WAVES_OPTICS), OPTICS(Module.WAVES_OPTICS),
    RELATIVITY(Module.MODERN), QUANTUM(Module.MODERN), ATOMIC(Module.MODERN), NUCLEAR(Module.MODERN),
    ALGEBRA(Module.MATHEMATICS), GEOMETRY_2D(Module.MATHEMATICS), GEOMETRY_3D(Module.MATHEMATICS), TRIGONOMETRY(Module.MATHEMATICS),
    COORDINATE(Module.MATHEMATICS), SEQUENCES(Module.MATHEMATICS), PROBABILITY(Module.MATHEMATICS), FINANCE(Module.MATHEMATICS)
}

/** ACUTE: an angle between 0 and 90° (incidence, launch and incline angles). */
enum class Constraint { ANY, POSITIVE, NON_NEGATIVE, ACUTE }

/** A variable of a formula. [symbol] is the identifier used in the equation text. */
data class FVar(val symbol: String, val quantity: Quantity, val constraint: Constraint, val default: Double? = null)

data class Formula(val id: String, val topic: Topic, val equation: String, val vars: List<FVar>, val premium: Boolean = false) {
    fun variable(sym: String) = vars.first { it.symbol == sym }
}

/** A physical constant usable inside formulas (see [PhysConstants]). */
data class PhysConst(val symbol: String, val value: Double, val dim: Dim, val display: String)

/**
 * Physical constants, CODATA 2022 recommended values as published by NIST
 * (https://physics.nist.gov/cuu/Constants/Table/allascii.txt, "2022 CODATA adjustment").
 * c, h, e, k_B, N_A (and so R, ħ, σ, b) are exact by the 2019 SI definition. v_s0, T_ref and I_0 are
 * conventional reference values, not CODATA constants.
 */
object PhysConstants {
    val all = listOf(
        PhysConst("c_0", 299792458.0, Dim.of(L = 1, T = -1), "c"),
        PhysConst("G_N", 6.67430e-11, Dim.of(L = 3, M = -1, T = -2), "G"),
        PhysConst("h_P", 6.62607015e-34, Dim.of(L = 2, M = 1, T = -1), "h"),
        PhysConst("hbar", 1.054571817e-34, Dim.of(L = 2, M = 1, T = -1), "ħ"),
        PhysConst("k_B", 1.380649e-23, Dim.of(L = 2, M = 1, T = -2, K = -1), "k_B"),
        PhysConst("N_A", 6.02214076e23, Dim.of(mol = -1), "N_A"),
        PhysConst("R_gas", 8.314462618, Dim.of(L = 2, M = 1, T = -2, K = -1, mol = -1), "R"),
        PhysConst("q_e", 1.602176634e-19, Dim.of(T = 1, I = 1), "e"),
        PhysConst("m_e", 9.1093837139e-31, Dim.of(M = 1), "mₑ"),
        PhysConst("m_p", 1.67262192595e-27, Dim.of(M = 1), "mₚ"),
        PhysConst("eps_0", 8.8541878188e-12, Dim.of(L = -3, M = -1, T = 4, I = 2), "ε₀"),
        PhysConst("mu_0", 1.25663706127e-6, Dim.of(L = 1, M = 1, T = -2, I = -2), "μ₀"),
        PhysConst("k_e", 8.9875517862e9, Dim.of(L = 3, M = 1, T = -4, I = -2), "k"),
        PhysConst("sigma_SB", 5.670374419e-8, Dim.of(M = 1, T = -3, K = -4), "σ"),
        PhysConst("b_W", 2.897771955e-3, Dim.of(L = 1, K = 1), "b"),
        PhysConst("R_inf", 10973731.568157, Dim.of(L = -1), "R∞"),
        PhysConst("E_R", 2.1798723611030e-18, Dim.of(L = 2, M = 1, T = -2), "R_E"),
        PhysConst("I_0", 1e-12, Dim.of(M = 1, T = -3), "I₀"),
        PhysConst("a_0", 5.29177210544e-11, Dim.of(L = 1), "a₀"),
        PhysConst("v_s0", 331.3, Dim.of(L = 1, T = -1), "v₀"),
        PhysConst("T_ref", 273.15, Dim.of(K = 1), "T₀"),
        PhysConst("g_n", 9.80665, Dim.of(L = 1, T = -2), "gₙ")
    )
    val bySymbol = all.associateBy { it.symbol }
}

private fun v(sym: String, q: Quantity, c: Constraint? = null, default: Double? = null) = FVar(sym, q, c ?: defaultConstraint(q), default)

private fun defaultConstraint(q: Quantity) = when (q) {
    MASS, AREA, VOLUME, TIME, TEMPERATURE, DENSITY, RESISTANCE, CAPACITANCE, INDUCTANCE, FREQUENCY, AMOUNT, MOLAR_MASS,
    SPRING_CONSTANT, MOMENT_OF_INERTIA, SPECIFIC_HEAT, DECAY_CONSTANT, ACTIVITY, INTENSITY, THERMAL_CONDUCTIVITY,
    LINEAR_DENSITY, RESISTIVITY, PRESSURE, LATENT_HEAT -> Constraint.POSITIVE
    else -> Constraint.ANY
}

private val G0 = 9.80665
private val P = Constraint.POSITIVE
private val NN = Constraint.NON_NEGATIVE
private val ANY = Constraint.ANY
private val AC = Constraint.ACUTE

object FormulaLibrary {
    private fun f(id: String, t: Topic, eq: String, vararg vars: FVar, premium: Boolean = false) = Formula(id, t, eq, vars.toList(), premium)

    val all: List<Formula> = listOf(
        // ---------------- kinematics
        f("avg_speed", Topic.KINEMATICS, "v = s/t", v("v", SPEED), v("s", LENGTH), v("t", TIME)),
        f("accel_def", Topic.KINEMATICS, "a = (v - v0)/t", v("a", ACCELERATION), v("v", SPEED), v("v0", SPEED), v("t", TIME)),
        f("suvat_v", Topic.KINEMATICS, "v = v0 + a*t", v("v", SPEED), v("v0", SPEED), v("a", ACCELERATION), v("t", TIME)),
        f("suvat_s", Topic.KINEMATICS, "s = v0*t + a*t^2/2", v("s", LENGTH), v("v0", SPEED), v("t", TIME), v("a", ACCELERATION)),
        f("suvat_v2", Topic.KINEMATICS, "v^2 = v0^2 + 2*a*s", v("v", SPEED), v("v0", SPEED), v("a", ACCELERATION), v("s", LENGTH)),
        f("suvat_avg", Topic.KINEMATICS, "s = (v0 + v)*t/2", v("s", LENGTH), v("v0", SPEED), v("v", SPEED), v("t", TIME)),
        f("free_fall_h", Topic.KINEMATICS, "h = g*t^2/2", v("h", LENGTH, NN), v("g", ACCELERATION, P, G0), v("t", TIME)),
        f("free_fall_v", Topic.KINEMATICS, "v = sqrt(2*g*h)", v("v", SPEED, NN), v("g", ACCELERATION, P, G0), v("h", LENGTH, NN)),
        // ---------------- dynamics
        f("newton2", Topic.DYNAMICS, "F = m*a", v("F", FORCE), v("m", MASS), v("a", ACCELERATION)),
        f("weight", Topic.DYNAMICS, "W = m*g", v("W", FORCE, NN), v("m", MASS), v("g", ACCELERATION, P, G0)),
        f("hooke", Topic.DYNAMICS, "F = k*x", v("F", FORCE), v("k", SPRING_CONSTANT), v("x", LENGTH)),
        f("incline_accel", Topic.DYNAMICS, "a = g*(sin(theta) - mu*cos(theta))", v("a", ACCELERATION), v("g", ACCELERATION, P, G0), v("theta", ANGLE, AC), v("mu", DIMENSIONLESS, NN)),
        f("net_force2", Topic.DYNAMICS, "F = sqrt(F1^2 + F2^2)", v("F", FORCE, NN), v("F1", FORCE), v("F2", FORCE)),
        f("tension_atwood", Topic.DYNAMICS, "a = (m1 - m2)*g/(m1 + m2)", v("a", ACCELERATION), v("m1", MASS), v("m2", MASS), v("g", ACCELERATION, P, G0), premium = true),
        // ---------------- friction
        f("friction", Topic.FRICTION, "F_f = mu*F_N", v("F_f", FORCE, NN), v("mu", DIMENSIONLESS, NN), v("F_N", FORCE, NN)),
        f("friction_flat", Topic.FRICTION, "F_f = mu*m*g", v("F_f", FORCE, NN), v("mu", DIMENSIONLESS, NN), v("m", MASS), v("g", ACCELERATION, P, G0)),
        f("normal_incline", Topic.FRICTION, "F_N = m*g*cos(theta)", v("F_N", FORCE, NN), v("m", MASS), v("g", ACCELERATION, P, G0), v("theta", ANGLE, AC)),
        f("drag", Topic.FRICTION, "F_d = rho*v^2*C_d*A/2", v("F_d", FORCE, NN), v("rho", DENSITY), v("v", SPEED, NN), v("C_d", DIMENSIONLESS, P), v("A", AREA), premium = true),
        // ---------------- work, energy, power
        f("work", Topic.WORK_ENERGY, "W = F*d*cos(theta)", v("W", ENERGY), v("F", FORCE), v("d", LENGTH), v("theta", ANGLE)),
        f("kinetic", Topic.WORK_ENERGY, "E_k = m*v^2/2", v("E_k", ENERGY, NN), v("m", MASS), v("v", SPEED)),
        f("potential", Topic.WORK_ENERGY, "E_p = m*g*h", v("E_p", ENERGY), v("m", MASS), v("g", ACCELERATION, P, G0), v("h", LENGTH)),
        f("spring_energy", Topic.WORK_ENERGY, "E = k*x^2/2", v("E", ENERGY, NN), v("k", SPRING_CONSTANT), v("x", LENGTH)),
        f("power", Topic.WORK_ENERGY, "P = W/t", v("P", POWER), v("W", ENERGY), v("t", TIME)),
        f("power_fv", Topic.WORK_ENERGY, "P = F*v", v("P", POWER), v("F", FORCE), v("v", SPEED)),
        f("efficiency", Topic.WORK_ENERGY, "eta = P_out/P_in", v("eta", RATE, NN), v("P_out", POWER), v("P_in", POWER)),
        // ---------------- momentum
        f("momentum", Topic.MOMENTUM, "p = m*v", v("p", MOMENTUM), v("m", MASS), v("v", SPEED)),
        f("impulse", Topic.MOMENTUM, "J = F*t", v("J", MOMENTUM), v("F", FORCE), v("t", TIME)),
        f("impulse_dp", Topic.MOMENTUM, "F*t = m*(v - v0)", v("F", FORCE), v("t", TIME), v("m", MASS), v("v", SPEED), v("v0", SPEED)),
        f("inelastic", Topic.MOMENTUM, "m1*v1 + m2*v2 = (m1 + m2)*v", v("v", SPEED), v("m1", MASS), v("v1", SPEED), v("m2", MASS), v("v2", SPEED)),
        f("elastic_v1", Topic.MOMENTUM, "u1 = ((m1 - m2)*v1 + 2*m2*v2)/(m1 + m2)", v("u1", SPEED), v("m1", MASS), v("m2", MASS), v("v1", SPEED), v("v2", SPEED), premium = true),
        // ---------------- circular motion
        f("centripetal_acc", Topic.CIRCULAR, "a_c = v^2/r", v("a_c", ACCELERATION, NN), v("v", SPEED), v("r", LENGTH, P)),
        f("centripetal_force", Topic.CIRCULAR, "F_c = m*v^2/r", v("F_c", FORCE, NN), v("m", MASS), v("v", SPEED), v("r", LENGTH, P)),
        f("angular_speed", Topic.CIRCULAR, "v = omega*r", v("v", SPEED), v("omega", ANGULAR_VELOCITY), v("r", LENGTH, P)),
        f("period_circular", Topic.CIRCULAR, "T = 2*pi*r/v", v("T", TIME), v("r", LENGTH, P), v("v", SPEED, P)),
        f("omega_freq", Topic.CIRCULAR, "omega = 2*pi*f", v("omega", ANGULAR_VELOCITY), v("f", FREQUENCY)),
        // ---------------- gravitation
        f("gravity_law", Topic.GRAVITATION, "F = G_N*m1*m2/r^2", v("F", FORCE, P), v("m1", MASS), v("m2", MASS), v("r", LENGTH, P)),
        f("gravity_field", Topic.GRAVITATION, "g = G_N*M/r^2", v("g", ACCELERATION, P), v("M", MASS), v("r", LENGTH, P)),
        f("orbital_speed", Topic.GRAVITATION, "v = sqrt(G_N*M/r)", v("v", SPEED, P), v("M", MASS), v("r", LENGTH, P)),
        f("escape_speed", Topic.GRAVITATION, "v = sqrt(2*G_N*M/r)", v("v", SPEED, P), v("M", MASS), v("r", LENGTH, P)),
        f("kepler3", Topic.GRAVITATION, "T^2 = 4*pi^2*a^3/(G_N*M)", v("T", TIME), v("a", LENGTH, P), v("M", MASS)),
        f("grav_potential", Topic.GRAVITATION, "U = -G_N*M*m/r", v("U", ENERGY), v("M", MASS), v("m", MASS), v("r", LENGTH, P), premium = true),
        // ---------------- projectile
        f("proj_range", Topic.PROJECTILE, "R = v0^2*sin(2*theta)/g", v("R", LENGTH), v("v0", SPEED, P), v("theta", ANGLE, AC), v("g", ACCELERATION, P, G0)),
        f("proj_hmax", Topic.PROJECTILE, "H = v0^2*sin(theta)^2/(2*g)", v("H", LENGTH, NN), v("v0", SPEED, P), v("theta", ANGLE, AC), v("g", ACCELERATION, P, G0)),
        f("proj_time", Topic.PROJECTILE, "T = 2*v0*sin(theta)/g", v("T", TIME), v("v0", SPEED, P), v("theta", ANGLE, AC), v("g", ACCELERATION, P, G0)),
        f("proj_height", Topic.PROJECTILE, "y = y0 + v0*sin(theta)*t - g*t^2/2", v("y", LENGTH), v("y0", LENGTH), v("v0", SPEED, P), v("theta", ANGLE, AC), v("t", TIME), v("g", ACCELERATION, P, G0)),
        // ---------------- rotation
        f("torque", Topic.ROTATION, "tau = r*F*sin(theta)", v("tau", TORQUE), v("r", LENGTH, P), v("F", FORCE), v("theta", ANGLE)),
        f("newton2_rot", Topic.ROTATION, "tau = I*alpha", v("tau", TORQUE), v("I", MOMENT_OF_INERTIA), v("alpha", ANGULAR_ACCELERATION)),
        f("rot_ke", Topic.ROTATION, "E = I*omega^2/2", v("E", ENERGY, NN), v("I", MOMENT_OF_INERTIA), v("omega", ANGULAR_VELOCITY)),
        f("ang_momentum", Topic.ROTATION, "L = I*omega", v("L", ANGULAR_MOMENTUM), v("I", MOMENT_OF_INERTIA), v("omega", ANGULAR_VELOCITY)),
        f("inertia_disk", Topic.ROTATION, "I = m*r^2/2", v("I", MOMENT_OF_INERTIA), v("m", MASS), v("r", LENGTH, P)),
        f("inertia_sphere", Topic.ROTATION, "I = 2*m*r^2/5", v("I", MOMENT_OF_INERTIA), v("m", MASS), v("r", LENGTH, P), premium = true),
        // ---------------- oscillations
        f("pendulum", Topic.OSCILLATIONS, "T = 2*pi*sqrt(L/g)", v("T", TIME), v("L", LENGTH, P), v("g", ACCELERATION, P, G0)),
        f("spring_period", Topic.OSCILLATIONS, "T = 2*pi*sqrt(m/k)", v("T", TIME), v("m", MASS), v("k", SPRING_CONSTANT)),
        f("period_freq", Topic.OSCILLATIONS, "T = 1/f", v("T", TIME), v("f", FREQUENCY)),
        f("shm_vmax", Topic.OSCILLATIONS, "v_max = A*omega", v("v_max", SPEED, NN), v("A", LENGTH, NN), v("omega", ANGULAR_VELOCITY, P)),
        f("shm_x", Topic.OSCILLATIONS, "x = A*cos(omega*t + phi0)", v("x", LENGTH), v("A", LENGTH, NN), v("omega", ANGULAR_VELOCITY, P), v("t", TIME), v("phi0", ANGLE), premium = true),
        // ---------------- fluids / pressure
        f("pressure", Topic.FLUIDS, "p = F/A", v("p", PRESSURE), v("F", FORCE), v("A", AREA)),
        f("hydrostatic", Topic.FLUIDS, "p = rho*g*h", v("p", PRESSURE), v("rho", DENSITY), v("g", ACCELERATION, P, G0), v("h", LENGTH, NN)),
        f("buoyancy", Topic.FLUIDS, "F_b = rho*V*g", v("F_b", FORCE, NN), v("rho", DENSITY), v("V", VOLUME), v("g", ACCELERATION, P, G0)),
        f("density", Topic.FLUIDS, "rho = m/V", v("rho", DENSITY), v("m", MASS), v("V", VOLUME)),
        f("continuity", Topic.FLUIDS, "A1*v1 = A2*v2", v("A1", AREA), v("v1", SPEED), v("A2", AREA), v("v2", SPEED), premium = true),
        // ---------------- circuits
        f("ohm", Topic.CIRCUITS, "V = I*R", v("V", VOLTAGE), v("I", CURRENT), v("R", RESISTANCE)),
        f("elec_power", Topic.CIRCUITS, "P = V*I", v("P", POWER), v("V", VOLTAGE), v("I", CURRENT)),
        f("elec_power_r", Topic.CIRCUITS, "P = I^2*R", v("P", POWER, NN), v("I", CURRENT), v("R", RESISTANCE)),
        f("elec_power_v", Topic.CIRCUITS, "P = V^2/R", v("P", POWER, NN), v("V", VOLTAGE), v("R", RESISTANCE)),
        f("series2", Topic.CIRCUITS, "R = R1 + R2", v("R", RESISTANCE), v("R1", RESISTANCE), v("R2", RESISTANCE)),
        f("series3", Topic.CIRCUITS, "R = R1 + R2 + R3", v("R", RESISTANCE), v("R1", RESISTANCE), v("R2", RESISTANCE), v("R3", RESISTANCE)),
        f("parallel2", Topic.CIRCUITS, "1/R = 1/R1 + 1/R2", v("R", RESISTANCE), v("R1", RESISTANCE), v("R2", RESISTANCE)),
        f("parallel3", Topic.CIRCUITS, "1/R = 1/R1 + 1/R2 + 1/R3", v("R", RESISTANCE), v("R1", RESISTANCE), v("R2", RESISTANCE), v("R3", RESISTANCE)),
        f("charge_current", Topic.CIRCUITS, "Q = I*t", v("Q", CHARGE), v("I", CURRENT), v("t", TIME)),
        f("resistivity", Topic.CIRCUITS, "R = rho_e*L/A", v("R", RESISTANCE), v("rho_e", RESISTIVITY), v("L", LENGTH, P), v("A", AREA)),
        f("elec_energy", Topic.CIRCUITS, "E = P*t", v("E", ENERGY), v("P", POWER), v("t", TIME)),
        f("rc_tau", Topic.CIRCUITS, "tau = R*C", v("tau", TIME), v("R", RESISTANCE), v("C", Quantity.CAPACITANCE)),
        // ---------------- electrostatics
        f("coulomb", Topic.ELECTROSTATICS, "F = k_e*q1*q2/r^2", v("F", FORCE), v("q1", CHARGE), v("q2", CHARGE), v("r", LENGTH, P)),
        f("efield_point", Topic.ELECTROSTATICS, "E = k_e*q/r^2", v("E", ELECTRIC_FIELD), v("q", CHARGE), v("r", LENGTH, P)),
        f("efield_force", Topic.ELECTROSTATICS, "F = q*E", v("F", FORCE), v("q", CHARGE), v("E", ELECTRIC_FIELD)),
        f("efield_plates", Topic.ELECTROSTATICS, "E = V/d", v("E", ELECTRIC_FIELD), v("V", VOLTAGE), v("d", LENGTH, P)),
        f("potential_point", Topic.ELECTROSTATICS, "V = k_e*q/r", v("V", VOLTAGE), v("q", CHARGE), v("r", LENGTH, P)),
        f("elec_pe", Topic.ELECTROSTATICS, "U = k_e*q1*q2/r", v("U", ENERGY), v("q1", CHARGE), v("q2", CHARGE), v("r", LENGTH, P), premium = true),
        // ---------------- capacitance
        f("capacitance", Topic.CAPACITANCE, "C = Q/V", v("C", Quantity.CAPACITANCE), v("Q", CHARGE), v("V", VOLTAGE)),
        f("plate_cap", Topic.CAPACITANCE, "C = eps_r*eps_0*A/d", v("C", Quantity.CAPACITANCE), v("eps_r", DIMENSIONLESS, P, 1.0), v("A", AREA), v("d", LENGTH, P)),
        f("cap_energy", Topic.CAPACITANCE, "E = C*V^2/2", v("E", ENERGY, NN), v("C", Quantity.CAPACITANCE), v("V", VOLTAGE)),
        f("cap_parallel", Topic.CAPACITANCE, "C = C1 + C2", v("C", Quantity.CAPACITANCE), v("C1", Quantity.CAPACITANCE), v("C2", Quantity.CAPACITANCE)),
        f("cap_series", Topic.CAPACITANCE, "1/C = 1/C1 + 1/C2", v("C", Quantity.CAPACITANCE), v("C1", Quantity.CAPACITANCE), v("C2", Quantity.CAPACITANCE)),
        f("rc_charge", Topic.CAPACITANCE, "V_C = V0*(1 - e^(-t/(R*C)))", v("V_C", VOLTAGE), v("V0", VOLTAGE), v("t", TIME), v("R", RESISTANCE), v("C", Quantity.CAPACITANCE), premium = true),
        // ---------------- magnetism
        f("lorentz", Topic.MAGNETISM, "F = q*v*B*sin(theta)", v("F", FORCE), v("q", CHARGE), v("v", SPEED), v("B", MAGNETIC_FIELD), v("theta", ANGLE)),
        f("wire_force", Topic.MAGNETISM, "F = B*I*L*sin(theta)", v("F", FORCE), v("B", MAGNETIC_FIELD), v("I", CURRENT), v("L", LENGTH, P), v("theta", ANGLE)),
        f("wire_field", Topic.MAGNETISM, "B = mu_0*I/(2*pi*r)", v("B", MAGNETIC_FIELD), v("I", CURRENT), v("r", LENGTH, P)),
        f("solenoid", Topic.MAGNETISM, "B = mu_0*N*I/L", v("B", MAGNETIC_FIELD), v("N", DIMENSIONLESS, P), v("I", CURRENT), v("L", LENGTH, P)),
        f("cyclotron_radius", Topic.MAGNETISM, "r = m*v/(q*B)", v("r", LENGTH, P), v("m", MASS), v("v", SPEED, P), v("q", CHARGE, P), v("B", MAGNETIC_FIELD, P), premium = true),
        // ---------------- induction
        f("flux", Topic.INDUCTION, "Phi = B*A*cos(theta)", v("Phi", MAGNETIC_FLUX), v("B", MAGNETIC_FIELD), v("A", AREA), v("theta", ANGLE)),
        f("faraday", Topic.INDUCTION, "emf = N*dPhi/t", v("emf", VOLTAGE), v("N", DIMENSIONLESS, P), v("dPhi", MAGNETIC_FLUX), v("t", TIME)),
        f("motional_emf", Topic.INDUCTION, "emf = B*L*v", v("emf", VOLTAGE), v("B", MAGNETIC_FIELD), v("L", LENGTH, P), v("v", SPEED)),
        f("transformer", Topic.INDUCTION, "V_s/V_p = N_s/N_p", v("V_s", VOLTAGE), v("V_p", VOLTAGE), v("N_s", DIMENSIONLESS, P), v("N_p", DIMENSIONLESS, P)),
        f("inductor_energy", Topic.INDUCTION, "E = L*I^2/2", v("E", ENERGY, NN), v("L", INDUCTANCE), v("I", CURRENT)),
        f("lc_freq", Topic.INDUCTION, "f = 1/(2*pi*sqrt(L*C))", v("f", FREQUENCY), v("L", INDUCTANCE), v("C", Quantity.CAPACITANCE), premium = true),
        // ---------------- heat
        f("heat", Topic.HEAT, "Q = m*c*dT", v("Q", ENERGY), v("m", MASS), v("c", SPECIFIC_HEAT), v("dT", TEMPERATURE_DIFF)),
        f("latent", Topic.HEAT, "Q = m*L_h", v("Q", ENERGY), v("m", MASS), v("L_h", LATENT_HEAT)),
        f("lin_expansion", Topic.HEAT, "dL = alpha_T*L0*dT", v("dL", LENGTH), v("alpha_T", THERMAL_EXPANSION), v("L0", LENGTH, P), v("dT", TEMPERATURE_DIFF)),
        f("vol_expansion", Topic.HEAT, "dV = beta_T*V0*dT", v("dV", VOLUME, ANY), v("beta_T", THERMAL_EXPANSION), v("V0", VOLUME), v("dT", TEMPERATURE_DIFF)),
        f("conduction", Topic.HEAT, "P = k_t*A*dT/d", v("P", HEAT_FLOW), v("k_t", THERMAL_CONDUCTIVITY), v("A", AREA), v("dT", TEMPERATURE_DIFF), v("d", LENGTH, P)),
        f("stefan", Topic.HEAT, "P = eps*sigma_SB*A*T^4", v("P", POWER, NN), v("eps", DIMENSIONLESS, P, 1.0), v("A", AREA), v("T", TEMPERATURE)),
        f("mixing", Topic.HEAT, "m1*c1*(T1 - T) = m2*c2*(T - T2)", v("T", TEMPERATURE), v("m1", MASS), v("c1", SPECIFIC_HEAT), v("T1", TEMPERATURE), v("m2", MASS), v("c2", SPECIFIC_HEAT), v("T2", TEMPERATURE), premium = true),
        // ---------------- gas laws
        f("ideal_gas", Topic.GAS_LAWS, "p*V = n*R_gas*T", v("p", PRESSURE), v("V", VOLUME), v("n", AMOUNT), v("T", TEMPERATURE)),
        f("boyle", Topic.GAS_LAWS, "p1*V1 = p2*V2", v("p1", PRESSURE), v("V1", VOLUME), v("p2", PRESSURE), v("V2", VOLUME)),
        f("charles", Topic.GAS_LAWS, "V1/T1 = V2/T2", v("V1", VOLUME), v("T1", TEMPERATURE), v("V2", VOLUME), v("T2", TEMPERATURE)),
        f("gay_lussac", Topic.GAS_LAWS, "p1/T1 = p2/T2", v("p1", PRESSURE), v("T1", TEMPERATURE), v("p2", PRESSURE), v("T2", TEMPERATURE)),
        f("combined_gas", Topic.GAS_LAWS, "p1*V1/T1 = p2*V2/T2", v("p1", PRESSURE), v("V1", VOLUME), v("T1", TEMPERATURE), v("p2", PRESSURE), v("V2", VOLUME), v("T2", TEMPERATURE)),
        f("moles_mass", Topic.GAS_LAWS, "n = m/M_m", v("n", AMOUNT), v("m", MASS), v("M_m", MOLAR_MASS)),
        f("rms_speed", Topic.GAS_LAWS, "v_rms = sqrt(3*R_gas*T/M_m)", v("v_rms", SPEED, P), v("T", TEMPERATURE), v("M_m", MOLAR_MASS), premium = true),
        // ---------------- thermodynamics laws
        f("first_law", Topic.THERMO_LAWS, "dU = Q - W", v("dU", ENERGY), v("Q", ENERGY), v("W", ENERGY)),
        f("isobaric_work", Topic.THERMO_LAWS, "W = p*dV", v("W", ENERGY), v("p", PRESSURE), v("dV", VOLUME, ANY)),
        f("carnot", Topic.THERMO_LAWS, "eta = 1 - T_c/T_h", v("eta", RATE, NN), v("T_c", TEMPERATURE), v("T_h", TEMPERATURE)),
        f("heat_engine", Topic.THERMO_LAWS, "eta = W/Q_h", v("eta", RATE, NN), v("W", ENERGY), v("Q_h", ENERGY)),
        f("isothermal_work", Topic.THERMO_LAWS, "W = n*R_gas*T*ln(V2/V1)", v("W", ENERGY), v("n", AMOUNT), v("T", TEMPERATURE), v("V2", VOLUME), v("V1", VOLUME), premium = true),
        f("kinetic_temp", Topic.THERMO_LAWS, "E = 3*k_B*T/2", v("E", ENERGY, P), v("T", TEMPERATURE)),
        // ---------------- waves
        f("wave_speed", Topic.WAVES, "v = f*lambda", v("v", SPEED, P), v("f", FREQUENCY), v("lambda", LENGTH, P)),
        f("wave_period", Topic.WAVES, "v = lambda/T", v("v", SPEED, P), v("lambda", LENGTH, P), v("T", TIME)),
        f("string_speed", Topic.WAVES, "v = sqrt(F_T/mu_l)", v("v", SPEED, P), v("F_T", FORCE, P), v("mu_l", LINEAR_DENSITY)),
        f("string_harmonic", Topic.WAVES, "f = n*v/(2*L)", v("f", FREQUENCY), v("n", DIMENSIONLESS, P, 1.0), v("v", SPEED, P), v("L", LENGTH, P)),
        f("em_wave", Topic.WAVES, "c_0 = f*lambda", v("f", FREQUENCY), v("lambda", LENGTH, P)),
        // ---------------- sound
        f("sound_level", Topic.SOUND, "beta = 10*log10(I/I_0)", v("beta", SOUND_LEVEL), v("I", INTENSITY)),
        f("intensity_point", Topic.SOUND, "I = P/(4*pi*r^2)", v("I", INTENSITY), v("P", POWER, P), v("r", LENGTH, P)),
        f("doppler", Topic.SOUND, "f_o = f_s*(v + v_o)/(v - v_s)", v("f_o", FREQUENCY), v("f_s", FREQUENCY), v("v", SPEED, P, 343.0), v("v_o", SPEED), v("v_s", SPEED)),
        f("sound_speed_air", Topic.SOUND, "v = v_s0*sqrt(T/T_ref)", v("v", SPEED, P), v("T", TEMPERATURE), premium = true),
        f("beats", Topic.SOUND, "f_b = abs(f1 - f2)", v("f_b", FREQUENCY, NN), v("f1", FREQUENCY), v("f2", FREQUENCY)),
        // ---------------- optics
        f("snell", Topic.OPTICS, "n1*sin(theta1) = n2*sin(theta2)", v("n1", DIMENSIONLESS, P, 1.0), v("theta1", ANGLE, AC), v("n2", DIMENSIONLESS, P, 1.33), v("theta2", ANGLE, AC)),
        f("refr_index", Topic.OPTICS, "n = c_0/v", v("n", DIMENSIONLESS, P, 1.5), v("v", SPEED, P)),
        f("critical_angle", Topic.OPTICS, "sin(theta_c) = n2/n1", v("theta_c", ANGLE, AC), v("n2", DIMENSIONLESS, P, 1.0), v("n1", DIMENSIONLESS, P, 1.5)),
        f("thin_lens", Topic.OPTICS, "1/f = 1/d_o + 1/d_i", v("f", LENGTH), v("d_o", LENGTH), v("d_i", LENGTH)),
        f("magnification", Topic.OPTICS, "M = -d_i/d_o", v("M", DIMENSIONLESS), v("d_i", LENGTH), v("d_o", LENGTH)),
        f("lens_power", Topic.OPTICS, "D = 1/f", v("D", OPTICAL_POWER), v("f", LENGTH)),
        f("mirror", Topic.OPTICS, "f = R_c/2", v("f", LENGTH), v("R_c", LENGTH)),
        f("double_slit", Topic.OPTICS, "d*sin(theta) = m_o*lambda", v("d", LENGTH, P), v("theta", ANGLE, AC), v("m_o", DIMENSIONLESS, NN, 1.0), v("lambda", LENGTH, P), premium = true),
        // ---------------- relativity
        f("mass_energy", Topic.RELATIVITY, "E = m*c_0^2", v("E", ENERGY, NN), v("m", MASS)),
        f("lorentz_factor", Topic.RELATIVITY, "gamma_ = 1/sqrt(1 - v^2/c_0^2)", v("gamma_", DIMENSIONLESS, P), v("v", SPEED)),
        f("time_dilation", Topic.RELATIVITY, "t = t0/sqrt(1 - v^2/c_0^2)", v("t", TIME), v("t0", TIME), v("v", SPEED)),
        f("length_contraction", Topic.RELATIVITY, "L = L0*sqrt(1 - v^2/c_0^2)", v("L", LENGTH, NN), v("L0", LENGTH, P), v("v", SPEED)),
        f("rel_momentum", Topic.RELATIVITY, "p = m*v/sqrt(1 - v^2/c_0^2)", v("p", MOMENTUM), v("m", MASS), v("v", SPEED), premium = true),
        // ---------------- quantum
        f("photon_energy", Topic.QUANTUM, "E = h_P*f", v("E", ENERGY, P), v("f", FREQUENCY)),
        f("photon_wavelength", Topic.QUANTUM, "E = h_P*c_0/lambda", v("E", ENERGY, P), v("lambda", LENGTH, P)),
        f("photoelectric", Topic.QUANTUM, "E_k = h_P*f - phi_w", v("E_k", ENERGY), v("f", FREQUENCY), v("phi_w", ENERGY, P)),
        f("de_broglie", Topic.QUANTUM, "lambda = h_P/p", v("lambda", LENGTH, P), v("p", MOMENTUM, P)),
        f("photon_momentum", Topic.QUANTUM, "p = h_P/lambda", v("p", MOMENTUM, P), v("lambda", LENGTH, P)),
        f("wien", Topic.QUANTUM, "lambda = b_W/T", v("lambda", LENGTH, P), v("T", TEMPERATURE)),
        // ---------------- atomic
        f("bohr_energy", Topic.ATOMIC, "E = -E_R*Z^2/n^2", v("E", ENERGY), v("Z", DIMENSIONLESS, P, 1.0), v("n", DIMENSIONLESS, P)),
        f("rydberg", Topic.ATOMIC, "1/lambda = R_inf*(1/n1^2 - 1/n2^2)", v("lambda", LENGTH, P), v("n1", DIMENSIONLESS, P), v("n2", DIMENSIONLESS, P)),
        f("bohr_radius", Topic.ATOMIC, "r = a_0*n^2/Z", v("r", LENGTH, P), v("n", DIMENSIONLESS, P), v("Z", DIMENSIONLESS, P, 1.0), premium = true),
        // ---------------- nuclear
        f("decay", Topic.NUCLEAR, "N = N0*e^(-lambda_d*t)", v("N", DIMENSIONLESS, P), v("N0", DIMENSIONLESS, P), v("lambda_d", DECAY_CONSTANT), v("t", TIME, NN)),
        f("half_life", Topic.NUCLEAR, "t_h = ln(2)/lambda_d", v("t_h", TIME), v("lambda_d", DECAY_CONSTANT)),
        f("decay_halflife", Topic.NUCLEAR, "N = N0*(1/2)^(t/t_h)", v("N", DIMENSIONLESS, P), v("N0", DIMENSIONLESS, P), v("t", TIME, NN), v("t_h", TIME)),
        f("activity", Topic.NUCLEAR, "A = lambda_d*N", v("A", ACTIVITY), v("lambda_d", DECAY_CONSTANT), v("N", DIMENSIONLESS, P)),
        f("binding_energy", Topic.NUCLEAR, "E = dm*c_0^2", v("E", ENERGY, NN), v("dm", MASS)),
        // ---------------- mathematics: 2D geometry
        f("circle_area", Topic.GEOMETRY_2D, "A = pi*r^2", v("A", AREA), v("r", LENGTH, P)),
        f("circle_circ", Topic.GEOMETRY_2D, "C_c = 2*pi*r", v("C_c", LENGTH, P), v("r", LENGTH, P)),
        f("rect_area", Topic.GEOMETRY_2D, "A = a*b", v("A", AREA), v("a", LENGTH, P), v("b", LENGTH, P)),
        f("rect_perimeter", Topic.GEOMETRY_2D, "P_r = 2*(a + b)", v("P_r", LENGTH, P), v("a", LENGTH, P), v("b", LENGTH, P)),
        f("triangle_area", Topic.GEOMETRY_2D, "A = b*h/2", v("A", AREA), v("b", LENGTH, P), v("h", LENGTH, P)),
        f("trapezoid", Topic.GEOMETRY_2D, "A = (a + b)*h/2", v("A", AREA), v("a", LENGTH, P), v("b", LENGTH, P), v("h", LENGTH, P)),
        f("ellipse_area", Topic.GEOMETRY_2D, "A = pi*a*b", v("A", AREA), v("a", LENGTH, P), v("b", LENGTH, P)),
        f("sector_area", Topic.GEOMETRY_2D, "A = r^2*theta/2", v("A", AREA), v("r", LENGTH, P), v("theta", ANGLE, P)),
        f("arc_length", Topic.GEOMETRY_2D, "s = r*theta", v("s", LENGTH, P), v("r", LENGTH, P), v("theta", ANGLE, P)),
        f("pythagoras", Topic.GEOMETRY_2D, "c^2 = a^2 + b^2", v("c", LENGTH, P), v("a", LENGTH, P), v("b", LENGTH, P)),
        f("polygon_angle", Topic.GEOMETRY_2D, "S = (n - 2)*pi", v("S", ANGLE, P), v("n", DIMENSIONLESS, P)),
        // ---------------- 3D geometry
        f("sphere_volume", Topic.GEOMETRY_3D, "V = 4*pi*r^3/3", v("V", VOLUME), v("r", LENGTH, P)),
        f("sphere_area", Topic.GEOMETRY_3D, "A = 4*pi*r^2", v("A", AREA), v("r", LENGTH, P)),
        f("cylinder_volume", Topic.GEOMETRY_3D, "V = pi*r^2*h", v("V", VOLUME), v("r", LENGTH, P), v("h", LENGTH, P)),
        f("cylinder_area", Topic.GEOMETRY_3D, "A = 2*pi*r*(r + h)", v("A", AREA), v("r", LENGTH, P), v("h", LENGTH, P)),
        f("cone_volume", Topic.GEOMETRY_3D, "V = pi*r^2*h/3", v("V", VOLUME), v("r", LENGTH, P), v("h", LENGTH, P)),
        f("cube_volume", Topic.GEOMETRY_3D, "V = a^3", v("V", VOLUME), v("a", LENGTH, P)),
        f("box_volume", Topic.GEOMETRY_3D, "V = a*b*c", v("V", VOLUME), v("a", LENGTH, P), v("b", LENGTH, P), v("c", LENGTH, P)),
        f("pyramid_volume", Topic.GEOMETRY_3D, "V = A_b*h/3", v("V", VOLUME), v("A_b", AREA), v("h", LENGTH, P)),
        f("box_diagonal", Topic.GEOMETRY_3D, "d = sqrt(a^2 + b^2 + c^2)", v("d", LENGTH, P), v("a", LENGTH, P), v("b", LENGTH, P), v("c", LENGTH, P), premium = true),
        // ---------------- trigonometry
        f("law_cosines", Topic.TRIGONOMETRY, "c^2 = a^2 + b^2 - 2*a*b*cos(gamma_)", v("c", LENGTH, P), v("a", LENGTH, P), v("b", LENGTH, P), v("gamma_", ANGLE, P)),
        f("law_sines", Topic.TRIGONOMETRY, "a/sin(alpha) = b/sin(beta)", v("a", LENGTH, P), v("alpha", ANGLE, P), v("b", LENGTH, P), v("beta", ANGLE, P)),
        f("right_sin", Topic.TRIGONOMETRY, "sin(theta) = a/c", v("theta", ANGLE, AC), v("a", LENGTH, P), v("c", LENGTH, P)),
        f("right_tan", Topic.TRIGONOMETRY, "tan(theta) = a/b", v("theta", ANGLE, AC), v("a", LENGTH, P), v("b", LENGTH, P)),
        f("tri_area_sas", Topic.TRIGONOMETRY, "A = a*b*sin(gamma_)/2", v("A", AREA), v("a", LENGTH, P), v("b", LENGTH, P), v("gamma_", ANGLE, P)),
        // ---------------- coordinate geometry
        f("distance2d", Topic.COORDINATE, "d = sqrt((x2 - x1)^2 + (y2 - y1)^2)", v("d", DIMENSIONLESS, NN), v("x1", DIMENSIONLESS), v("y1", DIMENSIONLESS), v("x2", DIMENSIONLESS), v("y2", DIMENSIONLESS)),
        f("slope", Topic.COORDINATE, "m_s = (y2 - y1)/(x2 - x1)", v("m_s", DIMENSIONLESS), v("y2", DIMENSIONLESS), v("y1", DIMENSIONLESS), v("x2", DIMENSIONLESS), v("x1", DIMENSIONLESS)),
        f("line_eq", Topic.COORDINATE, "y = m_s*x + b0", v("y", DIMENSIONLESS), v("m_s", DIMENSIONLESS), v("x", DIMENSIONLESS), v("b0", DIMENSIONLESS)),
        f("circle_eq", Topic.COORDINATE, "r^2 = (x - x0)^2 + (y - y0)^2", v("r", DIMENSIONLESS, P), v("x", DIMENSIONLESS), v("x0", DIMENSIONLESS), v("y", DIMENSIONLESS), v("y0", DIMENSIONLESS)),
        // ---------------- finance (exponential growth)
        f("simple_interest", Topic.FINANCE, "A_m = P_0*(1 + r_i*t_y)", v("A_m", MONEY, NN), v("P_0", MONEY, P), v("r_i", RATE, NN), v("t_y", DIMENSIONLESS, NN)),
        f("compound_interest", Topic.FINANCE, "A_m = P_0*(1 + r_i/n_c)^(n_c*t_y)", v("A_m", MONEY, NN), v("P_0", MONEY, P), v("r_i", RATE, NN), v("n_c", DIMENSIONLESS, P, 12.0), v("t_y", DIMENSIONLESS, NN)),
        f("continuous_growth", Topic.FINANCE, "A_m = P_0*e^(r_i*t_y)", v("A_m", MONEY, NN), v("P_0", MONEY, P), v("r_i", RATE), v("t_y", DIMENSIONLESS, NN), premium = true),
        // ---------------- more mathematics: algebra
        f("discriminant", Topic.ALGEBRA, "D = b^2 - 4*a*c", v("D", DIMENSIONLESS, ANY), v("a", DIMENSIONLESS, ANY), v("b", DIMENSIONLESS, ANY), v("c", DIMENSIONLESS, ANY)),
        f("quad_vertex_x", Topic.ALGEBRA, "x_v = -b/(2*a)", v("x_v", DIMENSIONLESS, ANY), v("a", DIMENSIONLESS, ANY), v("b", DIMENSIONLESS, ANY)),
        f("quad_vertex_y", Topic.ALGEBRA, "y_v = c - b^2/(4*a)", v("y_v", DIMENSIONLESS, ANY), v("a", DIMENSIONLESS, ANY), v("b", DIMENSIONLESS, ANY), v("c", DIMENSIONLESS, ANY)),
        f("vieta_sum", Topic.ALGEBRA, "x1 + x2 = -b/a", v("x1", DIMENSIONLESS, ANY), v("x2", DIMENSIONLESS, ANY), v("a", DIMENSIONLESS, ANY), v("b", DIMENSIONLESS, ANY)),
        f("vieta_product", Topic.ALGEBRA, "x1*x2 = c/a", v("x1", DIMENSIONLESS, ANY), v("x2", DIMENSIONLESS, ANY), v("a", DIMENSIONLESS, ANY), v("c", DIMENSIONLESS, ANY)),
        f("diff_squares", Topic.ALGEBRA, "S = a^2 - b^2", v("S", DIMENSIONLESS, ANY), v("a", DIMENSIONLESS, ANY), v("b", DIMENSIONLESS, ANY)),
        f("binom_square", Topic.ALGEBRA, "S = (a + b)^2", v("S", DIMENSIONLESS, ANY), v("a", DIMENSIONLESS, ANY), v("b", DIMENSIONLESS, ANY)),
        f("binom_cube", Topic.ALGEBRA, "S = (a + b)^3", v("S", DIMENSIONLESS, ANY), v("a", DIMENSIONLESS, ANY), v("b", DIMENSIONLESS, ANY)),
        f("sum_cubes", Topic.ALGEBRA, "S = a^3 + b^3", v("S", DIMENSIONLESS, ANY), v("a", DIMENSIONLESS, ANY), v("b", DIMENSIONLESS, ANY)),
        f("diff_cubes", Topic.ALGEBRA, "S = a^3 - b^3", v("S", DIMENSIONLESS, ANY), v("a", DIMENSIONLESS, ANY), v("b", DIMENSIONLESS, ANY)),
        f("log_base", Topic.ALGEBRA, "L = ln(x)/ln(b)", v("L", DIMENSIONLESS, ANY), v("x", DIMENSIONLESS, P), v("b", DIMENSIONLESS, P)),
        f("mean_arith", Topic.ALGEBRA, "M = (a + b)/2", v("M", DIMENSIONLESS, ANY), v("a", DIMENSIONLESS, ANY), v("b", DIMENSIONLESS, ANY)),
        f("mean_geo", Topic.ALGEBRA, "M = sqrt(a*b)", v("M", DIMENSIONLESS, P), v("a", DIMENSIONLESS, P), v("b", DIMENSIONLESS, P)),
        f("mean_harm", Topic.ALGEBRA, "M = 2*a*b/(a + b)", v("M", DIMENSIONLESS, P), v("a", DIMENSIONLESS, P), v("b", DIMENSIONLESS, P)),
        // ---------------- more mathematics: geometry_2d
        f("heron", Topic.GEOMETRY_2D, "A = sqrt((a + b + c)*(b + c - a)*(a + c - b)*(a + b - c))/4", v("A", AREA), v("a", LENGTH, P), v("b", LENGTH, P), v("c", LENGTH, P)),
        f("equilateral_area", Topic.GEOMETRY_2D, "A = sqrt(3)*a^2/4", v("A", AREA), v("a", LENGTH, P)),
        f("equilateral_height", Topic.GEOMETRY_2D, "h = sqrt(3)*a/2", v("h", LENGTH, P), v("a", LENGTH, P)),
        f("rhombus_area", Topic.GEOMETRY_2D, "A = d1*d2/2", v("A", AREA), v("d1", LENGTH, P), v("d2", LENGTH, P)),
        f("parallelogram_area", Topic.GEOMETRY_2D, "A = b*h", v("A", AREA), v("b", LENGTH, P), v("h", LENGTH, P)),
        f("regular_polygon_area", Topic.GEOMETRY_2D, "A = n*s^2/(4*tan(pi/n))", v("A", AREA), v("n", DIMENSIONLESS, P), v("s", LENGTH, P)),
        f("polygon_interior_angle", Topic.GEOMETRY_2D, "alpha_i = (n - 2)*pi/n", v("alpha_i", ANGLE, P), v("n", DIMENSIONLESS, P)),
        f("ellipse_perimeter", Topic.GEOMETRY_2D, "P_e = pi*(3*(a + b) - sqrt((3*a + b)*(a + 3*b)))", v("P_e", LENGTH, P), v("a", LENGTH, P), v("b", LENGTH, P)),
        f("annulus_area", Topic.GEOMETRY_2D, "A = pi*(R^2 - r^2)", v("A", AREA), v("R", LENGTH, P), v("r", LENGTH, P)),
        f("triangle_inradius", Topic.GEOMETRY_2D, "r = 2*A/(a + b + c)", v("r", LENGTH, P), v("A", AREA), v("a", LENGTH, P), v("b", LENGTH, P), v("c", LENGTH, P)),
        f("triangle_circumradius", Topic.GEOMETRY_2D, "R = a*b*c/(4*A)", v("R", LENGTH, P), v("a", LENGTH, P), v("b", LENGTH, P), v("c", LENGTH, P), v("A", AREA)),
        // ---------------- more mathematics: geometry_3d
        f("cone_area", Topic.GEOMETRY_3D, "A = pi*r*(r + sqrt(r^2 + h^2))", v("A", AREA), v("r", LENGTH, P), v("h", LENGTH, P)),
        f("cone_frustum", Topic.GEOMETRY_3D, "V = pi*h*(R^2 + R*r + r^2)/3", v("V", VOLUME), v("R", LENGTH, P), v("r", LENGTH, P), v("h", LENGTH, P)),
        f("pyramid_frustum", Topic.GEOMETRY_3D, "V = h*(A1 + sqrt(A1*A2) + A2)/3", v("V", VOLUME), v("A1", AREA), v("A2", AREA), v("h", LENGTH, P), premium = true),
        f("cap_volume", Topic.GEOMETRY_3D, "V = pi*h^2*(3*r - h)/3", v("V", VOLUME), v("r", LENGTH, P), v("h", LENGTH, P), premium = true),
        f("torus_volume", Topic.GEOMETRY_3D, "V = 2*pi^2*R*r^2", v("V", VOLUME), v("R", LENGTH, P), v("r", LENGTH, P), premium = true),
        f("torus_area", Topic.GEOMETRY_3D, "A = 4*pi^2*R*r", v("A", AREA), v("R", LENGTH, P), v("r", LENGTH, P), premium = true),
        f("ellipsoid_volume", Topic.GEOMETRY_3D, "V = 4*pi*a*b*c/3", v("V", VOLUME), v("a", LENGTH, P), v("b", LENGTH, P), v("c", LENGTH, P), premium = true),
        f("tetra_volume", Topic.GEOMETRY_3D, "V = sqrt(2)*a^3/12", v("V", VOLUME), v("a", LENGTH, P)),
        f("tetra_area", Topic.GEOMETRY_3D, "A = sqrt(3)*a^2", v("A", AREA), v("a", LENGTH, P)),
        f("octa_volume", Topic.GEOMETRY_3D, "V = sqrt(2)*a^3/3", v("V", VOLUME), v("a", LENGTH, P)),
        f("octa_area", Topic.GEOMETRY_3D, "A = 2*sqrt(3)*a^2", v("A", AREA), v("a", LENGTH, P)),
        // ---------------- more mathematics: trigonometry
        f("double_sin", Topic.TRIGONOMETRY, "S = 2*sin(alpha)*cos(alpha)", v("S", DIMENSIONLESS, ANY), v("alpha", ANGLE, P)),
        f("double_cos", Topic.TRIGONOMETRY, "K = cos(alpha)^2 - sin(alpha)^2", v("K", DIMENSIONLESS, ANY), v("alpha", ANGLE, P)),
        f("double_tan", Topic.TRIGONOMETRY, "T = 2*tan(alpha)/(1 - tan(alpha)^2)", v("T", DIMENSIONLESS, ANY), v("alpha", ANGLE, P)),
        f("half_sin", Topic.TRIGONOMETRY, "S_h = sqrt((1 - cos(alpha))/2)", v("S_h", DIMENSIONLESS, NN), v("alpha", ANGLE, P)),
        f("angle_sum_sin", Topic.TRIGONOMETRY, "S = sin(alpha)*cos(beta) + cos(alpha)*sin(beta)", v("S", DIMENSIONLESS, ANY), v("alpha", ANGLE, P), v("beta", ANGLE, P)),
        f("angle_sum_cos", Topic.TRIGONOMETRY, "K = cos(alpha)*cos(beta) - sin(alpha)*sin(beta)", v("K", DIMENSIONLESS, ANY), v("alpha", ANGLE, P), v("beta", ANGLE, P)),
        f("sum_to_product", Topic.TRIGONOMETRY, "P_s = 2*sin((alpha + beta)/2)*cos((alpha - beta)/2)", v("P_s", DIMENSIONLESS, ANY), v("alpha", ANGLE, P), v("beta", ANGLE, P), premium = true),
        f("rad_to_deg", Topic.TRIGONOMETRY, "d_g = r_d*180/pi", v("d_g", DIMENSIONLESS, ANY), v("r_d", DIMENSIONLESS, ANY)),
        // ---------------- more mathematics: coordinate
        f("distance3d", Topic.COORDINATE, "d = sqrt((x2 - x1)^2 + (y2 - y1)^2 + (z2 - z1)^2)", v("d", DIMENSIONLESS, NN), v("x1", DIMENSIONLESS, ANY), v("y1", DIMENSIONLESS, ANY), v("z1", DIMENSIONLESS, ANY), v("x2", DIMENSIONLESS, ANY), v("y2", DIMENSIONLESS, ANY), v("z2", DIMENSIONLESS, ANY)),
        f("midpoint", Topic.COORDINATE, "x_m = (x1 + x2)/2", v("x_m", DIMENSIONLESS, ANY), v("x1", DIMENSIONLESS, ANY), v("x2", DIMENSIONLESS, ANY)),
        f("point_line_distance", Topic.COORDINATE, "d = abs(a*x0 + b*y0 + c)/sqrt(a^2 + b^2)", v("d", DIMENSIONLESS, NN), v("a", DIMENSIONLESS, ANY), v("b", DIMENSIONLESS, ANY), v("c", DIMENSIONLESS, ANY), v("x0", DIMENSIONLESS, ANY), v("y0", DIMENSIONLESS, ANY)),
        f("dot2d", Topic.COORDINATE, "p = x1*x2 + y1*y2", v("p", DIMENSIONLESS, ANY), v("x1", DIMENSIONLESS, ANY), v("y1", DIMENSIONLESS, ANY), v("x2", DIMENSIONLESS, ANY), v("y2", DIMENSIONLESS, ANY)),
        f("angle2d", Topic.COORDINATE, "theta = acos((x1*x2 + y1*y2)/(sqrt(x1^2 + y1^2)*sqrt(x2^2 + y2^2)))", v("theta", ANGLE, P), v("x1", DIMENSIONLESS, ANY), v("y1", DIMENSIONLESS, ANY), v("x2", DIMENSIONLESS, ANY), v("y2", DIMENSIONLESS, ANY)),
        // ---------------- more mathematics: sequences
        f("arith_term", Topic.SEQUENCES, "a_n = a1 + (n - 1)*d", v("a_n", DIMENSIONLESS, ANY), v("a1", DIMENSIONLESS, ANY), v("n", DIMENSIONLESS, P), v("d", DIMENSIONLESS, ANY)),
        f("arith_sum", Topic.SEQUENCES, "S_n = n*(a1 + a_n)/2", v("S_n", DIMENSIONLESS, ANY), v("n", DIMENSIONLESS, P), v("a1", DIMENSIONLESS, ANY), v("a_n", DIMENSIONLESS, ANY)),
        f("geo_term", Topic.SEQUENCES, "a_n = a1*q^(n - 1)", v("a_n", DIMENSIONLESS, ANY), v("a1", DIMENSIONLESS, ANY), v("q", DIMENSIONLESS, P), v("n", DIMENSIONLESS, P)),
        f("geo_sum", Topic.SEQUENCES, "S_n = a1*(1 - q^n)/(1 - q)", v("S_n", DIMENSIONLESS, ANY), v("a1", DIMENSIONLESS, ANY), v("q", DIMENSIONLESS, P), v("n", DIMENSIONLESS, P)),
        f("geo_inf", Topic.SEQUENCES, "S_s = a1/(1 - q)", v("S_s", DIMENSIONLESS, ANY), v("a1", DIMENSIONLESS, ANY), v("q", DIMENSIONLESS, ANY)),
        f("sum_naturals", Topic.SEQUENCES, "S_n = n*(n + 1)/2", v("S_n", DIMENSIONLESS, P), v("n", DIMENSIONLESS, P)),
        f("sum_squares", Topic.SEQUENCES, "S_n = n*(n + 1)*(2*n + 1)/6", v("S_n", DIMENSIONLESS, P), v("n", DIMENSIONLESS, P)),
        // ---------------- more mathematics: probability
        f("cond_prob", Topic.PROBABILITY, "P_AgB = P_AnB/P_B", v("P_AgB", RATE, NN), v("P_AnB", RATE, NN), v("P_B", RATE, P)),
        f("bayes", Topic.PROBABILITY, "P_AgB = P_BgA*P_A/P_B", v("P_AgB", RATE, NN), v("P_BgA", RATE, NN), v("P_A", RATE, P), v("P_B", RATE, P), premium = true),
        f("z_score", Topic.PROBABILITY, "z = (x - mu)/sigma", v("z", DIMENSIONLESS, ANY), v("x", DIMENSIONLESS, ANY), v("mu", DIMENSIONLESS, ANY), v("sigma", DIMENSIONLESS, P)),
        f("std_error", Topic.PROBABILITY, "SE = sigma/sqrt(n)", v("SE", DIMENSIONLESS, P), v("sigma", DIMENSIONLESS, P), v("n", DIMENSIONLESS, P)),
        f("binom_mean", Topic.PROBABILITY, "E_b = n*p", v("E_b", DIMENSIONLESS, NN), v("n", DIMENSIONLESS, P), v("p", RATE, NN)),
        f("binom_var", Topic.PROBABILITY, "V_b = n*p*(1 - p)", v("V_b", DIMENSIONLESS, NN), v("n", DIMENSIONLESS, P), v("p", RATE, NN)),
        f("normal_pdf", Topic.PROBABILITY, "f_x = e^(-(x - mu)^2/(2*sigma^2))/(sigma*sqrt(2*pi))", v("f_x", DIMENSIONLESS, P), v("x", DIMENSIONLESS, ANY), v("mu", DIMENSIONLESS, ANY), v("sigma", DIMENSIONLESS, P), premium = true),
        // ---------------- more mathematics: finance
        f("exp_growth", Topic.FINANCE, "y = y0*(1 + r_g)^t", v("y", DIMENSIONLESS, P), v("y0", DIMENSIONLESS, P), v("r_g", RATE, NN), v("t", DIMENSIONLESS, NN)),
        f("exp_decay", Topic.FINANCE, "y = y0*(1 - r_g)^t", v("y", DIMENSIONLESS, P), v("y0", DIMENSIONLESS, P), v("r_g", RATE, NN), v("t", DIMENSIONLESS, NN)),
        f("doubling_time", Topic.FINANCE, "t_d = ln(2)/ln(1 + r_g)", v("t_d", DIMENSIONLESS, P), v("r_g", RATE, P)),
        f("loan_payment", Topic.FINANCE, "pmt = L_0*r_m/(1 - (1 + r_m)^(-n_p))", v("pmt", MONEY, P), v("L_0", MONEY, P), v("r_m", RATE, P), v("n_p", DIMENSIONLESS, P), premium = true),
    )

    val byId = all.associateBy { it.id }
    fun byTopic(t: Topic) = all.filter { it.topic == t }
}

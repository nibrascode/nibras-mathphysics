package com.nibrascode.mathphysics.ui.sim

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.core.Exactness
import com.nibrascode.mathphysics.engine.physics.RefNote
import com.nibrascode.mathphysics.engine.physics.RefTable
import com.nibrascode.mathphysics.engine.physics.ReferenceData
import com.nibrascode.mathphysics.engine.sim.Collisions
import com.nibrascode.mathphysics.engine.sim.InclineRun
import com.nibrascode.mathphysics.engine.sim.ThermalContact
import com.nibrascode.mathphysics.engine.three.Face
import com.nibrascode.mathphysics.engine.three.Mesh
import com.nibrascode.mathphysics.engine.three.Meshes
import com.nibrascode.mathphysics.engine.three.V3
import com.nibrascode.mathphysics.ui.common.*
import com.nibrascode.mathphysics.ui.i18n.L10n
import com.nibrascode.mathphysics.ui.three.*
import kotlin.math.*

// Shared helpers for the three labs ------------------------------------------------------------

private fun refValue(table: RefTable, item: String, note: RefNote = RefNote.NONE): Double =
    ReferenceData.all.first { it.table == table && it.item == item && it.note == note }.valueSI

@Composable
private fun itemName(key: String): String {
    val res = androidx.compose.ui.platform.LocalResources.current
    return key.split('+').joinToString(" – ") { k -> L10n.refItem(k)?.let { res.getString(it) } ?: k }
}

private fun rotXZ(p: V3, th: Double) = V3(p.x * cos(th) - p.z * sin(th), p.y, p.x * sin(th) + p.z * cos(th))

/** Cold → hot colour ramp (blue, pale, orange, red) for temperatures between [lo] and [hi]. */
fun heatColor(t: Double, lo: Double, hi: Double): Color {
    val f = if (hi - lo < 1e-9) 0.5f else ((t - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f)
    val stops = listOf(Color(0xFF1565C0), Color(0xFF64B5F6), Color(0xFFFFE0B2), Color(0xFFFF8A65), Color(0xFFC62828))
    val x = f * (stops.size - 1); val i = x.toInt().coerceAtMost(stops.size - 2); val r = x - i
    val a = stops[i]; val b = stops[i + 1]
    return Color(a.red + (b.red - a.red) * r, a.green + (b.green - a.green) * r, a.blue + (b.blue - a.blue) * r, 1f)
}

/** A stacked horizontal energy bar: each part as a share of [total]. */
@Composable
private fun EnergyBar(parts: List<Pair<String, Pair<Double, Color>>>, total: Double) {
    val env = LocalEnv.current
    Canvas(Modifier.fillMaxWidth().height(22.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        var x = 0f
        parts.forEach { (_, p) -> val w = if (total > 0) (p.first / total).toFloat().coerceIn(0f, 1f) * size.width else 0f; drawRect(p.second, Offset(x, 0f), Size(w, size.height)); x += w }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        parts.forEach { (label, p) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(p.second)); Spacer(Modifier.width(4.dp))
                Text("$label ${env.fmt(p.first)} J", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Seconds of lab time since the inputs last changed, looping every [period] seconds. */
@Composable
private fun loopTime(running: Boolean, period: Double, vararg keys: Any?): Double {
    val now = animatedTime(running)
    var t0 by remember(*keys) { mutableDoubleStateOf(-1.0) }
    if (t0 < 0) t0 = now
    return if (period <= 0) 0.0 else (now - t0) % period
}

// Inclined plane ------------------------------------------------------------------------------

private val SURFACES = listOf("wood+wood", "rubber+concrete", "steel+steel", "aluminium+steel", "glass+glass", "ice+ice", "teflon+teflon")

@Composable
fun InclineLab() {
    val env = LocalEnv.current
    var m by rememberSaveable { mutableStateOf(2f) }
    var ang by rememberSaveable { mutableStateOf(25f) }
    var surface by rememberSaveable { mutableStateOf("wood+wood") }
    var muS by rememberSaveable { mutableStateOf(0.5f) }
    var muK by rememberSaveable { mutableStateOf(0.3f) }
    var v0 by rememberSaveable { mutableStateOf(6f) }
    var len by rememberSaveable { mutableStateOf(8f) }
    var s0 by rememberSaveable { mutableStateOf(0f) }
    val running = rememberPlaying()
    val start = s0.coerceAtMost(len)
    val run = remember(m, ang, muS, muK, v0, len, start) { InclineRun(m.d(), Math.toRadians(ang.d()), muS.d(), min(muK, muS).d(), v0.d(), start.d(), len.d()) }
    val period = min(run.tEnd, 14.0) + 1.6
    val t = loopTime(running.value, period, run).coerceAtMost(run.tEnd)
    val st = run.at(t)
    val th = Math.toRadians(ang.d())

    SectionTitle(stringResource(R.string.fig_live))
    val view = rememberViewState(distance = 15.0, yaw = -0.35, pitch = 0.32)
    val scene = run {
        val L = len.d(); val lc = L * cos(th); val ls = L * sin(th); val w = 1.4
        val c = V3(lc / 2, 0.0, ls / 3)
        fun at(p: V3) = p - c
        val wedge = Mesh(listOf(V3(0.0, -w, 0.0), V3(lc, -w, 0.0), V3(lc, -w, ls), V3(0.0, w, 0.0), V3(lc, w, 0.0), V3(lc, w, ls)).map(::at),
            listOf(intArrayOf(0, 1, 2), intArrayOf(3, 5, 4), intArrayOf(0, 3, 4, 1), intArrayOf(1, 4, 5, 2), intArrayOf(0, 2, 5, 3)).map { Face(it) },
            listOf(0 to 1, 1 to 2, 2 to 0, 3 to 4, 4 to 5, 5 to 3, 0 to 3, 1 to 4, 2 to 5))
        val bw = 0.9 * cbrt(m / 2.0); val bh = bw * 0.6
        val centre = at(V3(st.s * cos(th) - sin(th) * bh / 2, 0.0, st.s * sin(th) + cos(th) * bh / 2))
        val block = Meshes.box(bw, 0.9, bh).mapped { rotXZ(it, th) + centre }
        val weight = m * 9.80665; val k = 1.6 / weight
        val along = V3(cos(th), 0.0, sin(th)); val normalDir = V3(-sin(th), 0.0, cos(th))
        val friction = when (st.phase) {
            InclineRun.Phase.UP -> along * (-run.frictionForce)
            InclineRun.Phase.DOWN -> along * run.frictionForce
            InclineRun.Phase.STUCK -> along * (weight * sin(th))   // static friction balances the slope component
            InclineRun.Phase.AT_END -> V3.ZERO
        }
        val arrows = buildList {
            add(SceneArrow(centre, centre + V3(0.0, 0.0, -weight * k), Color(0xFF6D4C41), "mg"))
            add(SceneArrow(centre, centre + normalDir * (weight * cos(th) * k), Color(0xFF43A047), "N"))
            if (friction.norm > 1e-9) add(SceneArrow(centre, centre + friction * k, Color(0xFFE53935), "f"))
            if (abs(st.v) > 1e-6) add(SceneArrow(centre + normalDir * (bh * 0.9), centre + normalDir * (bh * 0.9) + along * (st.v * 0.35), Scenes3D.Velocity, "v"))
        }
        Scene(meshes = listOf(SceneMesh(wedge, Scenes3D.Wood, smooth = false, edges = true, material = Material.MATTE), SceneMesh(block, Color(0xFF1E88E5), edges = true, smooth = false, material = Material.GLOSSY, closed = true)),
            arrows = arrows, floor = listOf(Scenes3D.floor(-1.5 - lc / 2, lc / 2 + 1.5, -2.5, 2.5, -ls / 3)))
    }
    Viewport3D(scene, view, height = 300.dp, playing = running)
    EnergyBar(listOf(
        stringResource(R.string.lab_ke) to (st.kinetic(m.d()) to Color(0xFF1E88E5)),
        stringResource(R.string.lab_pe) to (run.potential(st.s) to Color(0xFF43A047)),
        stringResource(R.string.lab_heat_friction) to (st.heat to Color(0xFFE53935)),
    ), run.initialEnergy)
    PlayPause(running)
    SectionTitle(stringResource(R.string.fig_adjust))
    Text(stringResource(R.string.lab_surface), style = MaterialTheme.typography.labelLarge)
    ChipRow(SURFACES, surface, { itemName(it) }) {
        surface = it
        muS = refValue(RefTable.FRICTION, it, RefNote.STATIC).toFloat(); muK = refValue(RefTable.FRICTION, it, RefNote.KINETIC).toFloat()
    }
    LabeledSlider(stringResource(R.string.p_mu_s), muS, 0f..1.2f, env.fmt(muS.d())) { muS = (it * 100).roundToInt() / 100f }
    LabeledSlider(stringResource(R.string.p_mu_k), muK, 0f..1.2f, env.fmt(muK.d())) { muK = (it * 100).roundToInt() / 100f }
    LabeledSlider(stringResource(R.string.p_angle), ang, 0f..60f, "${ang.roundToInt()}°") { ang = it.roundToInt().toFloat() }
    LabeledSlider(stringResource(R.string.p_mass) + " (kg)", m, 0.2f..20f, env.fmt(m.d())) { m = (it * 10).roundToInt() / 10f }
    LabeledSlider(stringResource(R.string.lab_launch_speed) + " (m/s)", v0, -6f..12f, env.fmt(v0.d())) { v0 = (it * 10).roundToInt() / 10f }
    LabeledSlider(stringResource(R.string.lab_slope_length) + " (m)", len, 2f..15f, env.fmt(len.d())) { len = it.roundToInt().toFloat() }
    LabeledSlider(stringResource(R.string.lab_start_position) + " (m)", start, 0f..len, env.fmt(start.d())) { s0 = (it * 10).roundToInt() / 10f }
    ResultCard(stringResource(R.string.label_results), Exactness.EXACT) {
        Text(stringResource(when (st.phase) {
            InclineRun.Phase.UP -> R.string.lab_phase_up; InclineRun.Phase.DOWN -> R.string.lab_phase_down
            InclineRun.Phase.STUCK -> R.string.lab_phase_stuck; InclineRun.Phase.AT_END -> R.string.lab_phase_end
        }), style = MaterialTheme.typography.labelLarge)
        ValueRow("t, s, v", "${env.fmt(t)} s, ${env.fmt(st.s)} m, ${env.fmt(st.v)} m/s")
        ValueRow(stringResource(R.string.lab_accel_up), "${env.fmt(run.aUp)} m/s²")
        ValueRow(stringResource(R.string.lab_accel_down), if (run.holds) "0 m/s² (tan θ ≤ μs)" else "${env.fmt(run.aDown)} m/s²")
        ValueRow(stringResource(R.string.o_normal), "${env.fmt(m * 9.80665 * cos(th))} N")
        ValueRow(stringResource(R.string.o_friction) + " (μk·N)", "${env.fmt(run.frictionForce)} N")
        ValueRow(stringResource(R.string.lab_total), "${env.fmt(run.initialEnergy)} J = KE + PE + Q")
        if (muK > muS) Text(stringResource(R.string.sim_mu_note), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.lab_incline_note), style = MaterialTheme.typography.bodySmall)
    }
}

// Collisions ----------------------------------------------------------------------------------

@Composable
fun CollisionLab() {
    val env = LocalEnv.current
    var twoD by rememberSaveable { mutableStateOf(false) }
    var m1 by rememberSaveable { mutableStateOf(2f) }
    var m2 by rememberSaveable { mutableStateOf(1f) }
    var u1 by rememberSaveable { mutableStateOf(3f) }
    var u2 by rememberSaveable { mutableStateOf(-1f) }
    var e by rememberSaveable { mutableStateOf(1f) }
    var b by rememberSaveable { mutableStateOf(0.3f) }
    val running = rememberPlaying()
    ChipRow(listOf(false, true), twoD, { stringResource(if (it) R.string.lab_2d else R.string.lab_1d) }) { twoD = it }
    SectionTitle(stringResource(R.string.fig_live))
    val view = rememberViewState(distance = 13.0, yaw = -0.25, pitch = if (twoD) 0.85 else 0.35)
    LaunchedEffect(twoD) { view.camera = view.camera.copy(pitch = if (twoD) 0.85 else 0.35) }
    val red = Color(0xFFE53935); val blue = Color(0xFF1E88E5)
    val before: List<Pair<Double, Double>>; val after: List<Pair<Double, Double>>?
    if (!twoD) {
        val w1 = 0.7 * cbrt(m1.d()); val w2 = 0.7 * cbrt(m2.d())
        val tr = remember(m1, m2, u1, u2, e) { Collisions.Track(m1.d(), u1.d(), m2.d(), u2.d(), e.d(), -3.5, 1.5, w1, w2) }
        val period = (tr.tContact ?: 3.0) + 3.0
        val t = loopTime(running.value, period, tr)
        val (x1, x2) = tr.positions(t); val (v1, v2) = tr.velocities(t)
        val xcm = (m1 * x1 + m2 * x2) / (m1 + m2)
        fun cart(x: Double, w: Double, c: Color) = SceneMesh(Meshes.box(w, 0.8, 0.5 * cbrt(w)).moved(V3(x, 0.0, 0.3)), c, edges = true, smooth = false, material = Material.GLOSSY, closed = true)
        val vis = { x: Double -> abs(x) < 9 }
        Viewport3D(Scene(
            meshes = listOfNotNull(SceneMesh(Meshes.box(18.0, 0.3, 0.05).moved(V3(0.0, 0.0, 0.02)), Scenes3D.Metal, material = Material.METAL, closed = true),
                cart(x1, w1, red).takeIf { vis(x1) }, cart(x2, w2, blue).takeIf { vis(x2) }),
            arrows = listOfNotNull(
                SceneArrow(V3(x1, 0.0, 0.9), V3(x1 + v1 * 0.5, 0.0, 0.9), red, "v₁").takeIf { abs(v1) > 1e-6 && vis(x1) },
                SceneArrow(V3(x2, 0.0, 0.9), V3(x2 + v2 * 0.5, 0.0, 0.9), blue, "v₂").takeIf { abs(v2) > 1e-6 && vis(x2) }),
            balls = listOfNotNull(SceneBall(V3(xcm, 0.0, 1.35), 0.1, Gold, glow = true).takeIf { vis(xcm) }),
            floor = listOf(Scenes3D.floor(-9.0, 9.0, -2.0, 2.0, 0.0, nx = 18, ny = 4))), view, height = 280.dp, playing = running)
        before = listOf(u1.d() to 0.0, u2.d() to 0.0); after = if (tr.tContact != null) listOf(tr.after.first to 0.0, tr.after.second to 0.0) else null
    } else {
        val r1 = 0.3 * cbrt(m1.d()); val r2 = 0.3 * cbrt(m2.d())
        val table = remember(m1, m2, u1, e, b) { Collisions.Table(Collisions.Puck(m1.d(), r1, -4.0, b.d() * (r1 + r2), u1.d(), 0.0), Collisions.Puck(m2.d(), r2, 0.0, 0.0, 0.0, 0.0), e.d()) }
        val period = (table.tContact ?: (8.0 / u1)) + 3.0
        val t = loopTime(running.value, period, table)
        val (p, q) = table.at(t)
        fun puck(pk: Collisions.Puck, c: Color) = SceneMesh(Meshes.frustum(pk.r, pk.r, 0.18, 32).moved(V3(pk.x, pk.y, 0.09)), c, material = Material.GLOSSY, closed = true)
        fun trail(f: (Double) -> Collisions.Puck, c: Color) = SceneLine((0..24).map { k -> val tt = max(0.0, t - 1.6 * (24 - k) / 24); f(tt).let { V3(it.x, it.y, 0.02) } }, c.copy(alpha = 0.8f), 5f, fade = true)
        Viewport3D(Scene(
            meshes = listOf(puck(p, red), puck(q, blue)),
            lines = listOf(trail({ table.at(it).first }, red), trail({ table.at(it).second }, blue)),
            arrows = listOfNotNull(
                SceneArrow(V3(p.x, p.y, 0.3), V3(p.x + p.vx * 0.5, p.y + p.vy * 0.5, 0.3), red, "v₁").takeIf { hypot(p.vx, p.vy) > 1e-6 },
                SceneArrow(V3(q.x, q.y, 0.3), V3(q.x + q.vx * 0.5, q.y + q.vy * 0.5, 0.3), blue, "v₂").takeIf { hypot(q.vx, q.vy) > 1e-6 }),
            floor = listOf(Scenes3D.floor(-6.0, 6.0, -4.0, 4.0, 0.0, nx = 12, ny = 8, color = Color(0xFF90A4AE)))), view, height = 300.dp, playing = running)
        before = listOf(u1.d() to 0.0, 0.0 to 0.0)
        after = table.after?.let { (pa, pb) -> listOf(pa.vx to pa.vy, pb.vx to pb.vy) }
    }
    PlayPause(running)
    SectionTitle(stringResource(R.string.fig_adjust))
    ChipRow(listOf(1f, 0.5f, 0f), e, { stringResource(when (it) { 1f -> R.string.lab_elastic; 0f -> R.string.lab_perfectly_inelastic; else -> R.string.lab_inelastic }) }) { e = it }
    LabeledSlider(stringResource(R.string.lab_restitution) + " e", e, 0f..1f, env.fmt(e.d())) { e = (it * 20).roundToInt() / 20f }
    LabeledSlider(stringResource(R.string.p_mass) + " m₁ (kg)", m1, 0.2f..5f, env.fmt(m1.d())) { m1 = (it * 10).roundToInt() / 10f }
    LabeledSlider(stringResource(R.string.p_mass) + " m₂ (kg)", m2, 0.2f..5f, env.fmt(m2.d())) { m2 = (it * 10).roundToInt() / 10f }
    LabeledSlider(stringResource(R.string.lab_velocity) + " u₁ (m/s)", u1, if (twoD) 0.5f..5f else -5f..5f, env.fmt(u1.d())) { u1 = (it * 10).roundToInt() / 10f }
    if (!twoD) LabeledSlider(stringResource(R.string.lab_velocity) + " u₂ (m/s)", u2, -5f..5f, env.fmt(u2.d())) { u2 = (it * 10).roundToInt() / 10f }
    else LabeledSlider(stringResource(R.string.lab_offset) + " b/(r₁+r₂)", b, 0f..1.1f, env.fmt(b.d())) { b = (it * 20).roundToInt() / 20f }
    ResultCard(stringResource(R.string.label_results), Exactness.EXACT) {
        val ms = listOf(m1.d(), m2.d())
        fun px(v: List<Pair<Double, Double>>) = ms[0] * v[0].first + ms[1] * v[1].first
        fun py(v: List<Pair<Double, Double>>) = ms[0] * v[0].second + ms[1] * v[1].second
        fun ke(v: List<Pair<Double, Double>>) = (0..1).sumOf { 0.5 * ms[it] * (v[it].first * v[it].first + v[it].second * v[it].second) }
        fun vec(v: Pair<Double, Double>) = if (twoD) "(${env.fmt(v.first)}, ${env.fmt(v.second)}) m/s" else "${env.fmt(v.first)} m/s"
        Text(stringResource(R.string.lab_before), style = MaterialTheme.typography.labelLarge)
        ValueRow("v₁, v₂", vec(before[0]) + "; " + vec(before[1]))
        ValueRow(stringResource(R.string.lab_momentum), if (twoD) "(${env.fmt(px(before))}, ${env.fmt(py(before))}) kg·m/s" else "${env.fmt(px(before))} kg·m/s")
        ValueRow(stringResource(R.string.lab_ke), "${env.fmt(ke(before))} J")
        if (after == null) Text(stringResource(if (twoD) R.string.lab_miss else R.string.lab_never_meet), style = MaterialTheme.typography.bodyMedium)
        else {
            Text(stringResource(R.string.lab_after), style = MaterialTheme.typography.labelLarge)
            ValueRow("v₁′, v₂′", vec(after[0]) + "; " + vec(after[1]))
            ValueRow(stringResource(R.string.lab_momentum), if (twoD) "(${env.fmt(px(after))}, ${env.fmt(py(after))}) kg·m/s" else "${env.fmt(px(after))} kg·m/s")
            ValueRow(stringResource(R.string.lab_ke), "${env.fmt(ke(after))} J")
            ValueRow(stringResource(R.string.lab_ke_lost), "${env.fmt(ke(before) - ke(after))} J (${env.fmt(100 * (1 - ke(after) / ke(before)))} %)")
            if (twoD) {
                fun deg(v: Pair<Double, Double>) = if (hypot(v.first, v.second) < 1e-9) "–" else "${env.fmt(Math.toDegrees(atan2(v.second, v.first)))}°"
                ValueRow(stringResource(R.string.lab_directions), deg(after[0]) + "; " + deg(after[1]))
            }
        }
        Text(stringResource(R.string.lab_e_note), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.lab_cm_note), style = MaterialTheme.typography.bodySmall)
    }
}

// Heat transfer -------------------------------------------------------------------------------

private val BODIES = listOf("water", "aluminium", "iron", "copper", "lead", "gold", "glass", "concrete")
private val RODS = listOf("copper", "aluminium", "steel", "glass", "wood", "silver")

@Composable
fun HeatLab() {
    val env = LocalEnv.current
    var mat1 by rememberSaveable { mutableStateOf("copper") }
    var mat2 by rememberSaveable { mutableStateOf("water") }
    var rod by rememberSaveable { mutableStateOf("copper") }
    var m1 by rememberSaveable { mutableStateOf(1f) }
    var m2 by rememberSaveable { mutableStateOf(1f) }
    var t1 by rememberSaveable { mutableStateOf(90f) }
    var t2 by rememberSaveable { mutableStateOf(15f) }
    var rodL by rememberSaveable { mutableStateOf(0.2f) }
    var rodD by rememberSaveable { mutableStateOf(2f) }
    val running = rememberPlaying()
    val tc = remember(mat1, mat2, rod, m1, m2, t1, t2, rodL, rodD) {
        ThermalContact(m1.d(), refValue(RefTable.SPECIFIC_HEAT, mat1), t1.d(), m2.d(), refValue(RefTable.SPECIFIC_HEAT, mat2), t2.d(),
            refValue(RefTable.THERMAL_CONDUCTIVITY, rod), PI * (rodD / 200.0).pow(2), rodL.d())
    }
    // 5 τ of lab time are shown in 8 s of animation, then it rests for 2 s and starts again
    val loop = loopTime(running.value, 10.0, tc)
    val t = (loop / 8.0).coerceAtMost(1.0) * 5 * tc.tau
    val lo = min(t1, t2).d(); val hi = max(t1, t2).d()
    val T1 = tc.temp1(t); val T2 = tc.temp2(t)

    SectionTitle(stringResource(R.string.fig_live))
    val view = rememberViewState(distance = 9.0, yaw = -0.45, pitch = 0.4)
    val scene = run {
        val side1 = cbrt(m1 / refValue(RefTable.DENSITY, mat1)); val side2 = cbrt(m2 / refValue(RefTable.DENSITY, mat2))
        val s = 1.5 / max(side1, side2)
        val a = (side1 * s).coerceAtLeast(0.35); val bb = (side2 * s).coerceAtLeast(0.35)
        val rodLen = 1.2 + 2.0 * rodL / 1.0; val rr = 0.05 + 0.05 * rodD
        val xa = -(rodLen / 2 + a / 2); val xb = rodLen / 2 + bb / 2
        val zRod = 0.45
        val n = 14
        val segs = (0 until n).map { i ->
            val f0 = i.toDouble() / n; val f1 = (i + 1.0) / n
            SceneMesh(Meshes.cylinderBetween(V3(-rodLen / 2 + rodLen * f0, 0.0, zRod), V3(-rodLen / 2 + rodLen * f1, 0.0, zRod), rr, 16),
                heatColor(tc.rodTemp(t, (f0 + f1) / 2), lo, hi), material = Material.METAL)
        }
        val hotLeft = T1 >= T2
        val p = abs(tc.power(t))
        Scene(
            meshes = listOf(
                SceneMesh(Meshes.box(a, a, a).moved(V3(xa, 0.0, a / 2)), heatColor(T1, lo, hi), edges = true, smooth = false, material = Material.SATIN, closed = true),
                SceneMesh(Meshes.box(bb, bb, bb).moved(V3(xb, 0.0, bb / 2)), heatColor(T2, lo, hi), edges = true, smooth = false, material = Material.SATIN, closed = true),
            ) + segs,
            arrows = listOfNotNull(if (p > 1e-9 && abs(T1 - T2) > 0.05 * (hi - lo + 1e-9)) {
                val from = V3(if (hotLeft) -rodLen / 3 else rodLen / 3, 0.0, zRod + 0.55); val to = V3(if (hotLeft) rodLen / 3 else -rodLen / 3, 0.0, zRod + 0.55)
                SceneArrow(from, to, Color(0xFFFF7043), "Q̇ = ${env.fmt(p)} W")
            } else null),
            floor = listOf(Scenes3D.floor(-4.0, 4.0, -2.0, 2.0, 0.0, color = Color(0xFFB0BEC5))),
        )
    }
    Viewport3D(scene, view, height = 280.dp, playing = running)
    TemperatureChart(tc, t, lo, hi)
    PlayPause(running)
    SectionTitle(stringResource(R.string.fig_adjust))
    Text(stringResource(R.string.lab_body1), style = MaterialTheme.typography.labelLarge)
    ChipRow(BODIES, mat1, { itemName(it) }) { mat1 = it }
    LabeledSlider(stringResource(R.string.p_mass) + " m₁ (kg)", m1, 0.1f..5f, env.fmt(m1.d())) { m1 = (it * 10).roundToInt() / 10f }
    LabeledSlider(stringResource(R.string.lab_temperature) + " T₁ (°C)", t1, -20f..300f, "${t1.roundToInt()} °C") { t1 = it.roundToInt().toFloat() }
    Text(stringResource(R.string.lab_body2), style = MaterialTheme.typography.labelLarge)
    ChipRow(BODIES, mat2, { itemName(it) }) { mat2 = it }
    LabeledSlider(stringResource(R.string.p_mass) + " m₂ (kg)", m2, 0.1f..5f, env.fmt(m2.d())) { m2 = (it * 10).roundToInt() / 10f }
    LabeledSlider(stringResource(R.string.lab_temperature) + " T₂ (°C)", t2, -20f..300f, "${t2.roundToInt()} °C") { t2 = it.roundToInt().toFloat() }
    Text(stringResource(R.string.lab_rod), style = MaterialTheme.typography.labelLarge)
    ChipRow(RODS, rod, { itemName(it) }) { rod = it }
    LabeledSlider(stringResource(R.string.p_length) + " (m)", rodL, 0.05f..1f, env.fmt(rodL.d())) { rodL = (it * 100).roundToInt() / 100f }
    LabeledSlider(stringResource(R.string.lab_diameter) + " (cm)", rodD, 0.5f..5f, env.fmt(rodD.d())) { rodD = (it * 10).roundToInt() / 10f }
    ResultCard(stringResource(R.string.label_results), Exactness.APPROXIMATE) {
        ValueRow(stringResource(R.string.lab_teq), "${env.fmt(tc.equilibrium)} °C")
        ValueRow(stringResource(R.string.lab_heat_total), "${env.fmt(abs(tc.totalHeat))} J")
        ValueRow(stringResource(R.string.lab_capacity) + " C₁, C₂", "${env.fmt(tc.cap1)}, ${env.fmt(tc.cap2)} J/K")
        ValueRow(stringResource(R.string.lab_conductance) + " G = kA/L", "${env.fmt(tc.conductance)} W/K")
        ValueRow(stringResource(R.string.lab_tau), timeText(tc.tau, env))
        ValueRow(stringResource(R.string.lab_half_time), timeText(tc.timeToFraction(0.5), env))
        Text("t = " + timeText(t, env), style = MaterialTheme.typography.labelLarge)
        ValueRow("T₁, T₂", "${env.fmt(T1)} °C, ${env.fmt(T2)} °C")
        ValueRow(stringResource(R.string.lab_power_now), "${env.fmt(abs(tc.power(t)))} W")
        ValueRow(stringResource(R.string.lab_heat_so_far), "${env.fmt(abs(tc.heat(t)))} J")
        Text(stringResource(R.string.lab_heat_note), style = MaterialTheme.typography.bodySmall)
    }
}

private fun timeText(s: Double, env: AppEnv): String = when {
    s < 120 -> "${env.fmt(s)} s"
    s < 7200 -> "${env.fmt(s / 60)} min"
    s < 172800 -> "${env.fmt(s / 3600)} h"
    else -> "${env.fmt(s / 86400)} d"
}

@Composable
private fun TemperatureChart(tc: ThermalContact, now: Double, lo: Double, hi: Double) {
    val c1 = heatColor(hi, lo, hi); val c2 = heatColor(lo, lo, hi); val grid = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    Canvas(Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        val pad = 10f * density; val w = size.width - 2 * pad; val h = size.height - 2 * pad
        val tMax = 5 * tc.tau; val span = (hi - lo).coerceAtLeast(1e-9)
        fun p(t: Double, temp: Double) = Offset(pad + (t / tMax * w).toFloat(), pad + ((hi - temp) / span * h).toFloat())
        drawLine(grid, p(0.0, tc.equilibrium), p(tMax, tc.equilibrium), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)))
        for ((f, col) in listOf<Pair<(Double) -> Double, Color>>({ x: Double -> tc.temp1(x) } to (if (tc.t1 >= tc.t2) c1 else c2), { x: Double -> tc.temp2(x) } to (if (tc.t2 > tc.t1) c1 else c2))) {
            val path = Path(); for (k in 0..100) { val tt = tMax * k / 100; val o = p(tt, f(tt)); if (k == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
            drawPath(path, col, style = Stroke(3f * density))
        }
        val x = p(now.coerceAtMost(tMax), lo).x
        drawLine(grid, Offset(x, pad), Offset(x, pad + h), 2f)
    }
}

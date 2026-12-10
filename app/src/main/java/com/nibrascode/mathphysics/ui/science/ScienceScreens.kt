package com.nibrascode.mathphysics.ui.science

import com.nibrascode.mathphysics.ui.ar.ArActivity
import com.nibrascode.mathphysics.ui.ar.ArButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.core.Exactness
import com.nibrascode.mathphysics.engine.science.*
import com.nibrascode.mathphysics.engine.three.*
import com.nibrascode.mathphysics.ui.common.*
import com.nibrascode.mathphysics.ui.sim.*
import com.nibrascode.mathphysics.ui.three.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.*

private data class SciTool(val id: String, val title: Int, val icon: ImageVector)
private data class SciModule(val title: Int, val tools: List<SciTool>)

private val MODULES = listOf(
    SciModule(R.string.sci_chem, listOf(SciTool("molecules", R.string.sci_molecules, Icons.Default.Hub))),
    SciModule(R.string.sci_em, listOf(
        SciTool("efield", R.string.sci_efield, Icons.Default.Bolt),
        SciTool("bfield", R.string.sci_bfield, Icons.Default.Explore),
        SciTool("dc", R.string.sci_dc, Icons.Default.ElectricalServices),
    )),
    SciModule(R.string.sci_waves, listOf(
        SciTool("interference", R.string.sci_interference, Icons.Default.Waves),
        SciTool("optics", R.string.sci_optics, Icons.Default.Lens),
    )),
    SciModule(R.string.sci_atoms_module, listOf(
        SciTool("periodic", R.string.sci_periodic, Icons.Default.GridView),
        SciTool("constants", R.string.sci_constants, Icons.Default.Tag),
    )),
)

@Composable
fun ScienceHome() {
    val env = LocalEnv.current
    ToolScaffold(stringResource(R.string.sci_title)) {
        MODULES.forEach { m ->
            SectionTitle(stringResource(m.title))
            m.tools.forEach { t ->
                ElevatedCard(Modifier.fillMaxWidth().clickable { env.navigate("science/${t.id}") }) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(t.icon, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(16.dp))
                        Text(stringResource(t.title), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}

@Composable
fun ScienceScreen(id: String) {
    val tool = MODULES.flatMap { it.tools }.firstOrNull { it.id == id } ?: MODULES[0].tools[0]
    FavoriteScreen("science:${tool.id}") { ToolScaffold(stringResource(tool.title)) {
        when (tool.id) {
            "molecules" -> MoleculesPanel(); "efield" -> ChargesPanel(); "bfield" -> MagneticPanel(); "dc" -> DcPanel()
            "interference" -> InterferencePanel(); "periodic" -> PeriodicTablePanel(); "constants" -> ConstantsPanel(); else -> OpticsPanel()
        }
    } }
}

fun scienceTitle(id: String): Int? = MODULES.flatMap { it.tools }.firstOrNull { it.id == id }?.title

// ------------------------------------------------------------------ chemistry
fun moleculeName(id: String): Int = when (id) {
    "H2O" -> R.string.mol_H2O; "CO2" -> R.string.mol_CO2; "CH4" -> R.string.mol_CH4; "NH3" -> R.string.mol_NH3; "O2" -> R.string.mol_O2
    "N2" -> R.string.mol_N2; "HCl" -> R.string.mol_HCl; "C2H5OH" -> R.string.mol_C2H5OH; "C6H6" -> R.string.mol_C6H6; "C2H4" -> R.string.mol_C2H4
    else -> R.string.mol_C2H2
}

fun shapeName(s: MoleculeShape): Int = when (s) {
    MoleculeShape.DIATOMIC -> R.string.shape_DIATOMIC; MoleculeShape.LINEAR -> R.string.shape_LINEAR; MoleculeShape.BENT -> R.string.shape_BENT
    MoleculeShape.TRIGONAL_PLANAR -> R.string.shape_TRIGONAL_PLANAR; MoleculeShape.TRIGONAL_PYRAMIDAL -> R.string.shape_TRIGONAL_PYRAMIDAL
    MoleculeShape.TETRAHEDRAL -> R.string.shape_TETRAHEDRAL; MoleculeShape.PLANAR_RING -> R.string.shape_PLANAR_RING; MoleculeShape.CHAIN -> R.string.shape_CHAIN
}

@Composable
fun MoleculesPanel() {
    val env = LocalEnv.current
    var id by rememberSaveable { mutableStateOf("H2O") }
    val fill = rememberSaveable { mutableStateOf(false) }
    val m = Molecules.byId(id) ?: Molecules.H2O
    ChipRow(Molecules.all.map { it.id }, id, { mid -> Molecules.byId(mid)!!.formula }) { id = it }
    ChipRow(listOf(false, true), fill.value, { stringResource(if (it) R.string.sci_space_fill else R.string.sci_ball_stick) }) { fill.value = it }
    val view = rememberViewState(ScienceScenes.moleculeViewDistance(m, fill.value), pitch = 0.35, autoRotate = true)
    LaunchedEffect(m.id, fill.value) { view.camera = view.camera.copy(distance = ScienceScenes.moleculeViewDistance(m, fill.value), pan = 0.0 to 0.0) }
    val scene = remember(m, fill.value) { ScienceScenes.molecule(m, fill.value) }
    Viewport3D(scene, view, height = 320.dp)
    run { val ctx = LocalContext.current; ArButton { ArActivity.moleculeIntent(ctx, m.id) } }
    ResultCard(stringResource(moleculeName(m.id)) + " · " + m.formula, Exactness.APPROXIMATE) {
        ValueRow(stringResource(R.string.sci_shape), stringResource(shapeName(m.shape)), mono = false)
        ValueRow(stringResource(R.string.sci_molar_mass), "${env.fmt(m.molarMass)} g/mol")
        ValueRow(stringResource(R.string.sci_atoms), m.atoms.groupBy { it.element }.entries.joinToString(", ") { "${it.key.symbol}×${it.value.size}" })
        val angles = m.angleSummary()
        if (angles.isNotEmpty()) {
            Text(stringResource(R.string.sci_bond_angles), style = MaterialTheme.typography.labelLarge)
            angles.forEach { (k, v) -> ValueRow(k, "%.1f°".format(java.util.Locale.ROOT, v)) }
        }
        Text(stringResource(R.string.sci_bond_lengths), style = MaterialTheme.typography.labelLarge)
        m.lengthSummary().forEach { (k, v) -> ValueRow(k, "%.3f Å".format(java.util.Locale.ROOT, v)) }
        Text(stringResource(R.string.sci_mol_note), style = MaterialTheme.typography.bodySmall)
    }
}

// ------------------------------------------------------------------ electric field
private fun presetCharges(i: Int): List<PointCharge> = when (i) {
    0 -> listOf(PointCharge(1.0, V3(-1.0, 0.0, 0.0)), PointCharge(-1.0, V3(1.0, 0.0, 0.0)))
    1 -> listOf(PointCharge(1.0, V3(-1.0, 0.0, 0.0)), PointCharge(1.0, V3(1.0, 0.0, 0.0)))
    2 -> listOf(PointCharge(1.0, V3.ZERO))
    else -> listOf(PointCharge(1.0, V3(1.0, 1.0, 0.0)), PointCharge(-1.0, V3(-1.0, 1.0, 0.0)), PointCharge(1.0, V3(-1.0, -1.0, 0.0)), PointCharge(-1.0, V3(1.0, -1.0, 0.0)))
}

@Composable
fun ChargesPanel() {
    val env = LocalEnv.current
    val charges = remember { mutableStateListOf<PointCharge>().apply { addAll(presetCharges(0)) } }
    var px by rememberSaveable { mutableStateOf(0f) }
    var py by rememberSaveable { mutableStateOf(1f) }
    var pz by rememberSaveable { mutableStateOf(0f) }
    val presets = listOf(R.string.td_dipole, R.string.td_like, R.string.td_single, R.string.td_quad)
    Text(stringResource(R.string.sci_presets), style = MaterialTheme.typography.labelLarge)
    ChipRow(presets.indices.toList(), -1, { stringResource(presets[it]) }) { charges.clear(); charges.addAll(presetCharges(it)) }
    val list = charges.toList()
    val lines by produceState(emptyList<List<V3>>(), list) { value = withContext(Dispatchers.Default) { Fields3D.fieldLines(list.filter { it.q != 0.0 }, perCharge = 14) } }
    val probe = V3(px.d(), py.d(), pz.d())
    val view = rememberViewState(10.0, autoRotate = true)
    val play = rememberPlaying()
    val ph = animatedPhase(0.35, play.value)
    Viewport3D(ScienceScenes.charges(list, lines, probe, ph), view, height = 330.dp, playing = play)
    val e = Fields3D.field(list, probe)
    ResultCard(stringResource(R.string.sci_probe), Exactness.EXACT) {
        ValueRow("E", "(${env.fmt(e.x)}, ${env.fmt(e.y)}, ${env.fmt(e.z)})")
        ValueRow("|E|", env.fmt(e.norm))
        Text(stringResource(R.string.sci_efield_note), style = MaterialTheme.typography.bodySmall)
    }
    LabeledSlider(stringResource(R.string.sci_probe) + " x", px, -3f..3f, env.fmt(px.d())) { px = (it * 10).roundToInt() / 10f }
    LabeledSlider(stringResource(R.string.sci_probe) + " y", py, -3f..3f, env.fmt(py.d())) { py = (it * 10).roundToInt() / 10f }
    LabeledSlider(stringResource(R.string.sci_probe) + " z", pz, -3f..3f, env.fmt(pz.d())) { pz = (it * 10).roundToInt() / 10f }
    SectionTitle(stringResource(R.string.td_charges))
    list.forEachIndexed { i, c ->
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.sci_charge) + " ${i + 1}", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = if (c.q > 0) Coral else Steel)
                    if (list.size > 1) IconButton(onClick = { charges.removeAt(i) }) { Icon(Icons.Default.Delete, stringResource(R.string.action_delete)) }
                }
                LabeledSlider("q", c.q.toFloat(), -3f..3f, env.fmt(c.q)) { v -> charges[i] = c.copy(q = ((v * 2).roundToInt() / 2.0).let { if (it == 0.0) 0.5 else it }) }
                LabeledSlider("x", c.pos.x.toFloat(), -2.5f..2.5f, env.fmt(c.pos.x)) { v -> charges[i] = c.copy(pos = c.pos.copy(x = (v * 10).roundToInt() / 10.0)) }
                LabeledSlider("y", c.pos.y.toFloat(), -2.5f..2.5f, env.fmt(c.pos.y)) { v -> charges[i] = c.copy(pos = c.pos.copy(y = (v * 10).roundToInt() / 10.0)) }
                LabeledSlider("z", c.pos.z.toFloat(), -2.5f..2.5f, env.fmt(c.pos.z)) { v -> charges[i] = c.copy(pos = c.pos.copy(z = (v * 10).roundToInt() / 10.0)) }
            }
        }
    }
    if (list.size < 5) OutlinedButton(onClick = { charges.add(PointCharge(if (list.size % 2 == 0) 1.0 else -1.0, V3(0.0, -1.5, 0.0))) }) {
        Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.sci_add_charge)) }
}

// ------------------------------------------------------------------ magnetic field
@Composable
fun MagneticPanel() {
    val env = LocalEnv.current
    var mode by rememberSaveable { mutableStateOf(0) }
    var current by rememberSaveable { mutableStateOf(5f) }
    var dist by rememberSaveable { mutableStateOf(5f) }
    var turns by rememberSaveable { mutableStateOf(12f) }
    var lenCm by rememberSaveable { mutableStateOf(10f) }
    var radCm by rememberSaveable { mutableStateOf(2f) }
    ChipRow(listOf(0, 1), mode, { stringResource(if (it == 0) R.string.sci_wire else R.string.sci_solenoid) }) { mode = it }
    val view = rememberViewState(8.0, pitch = 0.35, autoRotate = true)
    val play = rememberPlaying()
    val ph = animatedPhase(0.25, play.value)
    if (mode == 0) {
        Viewport3D(ScienceScenes.wire(current.d(), 0.3 + dist / 20.0 * 1.4, ph), view, height = 320.dp, playing = play)
        LabeledSlider(stringResource(R.string.sci_current) + " (A)", current, -20f..20f, env.fmt(current.d())) { current = (it * 2).roundToInt() / 2f }
        LabeledSlider(stringResource(R.string.sci_distance) + " (cm)", dist, 0.5f..20f, env.fmt(dist.d())) { dist = (it * 2).roundToInt() / 2f }
        ResultCard(exactness = Exactness.EXACT) {
            MathText("B = μ₀ I / (2π r)")
            ValueRow(stringResource(R.string.sci_b_at_r), "${env.fmt(Magnetism.wireB(current.d(), dist / 100.0) * 1e6)} μT")
            Text(stringResource(R.string.sci_bfield_note), style = MaterialTheme.typography.bodySmall)
        }
    } else {
        // scene units: the coil is drawn with a fixed screen size, the ratio radius/length follows the sliders
        val scale = 2.6 / max(lenCm.d(), 2 * radCm.d())
        val r = radCm * scale; val l = lenCm * scale; val n = turns.roundToInt()
        val lines by produceState(emptyList<List<V3>>(), r, l, n) { value = withContext(Dispatchers.Default) { ScienceScenes.solenoidLines(r, l, n) } }
        Viewport3D(ScienceScenes.solenoid(r, l, n, lines, current.d(), ph), view, height = 320.dp, playing = play)
        LabeledSlider(stringResource(R.string.sci_current) + " (A)", current, -20f..20f, env.fmt(current.d())) { current = (it * 2).roundToInt() / 2f }
        LabeledSlider(stringResource(R.string.sci_turns), turns, 3f..30f, n.toString(), steps = 26) { turns = it.roundToInt().toFloat() }
        LabeledSlider(stringResource(R.string.sci_sol_length) + " (cm)", lenCm, 2f..30f, env.fmt(lenCm.d())) { lenCm = it.roundToInt().toFloat() }
        LabeledSlider(stringResource(R.string.sci_radius) + " (cm)", radCm, 0.5f..6f, env.fmt(radCm.d())) { radCm = (it * 2).roundToInt() / 2f }
        val bc = remember(current, n, lenCm, radCm) { Magnetism.solenoidField(V3.ZERO, radCm / 100.0, lenCm / 100.0, n, current.d(), 48).z }
        ResultCard(exactness = Exactness.APPROXIMATE) {
            MathText("B = μ₀ n I,  n = N / L")
            ValueRow(stringResource(R.string.sci_b_center), "${env.fmt(abs(bc) * 1e3)} mT")
            ValueRow(stringResource(R.string.sci_b_ideal), "${env.fmt(abs(Magnetism.solenoidB(n / (lenCm / 100.0), current.d())) * 1e3)} mT")
            Text(stringResource(R.string.sci_bfield_note), style = MaterialTheme.typography.bodySmall)
        }
    }
}

// ------------------------------------------------------------------ DC circuits
@Composable
fun DcPanel() {
    val env = LocalEnv.current
    var parallel by rememberSaveable { mutableStateOf(false) }
    var volts by rememberSaveable { mutableStateOf(12f) }
    val rs = remember { mutableStateListOf(100.0, 220.0, 330.0) }
    ChipRow(listOf(false, true), parallel, { stringResource(if (it) R.string.sci_parallel else R.string.sci_series) }) { parallel = it }
    val res = attempt { DcCircuit.analyze(volts.d(), rs.toList(), parallel) }
    Schematic(rs.toList(), parallel, res.getOrNull())
    LabeledSlider(stringResource(R.string.p_voltage) + " (V)", volts, 1f..48f, env.fmt(volts.d())) { volts = (it * 2).roundToInt() / 2f }
    SectionTitle(stringResource(R.string.sci_resistors))
    rs.forEachIndexed { i, r ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { LabeledSlider("R${i + 1} (Ω)", r.toFloat(), 1f..1000f, env.fmt(r)) { rs[i] = it.roundToInt().coerceAtLeast(1).toDouble() } }
            if (rs.size > 1) IconButton(onClick = { rs.removeAt(i) }) { Icon(Icons.Default.Delete, stringResource(R.string.action_delete)) }
        }
    }
    if (rs.size < 6) OutlinedButton(onClick = { rs.add(100.0) }) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.action_add)) }
    res.onFailure { ErrorCard(it) }.onSuccess { c ->
        ResultCard(exactness = Exactness.EXACT) {
            MathText(if (parallel) "1/Rₑ = Σ 1/Rᵢ" else "Rₑ = Σ Rᵢ")
            ValueRow(stringResource(R.string.sci_equivalent), "${env.fmt(c.equivalent)} Ω")
            ValueRow(stringResource(R.string.sci_total_current), "${env.fmt(c.totalCurrent * 1000)} mA")
            ValueRow(stringResource(R.string.sci_total_power), "${env.fmt(c.totalPower)} W")
            c.parts.forEachIndexed { i, p -> ValueRow("R${i + 1}", "${env.fmt(p.voltage)} V · ${env.fmt(p.current * 1000)} mA · ${env.fmt(p.power)} W") }
        }
    }
    OhmCalculator()
}

@Composable
private fun Schematic(rs: List<Double>, parallel: Boolean, res: CircuitResult?) {
    val t = animatedTime(true)
    val wire = MaterialTheme.colorScheme.onSurfaceVariant
    SimCanvas(200.dp) {
        val l = 40f * u; val r = size.width - 30f * u; val top = 36f * u; val bottom = size.height - 30f * u
        val sy = (top + bottom) / 2
        drawLine(wire, Offset(l, bottom), Offset(l, sy + 10 * u), 3f * u); drawLine(wire, Offset(l, sy - 10 * u), Offset(l, top), 3f * u)
        drawLine(Color(0xFFE53935), Offset(l - 16 * u, sy - 6 * u), Offset(l + 16 * u, sy - 6 * u), 4f * u)
        drawLine(Color(0xFF263238), Offset(l - 9 * u, sy + 6 * u), Offset(l + 9 * u, sy + 6 * u), 4f * u)
        drawLine(wire, Offset(l, bottom), Offset(r, bottom), 3f * u); drawLine(wire, Offset(r, bottom), Offset(r, top), 3f * u)
        val maxR = rs.maxOrNull() ?: 1.0
        if (!parallel) {
            drawLine(wire, Offset(l, top), Offset(r, top), 3f * u)
            val seg = (r - l) / (rs.size + 1)
            rs.forEachIndexed { i, rv -> val cx = l + seg * (i + 1); val len = (seg * 0.7f).coerceAtMost(70f * u)
                drawRect(Color(0xFFFFF8E1), Offset(cx - len / 2, top - 9 * u), Size(len, 18 * u)); coil(Offset(cx - len / 2, top), Offset(cx + len / 2, top), 3 + (5 * rv / maxR).toInt(), 6f * u, Color(0xFF6D4C41)) }
        } else {
            val x0 = l + (r - l) * 0.25f; val x1 = l + (r - l) * 0.8f
            val gap = if (rs.size == 1) 0f else (bottom - top - 40 * u) / (rs.size - 1)
            drawLine(wire, Offset(l, top), Offset(x0, top), 3f * u); drawLine(wire, Offset(x1, top), Offset(r, top), 3f * u)
            rs.forEachIndexed { i, rv -> val y = top + gap * i
                drawLine(wire, Offset(x0, top), Offset(x0, y), 3f * u); drawLine(wire, Offset(x1, top), Offset(x1, y), 3f * u)
                drawLine(wire, Offset(x0, y), Offset(x0 + 12 * u, y), 3f * u); drawLine(wire, Offset(x1 - 12 * u, y), Offset(x1, y), 3f * u)
                drawRect(Color(0xFFFFF8E1), Offset(x0 + 12 * u, y - 9 * u), Size(x1 - x0 - 24 * u, 18 * u))
                coil(Offset(x0 + 12 * u, y), Offset(x1 - 12 * u, y), 3 + (5 * rv / maxR).toInt(), 6f * u, Color(0xFF6D4C41)) }
        }
        // electrons drift with a speed that follows the total current
        val speed = ((res?.totalCurrent ?: 0.0) * 400).toFloat().coerceIn(5f, 160f)
        val per = 2 * ((r - l) + (bottom - top))
        for (i in 0 until 16) {
            val d = (((i * per / 16) + (t * speed).toFloat() * u) % per + per) % per
            val pos = when { d < bottom - top -> Offset(l, bottom - d); d < (bottom - top) + (r - l) -> Offset(l + d - (bottom - top), top)
                d < 2 * (bottom - top) + (r - l) -> Offset(r, top + d - (bottom - top) - (r - l)); else -> Offset(r - (d - 2 * (bottom - top) - (r - l)), bottom) }
            drawCircle(Color(0xFFFFC107), 3.5f * u, pos)
        }
    }
}

@Composable
private fun OhmCalculator() {
    val env = LocalEnv.current
    var v by rememberSaveable { mutableStateOf("12") }
    var i by rememberSaveable { mutableStateOf("") }
    var r by rememberSaveable { mutableStateOf("100") }
    var p by rememberSaveable { mutableStateOf("") }
    var out by remember { mutableStateOf<Result<DoubleArray>?>(null) }
    SectionTitle(stringResource(R.string.sci_ohm))
    Text(stringResource(R.string.sci_ohm_hint), style = MaterialTheme.typography.bodySmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumField(v, { v = it }, stringResource(R.string.sci_voltage) + " (V)", Modifier.weight(1f)); NumField(i, { i = it }, stringResource(R.string.sci_current) + " (A)", Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumField(r, { r = it }, stringResource(R.string.p_resistance) + " (Ω)", Modifier.weight(1f)); NumField(p, { p = it }, stringResource(R.string.sci_power) + " (W)", Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = {
            // the first two filled fields (in the order V, I, R, P) are the inputs
            val vals = listOf(parseNumber(v), parseNumber(i), parseNumber(r), parseNumber(p))
            val use = vals.indices.filter { vals[it] != null }.take(2).toSet()
            out = attempt { DcCircuit.ohm(vals[0].takeIf { 0 in use }, vals[1].takeIf { 1 in use }, vals[2].takeIf { 2 in use }, vals[3].takeIf { 3 in use }) }
            out?.getOrNull()?.let { a -> v = env.fmt(a[0]); i = env.fmt(a[1]); r = env.fmt(a[2]); p = env.fmt(a[3]) }
        }) { Text(stringResource(R.string.action_calculate)) }
        OutlinedButton(onClick = { v = ""; i = ""; r = ""; p = ""; out = null }) { Text(stringResource(R.string.action_clear)) }
    }
    out?.onFailure { ErrorCard(it) }?.onSuccess { MathText("V = I·R,  P = V·I = I²R = V²/R") }
}

// ------------------------------------------------------------------ interference
@Composable
fun InterferencePanel() {
    val env = LocalEnv.current
    var lambda by rememberSaveable { mutableStateOf(1.2f) }
    var sep by rememberSaveable { mutableStateOf(3f) }
    var phase by rememberSaveable { mutableStateOf(0f) }
    val amp = rememberSaveable { mutableStateOf(false) }
    val running = rememberPlaying()
    ChipRow(listOf(false, true), amp.value, { stringResource(if (it) R.string.sci_intensity else R.string.sci_instant) }) { amp.value = it }
    val t = animatedPhase(1.0, running.value && !amp.value)
    val w = remember(lambda, sep, phase) { TwoSourceInterference(lambda.d(), sep.d(), Math.toRadians(phase.d())) }
    // the picture glides to new slider values (the readouts below use the exact ones)
    val shown = TwoSourceInterference(smoothValue(lambda.d()).coerceAtLeast(0.3), smoothValue(sep.d()), Math.toRadians(phase.d()))
    val view = rememberViewState(11.0, pitch = 0.75)
    Viewport3D(ScienceScenes.interference(shown, t, amp.value, 36), view, height = 320.dp, playing = if (amp.value) null else running)
    LabeledSlider(stringResource(R.string.p_wavelength) + " λ", lambda, 0.5f..2.5f, env.fmt(lambda.d())) { lambda = (it * 10).roundToInt() / 10f }
    LabeledSlider(stringResource(R.string.sci_separation), sep, 0f..5f, env.fmt(sep.d())) { sep = (it * 10).roundToInt() / 10f }
    LabeledSlider(stringResource(R.string.sci_phase), phase, 0f..360f, "${phase.roundToInt()}°") { phase = (it / 15).roundToInt() * 15f }
    ResultCard(exactness = Exactness.EXACT) {
        MathText("Δr = r₂ − r₁ = mλ  |  (m + ½)λ")
        ValueRow("d / λ", env.fmt(sep / lambda.d()))
        if (phase == 0f) {
            ValueRow(stringResource(R.string.sci_maxima), w.maximaCount.toString())
            ValueRow(stringResource(R.string.sci_minima), w.minimaCount.toString())
        }
        Text(stringResource(R.string.sci_interf_note), style = MaterialTheme.typography.bodySmall)
    }
}

// ------------------------------------------------------------------ lenses and mirrors
fun opticName(k: OpticKind): Int = when (k) {
    OpticKind.CONVERGING_LENS -> R.string.optic_CONVERGING_LENS; OpticKind.DIVERGING_LENS -> R.string.optic_DIVERGING_LENS
    OpticKind.CONCAVE_MIRROR -> R.string.optic_CONCAVE_MIRROR; OpticKind.CONVEX_MIRROR -> R.string.optic_CONVEX_MIRROR
}

@Composable
fun OpticsPanel() {
    val env = LocalEnv.current
    var kind by rememberSaveable { mutableStateOf(OpticKind.CONVERGING_LENS) }
    var f by rememberSaveable { mutableStateOf(10f) }
    var dO by rememberSaveable { mutableStateOf(25f) }
    var hO by rememberSaveable { mutableStateOf(4f) }
    ChipRow(OpticKind.entries, kind, { stringResource(opticName(it)) }) { kind = it }
    val img = RayOptics.image(kind, f.d(), dO.d(), hO.d())
    RayDiagram(kind, img, dO.d(), hO.d())
    LabeledSlider(stringResource(R.string.p_focal) + " |f| (cm)", f, 2f..30f, env.fmt(f.d())) { f = it.roundToInt().toFloat() }
    LabeledSlider(stringResource(R.string.p_object_dist) + " (cm)", dO, 1f..60f, env.fmt(dO.d())) { dO = (it * 2).roundToInt() / 2f }
    LabeledSlider(stringResource(R.string.p_height) + " (cm)", hO, 1f..8f, env.fmt(hO.d())) { hO = (it * 2).roundToInt() / 2f }
    ResultCard(exactness = Exactness.EXACT) {
        MathText(if (kind.mirror) "1/f = 1/dₒ + 1/dᵢ,  f = R/2" else "1/f = 1/dₒ + 1/dᵢ")
        ValueRow("f", "${env.fmt(img.f)} cm")
        if (img.atInfinity) Text(stringResource(R.string.o_no_image)) else {
            ValueRow(stringResource(R.string.o_image_dist), "${env.fmt(img.di)} cm")
            ValueRow(stringResource(R.string.o_magnification), env.fmt(img.magnification))
            ValueRow(stringResource(R.string.sim_image_height), "${env.fmt(img.imageHeight)} cm")
            val nature = listOf(
                stringResource(if (img.real) R.string.sci_image_real else R.string.sci_image_virtual),
                stringResource(if (img.upright) R.string.sci_upright else R.string.sci_inverted),
                stringResource(if (img.enlarged) R.string.sci_enlarged else if (img.reduced) R.string.sci_reduced else R.string.sci_same_size),
            ).joinToString(", ")
            ValueRow(stringResource(R.string.sci_image_nature), nature, mono = false)
        }
        Text(stringResource(R.string.sci_optics_note), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun RayDiagram(kind: OpticKind, img: OpticImage, dO: Double, hO: Double) {
    val axis = MaterialTheme.colorScheme.onSurfaceVariant
    SimCanvas(260.dp) {
        val fAbs = abs(img.f)
        val xr = (maxOf(dO, fAbs * 1.3, if (img.di.isFinite()) min(abs(img.di), 90.0) else 0.0) * 1.2).coerceIn(12.0, 100.0)
        val yr = maxOf(hO * 1.7, if (img.imageHeight.isFinite()) min(abs(img.imageHeight), 40.0) * 1.2 else 0.0, xr / 4.5)
        val w = World(-xr, xr, -yr, yr, size.width, size.height, 12f)
        val ay = w.p(0.0, 0.0).y
        drawLine(axis.copy(alpha = 0.6f), Offset(0f, ay), Offset(size.width, ay), 1.5f)
        // element
        val lh = yr * 0.85; val top = w.p(0.0, lh); val bot = w.p(0.0, -lh)
        if (kind.mirror) {
            val bulge = (if (kind.converging) 1f else -1f) * 14f * u
            val p = Path().apply { moveTo(top.x - bulge, top.y); quadraticTo(top.x + bulge, ay, bot.x - bulge, bot.y) }
            drawPath(p, Color(0xFF90A4AE), style = Stroke(6f * u))
            drawPath(Path().apply { moveTo(top.x - bulge + 5 * u, top.y); quadraticTo(top.x + bulge + 5 * u, ay, bot.x - bulge + 5 * u, bot.y) }, Color(0xFF37474F), style = Stroke(2f * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))))
        } else {
            val b = (if (kind.converging) 1.6f else -1.0f) * 10f * u
            val lens = Path().apply {
                if (kind.converging) { moveTo(top.x, top.y); quadraticTo(top.x + b * 2, ay, bot.x, bot.y); quadraticTo(top.x - b * 2, ay, top.x, top.y) }
                else { moveTo(top.x - 10 * u, top.y); lineTo(top.x + 10 * u, top.y); quadraticTo(top.x + 10 * u + b, ay, bot.x + 10 * u, bot.y); lineTo(bot.x - 10 * u, bot.y); quadraticTo(bot.x - 10 * u - b, ay, top.x - 10 * u, top.y) }
                close()
            }
            drawPath(lens, Color(0xFF4FC3F7).copy(alpha = 0.55f)); drawPath(lens, Color(0xFF0288D1), style = Stroke(2f * u))
        }
        // focal points (for a mirror both F and C = 2F lie on the reflecting side or behind it)
        listOf(-fAbs, fAbs).forEach { drawCircle(Color(0xFF6A1B9A), 4.5f * u, w.p(it, 0.0)) }
        if (kind.mirror) drawCircle(Color(0xFF6A1B9A).copy(alpha = 0.5f), 4f * u, w.p(-2 * img.f, 0.0))
        // object
        val ot = w.p(-dO, hO)
        arrow(w.p(-dO, 0.0), ot, Color(0xFF2E7D32), 5f)
        val f = img.f
        // outgoing rays as (start point at the element, direction) in the unfolded (lens) frame; mirrors flip x afterwards
        val rays = listOf(
            Triple(Color(0xFFFFA000), 0.0 to hO, (f to -hO).let { (x, y) -> if (f >= 0) x to y else -x to -y }),
            Triple(Color(0xFFEF6C00), 0.0 to 0.0, dO to -hO),
            Triple(Color(0xFFD84315), 0.0 to RayOptics.focalRayHeight(f, dO, hO), 1.0 to 0.0),
        )
        val sx = if (kind.mirror) -1.0 else 1.0
        for ((col, start, dir) in rays) {
            val y0 = start.second
            if (!y0.isFinite() || abs(y0) > yr * 4) continue
            val hit = w.p(0.0, y0)
            drawLine(col, ot, hit, 2f * u)
            val len = hypot(dir.first, dir.second).coerceAtLeast(1e-9); val ux = dir.first / len; val uy = dir.second / len
            val far = w.p(sx * ux * xr * 3, y0 + uy * xr * 3)
            drawLine(col, hit, far, 2f * u)
            if (!img.real && img.di.isFinite()) {
                // virtual image: extend the outgoing ray backwards to the image point
                val back = w.p(-sx * ux * xr * 3, y0 - uy * xr * 3)
                drawLine(col.copy(alpha = 0.45f), hit, back, 1.5f * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
            }
        }
        if (img.di.isFinite() && abs(img.di) < xr * 1.5) {
            val ix = if (kind.mirror) -img.di else img.di
            arrow(w.p(ix, 0.0), w.p(ix, img.imageHeight), Color(0xFFC62828).copy(alpha = if (img.real) 1f else 0.55f), 5f)
        }
    }
}

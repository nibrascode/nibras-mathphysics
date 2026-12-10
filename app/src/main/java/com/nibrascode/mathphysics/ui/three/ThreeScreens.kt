package com.nibrascode.mathphysics.ui.three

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.sim.SpringOscillator
import com.nibrascode.mathphysics.engine.three.*
import com.nibrascode.mathphysics.ui.common.*
import com.nibrascode.mathphysics.ui.i18n.L10n
import com.nibrascode.mathphysics.ui.sim.d
import kotlin.math.*

private data class ThreeTool(val id: String, val title: Int, val icon: ImageVector, val premium: Boolean)

private val THREE_TOOLS = listOf(
    ThreeTool("solids", R.string.td_solids, Icons.Default.ViewInAr, false),
    ThreeTool("vectors", R.string.td_vectors, Icons.Default.NorthEast, false),
    ThreeTool("forces", R.string.td_forces, Icons.Default.OpenWith, false),
    ThreeTool("spring", R.string.td_spring, Icons.Default.LinearScale, false),
    ThreeTool("surface", R.string.td_surface, Icons.Default.Landscape, true),
    ThreeTool("curve", R.string.td_param_curve, Icons.Default.Gesture, true),
    ThreeTool("psurface", R.string.td_param_surface, Icons.Default.Texture, true),
    ThreeTool("field", R.string.td_field, Icons.Default.Bolt, true),
    ThreeTool("orbit", R.string.td_orbit, Icons.Default.Public, true),
    ThreeTool("pendulum", R.string.td_pendulum, Icons.Default.Timelapse, true),
)

@Composable
fun ThreeHome() {
    val env = LocalEnv.current
    ToolScaffold(stringResource(R.string.td_title)) {
        THREE_TOOLS.forEach { t ->
            ElevatedCard(Modifier.fillMaxWidth().clickable { env.navigate("three/${t.id}") }) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(t.icon, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(16.dp))
                    Text(stringResource(t.title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    if (t.premium && !env.premium) Icon(Icons.Default.Lock, stringResource(R.string.label_premium), tint = MaterialTheme.colorScheme.tertiary)
                }
            }
        }
    }
}

@Composable
fun ThreeScreen(id: String) {
    val tool = THREE_TOOLS.firstOrNull { it.id == id } ?: THREE_TOOLS[0]
    FavoriteScreen("three:${tool.id}") { ToolScaffold(stringResource(tool.title)) {
        val body: @Composable () -> Unit = {
            when (tool.id) {
                "solids" -> SolidsPanel(); "vectors" -> VectorsPanel(); "forces" -> ForcesPanel(); "spring" -> Spring3DPanel()
                "surface" -> SurfacePanel(); "curve" -> CurvePanel(); "psurface" -> ParamSurfacePanel()
                "field" -> FieldPanel(); "orbit" -> OrbitPanel(); else -> SphericalPendulumPanel()
            }
        }
        if (tool.premium) PremiumGate(body) else body()
    } }
}

fun threeTitle(id: String): Int? = THREE_TOOLS.firstOrNull { it.id == id }?.title

val Gold = Color(0xFFE8B23A)
val Steel = Color(0xFF5C8DD6)
val Coral = Color(0xFFE5674F)
val Teal = Color(0xFF2BB3A3)
val PurplePalette = listOf(Color(0xFF4A2C8F), Color(0xFF7E57C2), Color(0xFFB39DDB), Color(0xFFF48FB1), Color(0xFFFFD180))

// ------------------------------------------------------------------ solids
private val SOLID_FORMULAS = mapOf(
    SolidKind.CUBE to "V = a³,  S = 6a²", SolidKind.CUBOID to "V = abc,  S = 2(ab + bc + ca)", SolidKind.SPHERE to "V = 4⁄3·πr³,  S = 4πr²",
    SolidKind.HEMISPHERE to "V = 2⁄3·πr³,  S = 3πr²", SolidKind.CYLINDER to "V = πr²h,  S = 2πr(r + h)", SolidKind.CONE to "V = 1⁄3·πr²h,  S = πr(r + l)",
    SolidKind.FRUSTUM to "V = 1⁄3·πh(R² + Rr + r²)", SolidKind.PYRAMID to "V = 1⁄3·abh", SolidKind.PRISM to "V = n·a²/(4·tan(π/n))·h",
    SolidKind.TETRAHEDRON to "V = a³/(6√2),  S = √3·a²", SolidKind.OCTAHEDRON to "V = √2⁄3·a³,  S = 2√3·a²", SolidKind.TORUS to "V = 2π²Rr²,  S = 4π²Rr",
    SolidKind.ELLIPSOID to "V = 4⁄3·πabc", SolidKind.CAPSULE to "V = πr²(4⁄3·r + h)",
)

private fun paramRange(name: String) = if (name == "n") 3f..12f else 0.2f..4f
private fun paramDefault(kind: SolidKind, name: String) = when (name) { "n" -> 6.0; "R" -> if (kind == SolidKind.TORUS) 2.0 else 1.6; "r" -> 1.0; "h" -> 2.0; "a" -> 2.0; "b" -> 1.5; else -> 1.2 }
private fun paramLabel(name: String): Int? = when (name) { "h" -> R.string.td_height; "n" -> R.string.td_sides; else -> null }

@Composable
fun SolidsPanel() {
    val env = LocalEnv.current
    var kind by rememberSaveable { mutableStateOf(SolidKind.CUBOID) }
    val values = remember { mutableStateMapOf<String, Double>() }
    val p = kind.params.associateWith { values["${kind.name}.$it"] ?: paramDefault(kind, it) }
    val view = rememberViewState(distance = 9.0, autoRotate = true)
    ChipRow(SolidKind.entries, kind, { k -> stringResource(L10n.solid(k)) + if (k.premium && !env.premium) " 🔒" else "" }) { kind = it }
    if (kind.premium && !env.premium) { PremiumGate {}; return }
    val measures = remember(kind, p) { attempt { Solids.measures(kind, p) } }
    // the drawn solid glides to new slider values and pops in when another solid is picked
    val ps = kind.params.associateWith { name -> key(kind.name, name) { if (name == "n") p[name]!! else smoothValue(p[name]!!) } }
    val pop = popScale(kind)
    val busy = view.busy
    val mesh = remember(kind, ps, measures.isSuccess, busy) { if (measures.isSuccess) Solids.mesh(kind, ps, if (busy) 24 else 72).mapped { it * pop } else null }
    SectionTitle(stringResource(R.string.fig_live))
    val polyhedron = kind in setOf(SolidKind.CUBE, SolidKind.CUBOID, SolidKind.PYRAMID, SolidKind.PRISM, SolidKind.TETRAHEDRON, SolidKind.OCTAHEDRON)
    val dimColor = MaterialTheme.colorScheme.primary
    val dims = remember(kind, ps, measures.isSuccess, dimColor, pop) {
        if (measures.isSuccess) solidDimensions(kind, ps, dimColor).map { it.copy(from = it.from * pop, to = it.to * pop) } else emptyList()
    }
    val bottom = mesh?.vertices?.filter { it.isFinite }?.minOfOrNull { it.z }
    Viewport3D(Scene(meshes = listOfNotNull(mesh?.let { SceneMesh(it, if (polyhedron) Steel else Gold, edges = polyhedron, material = if (polyhedron) Material.GLOSSY else Material.METAL, closed = true) }),
        arrows = dims, axes = 0.0, shadowZ = bottom?.let { it - 0.03 }), view)
    if (measures.isSuccess) { val ctx = LocalContext.current; ArButton { ArActivity.solidIntent(ctx, kind, p, if (polyhedron) 0xFF5C8DD6 else 0xFFE8B23A) } }
    SectionTitle(stringResource(R.string.fig_adjust))
    kind.params.forEach { name ->
        val v = p[name]!!
        val label = paramLabel(name)?.let { stringResource(it) + " $name" } ?: name
        LabeledSlider(label, v.toFloat(), paramRange(name), if (name == "n") v.toInt().toString() else env.fmt(v), steps = if (name == "n") 8 else 0) {
            values["${kind.name}.$name"] = if (name == "n") it.roundToInt().d() else (it * 100).roundToInt() / 100.0
        }
    }
    measures.onFailure { ErrorCard(it) }.onSuccess { m ->
        ResultCard(stringResource(L10n.solid(kind)), if (m.exactArea) Exactness.EXACT else Exactness.APPROXIMATE) {
            MathText(SOLID_FORMULAS[kind] ?: "")
            ValueRow(stringResource(R.string.td_volume), env.fmt(m.volume))
            ValueRow(stringResource(R.string.td_surface_area), env.fmt(m.surfaceArea))
            m.lateralArea?.let { ValueRow(stringResource(R.string.td_lateral), env.fmt(it)) }
            m.baseArea?.let { ValueRow(stringResource(R.string.td_base), env.fmt(it)) }
            m.extra.forEach { (k, v) ->
                val l = when (k) { "d" -> R.string.td_diagonal; "l" -> R.string.td_slant; "e" -> R.string.td_edge; else -> R.string.td_height }
                ValueRow(stringResource(l), env.fmt(v))
            }
            if (!m.exactArea) Text(stringResource(R.string.td_numeric_note), style = MaterialTheme.typography.bodySmall)
            ShareBar("3d", stringResource(L10n.solid(kind)), p.entries.joinToString(", ") { "${it.key} = ${env.fmt(it.value)}" },
                "V = ${env.fmt(m.volume)}, S = ${env.fmt(m.surfaceArea)}")
        }
    }
}

// ------------------------------------------------------------------ vectors & forces
@Composable
fun VectorsPanel() {
    val env = LocalEnv.current
    val comps = remember { mutableStateListOf(2.0, 1.0, 1.0, -1.0, 2.0, 0.5) }
    val a = V3(comps[0], comps[1], comps[2]); val b = V3(comps[3], comps[4], comps[5])
    val c = a cross b
    val view = rememberViewState(6.5, autoRotate = true)
    val k = 2.2 / maxOf(a.norm, b.norm, c.norm, 1e-9)
    Viewport3D(Scene(arrows = listOf(SceneArrow(V3.ZERO, a * k, Coral, "a"), SceneArrow(V3.ZERO, b * k, Steel, "b"), SceneArrow(V3.ZERO, c * k, Gold, "a×b")), axes = 2.6), view)
    listOf("a", "b").forEachIndexed { vi, n ->
        listOf("x", "y", "z").forEachIndexed { ci, cn ->
            LabeledSlider("$n$cn", comps[vi * 3 + ci].toFloat(), -5f..5f, env.fmt(comps[vi * 3 + ci])) { comps[vi * 3 + ci] = (it * 10).roundToInt() / 10.0 }
        }
    }
    ResultCard(exactness = Exactness.APPROXIMATE) {
        fun vs(v: V3) = "(${env.fmt(v.x)}, ${env.fmt(v.y)}, ${env.fmt(v.z)})"
        ValueRow("|a|, |b|", "${env.fmt(a.norm)}, ${env.fmt(b.norm)}")
        ValueRow(stringResource(R.string.vec_dot), env.fmt(a dot b))
        ValueRow(stringResource(R.string.vec_cross), vs(c))
        if (a.norm > 0 && b.norm > 0) ValueRow(stringResource(R.string.vec_angle), env.fmt(Math.toDegrees(acos(((a dot b) / (a.norm * b.norm)).coerceIn(-1.0, 1.0)))) + "°")
        ValueRow(stringResource(R.string.vec_parallelogram), env.fmt(c.norm))
    }
}

@Composable
fun ForcesPanel() {
    val env = LocalEnv.current
    val forces = remember { mutableStateListOf("3, 0, 0", "0, 4, 0", "0, 0, -2") }
    val parsed = forces.map { runCatching { com.nibrascode.mathphysics.ui.math.parseVector(it).takeIf { v -> v.size == 3 }?.let { v -> V3(v[0], v[1], v[2]) } }.getOrNull() }
    val valid = parsed.filterNotNull()
    val res = ForceDiagram.resultant(valid.mapIndexed { i, v -> Force3("F${i + 1}", v) })
    val maxN = (valid.map { it.norm } + res.norm).maxOrNull()?.coerceAtLeast(1e-9) ?: 1.0
    val k = 2.2 / maxN
    val colors = listOf(Coral, Steel, Teal, Color(0xFF9C6ADE), Color(0xFF8D6E63), Color(0xFFEC407A))
    val view = rememberViewState(6.5, autoRotate = true)
    Viewport3D(Scene(
        arrows = valid.mapIndexed { i, v -> SceneArrow(V3.ZERO, v * k, colors[i % colors.size], "F${i + 1}") } + SceneArrow(V3.ZERO, res * k, Gold, "R"),
        balls = listOf(SceneBall(V3.ZERO, 0.25, Color(0xFF90A4AE), castShadow = false)), axes = 2.6), view)
    forces.forEachIndexed { i, f ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            ExprField(f, { forces[i] = it }, "F${i + 1} (Fx, Fy, Fz)", Modifier.weight(1f))
            IconButton(onClick = { forces.removeAt(i) }, enabled = forces.size > 1) { Icon(Icons.Default.Delete, stringResource(R.string.action_delete)) }
        }
        if (parsed[i] == null) Text(stringResource(R.string.err_INVALID_INPUT), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
    if (forces.size < 6) OutlinedButton(onClick = { forces.add("1, 1, 1") }) { Icon(Icons.Default.Add, null); Text(stringResource(R.string.td_add_force)) }
    ResultCard(stringResource(R.string.td_resultant), Exactness.APPROXIMATE) {
        ValueRow("R", "(${env.fmt(res.x)}, ${env.fmt(res.y)}, ${env.fmt(res.z)})")
        ValueRow("|R|", env.fmt(res.norm))
        if (res.norm > 0) {
            val (ax, ay, az) = ForceDiagram.directionAngles(res)
            ValueRow(stringResource(R.string.td_direction_angles), "${env.fmt(Math.toDegrees(ax))}°, ${env.fmt(Math.toDegrees(ay))}°, ${env.fmt(Math.toDegrees(az))}°")
        } else Text(stringResource(R.string.td_equilibrium))
    }
}

// ------------------------------------------------------------------ surfaces & curves
/** Maps a set of points into a ±2 box (x, y uniform; z separately) so any function stays viewable. */
private class Fit(pts: List<V3>, uniform: Boolean) {
    private val f = pts.filter { it.isFinite }
    val lo = V3(f.minOfOrNull { it.x } ?: -1.0, f.minOfOrNull { it.y } ?: -1.0, f.minOfOrNull { it.z } ?: -1.0)
    val hi = V3(f.maxOfOrNull { it.x } ?: 1.0, f.maxOfOrNull { it.y } ?: 1.0, f.maxOfOrNull { it.z } ?: 1.0)
    private val c = (lo + hi) * 0.5
    private val sxy = 4.0 / maxOf(hi.x - lo.x, hi.y - lo.y, if (uniform) hi.z - lo.z else 0.0, 1e-9)
    private val sz = if (uniform) sxy else 3.0 / maxOf(hi.z - lo.z, 1e-9)
    operator fun invoke(p: V3) = V3((p.x - c.x) * sxy, (p.y - c.y) * sxy, (p.z - c.z) * sz)
    fun mesh(m: Mesh) = m.copy(vertices = m.vertices.map { if (it.isFinite) this(it) else it })
}

@Composable
private fun RangeInfo(fit: Fit) {
    val env = LocalEnv.current
    Text("x ∈ [${env.fmt(fit.lo.x)}, ${env.fmt(fit.hi.x)}],  y ∈ [${env.fmt(fit.lo.y)}, ${env.fmt(fit.hi.y)}],  z ∈ [${env.fmt(fit.lo.z)}, ${env.fmt(fit.hi.z)}]",
        style = MaterialTheme.typography.bodySmall)
}

@Composable
fun SurfacePanel() {
    val env = LocalEnv.current
    var text by rememberSaveable { mutableStateOf("sin(x)*cos(y)") }
    var range by rememberSaveable { mutableStateOf(3f) }
    val presets = listOf("sin(x)*cos(y)", "x^2-y^2", "exp(-(x^2+y^2))", "sin(sqrt(x^2+y^2))", "x*y")
    ExprField(text, { text = it }, "z = f(x, y)")
    ChipRow(presets, text, { it }) { text = it }
    LabeledSlider(stringResource(R.string.td_range), range, 0.5f..10f, env.fmt(range.d())) { range = (it * 10).roundToInt() / 10f }
    val view = rememberViewState(10.0, autoRotate = true)
    val n = if (view.busy) 28 else 48 // coarser while a finger turns the view
    val r = remember(text, range, env.settings.angle, n) { attempt { val m = Plot3D.surface(text, range.d(), n, env.settings.angle); val fit = Fit(m.vertices, false); fit.mesh(m).heightColored() to fit } }
    r.onFailure { ErrorCard(it) }.onSuccess { (target, fit) ->
        val m = rememberMorph(target)
        Viewport3D(Scene(meshes = listOf(SceneMesh(m, Teal, material = Material.SATIN)), axes = 2.4, shadowZ = -2.0), view, height = 340.dp)
        RangeInfo(fit)
    }
}

@Composable
fun CurvePanel() {
    val env = LocalEnv.current
    var xs by rememberSaveable { mutableStateOf("cos(t)") }
    var ys by rememberSaveable { mutableStateOf("sin(t)") }
    var zs by rememberSaveable { mutableStateOf("t/5") }
    var t1 by rememberSaveable { mutableStateOf(20f) }
    ExprField(xs, { xs = it }, "x(t)"); ExprField(ys, { ys = it }, "y(t)"); ExprField(zs, { zs = it }, "z(t)")
    LabeledSlider(stringResource(R.string.td_t_range) + " 0 …", t1, 1f..60f, env.fmt(t1.d())) { t1 = it.roundToInt().toFloat() }
    val r = remember(xs, ys, zs, t1) { attempt { val pts = Plot3D.parametricCurve(xs, ys, zs, 0.0, t1.d(), 800); val fit = Fit(pts, true); pts.map { fit(it) } to fit } }
    val view = rememberViewState(10.0, autoRotate = true)
    val play = rememberPlaying()
    val ph = animatedPhase(0.08, play.value)
    r.onFailure { ErrorCard(it) }.onSuccess { (pts, fit) ->
        // a bead runs along the curve in the direction of increasing t
        val bead = pts.getOrNull(((ph - floor(ph)) * (pts.size - 1)).toInt())?.takeIf { it.isFinite } ?: pts.lastOrNull { it.isFinite }
        Viewport3D(Scene(lines = listOf(SceneLine(pts, Coral, 3.6f, tube = true)), balls = listOfNotNull(bead?.let { SceneBall(it, 0.12, Gold) }), axes = 2.4), view, playing = play)
        RangeInfo(fit)
    }
}

@Composable
fun ParamSurfacePanel() {
    var xs by rememberSaveable { mutableStateOf("(2+cos(v))*cos(u)") }
    var ys by rememberSaveable { mutableStateOf("(2+cos(v))*sin(u)") }
    var zs by rememberSaveable { mutableStateOf("sin(v)") }
    ExprField(xs, { xs = it }, "x(u, v)"); ExprField(ys, { ys = it }, "y(u, v)"); ExprField(zs, { zs = it }, "z(u, v)")
    Text(stringResource(R.string.td_u_range) + " 2π", style = MaterialTheme.typography.bodySmall)
    val view = rememberViewState(10.0, autoRotate = true)
    val n = if (view.busy) 26 else 48
    val r = remember(xs, ys, zs, n) { attempt { val m = Plot3D.parametricSurface(xs, ys, zs, 0.0 to 2 * PI, 0.0 to 2 * PI, n); val fit = Fit(m.vertices, true); fit.mesh(m).heightColored(PurplePalette) to fit } }
    r.onFailure { ErrorCard(it) }.onSuccess { (target, fit) ->
        val m = rememberMorph(target)
        Viewport3D(Scene(meshes = listOf(SceneMesh(m, Color(0xFF9C6ADE), material = Material.GLOSSY)), shadowZ = -2.3), view, height = 340.dp)
        RangeInfo(fit)
    }
}

// ------------------------------------------------------------------ field lines
@Composable
fun FieldPanel() {
    val env = LocalEnv.current
    var config by rememberSaveable { mutableStateOf(0) }
    var q2 by rememberSaveable { mutableStateOf(1f) }
    var sep by rememberSaveable { mutableStateOf(2f) }
    val names = listOf(R.string.td_dipole, R.string.td_like, R.string.td_single, R.string.td_quad)
    ChipRow(names.indices.toList(), config, { stringResource(names[it]) }) { config = it }
    if (config < 2) LabeledSlider("|q₂| / |q₁|", q2, 0.2f..3f, env.fmt(q2.d())) { q2 = (it * 10).roundToInt() / 10f }
    if (config != 2) LabeledSlider(stringResource(R.string.td_separation), sep, 1f..3f, env.fmt(sep.d())) { sep = (it * 10).roundToInt() / 10f }
    val charges = remember(config, q2, sep) {
        val d = sep / 2.0
        when (config) {
            0 -> listOf(PointCharge(1.0, V3(-d, 0.0, 0.0)), PointCharge(-q2.d(), V3(d, 0.0, 0.0)))
            1 -> listOf(PointCharge(1.0, V3(-d, 0.0, 0.0)), PointCharge(q2.d(), V3(d, 0.0, 0.0)))
            2 -> listOf(PointCharge(1.0, V3.ZERO))
            else -> listOf(PointCharge(1.0, V3(d, d, 0.0)), PointCharge(-1.0, V3(-d, d, 0.0)), PointCharge(1.0, V3(-d, -d, 0.0)), PointCharge(-1.0, V3(d, -d, 0.0)))
        }
    }
    val lines = remember(charges) { Fields3D.fieldLines(charges, perCharge = 16) }
    val view = rememberViewState(10.0, autoRotate = true)
    val play = rememberPlaying()
    val ph = animatedPhase(0.35, play.value)
    // little sparks flow along every line from + to −, showing the direction of the field
    val sparks = lines.flatMapIndexed { i, l ->
        if (l.size < 4) emptyList() else listOf(0.0, 0.5).mapNotNull { o -> val f = ph + o + i * 0.137; l.getOrNull(((f - floor(f)) * (l.size - 1)).toInt()) }
    }
    Viewport3D(Scene(lines = lines.map { SceneLine(it, Gold.copy(alpha = 0.8f), 2.2f) },
        balls = charges.map { SceneBall(it.pos, 0.12 + 0.08 * sqrt(abs(it.q)), if (it.q > 0) Coral else Steel, glow = true) } +
            sparks.map { SceneBall(it, 0.035, Gold.lighter(0.5f), castShadow = false) }), view, height = 340.dp, playing = play)
    ResultCard(stringResource(R.string.td_charges)) {
        charges.forEach { ValueRow("q = ${env.fmt(it.q)}", "(${env.fmt(it.pos.x)}, ${env.fmt(it.pos.y)}, ${env.fmt(it.pos.z)})") }
        Text(stringResource(R.string.td_field_note), style = MaterialTheme.typography.bodySmall)
    }
}

// ------------------------------------------------------------------ orbit
@Composable
fun OrbitPanel() {
    val env = LocalEnv.current
    var a by rememberSaveable { mutableStateOf(2f) }
    var e by rememberSaveable { mutableStateOf(0.4f) }
    var inc by rememberSaveable { mutableStateOf(30f) }
    var node by rememberSaveable { mutableStateOf(0f) }
    val running = rememberPlaying()
    val period = a.d().pow(1.5) // years when a is in AU (Sun)
    val frac = animatedPhase(1 / (4 * period), running.value)
    val path = remember(a, e, inc, node) { Orbit3D.points(a.d(), e.d(), Math.toRadians(inc.d()), Math.toRadians(node.d()), 0.0, 240) }
    fun at(f: Double) = Orbit3D.positionAt(a.d(), e.d(), Math.toRadians(inc.d()), Math.toRadians(node.d()), 0.0, f)
    val planet = at(frac)
    val trail = (24 downTo 0).map { at(frac - 0.006 * it) }
    val view = rememberViewState(12.0, pitch = 0.6)
    Viewport3D(Scene(lines = listOf(SceneLine(path, Teal.copy(alpha = 0.85f), 2.2f), SceneLine(trail, Steel.lighter(0.45f), 6f, fade = true), SceneLine(listOf(V3.ZERO, planet), Color.White.copy(alpha = 0.3f), 1.2f)),
        balls = listOf(SceneBall(V3.ZERO, 0.3, Color(0xFFFFB300), glow = true), SceneBall(planet, 0.14, Steel)), axes = 0.0, backdrop = Backdrop.SPACE), view, height = 320.dp, playing = running)
    PlayPause(running)
    LabeledSlider(stringResource(R.string.td_semi_major) + " (AU)", a, 0.5f..4f, env.fmt(a.d())) { a = (it * 10).roundToInt() / 10f }
    LabeledSlider(stringResource(R.string.p_eccentricity), e, 0f..0.9f, env.fmt(e.d())) { e = (it * 100).roundToInt() / 100f }
    LabeledSlider(stringResource(R.string.p_inclination), inc, 0f..90f, "${inc.roundToInt()}°") { inc = it.roundToInt().toFloat() }
    LabeledSlider(stringResource(R.string.td_node), node, 0f..360f, "${node.roundToInt()}°") { node = it.roundToInt().toFloat() }
    ResultCard(exactness = Exactness.APPROXIMATE) {
        ValueRow(stringResource(R.string.o_kepler), "${env.fmt(period)} yr")
        ValueRow(stringResource(R.string.td_perihelion), "${env.fmt(a * (1.0 - e))} AU")
        ValueRow(stringResource(R.string.td_aphelion), "${env.fmt(a * (1.0 + e))} AU")
        ValueRow(stringResource(R.string.td_distance_now), "${env.fmt(planet.norm)} AU")
        ValueRow(stringResource(R.string.td_speed_now), "${env.fmt(29.78 * sqrt(2 / planet.norm - 1 / a))} km/s")
        Text(stringResource(R.string.td_orbit_note), style = MaterialTheme.typography.bodySmall)
    }
}

/** Seconds since composition, advancing only while [running]; drives smooth animations. */
@Composable
fun animatedTime(running: Boolean, speed: Double = 1.0): Double {
    var t by remember { mutableDoubleStateOf(0.0) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) { withFrameNanos { now -> t += (now - last) / 1e9 * speed; last = now } }
    }
    return t
}

@Composable
fun PlayPause(running: MutableState<Boolean>, onReset: (() -> Unit)? = null) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = { running.value = !running.value }) {
            Icon(if (running.value) Icons.Default.Pause else Icons.Default.PlayArrow, null); Spacer(Modifier.width(6.dp))
            Text(stringResource(if (running.value) R.string.action_pause else R.string.action_start))
        }
        onReset?.let { OutlinedButton(onClick = it) { Icon(Icons.Default.Replay, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.action_reset)) } }
    }
}

// ------------------------------------------------------------------ spherical pendulum
@Composable
fun SphericalPendulumPanel() {
    val env = LocalEnv.current
    var len by rememberSaveable { mutableStateOf(2f) }
    var th0 by rememberSaveable { mutableStateOf(40f) }
    var swirl by rememberSaveable { mutableStateOf(1.2f) }
    val running = rememberPlaying()
    val sp = remember(len) { SphericalPendulum(len.d()) }
    var state by remember(len, th0, swirl) { mutableStateOf(doubleArrayOf(Math.toRadians(th0.d()), 0.0, 0.0, swirl / max(sin(Math.toRadians(th0.d())), 0.05))) }
    val trail = remember(len, th0, swirl) { mutableStateListOf<V3>() }
    val e0 = remember(len, th0, swirl) { sp.energyPerMass(state) }
    LaunchedEffect(running.value, len, th0, swirl) {
        if (!running.value) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val dt = ((now - last) / 1e9).coerceAtMost(0.05); last = now
                var s = state; val n = 8
                repeat(n) { s = sp.step(s, dt / n) }
                state = s
                trail.add(sp.position(s)); if (trail.size > 400) trail.removeAt(0)
            }
        }
    }
    val pos = sp.position(state)
    val view = rememberViewState(9.0, pitch = 0.25)
    Viewport3D(Scene(
        lines = listOf(SceneLine(listOf(V3(0.0, 0.0, 0.0), pos), Color(0xFF78909C), 2.8f, tube = true), SceneLine(trail.toList(), Teal.copy(alpha = 0.85f), 3f, fade = true)),
        balls = listOf(SceneBall(pos, 0.18, Coral), SceneBall(V3.ZERO, 0.06, Color.DarkGray, castShadow = false)),
        meshes = listOf(SceneMesh(Meshes.box(1.2, 1.2, 0.08).let { m -> m.copy(vertices = m.vertices.map { it + V3(0.0, 0.0, 0.04) }) }, Color(0xFF8D6E63), material = Material.MATTE, closed = true, castShadow = false)),
        floor = listOf(Scenes3D.floor(-2.4, 2.4, -2.4, 2.4, -len - 0.35, 8, 8, Color(0xFFCFD8DC), 0.5f))), view, height = 320.dp, playing = running)
    PlayPause(running)
    LabeledSlider(stringResource(R.string.p_length) + " (m)", len, 0.5f..3f, env.fmt(len.d())) { len = (it * 10).roundToInt() / 10f }
    LabeledSlider(stringResource(R.string.p_angle), th0, 5f..80f, "${th0.roundToInt()}°") { th0 = it.roundToInt().toFloat() }
    LabeledSlider(stringResource(R.string.td_swirl) + " (m/s)", swirl, 0f..4f, env.fmt(swirl.d())) { swirl = (it * 10).roundToInt() / 10f }
    ResultCard(exactness = Exactness.APPROXIMATE) {
        ValueRow(stringResource(R.string.o_period_small), "${env.fmt(2 * PI * sqrt(len / 9.80665))} s")
        ValueRow(stringResource(R.string.td_lz), env.fmt(sp.lz(state)))
        ValueRow(stringResource(R.string.td_energy_drift), env.fmt(abs(sp.energyPerMass(state) - e0) / max(abs(e0), 1e-9) * 100) + " %")
    }
}

// ------------------------------------------------------------------ 3D spring
@Composable
fun Spring3DPanel() {
    val env = LocalEnv.current
    var m by rememberSaveable { mutableStateOf(1f) }
    var k by rememberSaveable { mutableStateOf(20f) }
    var amp by rememberSaveable { mutableStateOf(0.4f) }
    var damping by rememberSaveable { mutableStateOf(0.2f) }
    var coils by rememberSaveable { mutableStateOf(10f) }
    val running = rememberPlaying()
    val osc = remember(m, k, amp, damping) { SpringOscillator(m.d(), k.d(), damping.d(), amp.d(), 0.0) }
    var t0 by remember(m, k, amp, damping) { mutableDoubleStateOf(0.0) }
    val t = animatedTime(running.value) - 0.0
    LaunchedEffect(m, k, amp, damping) { t0 = t }
    val tt = t - t0
    val x = osc.position(tt)
    val rest = 2.2
    val bottom = -(rest + x)
    val helix = remember(coils, bottom) { Meshes.helix(0.3, 0.0, bottom + 0.3, coils.d(), 360) }
    val view = rememberViewState(9.0, pitch = 0.2)
    Viewport3D(Scene(
        meshes = listOf(SceneMesh(Meshes.box(1.4, 1.4, 0.12).let { b -> b.copy(vertices = b.vertices.map { it + V3(0.0, 0.0, 0.06) }) }, Color(0xFF8D6E63), material = Material.MATTE, closed = true)),
        lines = listOf(SceneLine(helix, Color(0xFF90A4AE), 3.4f, tube = true), SceneLine(listOf(V3(0.9, 0.0, -rest), V3(1.3, 0.0, -rest)), Color.Gray, 2f)),
        balls = listOf(SceneBall(V3(0.0, 0.0, bottom), 0.3 * m.d().pow(1.0 / 3), Coral))), view, height = 340.dp, playing = running)
    PlayPause(running)
    LabeledSlider(stringResource(R.string.p_mass) + " (kg)", m, 0.2f..5f, env.fmt(m.d())) { m = (it * 10).roundToInt() / 10f }
    LabeledSlider(stringResource(R.string.p_stiffness) + " (N/m)", k, 2f..100f, env.fmt(k.d())) { k = it.roundToInt().toFloat() }
    LabeledSlider(stringResource(R.string.p_amplitude) + " (m)", amp, 0.05f..1f, env.fmt(amp.d())) { amp = (it * 100).roundToInt() / 100f }
    LabeledSlider(stringResource(R.string.p_damping) + " (kg/s)", damping, 0f..5f, env.fmt(damping.d())) { damping = (it * 10).roundToInt() / 10f }
    LabeledSlider(stringResource(R.string.td_coils), coils, 4f..20f, coils.roundToInt().toString()) { coils = it.roundToInt().toFloat() }
    ResultCard(exactness = Exactness.EXACT) {
        ValueRow(stringResource(R.string.o_period), "T = 2π√(m/k) = ${env.fmt(2 * PI * sqrt(m.d() / k))} s")
        ValueRow("x(t)", "${env.fmt(x)} m")
        ValueRow(stringResource(R.string.o_energy), "${env.fmt(osc.energy(tt))} J")
        ValueRow(stringResource(R.string.o_regime), stringResource(regimeLabel(osc.regime)))
    }
}

fun regimeLabel(r: Any): Int = when (r.toString()) { "UNDER", "UNDERDAMPED" -> R.string.o_under; "CRITICAL" -> R.string.o_critical; "NONE", "UNDAMPED" -> R.string.o_under; else -> R.string.o_over }

package com.nibrascode.mathphysics.ui.science

import androidx.compose.ui.graphics.Color
import com.nibrascode.mathphysics.engine.science.*
import com.nibrascode.mathphysics.engine.three.*
import com.nibrascode.mathphysics.ui.three.*
import kotlin.math.*

/** Pure scene builders for the science lab (kept free of Compose state so they can be unit-tested and previewed). */
object ScienceScenes {
    private val StickGrey = Color(0xFFB0BEC5)
    val Copper = Color(0xFFD08A4C)

    fun elementColor(e: Element) = Color(e.color.toInt())
    fun atomRadius(e: Element, spaceFill: Boolean) = if (spaceFill) e.vdw * 0.85 else 0.16 + e.covalent * 0.32

    /** Ball-and-stick (bonds split in the two atom colours, double/triple bonds as parallel sticks) or space-filling model. */
    /** Camera distance that makes the molecule fill most of the viewport (fov 0.9 → 1/tan(0.45) ≈ 2.07). */
    fun moleculeViewDistance(m: Molecule, spaceFill: Boolean): Double =
        (m.centred().atoms.maxOf { it.pos.norm + atomRadius(it.element, spaceFill) } * 2.7 + 0.3).coerceAtLeast(2.2)

    fun molecule(m: Molecule, spaceFill: Boolean): Scene {
        val atoms = m.centred().atoms
        val balls = atoms.map { SceneBall(it.pos, atomRadius(it.element, spaceFill), elementColor(it.element)) }
        // a soft shadow falls on an invisible plane just under the molecule
        val shadowZ = atoms.minOf { it.pos.z - atomRadius(it.element, spaceFill) } - 0.25
        if (spaceFill) return Scene(balls = balls, shadowZ = shadowZ)
        val meshes = ArrayList<SceneMesh>()
        for (b in m.bonds) {
            val pa = atoms[b.a].pos; val pb = atoms[b.b].pos
            val d = (pb - pa).unit()
            // offset direction for multiple bonds: in the plane of a neighbouring atom when there is one
            val other = (m.neighbours(b.a) - b.b).firstOrNull()?.let { atoms[it].pos - pa } ?: (m.neighbours(b.b) - b.a).firstOrNull()?.let { atoms[it].pos - pb }
            val ref = other?.let { (it - d * (it dot d)) }?.takeIf { it.norm > 1e-6 } ?: (d cross (if (abs(d.z) < 0.9) V3.Z else V3.X))
            val off = ref.unit() * 0.11
            val offsets = when (b.order) { 2 -> listOf(off * 0.5, off * -0.5); 3 -> listOf(off, V3.ZERO, off * -1.0); else -> listOf(V3.ZERO) }
            val r = if (b.order == 1) 0.075 else 0.05
            val mid = (pa + pb) * 0.5
            // sticks start just inside each ball's surface, so the painter's algorithm never draws them across a ball
            val sa = pa + d * (atomRadius(atoms[b.a].element, false) * 0.8); val sb = pb - d * (atomRadius(atoms[b.b].element, false) * 0.8)
            for (o in offsets) {
                meshes += SceneMesh(Meshes.cylinderBetween(sa + o, mid + o, r, 12), elementColor(atoms[b.a].element).lighterStick(), material = Material.PLASTIC, closed = true)
                meshes += SceneMesh(Meshes.cylinderBetween(mid + o, sb + o, r, 12), elementColor(atoms[b.b].element).lighterStick(), material = Material.PLASTIC, closed = true)
            }
        }
        return Scene(meshes = meshes, balls = balls, shadowZ = shadowZ)
    }

    /** Small bright dots that travel along [lines] ([phase] is in line-lengths; the fractional part is used; [reverse] flows backwards). */
    fun sparks(lines: List<List<V3>>, phase: Double, reverse: Boolean = false, perLine: Int = 2): List<SceneBall> =
        lines.flatMapIndexed { i, l ->
            if (l.size < 4) emptyList() else (0 until perLine).mapNotNull { k ->
                val f0 = phase + k.toDouble() / perLine + i * 0.137
                val f = f0 - floor(f0)
                l.getOrNull((((if (reverse) 1 - f else f)) * (l.size - 1)).toInt())?.let { SceneBall(it, 0.035, Gold.lighter(0.55f), castShadow = false) }
            }
        }
    private fun Color.lighterStick() = if (red + green + blue > 2.6f) StickGrey else this

    /** Point charges with their field lines and a probe arrow showing E at [probe] (k = 1 units). */
    fun charges(charges: List<PointCharge>, lines: List<List<V3>>, probe: V3?, phase: Double = 0.0): Scene {
        val arrows = ArrayList<SceneArrow>()
        probe?.let { p ->
            val e = Fields3D.field(charges, p)
            if (e.norm > 1e-9) arrows += SceneArrow(p, p + e.unit() * (0.4 + 0.5 * tanh(e.norm)), Color(0xFF6A1B9A), "E")
        }
        return Scene(
            lines = lines.map { SceneLine(it, Gold.copy(alpha = 0.85f), 2.5f) }, arrows = arrows,
            balls = charges.map { SceneBall(it.pos, 0.12 + 0.08 * sqrt(abs(it.q)), if (it.q > 0) Coral else Steel, glow = true) } +
                listOfNotNull(probe?.let { SceneBall(it, 0.07, Color(0xFFFFD54F)) }) + sparks(lines, phase),
        )
    }

    /** Long straight wire along z with circular field lines (direction by the right-hand rule) and a probe at distance [r]. */
    fun wire(currentSign: Double, r: Double, phase: Double = 0.0): Scene {
        val s = if (currentSign < 0) -1.0 else 1.0
        val lines = ArrayList<SceneLine>(); val arrows = ArrayList<SceneArrow>()
        for (z in listOf(-1.4, 0.0, 1.4)) for (rad in listOf(0.45, 0.9, 1.4)) {
            lines += SceneLine(Scenes3D.circle(V3(0.0, 0.0, z), rad, 64), Steel.copy(alpha = 0.8f), 2f)
            val a = if (z == 0.0) 0.6 else 2.4
            val p = V3(rad * cos(a), rad * sin(a), z); val t = V3(-sin(a), cos(a), 0.0) * (0.35 * s)
            arrows += SceneArrow(p, p + t, Steel, null)
        }
        val probe = V3(r, 0.0, 0.0)
        arrows += SceneArrow(V3(0.0, 0.0, -2.3), V3(0.0, 0.0, -2.3) + V3(0.0, 0.0, 0.9 * s), Coral, "I")
        arrows += SceneArrow(probe, probe + V3(0.0, 0.55 * s, 0.0), Color(0xFF6A1B9A), "B")
        return Scene(
            meshes = listOf(SceneMesh(Meshes.cylinderBetween(V3(0.0, 0.0, -2.4), V3(0.0, 0.0, 2.4), 0.07, 14), Copper, material = Material.METAL, closed = true)),
            lines = lines + SceneLine(listOf(V3.ZERO, probe), Color.Gray, 1.2f), arrows = arrows,
            // charge carriers drift along the wire in the direction of the current, and also circle with the field
            balls = listOf(SceneBall(probe, 0.07, Color(0xFFFFD54F))) + (0 until 6).map { k ->
                val f = (phase * 2 + k / 6.0).let { it - floor(it) }
                SceneBall(V3(0.0, 0.0, (if (s > 0) -2.3 + 4.6 * f else 2.3 - 4.6 * f)), 0.06, Gold.lighter(0.5f), castShadow = false, glow = true)
            } + circleSparks(s, phase),
        )
    }

    private fun circleSparks(s: Double, phase: Double): List<SceneBall> = listOf(-1.4, 0.0, 1.4).flatMap { z -> listOf(0.45, 0.9, 1.4).map { rad ->
        val a = s * (phase * 2 * PI * (0.9 / rad)) + z
        SceneBall(V3(rad * cos(a), rad * sin(a), z), 0.03, Steel.lighter(0.6f), castShadow = false)
    } }

    /** Solenoid coil (radius [radius], length [length], [turns] windings) with precomputed field [lines]. */
    fun solenoid(radius: Double, length: Double, turns: Int, lines: List<List<V3>>, currentSign: Double, phase: Double = 0.0): Scene {
        val coil = Meshes.helix(radius, -length / 2, length / 2, turns.toDouble(), turns * 24)
        val s = if (currentSign < 0) -1.0 else 1.0
        return Scene(
            lines = lines.map { SceneLine(it, Steel.copy(alpha = 0.85f), 2f) } + SceneLine(coil, Copper, 4.2f, tube = true),
            balls = sparks(lines, phase * 0.6, reverse = s < 0),
            arrows = listOf(SceneArrow(V3(0.0, 0.0, -length * 0.3 * s), V3(0.0, 0.0, length * 0.3 * s), Color(0xFF6A1B9A), "B")),
        )
    }

    /** Field lines of a solenoid in scene units: seeds across the mid-plane, traced both ways. */
    fun solenoidLines(radius: Double, length: Double, turns: Int): List<List<V3>> {
        val f = { p: V3 -> Magnetism.solenoidField(p, radius, length, turns, 1.0, 28) }
        val out = ArrayList<List<V3>>()
        for (k in listOf(0.0, 0.3, 0.6, 0.85)) for (side in listOf(1.0, -1.0)) {
            if (k == 0.0 && side < 0) continue
            val start = V3(side * k * radius, 0.0, 0.0)
            val fwd = Magnetism.traceLine(f, start, 0.05, 700, 3.2)
            if (fwd.last() == start && fwd.size > 3) { out += fwd; continue }
            val back = Magnetism.traceLine({ p -> -f(p) }, start, 0.05, 700, 3.2)
            out += back.reversed() + fwd.drop(1)
        }
        return out
    }

    /** Water-surface view of two coherent sources; [amplitudeMode] shows the time-averaged amplitude instead. */
    fun interference(w: TwoSourceInterference, t: Double, amplitudeMode: Boolean, n: Int = 40, half: Double = 5.0): Scene {
        val mesh = Meshes.surface({ x, y -> if (amplitudeMode) 0.35 * w.amplitude(x, y) else 0.3 * w.height(x, y, t) }, -half to half, -half to half, n)
        val d = w.separation / 2
        return Scene(
            meshes = listOf(SceneMesh(mesh, Color(0xFF4FA3E0), material = Material.GLOSSY, castShadow = false)),
            balls = listOf(SceneBall(V3(-d, 0.0, 0.8), 0.13, Coral, glow = true), SceneBall(V3(d, 0.0, 0.8), 0.13, Coral, glow = true)),
            lines = listOf(SceneLine(listOf(V3(-d, 0.0, 0.0), V3(-d, 0.0, 0.8)), Color.Gray, 1.5f), SceneLine(listOf(V3(d, 0.0, 0.0), V3(d, 0.0, 0.8)), Color.Gray, 1.5f)),
        )
    }
}

package com.nibrascode.mathphysics.engine.science

import com.nibrascode.mathphysics.engine.three.V3
import kotlin.math.*

/** Element data for the molecule viewer: CPK colour (ARGB), covalent and van der Waals radii (Å), atomic mass (u). */
enum class Element(val symbol: String, val color: Long, val covalent: Double, val vdw: Double, val mass: Double) {
    H("H", 0xFFF5F5F5, 0.31, 1.20, 1.008),
    C("C", 0xFF4A4A4A, 0.76, 1.70, 12.011),
    N("N", 0xFF3050F8, 0.71, 1.55, 14.007),
    O("O", 0xFFFF0D0D, 0.66, 1.52, 15.999),
    Cl("Cl", 0xFF1FC01F, 1.02, 1.75, 35.45),
}

data class Atom(val element: Element, val pos: V3)
/** [order] 1, 2 or 3; aromatic bonds are stored as alternating 1/2 (Kekulé) with [aromatic] = true. */
data class Bond(val a: Int, val b: Int, val order: Int = 1, val aromatic: Boolean = false)

enum class MoleculeShape { DIATOMIC, LINEAR, BENT, TRIGONAL_PLANAR, TRIGONAL_PYRAMIDAL, TETRAHEDRAL, PLANAR_RING, CHAIN }

data class Molecule(val id: String, val formula: String, val atoms: List<Atom>, val bonds: List<Bond>, val shape: MoleculeShape) {
    val molarMass: Double get() = atoms.sumOf { it.element.mass }
    fun neighbours(i: Int) = bonds.mapNotNull { if (it.a == i) it.b else if (it.b == i) it.a else null }
    fun length(b: Bond) = (atoms[b.a].pos - atoms[b.b].pos).norm

    /** Every bond angle X–A–Y in degrees, centred on atom A. */
    fun bondAngles(): List<BondAngle> {
        val out = ArrayList<BondAngle>()
        for (i in atoms.indices) {
            val n = neighbours(i)
            for (p in n.indices) for (q in p + 1 until n.size) {
                val u = atoms[n[p]].pos - atoms[i].pos; val v = atoms[n[q]].pos - atoms[i].pos
                val c = ((u dot v) / (u.norm * v.norm)).coerceIn(-1.0, 1.0)
                out += BondAngle(n[p], i, n[q], Math.toDegrees(acos(c)))
            }
        }
        return out
    }

    /** Angles grouped by element pattern (e.g. "H–C–H"), averaged, for a compact info card. */
    fun angleSummary(): List<Pair<String, Double>> = bondAngles().groupBy { a ->
        val ends = listOf(atoms[a.a].element.symbol, atoms[a.c].element.symbol).sorted()
        "${ends[0]}–${atoms[a.b].element.symbol}–${ends[1]}"
    }.map { (k, v) -> k to v.map { it.degrees }.average() }

    fun lengthSummary(): List<Pair<String, Double>> = bonds.groupBy { b ->
        val e = listOf(atoms[b.a].element.symbol, atoms[b.b].element.symbol).sorted()
        val sym = if (b.aromatic) "⋯" else when (b.order) { 2 -> "="; 3 -> "≡"; else -> "–" }
        "${e[0]}$sym${e[1]}".let { if (b.aromatic) "${e[0]}–${e[1]} (arom.)" else it }
    }.map { (k, v) -> k to v.map(::length).average() }

    /** Molecule recentred on its geometric centre. */
    fun centred(): Molecule {
        val c = atoms.fold(V3.ZERO) { s, a -> s + a.pos } * (1.0 / atoms.size)
        return copy(atoms = atoms.map { it.copy(pos = it.pos - c) })
    }
    val radius: Double get() = centred().atoms.maxOf { it.pos.norm + it.element.vdw * 0.5 }
}

data class BondAngle(val a: Int, val b: Int, val c: Int, val degrees: Double)

/** Experimental gas-phase geometries (bond lengths in Å, angles from the literature). */
object Molecules {
    private fun sph(r: Double, polarDeg: Double, azDeg: Double): V3 {
        val t = Math.toRadians(polarDeg); val p = Math.toRadians(azDeg)
        return V3(r * sin(t) * cos(p), r * sin(t) * sin(p), r * cos(t))
    }

    private fun bent(center: Element, side: Element, r: Double, angle: Double, id: String, formula: String): Molecule {
        val h = Math.toRadians(angle / 2)
        return Molecule(id, formula, listOf(Atom(center, V3.ZERO), Atom(side, V3(r * sin(h), 0.0, -r * cos(h))), Atom(side, V3(-r * sin(h), 0.0, -r * cos(h)))),
            listOf(Bond(0, 1), Bond(0, 2)), MoleculeShape.BENT).centred()
    }

    /** Central atom with three equal substituents forming the angle [angle] between each pair (pyramidal). */
    private fun pyramidal(center: Element, side: Element, r: Double, angle: Double, id: String, formula: String): Molecule {
        val cosT = sqrt((2 * cos(Math.toRadians(angle)) + 1) / 3)
        val polar = 180 - Math.toDegrees(acos(cosT))
        val atoms = listOf(Atom(center, V3.ZERO)) + (0 until 3).map { Atom(side, sph(r, polar, 120.0 * it)) }
        return Molecule(id, formula, atoms, (1..3).map { Bond(0, it) }, MoleculeShape.TRIGONAL_PYRAMIDAL).centred()
    }

    private fun diatomic(a: Element, b: Element, r: Double, order: Int, id: String, formula: String) =
        Molecule(id, formula, listOf(Atom(a, V3(0.0, 0.0, r / 2)), Atom(b, V3(0.0, 0.0, -r / 2))), listOf(Bond(0, 1, order)), MoleculeShape.DIATOMIC)

    val H2O = bent(Element.O, Element.H, 0.9572, 104.52, "H2O", "H₂O")
    val CO2 = Molecule("CO2", "CO₂", listOf(Atom(Element.C, V3.ZERO), Atom(Element.O, V3(1.16, 0.0, 0.0)), Atom(Element.O, V3(-1.16, 0.0, 0.0))),
        listOf(Bond(0, 1, 2), Bond(0, 2, 2)), MoleculeShape.LINEAR)
    val CH4: Molecule = run {
        val d = 1.087 / sqrt(3.0)
        Molecule("CH4", "CH₄", listOf(Atom(Element.C, V3.ZERO), Atom(Element.H, V3(d, d, d)), Atom(Element.H, V3(d, -d, -d)), Atom(Element.H, V3(-d, d, -d)), Atom(Element.H, V3(-d, -d, d))),
            (1..4).map { Bond(0, it) }, MoleculeShape.TETRAHEDRAL)
    }
    val NH3 = pyramidal(Element.N, Element.H, 1.012, 106.7, "NH3", "NH₃")
    val O2 = diatomic(Element.O, Element.O, 1.208, 2, "O2", "O₂")
    val N2 = diatomic(Element.N, Element.N, 1.098, 3, "N2", "N₂")
    val HCl = diatomic(Element.H, Element.Cl, 1.275, 1, "HCl", "HCl")
    /** Ethanol, anti conformer. */
    val C2H5OH: Molecule = run {
        val a = listOf(
            Atom(Element.C, V3(1.1879, -0.3829, 0.0)), Atom(Element.C, V3(0.0, 0.5526, 0.0)), Atom(Element.O, V3(-1.1867, -0.2472, 0.0)),
            Atom(Element.H, V3(-1.9237, 0.3850, 0.0)), Atom(Element.H, V3(2.1220, 0.1845, 0.0)), Atom(Element.H, V3(1.1661, -1.0261, 0.8811)),
            Atom(Element.H, V3(1.1661, -1.0261, -0.8811)), Atom(Element.H, V3(0.0284, 1.2052, 0.8823)), Atom(Element.H, V3(0.0284, 1.2052, -0.8823)),
        )
        Molecule("C2H5OH", "C₂H₅OH", a, listOf(Bond(0, 1), Bond(1, 2), Bond(2, 3), Bond(0, 4), Bond(0, 5), Bond(0, 6), Bond(1, 7), Bond(1, 8)), MoleculeShape.CHAIN).centred()
    }
    val C6H6: Molecule = run {
        val rc = 1.397; val rh = rc + 1.084
        val atoms = (0 until 6).map { Atom(Element.C, V3(rc * cos(PI / 3 * it), rc * sin(PI / 3 * it), 0.0)) } +
            (0 until 6).map { Atom(Element.H, V3(rh * cos(PI / 3 * it), rh * sin(PI / 3 * it), 0.0)) }
        val bonds = (0 until 6).map { Bond(it, (it + 1) % 6, if (it % 2 == 0) 2 else 1, aromatic = true) } + (0 until 6).map { Bond(it, it + 6) }
        Molecule("C6H6", "C₆H₆", atoms, bonds, MoleculeShape.PLANAR_RING)
    }
    val C2H4: Molecule = run {
        val cc = 1.339 / 2; val ch = 1.087; val h = Math.toRadians(121.3)
        val hx = cc + ch * cos(PI - h); val hy = ch * sin(PI - h)
        Molecule("C2H4", "C₂H₄", listOf(Atom(Element.C, V3(cc, 0.0, 0.0)), Atom(Element.C, V3(-cc, 0.0, 0.0)),
            Atom(Element.H, V3(hx, hy, 0.0)), Atom(Element.H, V3(hx, -hy, 0.0)), Atom(Element.H, V3(-hx, hy, 0.0)), Atom(Element.H, V3(-hx, -hy, 0.0))),
            listOf(Bond(0, 1, 2), Bond(0, 2), Bond(0, 3), Bond(1, 4), Bond(1, 5)), MoleculeShape.TRIGONAL_PLANAR)
    }
    val C2H2 = Molecule("C2H2", "C₂H₂", listOf(Atom(Element.C, V3(0.601, 0.0, 0.0)), Atom(Element.C, V3(-0.601, 0.0, 0.0)),
        Atom(Element.H, V3(1.664, 0.0, 0.0)), Atom(Element.H, V3(-1.664, 0.0, 0.0))), listOf(Bond(0, 1, 3), Bond(0, 2), Bond(1, 3)), MoleculeShape.LINEAR)

    val all = listOf(H2O, CO2, CH4, NH3, O2, N2, HCl, C2H5OH, C6H6, C2H4, C2H2)
    fun byId(id: String) = all.firstOrNull { it.id == id }
}

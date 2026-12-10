package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.science.Block
import com.nibrascode.mathphysics.engine.science.BohrModel
import com.nibrascode.mathphysics.engine.science.ElementCategory
import com.nibrascode.mathphysics.engine.science.MatterState
import com.nibrascode.mathphysics.engine.science.PeriodicTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PeriodicTableTest {
    private val els = PeriodicTable.elements

    @Test fun all118ElementsInOrder() {
        assertEquals(118, els.size)
        els.forEachIndexed { i, e -> assertEquals(i + 1, e.z) }
        assertEquals(els.size, els.map { it.symbol }.toSet().size)
        assertEquals("Og", PeriodicTable.byZ(118).symbol)
        assertEquals(26, PeriodicTable.bySymbol("fe")!!.z)
    }

    @Test fun electronShellsAddUpToZ() {
        for (e in els) {
            assertEquals("${e.symbol} ${e.configuration}", e.z, e.shells.sum())
            assertEquals(e.symbol, e.z, e.subshells.sumOf { it.electrons })
            assertTrue(e.symbol, e.shells.all { it >= 0 })
            // Bohr capacities 2n² are never exceeded
            e.shells.forEachIndexed { i, c -> assertTrue(e.symbol, c <= 2 * (i + 1) * (i + 1)) }
            // the outermost occupied shell is the period (Pd is the one textbook exception: [Kr] 4d¹⁰)
            if (e.symbol != "Pd") assertEquals(e.symbol, e.period, e.shells.size)
        }
    }

    @Test fun textbookShellsAndConfigurations() {
        assertEquals(listOf(2, 8, 1), PeriodicTable.bySymbol("Na")!!.shells)
        assertEquals(listOf(2, 8, 18, 32, 18, 1), PeriodicTable.bySymbol("Au")!!.shells)
        assertEquals(listOf(2, 8, 13, 1), PeriodicTable.bySymbol("Cr")!!.shells)       // 3d⁵ 4s¹ exception
        assertEquals(listOf(2, 8, 18, 1), PeriodicTable.bySymbol("Cu")!!.shells)
        assertEquals("[Ar] 3d⁵ 4s¹", PeriodicTable.bySymbol("Cr")!!.prettyConfiguration)
        assertTrue(PeriodicTable.byZ(118).predictedConfiguration)
    }

    @Test fun periodsGroupsAndBlocks() {
        fun pg(s: String) = PeriodicTable.bySymbol(s)!!.let { it.period to it.group }
        assertEquals(1 to 1, pg("H")); assertEquals(1 to 18, pg("He")); assertEquals(2 to 13, pg("B")); assertEquals(3 to 17, pg("Cl"))
        assertEquals(4 to 8, pg("Fe")); assertEquals(5 to 11, pg("Ag")); assertEquals(6 to 4, pg("Hf")); assertEquals(6 to 18, pg("Rn"))
        assertEquals(7 to 18, pg("Og")); assertEquals(7 to 2, pg("Ra"))
        assertNull(PeriodicTable.bySymbol("La")!!.group); assertNull(PeriodicTable.bySymbol("Lr")!!.group)
        assertEquals(Block.F, PeriodicTable.bySymbol("U")!!.block); assertEquals(Block.S, PeriodicTable.bySymbol("He")!!.block)
        assertEquals(Block.D, PeriodicTable.bySymbol("Zn")!!.block); assertEquals(Block.P, PeriodicTable.bySymbol("Pb")!!.block)
        // every element has its own grid cell
        assertEquals(118, els.map { PeriodicTable.gridPosition(it.z) }.toSet().size)
        els.forEach { val (r, c) = PeriodicTable.gridPosition(it.z); assertTrue(r in 1..9 && c in 1..18) }
        // groups by category
        els.filter { it.category == ElementCategory.NOBLE_GAS }.forEach { assertEquals(18, it.group) }
        els.filter { it.category == ElementCategory.ALKALI_METAL }.forEach { assertEquals(1, it.group) }
        els.filter { it.category == ElementCategory.HALOGEN }.forEach { assertEquals(17, it.group) }
        assertEquals(15, els.count { it.category == ElementCategory.LANTHANIDE })
    }

    @Test fun physicalDataLooksRight() {
        assertEquals(MatterState.LIQUID, PeriodicTable.bySymbol("Hg")!!.state); assertEquals(MatterState.LIQUID, PeriodicTable.bySymbol("Br")!!.state)
        assertEquals(MatterState.GAS, PeriodicTable.bySymbol("N")!!.state)
        assertEquals(12.011, PeriodicTable.bySymbol("C")!!.atomicWeight, 0.01)
        assertEquals(30, PeriodicTable.bySymbol("Fe")!!.neutrons) // 56Fe
        assertEquals(3.98, PeriodicTable.bySymbol("F")!!.electronegativity!!, 1e-9)
        assertNull(PeriodicTable.bySymbol("C")!!.discovered) // "Ancient"
        els.zipWithNext().forEach { (a, b) -> if (a.z !in listOf(18, 27, 52, 90, 92)) assertTrue("${a.symbol}→${b.symbol}", b.atomicWeight > a.atomicWeight - 2.0) }
    }

    @Test fun searchByNameSymbolOrNumber() {
        val names = mapOf(26 to "Iron", 8 to "Oxygen", 76 to "Osmium")
        fun name(z: Int) = names[z] ?: "x"
        assertEquals(listOf(26), PeriodicTable.search("fe") { name(it.z) }.map { it.z })
        assertEquals(listOf(26), PeriodicTable.search("26") { name(it.z) }.map { it.z })
        assertEquals(listOf(26), PeriodicTable.search("iro") { name(it.z) }.map { it.z })
        assertTrue(PeriodicTable.search("o") { name(it.z) }.any { it.z == 8 })
        assertEquals(118, PeriodicTable.search(" ") { name(it.z) }.size)
    }

    @Test fun bohrGeometry() {
        val au = PeriodicTable.bySymbol("Au")!!
        val es = BohrModel.electrons(au.shells, 1.7)
        assertEquals(79, es.size)
        es.forEach { (n, p) -> assertEquals(BohrModel.shellRadius(n), p.norm, 1e-9) }
        assertTrue(BohrModel.angularSpeed(1) > BohrModel.angularSpeed(2))
        val nuc = BohrModel.nucleus(au.z, au.neutrons)
        assertEquals(BohrModel.NUCLEUS_MAX_BALLS, nuc.size)
        assertEquals(79.0 / 197, nuc.count { it.first }.toDouble() / nuc.size, 0.05)
        val he = BohrModel.nucleus(2, 2); assertEquals(4, he.size); assertEquals(2, he.count { it.first })
        assertEquals(1, BohrModel.nucleus(1, 0).size)
    }
}

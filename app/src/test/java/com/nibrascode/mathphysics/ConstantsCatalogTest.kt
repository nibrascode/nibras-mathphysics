package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.physics.ConstCategory
import com.nibrascode.mathphysics.engine.physics.ConstantsCatalog
import com.nibrascode.mathphysics.engine.physics.PhysConstants
import com.nibrascode.mathphysics.engine.physics.RefTable
import com.nibrascode.mathphysics.engine.physics.ReferenceData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

/** Checks every constant against the NIST CODATA 2022 listing (test resource codata2022_allascii.txt). */
class ConstantsCatalogTest {
    private data class Nist(val value: Double, val uncertainty: Double?, val truncated: Boolean)

    private val nist: Map<String, Nist> by lazy {
        val text = javaClass.classLoader!!.getResourceAsStream("codata2022_allascii.txt")!!.bufferedReader().readText()
        text.lines().dropWhile { !it.startsWith("-----") }.drop(1).filter { it.isNotBlank() }.associate { line ->
            val name = line.substring(0, 60).trim(); val v = line.substring(60, 85).trim(); val u = line.substring(85, 110).trim()
            fun num(s: String) = s.replace(" ", "").replace("...", "").replace("e", "E").toDouble()
            name to Nist(num(v), if (u == "(exact)") null else num(u), v.contains("..."))
        }
    }

    @Test fun everyConstantHasMetadataAndANameString() {
        val rows = ReferenceData.table(RefTable.CONSTANTS)
        assertEquals(rows.size, ConstantsCatalog.all.size)
        assertEquals(rows.size, ConstantsCatalog.infos.size)
        for (k in ConstantsCatalog.all) assertNotNull(k.info.symbol, com.nibrascode.mathphysics.ui.i18n.L10n.refItem(k.info.symbol))
    }

    @Test fun valuesAndUncertaintiesMatchCodata2022() {
        var checked = 0
        for (k in ConstantsCatalog.all) {
            val name = k.info.nistName ?: continue
            val n = nist[name] ?: error("'$name' not in the NIST table")
            val tol = if (n.truncated) 1e-9 else 1e-13
            assertEquals(name, if (k.info.nistNegative) -n.value else n.value, k.value, abs(n.value) * tol)
            if (n.uncertainty == null) assertNull(name, k.info.uncertainty)
            else assertEquals(name, n.uncertainty, k.info.uncertainty!!, n.uncertainty * 1e-9)
            checked++
        }
        assertTrue(checked >= 45)
    }

    @Test fun formulaConstantsAreTheSameObjects() {
        // single source: formula constants appear unchanged in the catalog
        for (c in PhysConstants.all) assertEquals(c.symbol, c.value, ConstantsCatalog.bySymbol(c.symbol)!!.value, 0.0)
        val k = ConstantsCatalog.bySymbol("k_e")!!
        assertTrue(k.info.derived)
        assertEquals(1 / (4 * PI * ConstantsCatalog.bySymbol("eps_0")!!.value), k.value, k.value * 1e-10)
        assertEquals(ConstantsCatalog.bySymbol("eps_0")!!.relativeUncertainty, k.relativeUncertainty, 1e-11)
    }

    @Test fun derivedRelationsHold() {
        fun v(s: String) = ConstantsCatalog.bySymbol(s)!!.value
        assertEquals(v("q_e") / v("h_P") * 2, v("K_J"), v("K_J") * 1e-9)
        assertEquals(v("h_P") / (v("q_e") * v("q_e")), v("R_K"), v("R_K") * 1e-9)
        assertEquals(v("m_p") / v("m_e"), v("mp_me"), 1e-6)
        assertEquals(v("N_A") * v("k_B"), v("R_gas"), 1e-8)
        assertEquals(v("q_e"), v("eV"), 0.0)
        assertTrue(ConstantsCatalog.bySymbol("c_0")!!.exact); assertEquals(0.0, ConstantsCatalog.bySymbol("c_0")!!.relativeUncertainty, 0.0)
        assertEquals(1.5e-10, ConstantsCatalog.bySymbol("alpha_fs")!!.relativeUncertainty, 0.1e-10)
    }

    @Test fun search() {
        val names = mapOf("h_P" to "Planck constant", "hbar" to "Reduced Planck constant", "mu_B" to "Bohr magneton", "a_0" to "Bohr radius")
        fun s(q: String, c: ConstCategory? = null) = ConstantsCatalog.search(q, c) { names[it.info.symbol] ?: it.info.symbol }.map { it.info.symbol }
        assertEquals(setOf("h_P", "hbar"), s("planck").toSet())
        assertTrue(s("bohr").containsAll(listOf("mu_B", "a_0")))
        assertEquals(listOf("a_0"), s("bohr", ConstCategory.ATOMIC_NUCLEAR))
        assertTrue(s("α").contains("alpha_fs"))
        assertTrue(s("magneton").contains("mu_N")) // NIST name
        assertEquals(ConstantsCatalog.all.size, s("").size)
    }
}

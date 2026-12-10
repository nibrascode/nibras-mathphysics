package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.units.ConverterCategory
import com.nibrascode.mathphysics.engine.units.UnitSearch
import com.nibrascode.mathphysics.engine.units.Units
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class UnitConverterTest {
    private fun conv(v: String, a: String, b: String) = Units.convert(BigDecimal(v), Units.get(a), Units.get(b))
    private fun eq(expected: String, actual: BigDecimal, digits: Int = 30) = assertEquals(0, BigDecimal(expected).round(java.math.MathContext(digits)).compareTo(actual.round(java.math.MathContext(digits))))

    @Test fun requiredCategoriesArePresent() {
        val need = listOf("LENGTH", "MASS", "TIME", "AREA", "VOLUME", "SPEED", "ENERGY", "POWER", "PRESSURE", "TEMPERATURE", "FORCE", "ANGLE", "DATA")
        val have = ConverterCategory.entries.map { it.name }
        need.forEach { assertTrue(it, it in have) }
        // every unit of a category shares its dimension
        ConverterCategory.entries.forEach { c -> c.quantity.units.forEach { assertEquals(c.quantity.dim, it.dim) } }
    }

    @Test fun exactDefinitions() {
        eq("0.3048", conv("1", "ft", "m")); eq("1609.344", conv("1", "mi", "m")); eq("0.45359237", conv("1", "lb", "kg"))
        eq("4.4482216152605", conv("1", "lbf", "N")); eq("101325", conv("1", "atm", "Pa")); eq("4.184", conv("1", "cal", "J"))
        eq("6894.757293168361", conv("1", "psi", "Pa"), 16)
        eq("100", conv("212", "degF", "degC")); eq("-40", conv("-40", "degC", "degF")); eq("0", conv("-459.67", "degF", "K"))
        eq("1024", conv("1", "KiB", "B")); eq("180", conv("3.14159265358979323846264338327950", "rad", "deg"), 20)
        val f = Units.factor(Units.get("in"), Units.get("cm"))!!; assertTrue(f.exact); assertEquals(0, BigDecimal("2.54").compareTo(f.value))
        val g = Units.factor(Units.get("deg"), Units.get("rad"))!!; assertFalse(g.exact)
        assertNull(Units.factor(Units.get("degC"), Units.get("degF")))
        assertTrue(Units.get("ft").exact); assertFalse(Units.get("deg").exact)
    }

    @Test fun searchFindsUnitsByNameSymbolAndCategory() {
        assertEquals("ft", UnitSearch.search("foot").first().unit.id)
        assertEquals("degF", UnitSearch.search("fahrenheit").first().unit.id)
        assertEquals("KiB", UnitSearch.search("KiB").first().unit.id)
        assertTrue(UnitSearch.search("pressure").isNotEmpty())
        assertTrue(UnitSearch.search("Druck") { if (it == ConverterCategory.PRESSURE) "Druck" else it.name }.all { it.category == ConverterCategory.PRESSURE })
        assertTrue(UnitSearch.search("zzzz").isEmpty())
    }

    @Test fun quickConversions() {
        val q = UnitSearch.quick("5 ft to m")!!; eq("1.524", q.result)
        eq("100", UnitSearch.quick("212 F in C")!!.result)
        eq("2.54", UnitSearch.quick("1 in to cm")!!.result)
        eq("1000", UnitSearch.quick("1,0 kW W")!!.result)
        eq("0.001", UnitSearch.quick("1 mW → W")!!.result)
        assertEquals("MW", UnitSearch.quick("1 MW to W")!!.from.id)
        assertNull(UnitSearch.quick("5 ft to kg")); assertNull(UnitSearch.quick("hello"))
        assertNotNull(UnitSearch.quick("90 deg to rad"))
    }
}

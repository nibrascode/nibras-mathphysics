package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.data.Favorites
import com.nibrascode.mathphysics.data.HistoryEntry
import com.nibrascode.mathphysics.data.HistoryLinks
import com.nibrascode.mathphysics.data.HistoryLinks.Category
import org.junit.Assert.*
import org.junit.Test

class FavoritesHistoryTest {
    @Test fun toggleKeepsOrderAndRoundTrips() {
        var f = emptyList<String>()
        f = Favorites.toggle(f, "formula:ohm"); f = Favorites.toggle(f, "math:equation"); f = Favorites.toggle(f, "science:molecules")
        assertEquals(listOf("formula:ohm", "math:equation", "science:molecules"), f)
        f = Favorites.toggle(f, "math:equation")
        assertEquals(listOf("formula:ohm", "science:molecules"), f)
        assertEquals(f, Favorites.decode(Favorites.encode(f)))
        assertEquals(f, Favorites.toggle(f, "bogus"))
        assertEquals(emptyList<String>(), Favorites.decode(null))
        assertEquals(listOf("sim:lens"), Favorites.decode("sim:lens\n\nnope\nsim:lens\nformula:"))
        var many = emptyList<String>(); repeat(Favorites.MAX + 5) { many = Favorites.toggle(many, "formula:f$it") }
        assertEquals(Favorites.MAX, many.size); assertEquals("formula:f${Favorites.MAX + 4}", many.last())
    }

    @Test fun favoriteRoutes() {
        assertEquals("formula/ohm", Favorites.route("formula:ohm"))
        assertEquals("math/equation", Favorites.route("math:equation"))
        assertEquals("science/optics", Favorites.route("science:optics"))
        assertEquals("three/solids", Favorites.route("three:solids"))
        assertEquals("sim/projectile", Favorites.route("sim:projectile"))
        assertEquals("converter", Favorites.route("screen:converter"))
        assertNull(Favorites.route("http:evil"))
    }

    @Test fun historyRoutesAndFilter() {
        val enc: (String) -> String = { java.net.URLEncoder.encode(it, "UTF-8") }
        assertEquals("math/equation?q=x%5E2%3D4", HistoryLinks.route("equation", "x^2=4", enc))
        assertEquals("math/system?q=" + enc("x+y=2\nx-y=0"), HistoryLinks.route("system", "x+y=2; x-y=0", enc))
        assertEquals("math/derivative", HistoryLinks.route("derivative", "sin(x)", enc))
        assertEquals("formula/ohm", HistoryLinks.route("formula:ohm", "V = I R", enc))
        assertEquals("calc", HistoryLinks.route("calc", "1+1", enc))
        assertNull(HistoryLinks.route("formula", "legacy entry without id", enc))
        val h = listOf(
            HistoryEntry(1, "calc", "2+2", "4"), HistoryEntry(2, "equation", "x^2=4", "x = -2; x = 2"),
            HistoryEntry(3, "formula:ohm", "V = I R", "V = 12 V"), HistoryEntry(4, "integral", "x^2", "x^3/3"), HistoryEntry(5, "convert", "1 m", "100 cm"))
        assertEquals(listOf(2L), HistoryLinks.filter(h, Category.ALGEBRA, "").map { it.id })
        assertEquals(listOf(3L), HistoryLinks.filter(h, Category.PHYSICS, "").map { it.id })
        assertEquals(listOf(4L), HistoryLinks.filter(h, Category.CALCULUS, "").map { it.id })
        assertEquals(listOf(5L), HistoryLinks.filter(h, Category.OTHER, "").map { it.id })
        assertEquals(listOf(2L, 4L), HistoryLinks.filter(h, Category.ALL, "X^").map { it.id })
        assertEquals(listOf(3L), HistoryLinks.filter(h, Category.ALL, "12 v").map { it.id })
    }
}

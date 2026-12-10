package com.nibrascode.mathphysics

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.nibrascode.mathphysics.data.ThemeMode
import com.nibrascode.mathphysics.engine.three.Meshes
import com.nibrascode.mathphysics.engine.three.V3
import com.nibrascode.mathphysics.ui.common.Adaptive
import com.nibrascode.mathphysics.ui.three.Backdrop
import com.nibrascode.mathphysics.ui.three.Scene
import com.nibrascode.mathphysics.ui.three.SceneArrow
import com.nibrascode.mathphysics.ui.three.SceneBall
import com.nibrascode.mathphysics.ui.three.SceneLine
import com.nibrascode.mathphysics.ui.three.SceneMesh
import com.nibrascode.mathphysics.ui.three.SceneTone
import com.nibrascode.mathphysics.ui.theme.BlackScheme
import com.nibrascode.mathphysics.ui.theme.DarkScheme
import com.nibrascode.mathphysics.ui.theme.LightScheme
import com.nibrascode.mathphysics.ui.theme.isDarkMode
import com.nibrascode.mathphysics.ui.theme.schemeFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class DarkModeTabletTest {
    private fun contrast(a: Color, b: Color): Double {
        val la = a.luminance() + 0.05; val lb = b.luminance() + 0.05
        return (max(la, lb) / min(la, lb)).toDouble()
    }

    private fun checkScheme(name: String, s: ColorScheme) {
        // WCAG AA (4.5:1) for text on every surface tone used by the app
        val surfaces = listOf(s.background, s.surface, s.surfaceContainerLowest, s.surfaceContainerLow, s.surfaceContainer, s.surfaceContainerHigh, s.surfaceContainerHighest)
        for (bg in surfaces) {
            assertTrue("$name onSurface", contrast(s.onSurface, bg) >= 4.5)
            assertTrue("$name onSurfaceVariant", contrast(s.onSurfaceVariant, bg) >= 4.5)
            assertTrue("$name primary", contrast(s.primary, bg) >= 4.5)
        }
        assertTrue(name, contrast(s.onPrimary, s.primary) >= 4.5)
        assertTrue(name, contrast(s.onPrimaryContainer, s.primaryContainer) >= 4.5)
        assertTrue(name, contrast(s.onSecondaryContainer, s.secondaryContainer) >= 4.5)
        assertTrue(name, contrast(s.onErrorContainer, s.errorContainer) >= 4.5)
        assertTrue(name, contrast(s.error, s.background) >= 4.5)
    }

    @Test fun colourSchemesAreCompleteAndReadable() {
        checkScheme("light", LightScheme); checkScheme("dark", DarkScheme); checkScheme("black", BlackScheme)
        // surface containers step monotonically (light: darker upward, dark: lighter upward)
        val dark = listOf(DarkScheme.surfaceContainerLowest, DarkScheme.surfaceContainerLow, DarkScheme.surfaceContainer, DarkScheme.surfaceContainerHigh, DarkScheme.surfaceContainerHighest).map { it.luminance() }
        assertEquals(dark.sorted(), dark)
        val light = listOf(LightScheme.surfaceContainerLowest, LightScheme.surfaceContainerLow, LightScheme.surfaceContainer, LightScheme.surfaceContainerHigh, LightScheme.surfaceContainerHighest).map { it.luminance() }
        assertEquals(light.sortedDescending(), light)
        assertEquals(Color.Black, BlackScheme.background)
        assertTrue(BlackScheme.surfaceContainer.luminance() > 0f) // cards stay visible on black
    }

    @Test fun themeModeResolution() {
        assertTrue(isDarkMode(ThemeMode.SYSTEM, true)); assertFalse(isDarkMode(ThemeMode.SYSTEM, false))
        assertTrue(isDarkMode(ThemeMode.DARK, false)); assertFalse(isDarkMode(ThemeMode.LIGHT, true))
        assertSame(LightScheme, schemeFor(false, true)) // pure black only applies to dark
        assertSame(BlackScheme, schemeFor(true, true)); assertSame(DarkScheme, schemeFor(true, false))
    }

    @Test fun darkSceneToneLiftsInkAndDimsFloors() {
        val floor = SceneMesh(Meshes.box(1.0, 1.0, 0.1), Color(0xFF9CCC65))
        val scene = Scene(
            meshes = listOf(SceneMesh(Meshes.box(1.0, 1.0, 1.0), Color(0xFF1E88E5))),
            lines = listOf(SceneLine(listOf(V3.ZERO, V3.X), Color(0xFF263238)), SceneLine(listOf(V3.ZERO, V3.Y), Color(0xFFE53935)),
                SceneLine(listOf(V3.ZERO, V3.Z), Color.Black.copy(alpha = 0.16f))),
            arrows = listOf(SceneArrow(V3.ZERO, V3.X, Color(0xFF37474F))),
            balls = listOf(SceneBall(V3.ZERO, 0.1, Color(0xFF263238)), SceneBall(V3.X, 0.1, Color(0xFFFFB300))),
            floor = listOf(floor),
        )
        val d = SceneTone.forDark(scene)
        assertTrue(d.lines[0].color.luminance() > 0.4f)                 // dark string → light
        assertEquals(scene.lines[1].color, d.lines[1].color)               // bright colours unchanged
        assertEquals(scene.lines[2].color, d.lines[2].color)               // faint shadow lines stay dark
        assertTrue(d.arrows[0].color.luminance() > 0.4f)
        assertTrue(d.balls[0].color.luminance() > 0.4f); assertEquals(scene.balls[1].color, d.balls[1].color)
        assertTrue(d.floor[0].color.luminance() < floor.color.luminance() * 0.5f)
        assertEquals(scene.meshes, d.meshes)
        val space = scene.copy(backdrop = Backdrop.SPACE)
        assertSame(space, SceneTone.forDark(space))
    }

    @Test fun windowSizeClassesDriveTheLayout() {
        fun c(w: Int, h: Int) = Adaptive.sizeClass(w.toFloat(), h.toFloat())
        // phone portrait: one pane, bottom bar
        assertFalse(Adaptive.twoPane(c(411, 891))); assertFalse(Adaptive.navigationRail(c(411, 891)))
        // phone landscape: rail and two panes
        assertTrue(Adaptive.twoPane(c(891, 411))); assertTrue(Adaptive.navigationRail(c(891, 411)))
        assertTrue(Adaptive.twoPane(c(720, 360)))
        // small tablet / foldable portrait: rail, one pane
        assertFalse(Adaptive.twoPane(c(700, 1000))); assertTrue(Adaptive.navigationRail(c(700, 1000)))
        // tablets
        assertTrue(Adaptive.twoPane(c(1280, 800))); assertTrue(Adaptive.twoPane(c(900, 1200)))
        assertTrue(Adaptive.listPaneWidth(c(1280, 800)) > Adaptive.listPaneWidth(c(720, 360)))
    }

    @Test fun everyDetailRouteHasItsHub() {
        assertEquals("science", Adaptive.hubOf("science/{id}")); assertEquals("science", Adaptive.hubOf("science/periodic"))
        assertEquals("sims", Adaptive.hubOf("sim/heat")); assertEquals("three", Adaptive.hubOf("three/solids"))
        assertEquals("math", Adaptive.hubOf("math/equation?q=x")); assertEquals("physics", Adaptive.hubOf("formula/ohm"))
        assertEquals("physics", Adaptive.hubOf("topic/KINEMATICS")); assertEquals("more", Adaptive.hubOf("settings"))
        assertEquals("more", Adaptive.hubOf("science"))
        assertNull(Adaptive.hubOf("calc")); assertNull(Adaptive.hubOf("graph")); assertNull(Adaptive.hubOf("quiz/MIXED")); assertNull(Adaptive.hubOf(null))
        for (h in Adaptive.HUBS) assertTrue(h, h in setOf("physics", "math", "more") || Adaptive.hubOf(h) == "more")
    }
}

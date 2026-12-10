package com.nibrascode.mathphysics

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.nibrascode.mathphysics.engine.export.ExportTheme
import com.nibrascode.mathphysics.engine.three.V3
import com.nibrascode.mathphysics.ui.common.A11y
import com.nibrascode.mathphysics.ui.common.SERIES_COLORS
import com.nibrascode.mathphysics.ui.theme.DarkScheme
import com.nibrascode.mathphysics.ui.theme.LightScheme
import com.nibrascode.mathphysics.ui.three.Backdrop
import com.nibrascode.mathphysics.ui.three.Scene
import com.nibrascode.mathphysics.ui.three.SceneArrow
import com.nibrascode.mathphysics.ui.three.SceneBall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityTest {
    private fun c(a: Color, b: Color) = ExportTheme.contrast(a.toArgb(), b.toArgb())

    @Test fun fontScaleSetting() {
        assertEquals(1f, A11y.fontScale(1f, 1f), 0f)
        assertEquals(2.6f, A11y.fontScale(1.3f, 2f), 1e-6f)
        assertEquals(A11y.MAX_SCALE, A11y.fontScale(2f, 2f), 0f) // capped
        assertEquals(0.85f, A11y.fontScale(1f, 0.1f), 1e-6f)
        assertEquals(1.15f, A11y.nearestScale(1.2f), 0f)
        assertTrue(A11y.FONT_SCALES.contains(1f) && A11y.FONT_SCALES.last() >= 2f)
    }

    @Test fun textAndPlotContrast() {
        for (s in listOf(LightScheme, DarkScheme)) {
            for ((fg, bg) in listOf(s.onSurface to s.surface, s.onSurfaceVariant to s.surface, s.onSurfaceVariant to s.surfaceContainerLow, s.onPrimary to s.primary,
                    s.onPrimaryContainer to s.primaryContainer, s.onSecondaryContainer to s.secondaryContainer, s.onTertiaryContainer to s.tertiaryContainer,
                    s.onErrorContainer to s.errorContainer, s.primary to s.surface, s.error to s.surface))
                assertTrue("${fg} on ${bg}: ${c(fg, bg)}", c(fg, bg) >= 4.5)
            // graph and chart lines: non-text contrast ≥ 3:1 against the plot background
            SERIES_COLORS.forEach { col -> assertTrue("$col ${c(col, s.surfaceContainerLow)}", c(col, s.surfaceContainerLow) >= 3.0) }
        }
    }

    @Test fun sceneSummaryForTalkBack() {
        val s = Scene(arrows = listOf(SceneArrow(V3(0.0, 0.0, 0.0), V3(1.0, 0.0, 0.0), Color.Red, "F"), SceneArrow(V3(0.0, 0.0, 0.0), V3(0.0, 1.0, 0.0), Color.Blue, "v"), SceneArrow(V3(0.0, 0.0, 0.0), V3(0.0, 0.0, 1.0), Color.Blue, "")),
            balls = listOf(SceneBall(V3(0.0, 0.0, 0.0), 0.1, Color.White)), backdrop = Backdrop.SPACE)
        val sum = A11y.summarize(s)
        assertEquals(3, sum.arrows); assertEquals(1, sum.points); assertEquals(listOf("F", "v"), sum.labels); assertTrue(sum.space)
        assertEquals(0, sum.solids)
    }
}

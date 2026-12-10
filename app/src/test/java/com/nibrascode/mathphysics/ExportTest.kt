package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.export.ExportDoc
import com.nibrascode.mathphysics.engine.export.ExportTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportTest {
    @Test fun bothPalettesMeetWcagAA() {
        for (t in ExportTheme.entries) {
            for ((name, fg) in listOf("title" to t.title, "text" to t.text, "muted" to t.muted, "accent" to t.accent, "math" to t.math))
                for (bg in listOf(t.card, t.background)) assertTrue("$t $name ${ExportTheme.contrast(fg, bg)}", ExportTheme.contrast(fg, bg) >= 4.5)
        }
        assertEquals(21.0, ExportTheme.contrast(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 1e-9)
        assertEquals(ExportTheme.DARK, ExportTheme.forDarkMode(true))
    }

    @Test fun safeFileNames() {
        assertEquals("nibras-kinetic-energy-5", ExportDoc("Kinetic energy", "", "").fileStem(5))
        assertEquals("nibras-معادلة-اليوم-1", ExportDoc("معادلة / اليوم", "", "").fileStem(1))
        assertEquals("nibras-export-1", ExportDoc("///", "", "").fileStem(1))
        assertTrue(ExportDoc("x".repeat(100), "", "").fileStem(1).length < 50)
    }
}

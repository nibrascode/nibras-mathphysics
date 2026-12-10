package com.nibrascode.mathphysics.engine.export

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class ExportFormat(val mime: String, val ext: String) { PNG("image/png", "png"), PDF("application/pdf", "pdf") }

/**
 * Colours of an exported image or PDF (ARGB). Both palettes follow the app's Material colours and are checked for
 * WCAG AA contrast in unit tests, so text stays readable whether the file is opened on a light or dark screen.
 */
enum class ExportTheme(val background: Int, val card: Int, val title: Int, val text: Int, val muted: Int, val accent: Int, val math: Int, val rule: Int) {
    LIGHT(0xFFF6F8FC.toInt(), 0xFFFFFFFF.toInt(), 0xFF1F3C88.toInt(), 0xFF1A1C20.toInt(), 0xFF5A5F69.toInt(), 0xFF1F5FBF.toInt(), 0xFF202A44.toInt(), 0xFFD7DCE6.toInt()),
    DARK(0xFF0F1115.toInt(), 0xFF1A1D23.toInt(), 0xFFA9C4FF.toInt(), 0xFFE6E8EE.toInt(), 0xFFAEB4C0.toInt(), 0xFF8DB4FF.toInt(), 0xFFDDE4F7.toInt(), 0xFF343944.toInt());

    companion object {
        fun forDarkMode(dark: Boolean) = if (dark) DARK else LIGHT
        private fun lin(c: Int): Double { val s = c / 255.0; return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4) }
        fun luminance(argb: Int) = 0.2126 * lin(argb shr 16 and 0xFF) + 0.7152 * lin(argb shr 8 and 0xFF) + 0.0722 * lin(argb and 0xFF)
        /** WCAG 2.x contrast ratio (1…21). */
        fun contrast(a: Int, b: Int): Double { val la = luminance(a); val lb = luminance(b); return (max(la, lb) + 0.05) / (min(la, lb) + 0.05) }
    }
}

/** What is exported: a formula, a calculation result or a step-by-step solution. */
data class ExportDoc(
    val title: String, val input: String, val result: String,
    /** (explanation, math) per step; either may be empty. */
    val steps: List<Pair<String, String>> = emptyList(),
    val subtitle: String = "",
) {
    /** File name without extension, safe on every file system. */
    fun fileStem(time: Long): String = "nibras-" + title.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), "-").trim('-').take(32).ifEmpty { "export" } + "-" + time
}

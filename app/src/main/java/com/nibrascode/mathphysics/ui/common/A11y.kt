package com.nibrascode.mathphysics.ui.common

import androidx.compose.runtime.staticCompositionLocalOf
import com.nibrascode.mathphysics.ui.three.Backdrop
import com.nibrascode.mathphysics.ui.three.Scene

/** Accessibility helpers shared by the settings, the theme and the 3D viewport. */
object A11y {
    /** Text sizes offered in Settings, multiplied with the system font size. */
    val FONT_SCALES = listOf(0.85f, 1f, 1.15f, 1.3f, 1.5f, 1.75f, 2f)
    /** Upper bound for system × app scale so screens stay usable even at the largest system setting. */
    const val MAX_SCALE = 3f

    fun fontScale(system: Float, user: Float): Float = (system * user.coerceIn(FONT_SCALES.first(), FONT_SCALES.last())).coerceIn(0.5f, MAX_SCALE)

    fun nearestScale(v: Float): Float = FONT_SCALES.minBy { kotlin.math.abs(it - v) }

    /** What a 3D scene contains, for TalkBack and the visible description under the viewport. */
    data class SceneSummary(val solids: Int, val curves: Int, val arrows: Int, val points: Int, val labels: List<String>, val space: Boolean, val hasFloor: Boolean)

    fun summarize(s: Scene) = SceneSummary(
        solids = s.meshes.size, curves = s.lines.size, arrows = s.arrows.size, points = s.balls.size,
        labels = s.arrows.mapNotNull { it.label?.takeIf { l -> l.isNotBlank() } }.distinct().take(8),
        space = s.backdrop == Backdrop.SPACE, hasFloor = s.floor.isNotEmpty(),
    )
}

/** Title of the current screen, so components such as the 3D viewport can name what they show. */
val LocalScreenTitle = staticCompositionLocalOf { "" }

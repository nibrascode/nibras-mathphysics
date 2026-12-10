package com.nibrascode.mathphysics.ui.three

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/**
 * Adapts a studio scene to the dark theme: floors are dimmed so they don't glare on the dark backdrop, and near-black
 * strokes, arrows and small balls (strings, pivots, dark labels) are lifted so they stay visible. Bright colours are
 * left alone. Space scenes are already dark and are not changed.
 */
object SceneTone {
    /** Luminance below which a line/arrow/ball colour is considered "ink" and lifted on dark backgrounds. */
    const val INK_LUMINANCE = 0.06f

    fun lift(c: Color): Color = if (c.luminance() < INK_LUMINANCE) lerp(c, Color(0xFFDDE3F0), 0.72f).copy(alpha = c.alpha) else c

    fun dimFloor(c: Color): Color = Color(c.red * 0.5f, c.green * 0.5f, c.blue * 0.55f, c.alpha)

    /** Opaque-ish near-black colours only: faint translucent shadow lines stay dark. */
    fun isInk(c: Color) = c.alpha >= 0.5f && c.luminance() < INK_LUMINANCE

    fun forDark(scene: Scene): Scene {
        if (scene.backdrop == Backdrop.SPACE) return scene
        return scene.copy(
            floor = scene.floor.map { it.copy(color = dimFloor(it.color)) },
            lines = scene.lines.map { if (isInk(it.color)) it.copy(color = lift(it.color)) else it },
            arrows = scene.arrows.map { if (isInk(it.color)) it.copy(color = lift(it.color)) else it },
            balls = scene.balls.map { if (isInk(it.color)) it.copy(color = lift(it.color)) else it },
        )
    }
}

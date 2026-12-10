package com.nibrascode.mathphysics.ui.three

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.nibrascode.mathphysics.engine.three.Mesh

/** True when the user turned animations off (Settings → Accessibility → Remove animations sets the animator scale to 0). */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
}

/** Play/pause state for an animated 3D scene: playing by default, paused by default when animations are turned off. */
@Composable
fun rememberPlaying(): MutableState<Boolean> {
    val reduce = rememberReduceMotion()
    return rememberSaveable { mutableStateOf(!reduce) }
}

/**
 * Follows [target] with a soft spring so a changed parameter glides into place instead of jumping
 * (jumps directly when animations are off or the value is not finite).
 */
@Composable
fun smoothValue(target: Double): Double {
    val reduce = rememberReduceMotion()
    if (!target.isFinite()) return target
    val anim = remember { Animatable(target.toFloat()) }
    LaunchedEffect(target, reduce) {
        if (reduce) anim.snapTo(target.toFloat())
        else anim.animateTo(target.toFloat(), spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
    }
    val v = anim.value.toDouble()
    return if (v.isFinite()) v else target
}

/** Morphs vertex positions from the previous mesh to [mesh] over ~0.45 s when both share a layout. */
@Composable
fun rememberMorph(mesh: Mesh): Mesh {
    val reduce = rememberReduceMotion()
    val ends = remember { arrayOf(mesh, mesh) } // [from, to]; plain holders, the Animatable drives recomposition
    val started = remember { arrayOf<Mesh?>(mesh) }
    val progress = remember { Animatable(1f) }
    if (mesh !== ends[1]) {
        ends[0] = lerpMesh(ends[0], ends[1], progress.value.toDouble()) // what is on screen now
        ends[1] = mesh
    }
    val morphable = !reduce && ends[0].vertices.size == mesh.vertices.size
    LaunchedEffect(mesh) {
        if (!morphable) { started[0] = mesh; progress.snapTo(1f); return@LaunchedEffect }
        progress.snapTo(0f); started[0] = mesh
        progress.animateTo(1f, tween(450))
    }
    if (!morphable) return mesh
    if (started[0] !== mesh) return ends[0]
    return lerpMesh(ends[0], ends[1], progress.value.toDouble())
}

/** Spring "pop" from [from] to 1 whenever [key] changes: a newly picked solid grows into view. */
@Composable
fun popScale(key: Any?, from: Float = 0.82f): Double {
    val reduce = rememberReduceMotion()
    val anim = remember { Animatable(1f) }
    val seen = remember { arrayOf(key) }
    val started = remember { arrayOf(key) }
    LaunchedEffect(key) {
        if (reduce || seen[0] == key) { started[0] = key; anim.snapTo(1f); return@LaunchedEffect }
        seen[0] = key
        anim.snapTo(from); started[0] = key
        anim.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow))
    }
    if (!reduce && started[0] != key) return from.toDouble()
    return anim.value.toDouble()
}

/**
 * Phase that advances at [rate] per second while [running]. Unlike rate × time it never jumps when the rate
 * changes (a slider changes a period), so moving objects keep their place and just speed up or slow down.
 */
@Composable
fun animatedPhase(rate: Double, running: Boolean): Double {
    var phase by remember { mutableDoubleStateOf(0.0) }
    val r by rememberUpdatedState(rate)
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val dt = ((now - last) / 1e9).coerceIn(0.0, 0.1); last = now
                if (r.isFinite()) phase += dt * r
            }
        }
    }
    return phase
}

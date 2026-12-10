package com.nibrascode.mathphysics.ui.common

import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowHeightSizeClass
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

/** Where a screen is drawn: alone, as the list (left) pane, or as the detail (right) pane of a two-pane layout. */
enum class PaneRole { SINGLE, LIST, DETAIL }

val LocalPaneRole = staticCompositionLocalOf { PaneRole.SINGLE }

/**
 * Adaptive layout rules based on Material window size classes:
 * - compact width (phones in portrait): one pane, bottom navigation bar;
 * - medium width: navigation rail; two panes only when the height is compact (phones in landscape);
 * - expanded width (tablets, foldables open, desktop windows): navigation rail and list–detail two panes.
 */
@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
object Adaptive {
    /** Readable maximum width of a single column of content. */
    val MaxContentWidth = 840.dp

    fun sizeClass(widthDp: Float, heightDp: Float): WindowSizeClass = WindowSizeClass.calculateFromSize(DpSize(widthDp.dp, heightDp.dp))

    fun twoPane(c: WindowSizeClass): Boolean = c.widthSizeClass == WindowWidthSizeClass.Expanded ||
        (c.widthSizeClass == WindowWidthSizeClass.Medium && c.heightSizeClass == WindowHeightSizeClass.Compact)

    fun navigationRail(c: WindowSizeClass): Boolean = c.widthSizeClass != WindowWidthSizeClass.Compact

    fun listPaneWidth(c: WindowSizeClass): Dp = if (c.widthSizeClass == WindowWidthSizeClass.Expanded) 380.dp else 300.dp

    /** Hub screens that list items; on two panes they stay on the left while an item opens on the right. */
    val HUBS = setOf("physics", "math", "more", "science", "sims", "three")

    private val MORE_ITEMS = setOf("quiz", "exam", "flashcards", "tables", "converter", "scan", "favorites", "history", "settings", "about", "premium")

    /** The hub whose list leads to [route] (a concrete route or a route pattern), or null when it has none. */
    fun hubOf(route: String?): String? = when {
        route == null -> null
        route.startsWith("science/") -> "science"
        route.startsWith("sim/") -> "sims"
        route.startsWith("three/") -> "three"
        route.startsWith("math/") -> "math"
        route.startsWith("topic/") || route.startsWith("formula/") -> "physics"
        route in MORE_ITEMS || route == "science" || route == "sims" || route == "three" -> "more"
        else -> null
    }
}

/** Current window size class, from the window's real size (follows multi-window and rotation). */
@Composable
fun rememberWindowSizeClass(): WindowSizeClass {
    val size = LocalWindowInfo.current.containerSize
    val d = LocalDensity.current
    return with(d) { Adaptive.sizeClass(size.width.toDp().value, size.height.toDp().value) }
}

package com.nibrascode.mathphysics.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.data.AppContainer
import com.nibrascode.mathphysics.data.AppSettings
import com.nibrascode.mathphysics.ui.calc.CalculatorScreen
import com.nibrascode.mathphysics.ui.common.Adaptive
import com.nibrascode.mathphysics.ui.common.AppEnv
import com.nibrascode.mathphysics.ui.common.LocalPaneRole
import com.nibrascode.mathphysics.ui.common.PaneRole
import com.nibrascode.mathphysics.ui.common.rememberWindowSizeClass
import com.nibrascode.mathphysics.ui.common.LocalEnv
import com.nibrascode.mathphysics.ui.common.FavoriteScreen
import com.nibrascode.mathphysics.ui.tools.ConverterScreen
import com.nibrascode.mathphysics.ui.graph.GraphScreen
import com.nibrascode.mathphysics.ui.math.MathHome
import com.nibrascode.mathphysics.ui.math.MathToolScreen
import com.nibrascode.mathphysics.ui.more.*
import com.nibrascode.mathphysics.ui.physics.FormulaScreen
import com.nibrascode.mathphysics.ui.physics.PhysicsHome
import com.nibrascode.mathphysics.ui.physics.ReferenceTablesScreen
import com.nibrascode.mathphysics.ui.quiz.QuizHome
import com.nibrascode.mathphysics.ui.quiz.QuizRunScreen
import com.nibrascode.mathphysics.ui.physics.TopicScreen
import com.nibrascode.mathphysics.ui.tools.ScanScreen
import com.nibrascode.mathphysics.ui.science.ScienceHome
import com.nibrascode.mathphysics.ui.science.ScienceScreen
import com.nibrascode.mathphysics.ui.sim.SimScreen
import com.nibrascode.mathphysics.ui.sim.SimsHome
import com.nibrascode.mathphysics.ui.three.ThreeHome
import com.nibrascode.mathphysics.ui.three.ThreeScreen

private data class Dest(val route: String, val label: Int, val icon: ImageVector)
private val DESTS = listOf(
    Dest("calc", R.string.nav_calculator, Icons.Default.Calculate),
    Dest("math", R.string.nav_math, Icons.Default.Functions),
    Dest("physics", R.string.nav_physics, Icons.Default.Science),
    Dest("graph", R.string.nav_graph, Icons.Default.ShowChart),
    Dest("more", R.string.nav_more, Icons.Default.Apps)
)

@Composable
fun NibrasRoot(container: AppContainer, settings: AppSettings, openRoute: String? = null, onRouteOpened: () -> Unit = {}) {
    val nav = rememberNavController()
    val env = remember(settings) { AppEnv(container, settings, navigate = { nav.navigate(it) }, back = { nav.popBackStack() }) }
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route
    val topLevel = DESTS.any { it.route == current }
    val size = rememberWindowSizeClass()
    val rail = Adaptive.navigationRail(size)
    val twoPane = Adaptive.twoPane(size)
    fun go(route: String) = nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true; restoreState = true
    }
    /** One destination: alone on narrow windows; next to its hub (list–detail) on wide ones. */
    @Composable
    fun Screen(route: String, content: @Composable () -> Unit) {
        val hub = Adaptive.hubOf(route)
        when {
            !twoPane -> content()
            hub != null -> TwoPane(size, list = {
                // the hub on the left replaces the right pane instead of stacking screens; its back leaves the hub
                val listEnv = remember(env, hub) {
                    AppEnv(container, settings, navigate = { target ->
                        if (Adaptive.hubOf(target) == hub) nav.navigate(target) { popUpTo(hub) } else nav.navigate(target)
                    }, back = { if (!nav.popBackStack(hub, inclusive = true)) nav.popBackStack() })
                }
                CompositionLocalProvider(LocalEnv provides listEnv) { HubScreen(hub) }
            }, detail = content)
            route in Adaptive.HUBS -> TwoPane(size, list = content, detail = { EmptyDetail() })
            else -> content()
        }
    }
    // a route requested by a home-screen widget (validated in MainActivity)
    LaunchedEffect(openRoute) {
        if (openRoute != null) { if (openRoute == "calc") go("calc") else nav.navigate(openRoute); onRouteOpened() }
    }
    CompositionLocalProvider(LocalEnv provides env) {
        Row(Modifier.fillMaxSize()) {
            if (rail) NavigationRail {
                DESTS.forEach { d -> NavigationRailItem(selected = current == d.route || Adaptive.hubOf(current) == d.route, onClick = { go(d.route) }, icon = { Icon(d.icon, null) }, label = { Text(stringResource(d.label)) }) }
            }
            Scaffold(Modifier.weight(1f), contentWindowInsets = WindowInsets(0), bottomBar = {
                if (!rail && topLevel) NavigationBar {
                    DESTS.forEach { d -> NavigationBarItem(selected = current == d.route, onClick = { go(d.route) }, icon = { Icon(d.icon, null) }, label = { Text(stringResource(d.label), maxLines = 1) }) }
                }
            }) { pad ->
                NavHost(nav, startDestination = "calc", modifier = Modifier.padding(pad)) {
                    composable("calc") { CalculatorScreen() }
                    composable("math") { Screen("math") { MathHome() } }
                    composable("math/{tool}?q={q}&rad={rad}", arguments = listOf(
                        navArgument("q") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("rad") { type = NavType.BoolType; defaultValue = false })) {
                        Screen("math/") { MathToolScreen(it.arguments?.getString("tool") ?: "equation", it.arguments?.getString("q"), it.arguments?.getBoolean("rad") ?: false) }
                    }
                    composable("physics") { Screen("physics") { PhysicsHome() } }
                    composable("topic/{topic}") { Screen("topic/") { TopicScreen(it.arguments?.getString("topic")!!) } }
                    composable("formula/{id}") { Screen("formula/") { FormulaScreen(it.arguments?.getString("id")!!) } }
                    composable("graph") { GraphScreen() }
                    composable("more") { Screen("more") { MoreScreen() } }
                    composable("three") { Screen("three") { ThreeHome() } }
                    composable("three/{id}") { Screen("three/") { ThreeScreen(it.arguments?.getString("id")!!) } }
                    composable("science") { Screen("science") { ScienceHome() } }
                    composable("science/{id}") { Screen("science/") { ScienceScreen(it.arguments?.getString("id")!!) } }
                    composable("sims") { Screen("sims") { SimsHome() } }
                    composable("quiz") { Screen("quiz") { FavoriteScreen("screen:quiz") { QuizHome() } } }
                    composable("flashcards") { Screen("flashcards") { FavoriteScreen("screen:flashcards") { com.nibrascode.mathphysics.ui.quiz.FlashcardsScreen() } } }
                    composable("exam") { Screen("exam") { FavoriteScreen("screen:exam") { com.nibrascode.mathphysics.ui.quiz.ExamHome() } } }
                    composable("exam/run/{topic}/{diff}/{count}/{minutes}") {
                        val a = it.arguments
                        com.nibrascode.mathphysics.ui.quiz.ExamRunScreen(a?.getString("topic") ?: "MIXED", a?.getString("diff") ?: "MEDIUM", a?.getString("count")?.toIntOrNull() ?: 10, a?.getString("minutes")?.toIntOrNull() ?: 10)
                    }
                    composable("quiz/{topic}") { QuizRunScreen(it.arguments?.getString("topic") ?: "MIXED") }
                    composable("tables") { Screen("tables") { FavoriteScreen("screen:tables") { ReferenceTablesScreen() } } }
                    composable("sim/{id}") { Screen("sim/") { SimScreen(it.arguments?.getString("id")!!) } }
                    composable("converter") { Screen("converter") { FavoriteScreen("screen:converter") { ConverterScreen() } } }
                    composable("scan") { Screen("scan") { FavoriteScreen("screen:scan") { ScanScreen() } } }
                    composable("favorites") { Screen("favorites") { FavoritesScreen() } }
                    composable("history") { Screen("history") { HistoryScreen() } }
                    composable("settings") { Screen("settings") { SettingsScreen() } }
                    composable("premium") { Screen("premium") { PremiumScreen() } }
                    composable("about") { Screen("about") { AboutScreen() } }
                }
            }
        }
    }
}

/** The list screen of a hub, drawn in the left pane. */
@Composable
private fun HubScreen(hub: String) = when (hub) {
    "physics" -> PhysicsHome(); "math" -> MathHome(); "science" -> ScienceHome(); "sims" -> SimsHome(); "three" -> ThreeHome()
    else -> MoreScreen()
}

@Composable
private fun TwoPane(size: androidx.compose.material3.windowsizeclass.WindowSizeClass, list: @Composable () -> Unit, detail: @Composable () -> Unit) {
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.width(Adaptive.listPaneWidth(size)).fillMaxHeight()) { CompositionLocalProvider(LocalPaneRole provides PaneRole.LIST) { list() } }
        VerticalDivider()
        Box(Modifier.weight(1f).fillMaxHeight()) { CompositionLocalProvider(LocalPaneRole provides PaneRole.DETAIL) { detail() } }
    }
}

/** Right pane before anything is picked. */
@Composable
private fun EmptyDetail() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Default.TouchApp, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
            Text(stringResource(R.string.pane_pick_item), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

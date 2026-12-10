package com.nibrascode.mathphysics.ui.math

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.ui.common.LocalEnv
import com.nibrascode.mathphysics.ui.common.FavoriteScreen
import com.nibrascode.mathphysics.ui.more.FavoritesStrip

data class MathTool(val id: String, val title: Int, val icon: ImageVector)

val MATH_TOOLS = listOf(
    MathTool("equation", R.string.math_equation, Icons.Default.Functions),
    MathTool("system", R.string.math_system, Icons.Default.TableRows),
    MathTool("inequality", R.string.math_inequality, Icons.Default.CompareArrows),
    MathTool("simplify", R.string.math_simplify, Icons.Default.AutoFixHigh),
    MathTool("derivative", R.string.math_derivative, Icons.Default.TrendingUp),
    MathTool("integral", R.string.math_integral, Icons.Default.AreaChart),
    MathTool("limit", R.string.math_limit, Icons.Default.VerticalAlignCenter),
    MathTool("ode", R.string.math_ode, Icons.Default.Timeline),
    MathTool("matrix", R.string.math_matrix, Icons.Default.GridOn),
    MathTool("vector", R.string.math_vector, Icons.Default.NorthEast),
    MathTool("complex", R.string.math_complex, Icons.Default.Adjust),
    MathTool("stats", R.string.math_stats, Icons.Default.BarChart),
    MathTool("probability", R.string.math_probability, Icons.Default.Casino),
    MathTool("number", R.string.math_number, Icons.Default.Tag),
    MathTool("combinatorics", R.string.math_combinatorics, Icons.Default.Shuffle),
    MathTool("series", R.string.math_series, Icons.Default.FormatListNumbered),
    MathTool("triangle", R.string.math_triangle, Icons.Default.ChangeHistory),
    MathTool("coordinate", R.string.math_coordinate, Icons.Default.GridGoldenratio),
    MathTool("numeric", R.string.math_numeric, Icons.Default.Calculate),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MathHome() {
    val env = LocalEnv.current
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_math)) }) }) { pad ->
        LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.padding(pad).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                ElevatedCard(onClick = { env.navigate("three") }, colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ViewInAr, null, Modifier.size(36.dp)); Spacer(Modifier.width(12.dp))
                        Column { Text(stringResource(R.string.td_title), style = MaterialTheme.typography.titleMedium); Text(stringResource(R.string.td_solids) + " · " + stringResource(R.string.td_surface), style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { FavoritesStrip() }
            items(MATH_TOOLS) { t ->
                ElevatedCard(onClick = { env.navigate("math/${t.id}") }, modifier = Modifier.heightIn(min = 104.dp)) {
                    Column(Modifier.fillMaxWidth().heightIn(min = 104.dp).padding(12.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(t.icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(t.title), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, maxLines = 2)
                    }
                }
            }
        }
    }
}

@Composable
fun MathToolScreen(tool: String, initial: String?, radians: Boolean = false) = FavoriteScreen("math:$tool") {
    when (tool) {
        "equation" -> EquationScreen(initial, radians)
        "system" -> SystemScreen(initial)
        "inequality" -> InequalityScreen()
        "simplify" -> SimplifyScreen(initial)
        "derivative" -> DerivativeScreen()
        "integral" -> IntegralScreen()
        "limit" -> LimitScreen()
        "ode" -> OdeScreen()
        "matrix" -> MatrixScreen()
        "vector" -> VectorScreen()
        "complex" -> ComplexScreen()
        "stats" -> StatsScreen()
        "probability" -> ProbabilityScreen()
        "number" -> NumberTheoryScreen()
        "combinatorics" -> CombinatoricsScreen()
        "series" -> SeriesScreen()
        "triangle" -> TriangleScreen()
        "coordinate" -> CoordinateScreen()
        else -> NumericScreen()
    }
}

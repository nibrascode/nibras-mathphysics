package com.nibrascode.mathphysics.ui.science

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.core.Exactness
import com.nibrascode.mathphysics.engine.core.NumberFormatter
import com.nibrascode.mathphysics.engine.physics.ConstCategory
import com.nibrascode.mathphysics.engine.physics.ConstantsCatalog
import com.nibrascode.mathphysics.engine.physics.PhysicalConstant
import com.nibrascode.mathphysics.engine.science.*
import com.nibrascode.mathphysics.ui.common.*
import com.nibrascode.mathphysics.ui.i18n.L10n
import com.nibrascode.mathphysics.ui.three.*

// ------------------------------------------------------------------ names and colours

@Composable
fun elementName(e: ChemElement): String = L10n.element(e.z.toString())?.let { stringResource(it) } ?: e.symbol

/** Category colours: pastel on light backgrounds, deeper tones on dark ones (text stays readable on both). */
fun categoryColor(c: ElementCategory, dark: Boolean): Color {
    val light = when (c) {
        ElementCategory.ALKALI_METAL -> Color(0xFFFFCDD2); ElementCategory.ALKALINE_EARTH -> Color(0xFFFFE0B2)
        ElementCategory.TRANSITION_METAL -> Color(0xFFFFF59D); ElementCategory.POST_TRANSITION -> Color(0xFFC8E6C9)
        ElementCategory.METALLOID -> Color(0xFFB2DFDB); ElementCategory.NONMETAL -> Color(0xFFBBDEFB)
        ElementCategory.HALOGEN -> Color(0xFFB3E5FC); ElementCategory.NOBLE_GAS -> Color(0xFFD1C4E9)
        ElementCategory.LANTHANIDE -> Color(0xFFF8BBD0); ElementCategory.ACTINIDE -> Color(0xFFE1BEE7)
    }
    return if (!dark) light else Color(light.red * 0.42f, light.green * 0.42f, light.blue * 0.42f, 1f)
}

@Composable
private fun isDark() = MaterialTheme.colorScheme.background.luminance() < 0.5f

// ------------------------------------------------------------------ periodic table

@Composable
fun PeriodicTablePanel() {
    val res = LocalResources.current
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<ElementCategory?>(null) }
    var selectedZ by rememberSaveable { mutableIntStateOf(26) }
    val dark = isDark()
    val names = remember(res) { PeriodicTable.elements.associate { e -> e.z to (L10n.element(e.z.toString())?.let { res.getString(it) } ?: e.symbol) } }
    val matches = remember(query, category, names) {
        PeriodicTable.search(query) { names.getValue(it.z) }.filter { category == null || it.category == category }.map { it.z }.toSet()
    }
    OutlinedTextField(query, { query = it; PeriodicTable.search(it) { e -> names.getValue(e.z) }.singleOrNull()?.let { e -> selectedZ = e.z } },
        Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.pt_search_hint)) }, leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true)
    ChipRow(listOf<ElementCategory?>(null) + ElementCategory.entries, category, { c ->
        if (c == null) stringResource(R.string.hist_cat_all) else stringResource(L10n.elementCategory(c.name)!!)
    }) { category = it }
    Text(stringResource(R.string.pt_tap_hint), style = MaterialTheme.typography.bodySmall)
    PeriodicGrid(selectedZ, matches, dark, names) { selectedZ = it }
    if (query.isNotBlank()) {
        if (matches.isEmpty()) Text(stringResource(R.string.pt_no_results), color = MaterialTheme.colorScheme.error)
        else ChipRow(matches.sorted().take(12), selectedZ, { z -> "${PeriodicTable.byZ(z).symbol} · ${names.getValue(z)}" }) { selectedZ = it }
    }
    ElementDetails(PeriodicTable.byZ(selectedZ))
}

@Composable
private fun PeriodicGrid(selected: Int, matches: Set<Int>, dark: Boolean, names: Map<Int, String>, onPick: (Int) -> Unit) {
    val cell = 46.dp; val gap = 2.dp
    val byPos = remember { PeriodicTable.elements.associateBy { PeriodicTable.gridPosition(it.z) } }
    Ltr {
        Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                for (row in 1..9) {
                    if (row == 8) Text(stringResource(R.string.pt_f_rows), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        for (col in 1..18) {
                            val e = byPos[row to col]
                            when {
                                e != null -> ElementCell(e, cell, e.z == selected, e.z in matches, dark, names.getValue(e.z)) { onPick(e.z) }
                                row in 6..7 && col == 3 -> Box(Modifier.size(cell).clip(RoundedCornerShape(6.dp)).background(categoryColor(if (row == 6) ElementCategory.LANTHANIDE else ElementCategory.ACTINIDE, dark).copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                                    Text(if (row == 6) "57–71" else "89–103", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurface)
                                }
                                else -> Spacer(Modifier.size(cell))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ElementCell(e: ChemElement, size: Dp, selected: Boolean, match: Boolean, dark: Boolean, name: String, onClick: () -> Unit) {
    val bg = categoryColor(e.category, dark)
    val fg = if (dark) Color(0xFFF1F1F1) else Color(0xFF1B1B1B)
    Box(
        Modifier.size(size).alpha(if (match) 1f else 0.22f).clip(RoundedCornerShape(6.dp)).background(bg)
            .then(if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp)) else Modifier)
            .clickable(onClick = onClick).semantics { contentDescription = "${e.z} ${e.symbol} $name" }
    ) {
        Text(e.z.toString(), Modifier.align(Alignment.TopStart).padding(start = 3.dp, top = 1.dp), fontSize = 8.sp, color = fg)
        Text(e.symbol, Modifier.align(Alignment.Center).padding(top = 4.dp), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = fg)
    }
}

@Composable
private fun ElementDetails(e: ChemElement) {
    val env = LocalEnv.current
    val dark = isDark()
    val name = elementName(e)
    ElevatedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)).background(categoryColor(e.category, dark)), contentAlignment = Alignment.Center) {
                Text(e.symbol, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = if (dark) Color(0xFFF1F1F1) else Color(0xFF1B1B1B))
            }
            Spacer(Modifier.width(16.dp))
            Column {
                Text(name, style = MaterialTheme.typography.headlineSmall)
                Text("Z = ${e.z} · ${stringResource(L10n.elementCategory(e.category.name)!!)}", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    SectionTitle(stringResource(R.string.pt_bohr))
    BohrAtomView(e)
    ResultCard(stringResource(R.string.label_results), Exactness.APPROXIMATE) {
        ValueRow(stringResource(R.string.pt_atomic_number), e.z.toString())
        ValueRow(stringResource(R.string.pt_category), stringResource(L10n.elementCategory(e.category.name)!!), mono = false)
        ValueRow(stringResource(R.string.pt_atomic_weight), "${NumberFormatter.format(e.atomicWeight, 10)} u")
        ValueRow(stringResource(R.string.pt_period) + ", " + stringResource(R.string.pt_group) + ", " + stringResource(R.string.pt_block),
            "${e.period}, ${e.group ?: "–"}, ${e.block.name.lowercase()}")
        ValueRow(stringResource(R.string.pt_config), e.prettyConfiguration + if (e.predictedConfiguration) " (" + stringResource(R.string.pt_predicted) + ")" else "")
        ValueRow(stringResource(R.string.pt_shells), e.shells.joinToString(", "))
        ValueRow(stringResource(R.string.pt_valence), e.valenceElectrons.toString())
        ValueRow(stringResource(R.string.pt_protons) + ", " + stringResource(R.string.pt_neutrons), "${e.z}, ${e.neutrons}")
        e.electronegativity?.let { ValueRow(stringResource(R.string.pt_en), env.fmt(it)) }
        e.atomicRadiusPm?.let { ValueRow(stringResource(R.string.pt_radius), "${env.fmt(it)} pm") }
        e.ionizationEv?.let { ValueRow(stringResource(R.string.pt_ionization), "${env.fmt(it)} eV") }
        e.electronAffinityEv?.let { ValueRow(stringResource(R.string.pt_affinity), "${env.fmt(it)} eV") }
        if (e.oxidationStates.isNotBlank()) ValueRow(stringResource(R.string.pt_oxidation), e.oxidationStates)
        ValueRow(stringResource(R.string.pt_state), stringResource(L10n.matterState(e.state.name)!!) + if (e.predictedState) " (" + stringResource(R.string.pt_predicted) + ")" else "", mono = false)
        e.meltingK?.let { ValueRow(stringResource(R.string.pt_melting), "${env.fmt(it)} K (${env.fmt(it - 273.15)} °C)") }
        e.boilingK?.let { ValueRow(stringResource(R.string.pt_boiling), "${env.fmt(it)} K (${env.fmt(it - 273.15)} °C)") }
        e.densityGcm3?.let { ValueRow(stringResource(R.string.pt_density), "${env.fmt(it)} g/cm³") }
        ValueRow(stringResource(R.string.pt_discovered), e.discovered?.toString() ?: stringResource(R.string.pt_ancient), mono = false)
        Text(stringResource(R.string.pt_source), style = MaterialTheme.typography.bodySmall)
    }
}

private val ProtonColor = Color(0xFFE53935)
private val NeutronColor = Color(0xFF90A4AE)
private val ElectronColor = Color(0xFF29B6F6)

/** Scene of an animated Bohr atom at time [t]; the outer shell's electrons are drawn in amber. */
fun bohrScene(e: ChemElement, t: Double, shellColor: Color): Scene {
    val nucleus = BohrModel.nucleus(e.z, e.neutrons).map { (p, pos) -> SceneBall(pos, BohrModel.BALL_RADIUS, if (p) ProtonColor else NeutronColor, castShadow = false) }
    val shells = e.shells
    val rings = shells.indices.map { i -> SceneLine(BohrModel.shellPath(i + 1), shellColor, width = 2f) }
    val outer = shells.size
    val electrons = BohrModel.electrons(shells, t).map { (n, pos) ->
        SceneBall(pos, 0.13, if (n == outer) Color(0xFFFFCA28) else ElectronColor, castShadow = false, glow = true)
    }
    return Scene(lines = rings, balls = nucleus + electrons)
}

@Composable
fun BohrAtomView(e: ChemElement, height: Dp = 320.dp) {
    val playing = rememberPlaying()
    val t = animatedTime(playing.value)
    val outerR = BohrModel.shellRadius(e.shells.size)
    val view = rememberViewState(distance = 9.0, yaw = 0.5, pitch = 0.75, autoRotate = true)
    LaunchedEffect(e.z) { view.camera = view.camera.copy(distance = 2.3 * outerR + 1.5, pan = 0.0 to 0.0) }
    val ring = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    Viewport3D(bohrScene(e, t, ring), view, height = height, playing = playing)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Legend(ProtonColor, "p⁺ ${e.z}"); Legend(NeutronColor, "n⁰ ${e.neutrons}"); Legend(ElectronColor, "e⁻ ${e.z}")
        Legend(Color(0xFFFFCA28), stringResource(R.string.pt_valence))
    }
    Text(stringResource(R.string.pt_bohr_note), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Legend(c: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(c)); Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

// ------------------------------------------------------------------ physical constants

@Composable
private fun constantName(k: PhysicalConstant): String = L10n.refItem(k.info.symbol)?.let { stringResource(it) } ?: k.info.symbol

@Composable
fun ConstantsPanel() {
    val ctx = LocalContext.current
    val res = LocalResources.current
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<ConstCategory?>(null) }
    Text(stringResource(R.string.const_subtitle), style = MaterialTheme.typography.bodyMedium)
    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.label_search)) },
        leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true)
    ChipRow(listOf<ConstCategory?>(null) + ConstCategory.entries, category, { c ->
        if (c == null) stringResource(R.string.hist_cat_all) else stringResource(L10n.constCategory(c.name)!!)
    }) { category = it }
    val rows = ConstantsCatalog.search(query, category) { k -> L10n.refItem(k.info.symbol)?.let { res.getString(it) } ?: k.info.symbol }
    if (rows.isEmpty()) Text(stringResource(R.string.label_no_results))
    rows.forEach { k -> ConstantCard(k) { copy(ctx, NumberFormatter.format(k.value, 15, pretty = false)) } }
    Text(stringResource(R.string.const_source), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun ConstantCard(k: PhysicalConstant, onClick: () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(constantName(k), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Ltr { Text(k.display, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
            }
            Ltr { Text(NumberFormatter.format(k.value, 15) + if (k.info.unit.isNotEmpty()) " " + k.info.unit else "", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyLarge) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    k.info.nistName == null && !k.info.derived -> Text(stringResource(R.string.const_conventional), style = MaterialTheme.typography.bodySmall)
                    k.exact -> Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
                        Text(stringResource(R.string.const_exact), Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall)
                    }
                    else -> Column {
                        Text(stringResource(R.string.const_uncertainty) + ": " + NumberFormatter.format(k.info.uncertainty!!, 2) + if (k.info.unit.isNotEmpty()) " " + k.info.unit else "",
                            style = MaterialTheme.typography.bodySmall)
                        Text(stringResource(R.string.const_rel_unc) + ": " + NumberFormatter.format(k.relativeUncertainty, 2, forceSci = true), style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (k.info.derived) Text(stringResource(R.string.const_derived), style = MaterialTheme.typography.bodySmall)
            }
            k.info.nistName?.let { Text(stringResource(R.string.const_nist_name) + ": " + it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

package com.nibrascode.mathphysics.ui.common

import androidx.compose.runtime.saveable.rememberSaveable
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.data.AppContainer
import com.nibrascode.mathphysics.data.AppSettings
import com.nibrascode.mathphysics.data.HistoryEntry
import com.nibrascode.mathphysics.data.Premium
import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.export.ExportDoc
import com.nibrascode.mathphysics.ui.i18n.L10n
import kotlinx.coroutines.launch

/** App-wide services available to every screen. */
class AppEnv(val container: AppContainer, val settings: AppSettings, val navigate: (String) -> Unit, val back: () -> Unit) {
    val premium get() = Premium.unlocked(settings)
    fun fmt(x: Double) = NumberFormatter.format(x, settings.precision)
}
val LocalEnv = staticCompositionLocalOf<AppEnv> { error("no env") }

/** The favourite id of the current screen; [ToolScaffold] then shows a star in its top bar. */
val LocalFavoriteId = staticCompositionLocalOf<String?> { null }

/** Runs [content] as a screen that can be starred under [id] (see [com.nibrascode.mathphysics.data.Favorites]). */
@Composable
fun FavoriteScreen(id: String, content: @Composable () -> Unit) = CompositionLocalProvider(LocalFavoriteId provides id, content = content)

@Composable
fun FavoriteStar(id: String) {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    val favs by env.container.settings.favorites.collectAsState(initial = emptyList())
    val on = id in favs
    IconButton(onClick = { scope.launch { try { env.container.settings.toggleFavorite(id) } catch (_: Exception) {} } }) {
        Icon(if (on) Icons.Default.Star else Icons.Default.StarBorder, stringResource(if (on) R.string.fav_remove else R.string.fav_add),
            tint = if (on) MaterialTheme.colorScheme.tertiary else LocalContentColor.current)
    }
}

// ------------------------------------------------------------------ localized text helpers (context based, usable for PDF too)
object Txt {
    fun step(ctx: Context, s: Step): String {
        val args = s.args.map { a -> if (s.kind == StepKind.INTEGRATE_RULE || s.kind == StepKind.DIFF_RULE) L10n.rule(a)?.let(ctx::getString) ?: a else a }
        return ctx.getString(L10n.step(s.kind), *args.toTypedArray())
    }
    fun error(ctx: Context, t: Throwable): String = when (t) {
        is MathException -> ctx.getString(L10n.error(t.code)) + if (t.detail.isNotBlank() && t.code in setOf(ErrorCode.UNKNOWN_FUNCTION, ErrorCode.UNKNOWN_VARIABLE, ErrorCode.UNEXPECTED_TOKEN, ErrorCode.MISSING_VALUE)) " (${t.detail})" else ""
        is ArithmeticException -> ctx.getString(R.string.err_DIVISION_BY_ZERO)
        is StackOverflowError, is OutOfMemoryError -> ctx.getString(R.string.err_NUMBER_TOO_LARGE)
        else -> ctx.getString(R.string.err_INVALID_INPUT)
    }
    fun stepsText(ctx: Context, steps: List<Step>) = steps.mapIndexed { i, s -> "${i + 1}. ${step(ctx, s)}" + if (s.math.isNotBlank()) "\n   ${s.math}" else "" }.joinToString("\n")
}

/** Runs an engine call, capturing failures (engine code is pure and fast; heavy calls use [rememberAsync]). */
inline fun <T> attempt(block: () -> T): Result<T> = try { Result.success(block()) } catch (e: Throwable) { if (e is OutOfMemoryError || e is StackOverflowError || e is Exception) Result.failure(e) else throw e }

// ------------------------------------------------------------------ layout
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolScaffold(title: String, scroll: Boolean = true, topLevel: Boolean = false, actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    val env = LocalEnv.current
    val role = LocalPaneRole.current
    Scaffold(topBar = {
        TopAppBar(title = { Text(title, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() }) }, navigationIcon = {
            if (!topLevel) IconButton(onClick = env.back) {
                Icon(if (role == PaneRole.DETAIL) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
            }
        }, actions = { LocalFavoriteId.current?.let { FavoriteStar(it) }; actions() },
            colors = if (role == PaneRole.LIST) TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) else TopAppBarDefaults.topAppBarColors())
    }, containerColor = if (role == PaneRole.LIST) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.background) { pad ->
        val m = Modifier.padding(pad).fillMaxSize().let { if (scroll) it.verticalScroll(rememberScrollState()) else it }
        // on wide windows the column keeps a readable width, centred
        Box(m, contentAlignment = Alignment.TopCenter) {
            CompositionLocalProvider(LocalScreenTitle provides title) {
                Column(Modifier.widthIn(max = Adaptive.MaxContentWidth).fillMaxWidth().let { if (scroll) it else it.fillMaxHeight() }.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
            }
        }
    }
}

/** Mathematical notation always reads left-to-right, even in Arabic and Urdu. */
@Composable
fun Ltr(content: @Composable () -> Unit) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)

@Composable
fun ExprField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, singleLine: Boolean = true, minLines: Int = 1, onDone: (() -> Unit)? = null) {
    Ltr {
        OutlinedTextField(
            value = value, onValueChange = onChange, label = { Text(label) }, singleLine = singleLine, minLines = minLines,
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
            trailingIcon = if (value.isNotEmpty()) ({ IconButton(onClick = { onChange("") }) { Icon(Icons.Default.Clear, stringResource(R.string.action_clear)) } }) else null,
            modifier = modifier.fillMaxWidth()
        )
    }
}

@Composable
fun NumField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, error: String? = null, trailing: (@Composable () -> Unit)? = null) {
    Ltr {
        OutlinedTextField(value, onChange, label = { Text(label, maxLines = 1) }, singleLine = true, modifier = modifier,
            isError = error != null, supportingText = error?.let { e -> { Text(e) } }, trailingIcon = trailing,
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, autoCorrectEnabled = false))
    }
}

/** Parses a number or a constant expression such as "pi/4" or "2e-3". */
fun parseNumber(text: String): Double? = text.trim().takeIf { it.isNotEmpty() }?.let { t ->
    t.replace(',', '.').toDoubleOrNull() ?: runCatching { Evaluator.eval(Parser.parseExpr(t)) }.getOrNull()
}?.takeIf { it.isFinite() }

@Composable
fun <T> ChipRow(options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> FilterChip(selected = o == selected, onClick = { onSelect(o) }, label = { Text(label(o)) }) }
    }
}

@Composable
fun SectionTitle(text: String) = Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.semantics { heading() })

@Composable
fun ValueRow(label: String, value: String, mono: Boolean = true) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
        Text(label, Modifier.weight(0.45f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Ltr { Text(value, Modifier.weight(0.55f), style = MaterialTheme.typography.bodyLarge.copy(fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default, fontWeight = FontWeight.Medium)) }
    }
}

@Composable
fun ExactChip(e: Exactness) {
    val exact = e == Exactness.EXACT
    // a label, not a button: TalkBack reads it as text
    Surface(shape = MaterialTheme.shapes.small, color = if (exact) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (exact) Icons.Default.Verified else Icons.Default.Approval, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
            Text(stringResource(if (exact) R.string.label_exact else R.string.label_approx), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun ResultCard(title: String = stringResource(R.string.label_result), exactness: Exactness? = null, content: @Composable ColumnScope.() -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
                exactness?.let { ExactChip(it) }
            }
            content()
        }
    }
}

@Composable
fun MathText(text: String, big: Boolean = false) = Ltr {
    Text(text, style = (if (big) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge).copy(fontFamily = FontFamily.Monospace))
}

@Composable
fun ErrorCard(t: Throwable) {
    val ctx = LocalContext.current
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.ErrorOutline, null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(12.dp))
            Text(Txt.error(ctx, t), color = MaterialTheme.colorScheme.onErrorContainer)
        }
    }
}

@Composable
fun StepsCard(steps: List<Step>, initiallyOpen: Boolean = true) {
    if (steps.isEmpty()) return
    val ctx = LocalContext.current
    var open by rememberSaveable { mutableStateOf(initiallyOpen) }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.FormatListNumbered, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.label_steps), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = { open = !open }) { Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, stringResource(if (open) R.string.a11y_collapse else R.string.a11y_expand)) }
            }
            AnimatedVisibility(open) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    steps.forEachIndexed { i, s ->
                        Row {
                            Text("${i + 1}.", Modifier.width(28.dp), color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
                            Column {
                                Text(Txt.step(ctx, s), style = MaterialTheme.typography.bodyMedium)
                                if (s.math.isNotBlank()) Ltr {
                                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small, modifier = Modifier.padding(top = 4.dp)) {
                                        Text(s.math, Modifier.padding(8.dp), style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, valueText: String, steps: Int = 0, onChange: (Float) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Ltr { Text(valueText, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary) }
        }
        Slider(value = value, onValueChange = onChange, valueRange = range, steps = steps)
    }
}

/** Copy, share and PDF export for a finished result; also records it in history. */
@Composable
fun ShareBar(tool: String, title: String, input: String, result: String, steps: List<Step> = emptyList()) {
    val ctx = LocalContext.current
    val env = LocalEnv.current
    LaunchedEffect(tool, input, result) {
        if (result.isNotBlank()) {
            val dao = env.container.db.history()
            try {
                dao.insert(HistoryEntry(tool = tool, input = input, result = result))
                if (!env.premium) dao.trim(Premium.FREE_HISTORY_LIMIT) else dao.trim(5000)
            } catch (_: Exception) {
                // History is a convenience; a full or locked database must never break a result screen.
            }
        }
    }
    val full = { "$title\n$input\n= $result" + if (steps.isNotEmpty()) "\n\n" + Txt.stepsText(ctx, steps) else "" }
    var export by remember { mutableStateOf(false) }
    if (export) ExportDialog({ ExportDoc(title, input, result, steps.map { Txt.step(ctx, it) to it.math }) }) { export = false }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AssistChip(onClick = { copy(ctx, full()) }, label = { Text(stringResource(R.string.action_copy)) }, leadingIcon = { Icon(Icons.Default.ContentCopy, null, Modifier.size(18.dp)) })
        AssistChip(onClick = { shareText(ctx, full()) }, label = { Text(stringResource(R.string.action_share)) }, leadingIcon = { Icon(Icons.Default.Share, null, Modifier.size(18.dp)) })
        AssistChip(onClick = { export = true }, label = { Text(stringResource(R.string.export_chip)) }, leadingIcon = { Icon(Icons.Default.Image, null, Modifier.size(18.dp)) })
    }
}

fun copy(ctx: Context, text: String) {
    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("result", text))
    Toast.makeText(ctx, R.string.copied, Toast.LENGTH_SHORT).show()
}

fun shareText(ctx: Context, text: String) {
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    try { ctx.startActivity(Intent.createChooser(i, null)) } catch (_: android.content.ActivityNotFoundException) { copy(ctx, text) }
}

@Composable
fun PremiumGate(content: @Composable () -> Unit) {
    val env = LocalEnv.current
    if (env.premium) content() else {
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.WorkspacePremium, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(40.dp))
                Text(stringResource(R.string.premium_locked), style = MaterialTheme.typography.titleMedium)
                Button(onClick = { env.navigate("premium") }) { Text(stringResource(R.string.premium_unlock)) }
            }
        }
    }
}

/** Runs [block] off the main thread and delivers success or the engine error. */
fun <T> kotlinx.coroutines.CoroutineScope.compute(block: () -> T, onResult: (Result<T>) -> Unit) = launch {
    onResult(kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { attempt(block) })
}

@Composable
fun SolveButton(text: String = stringResource(R.string.action_solve), enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().height(48.dp)) {
        Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(8.dp)); Text(text)
    }
}

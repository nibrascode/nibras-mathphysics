package com.nibrascode.mathphysics.ui.calc

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.data.CustomConstant
import com.nibrascode.mathphysics.data.HistoryEntry
import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.physics.PhysConstants
import com.nibrascode.mathphysics.engine.programmer.ProgrammerCalc
import com.nibrascode.mathphysics.engine.programmer.Radix
import com.nibrascode.mathphysics.engine.programmer.WordSize
import com.nibrascode.mathphysics.engine.symbolic.Simplifier
import com.nibrascode.mathphysics.ui.common.*
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class CalcMode(val label: Int) { STANDARD(R.string.calc_standard), SCIENTIFIC(R.string.calc_scientific), PROGRAMMER(R.string.calc_programmer), FRACTION(R.string.calc_fraction), COMPLEX(R.string.calc_complex) }

/** What the display shows for the current input. [exactText] is null when only a decimal exists. */
data class CalcOutput(val main: String, val exactText: String? = null, val extra: List<Pair<Int, String>> = emptyList(), val exactness: Exactness? = null, val value: Double? = null)

fun Expr.hasReal(): Boolean = when (this) {
    is Expr.Real -> true
    is Expr.Sum -> terms.any { it.hasReal() }
    is Expr.Prod -> factors.any { it.hasReal() }
    is Expr.Pow -> base.hasReal() || exp.hasReal()
    is Expr.Fn -> args.any { it.hasReal() }
    else -> false
}

object CalcEngine {
    fun compute(text: String, mode: CalcMode, angle: AngleMode, sig: Int, vars: Map<String, Double>, radix: Radix, word: WordSize): CalcOutput {
        when (mode) {
            CalcMode.PROGRAMMER -> {
                val pc = ProgrammerCalc(radix, word)
                val v = pc.eval(text)
                return CalcOutput(pc.format(v, radix), extra = listOf(R.string.calc_decimal to pc.format(v, Radix.DEC)),
                    exactness = Exactness.EXACT).let { o ->
                    o.copy(extra = Radix.entries.filter { it != radix }.map { r -> 0 to "${r.name}: ${pc.format(v, r)}" })
                }
            }
            CalcMode.COMPLEX -> {
                val e = Parser.parseExpr(text, ParseOptions(imaginaryUnit = true, knownVariables = vars.keys))
                val z = Evaluator.evalComplex(e, EvalContext(angle = angle, vars = vars)).cleaned()
                if (!z.isFinite) throw MathException(ErrorCode.OVERFLOW)
                val polar = "${NumberFormatter.format(z.abs, sig)} ∠ ${NumberFormatter.format(angle.fromRad(z.arg), sig)}${if (angle == AngleMode.DEG) "°" else ""}"
                return CalcOutput(NumberFormatter.formatComplex(z, sig), extra = listOf(R.string.calc_polar to polar), exactness = Exactness.APPROXIMATE)
            }
            else -> {
                val e = Parser.parseExpr(text, ParseOptions(knownVariables = vars.keys))
                val subst = if (vars.isEmpty()) e else e.substitute(vars.mapValues { (_, v) -> Rational.approximate(v, 1_000_000_000L, 0.0)?.let { Expr.Num(it) } ?: Expr.Real(v) })
                val rational = Evaluator.evalExact(subst)
                val value = Evaluator.eval(subst, EvalContext(angle = angle))
                if (rational != null) {
                    val frac = NumberFormatter.formatRational(rational)
                    val extra = ArrayList<Pair<Int, String>>()
                    if (rational.den != java.math.BigInteger.ONE) {
                        val neg = rational < Rational.ZERO
                        val a = rational.abs()
                        val whole = a.floor()
                        if (whole.signum() != 0) extra += R.string.calc_mixed to (if (neg) "−" else "") + "$whole ${NumberFormatter.formatRational(a - Rational.of(whole))}"
                        extra += R.string.calc_decimal to NumberFormatter.format(value, sig)
                    }
                    return if (mode == CalcMode.FRACTION || rational.den != java.math.BigInteger.ONE) CalcOutput(frac, null, extra, Exactness.EXACT, value)
                    else CalcOutput(frac, null, emptyList(), Exactness.EXACT, value)
                }
                if (mode == CalcMode.FRACTION) {
                    val approx = Rational.approximate(value, 1_000_000L, 1e-12)
                    return CalcOutput(NumberFormatter.format(value, sig), approx?.let { "≈ " + NumberFormatter.formatRational(it) }, emptyList(), Exactness.APPROXIMATE, value)
                }
                val simplified = runCatching { Simplifier.withAngle(angle) { Simplifier.simplify(subst) } }.getOrNull()
                val exact = simplified?.takeIf { !it.hasReal() && it !is Expr.Num }?.let { Printer.pretty(it) }
                return CalcOutput(NumberFormatter.format(value, sig), exact, emptyList(), if (exact != null) Exactness.EXACT else Exactness.APPROXIMATE, value)
            }
        }
    }
}

private val SCI_KEYS = listOf("sin(", "cos(", "tan(", "asin(", "acos(", "atan(", "ln(", "log(", "√(", "^", "²", "!", "π", "e", "abs(", "exp(", "sinh(", "cosh(", "nCr(", "E")
private val PROG_KEYS = listOf("A", "B", "C", "D", "E", "F", "AND", "OR", "XOR", "NOT", "<<", ">>", "MOD")

@Composable
fun CalculatorScreen() {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    var mode by rememberSaveable { mutableStateOf(CalcMode.SCIENTIFIC) }
    var field by remember { mutableStateOf(TextFieldValue("")) }
    var radix by rememberSaveable { mutableStateOf(Radix.DEC) }
    var word by rememberSaveable { mutableStateOf(WordSize.QWORD) }
    var ans by rememberSaveable { mutableStateOf<Double?>(null) }
    var sheet by remember { mutableStateOf<String?>(null) }
    val constants by env.container.db.constants().all().collectAsState(initial = emptyList())
    val vars = remember(constants, ans) { constants.associate { it.name to it.value } + (ans?.let { mapOf("ans" to it) } ?: emptyMap()) }
    val angle = env.settings.angle
    val out = remember(field.text, mode, angle, vars, radix, word, env.settings.precision) {
        if (field.text.isBlank()) null else attempt { CalcEngine.compute(field.text, mode, angle, env.settings.precision, vars, radix, word) }
    }

    fun insert(s: String) {
        val t = field.text; val sel = field.selection
        val ins = when (s) { "²" -> "^2"; "π" -> "pi"; "√(" -> "sqrt("; "E" -> if (mode == CalcMode.PROGRAMMER) "E" else "e"; "nCr(" -> "nCr("; "AND", "OR", "XOR", "MOD" -> " $s "; else -> s }
        val nt = t.substring(0, sel.min) + ins + t.substring(sel.max)
        field = TextFieldValue(nt, TextRange(sel.min + ins.length))
    }
    fun backspace() {
        val t = field.text; val sel = field.selection
        if (sel.min != sel.max) { field = TextFieldValue(t.removeRange(sel.min, sel.max), TextRange(sel.min)); return }
        if (sel.min == 0) return
        field = TextFieldValue(t.removeRange(sel.min - 1, sel.min), TextRange(sel.min - 1))
    }
    fun equals() {
        val r = out?.getOrNull() ?: return
        val entry = HistoryEntry(tool = "calc", input = field.text, result = r.exactText?.let { "$it = ${r.main}" } ?: r.main)
        scope.launch { runCatching { env.container.db.history().insert(entry) } }
        if (r.value != null) ans = r.value
        val txt = if (mode == CalcMode.PROGRAMMER || mode == CalcMode.COMPLEX) r.main.replace(" ", "") else (r.value?.let { NumberFormatter.format(it, 15, pretty = false) } ?: r.main)
        field = TextFieldValue(txt, TextRange(txt.length))
    }
    fun mem(op: String) = scope.launch {
        val v = out?.getOrNull()?.value
        when (op) {
            "MC" -> env.container.settings.setMemory(0.0)
            "M+" -> v?.let { env.container.settings.setMemory(env.settings.memory + it) }
            "M−" -> v?.let { env.container.settings.setMemory(env.settings.memory - it) }
            "MR" -> insert(NumberFormatter.format(env.settings.memory, 15, pretty = false))
        }
    }

    Scaffold(topBar = {
        @OptIn(ExperimentalMaterial3Api::class)
        TopAppBar(title = { Text(stringResource(R.string.nav_calculator)) }, actions = {
            TextButton(onClick = { scope.launch { env.container.settings.setAngle(AngleMode.entries[(angle.ordinal + 1) % 3]) } }) { Text(angle.name) }
            IconButton(onClick = { sheet = "constants" }) { Icon(Icons.Default.Bookmarks, stringResource(R.string.calc_constants)) }
            IconButton(onClick = { sheet = "history" }) { Icon(Icons.Default.History, stringResource(R.string.calc_history)) }
        })
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().padding(horizontal = 12.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CalcMode.entries.forEach { m -> FilterChip(selected = m == mode, onClick = { mode = m }, label = { Text(stringResource(m.label)) }) }
            }
            if (mode == CalcMode.PROGRAMMER) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                Radix.entries.forEach { r -> FilterChip(selected = r == radix, onClick = { radix = r }, label = { Text(r.name) }) }
                VerticalDivider(Modifier.height(32.dp))
                WordSize.entries.forEach { w -> FilterChip(selected = w == word, onClick = { word = w }, label = { Text("${w.bits}") }) }
            }
            // display
            Ltr {
                Column(Modifier.fillMaxWidth().weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.End) {
                    OutlinedTextField(field, { field = it }, Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Monospace, textAlign = TextAlign.End),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false), maxLines = 3)
                    Spacer(Modifier.height(8.dp))
                    out?.onSuccess { r ->
                        r.exactText?.let { Text(it, style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace), color = MaterialTheme.colorScheme.secondary) }
                        Text((if (r.exactness == Exactness.APPROXIMATE && mode != CalcMode.COMPLEX) "≈ " else "= ") + r.main,
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold), textAlign = TextAlign.End)
                        r.extra.forEach { (lbl, v) -> Text((if (lbl != 0) stringResource(lbl) + ": " else "") + v, style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }?.onFailure { if (field.text.isNotBlank()) Text(Txt.error(androidx.compose.ui.platform.LocalContext.current, it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                }
            }
            // keypad
            Ltr {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("MC", "MR", "M+", "M−").forEach { k -> Key(k, Modifier.weight(1f), small = true, tone = 2) { mem(k) } }
                        Key("ans", Modifier.weight(1f), small = true, tone = 2) { insert("ans") }
                    }
                    val extra = when (mode) { CalcMode.SCIENTIFIC -> SCI_KEYS; CalcMode.PROGRAMMER -> PROG_KEYS; CalcMode.COMPLEX -> listOf("i", "√(", "^", "abs(", "exp(", "ln(", "sin(", "cos(", "π", "e"); else -> emptyList() }
                    extra.chunked(5).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { row.forEach { k -> Key(k, Modifier.weight(1f), small = true, tone = 1) { insert(k) } }; repeat(5 - row.size) { Spacer(Modifier.weight(1f)) } } }
                    val main = listOf(listOf("C", "(", ")", "÷"), listOf("7", "8", "9", "×"), listOf("4", "5", "6", "−"), listOf("1", "2", "3", "+"), listOf("0", ".", "⌫", "="))
                    main.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { k ->
                                val tone = when (k) { "=" -> 3; "÷", "×", "−", "+" -> 1; "C", "⌫" -> 2; else -> 0 }
                                Key(k, Modifier.weight(1f), tone = tone) {
                                    when (k) { "C" -> field = TextFieldValue(""); "⌫" -> backspace(); "=" -> equals()
                                        "÷" -> insert(if (mode == CalcMode.PROGRAMMER) "/" else "÷"); "×" -> insert(if (mode == CalcMode.PROGRAMMER) "*" else "×"); "−" -> insert("-"); else -> insert(k) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    when (sheet) {
        "history" -> HistorySheet { sheet = null; it?.let { s -> field = TextFieldValue(s, TextRange(s.length)) } }
        "constants" -> ConstantsSheet(constants, onDismiss = { sheet = null }) { insert(it); sheet = null }
    }
}

@Composable
private fun Key(label: String, modifier: Modifier, small: Boolean = false, tone: Int = 0, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val (bg, fg) = when (tone) { 1 -> c.secondaryContainer to c.onSecondaryContainer; 2 -> c.surfaceVariant to c.onSurfaceVariant; 3 -> c.primary to c.onPrimary; else -> c.primaryContainer to c.onPrimaryContainer }
    Surface(onClick = onClick, color = bg, contentColor = fg, shape = MaterialTheme.shapes.medium, modifier = modifier.height(if (small) 40.dp else 56.dp)) {
        Box(contentAlignment = Alignment.Center) {
            if (label == "⌫") Icon(Icons.AutoMirrored.Filled.Backspace, null)
            else Text(if (label.length > 1) label.removeSuffix("(") else label, fontSize = if (small) 14.sp else 22.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistorySheet(onPick: (String?) -> Unit) {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    val items by env.container.db.history().recent(200).collectAsState(initial = emptyList())
    val calc = items.filter { it.tool == "calc" }
    ModalBottomSheet(onDismissRequest = { onPick(null) }) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.calc_history), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = { scope.launch { env.container.db.history().clear() } }) { Text(stringResource(R.string.calc_clear_history)) }
        }
        if (calc.isEmpty()) Text(stringResource(R.string.calc_empty_history), Modifier.padding(16.dp))
        LazyColumn(Modifier.heightIn(max = 480.dp)) {
            items(calc, key = { it.id }) { h ->
                ListItem(headlineContent = { Ltr { Text(h.input, fontFamily = FontFamily.Monospace) } }, supportingContent = { Ltr { Text("= " + h.result, fontFamily = FontFamily.Monospace) } },
                    modifier = Modifier.clickable { onPick(h.input) })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConstantsSheet(custom: List<CustomConstant>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.heightIn(max = 560.dp).padding(horizontal = 16.dp)) {
            item { SectionTitle(stringResource(R.string.calc_my_constants)) }
            items(custom, key = { "c" + it.name }) { c ->
                ListItem(headlineContent = { Ltr { Text(c.name, fontFamily = FontFamily.Monospace) } }, supportingContent = { Ltr { Text(NumberFormatter.format(c.value, 12)) } },
                    trailingContent = { IconButton(onClick = { scope.launch { env.container.db.constants().delete(c.name) } }) { Icon(Icons.Default.Delete, stringResource(R.string.action_delete)) } },
                    modifier = Modifier.clickable { onPick(c.name) })
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField(name, { name = it.filter { ch -> ch.isLetter() || ch == '_' } }, stringResource(R.string.calc_constant_name), Modifier.weight(1f))
                    NumField(value, { value = it }, stringResource(R.string.label_value), Modifier.weight(1f))
                    val v = parseNumber(value)
                    IconButton(enabled = name.length >= 2 && v != null && Functions.canonical(name) == null && Constants.canonical(name) == null, onClick = {
                        scope.launch { env.container.db.constants().upsert(CustomConstant(name, v!!)) }; name = ""; value = ""
                    }) { Icon(Icons.Default.AddCircle, stringResource(R.string.calc_add_constant)) }
                }
                Spacer(Modifier.height(12.dp))
                SectionTitle(stringResource(R.string.calc_constants))
            }
            items(PhysConstants.all, key = { "p" + it.symbol }) { c ->
                ListItem(headlineContent = { Ltr { Text(c.display, fontFamily = FontFamily.Monospace) } }, supportingContent = { Ltr { Text(NumberFormatter.format(c.value, 12)) } },
                    modifier = Modifier.clickable { onPick("(" + NumberFormatter.format(c.value, 17, pretty = false) + ")") })
            }
        }
    }
}

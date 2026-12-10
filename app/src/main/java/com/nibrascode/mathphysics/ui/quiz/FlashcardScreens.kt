package com.nibrascode.mathphysics.ui.quiz

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.core.NumberFormatter
import com.nibrascode.mathphysics.engine.learn.*
import com.nibrascode.mathphysics.engine.physics.ConstantsCatalog
import com.nibrascode.mathphysics.engine.physics.FormulaLibrary
import com.nibrascode.mathphysics.ui.common.*
import com.nibrascode.mathphysics.ui.i18n.L10n
import com.nibrascode.mathphysics.ui.physics.equationText
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Front (question) and back (answer) of a card in the user's language. */
@Composable
fun cardFaces(c: Flashcard): Pair<String, String> {
    val res = LocalResources.current
    return if (c.isFormula) {
        val f = FormulaLibrary.byId[c.ref]
        (L10n.formula(c.ref)?.let { res.getString(it) } ?: c.ref) to (f?.let { equationText(it) } ?: "")
    } else {
        val k = ConstantsCatalog.bySymbol(c.ref)
        val name = L10n.refItem(c.ref)?.let { res.getString(it) } ?: c.ref
        name to (k?.let { "${it.display} = " + NumberFormatter.format(it.value, 10) + if (it.info.unit.isNotEmpty()) " " + it.info.unit else "" } ?: c.ref)
    }
}

private fun gradeLabel(g: Grade) = when (g) { Grade.AGAIN -> R.string.flash_again; Grade.HARD -> R.string.flash_hard; Grade.GOOD -> R.string.flash_good; Grade.EASY -> R.string.flash_easy }

@Composable
fun FlashcardsScreen() {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now().toEpochDay() }
    val progress by env.container.flash.progress.collectAsState(initial = null)
    var session by remember { mutableStateOf<List<Flashcard>?>(null) }
    var pos by rememberSaveable { mutableStateOf(0) }
    var shown by rememberSaveable { mutableStateOf(false) }
    var reviewed by rememberSaveable { mutableStateOf(0) }
    ToolScaffold(stringResource(R.string.flash_title)) {
        val p = progress ?: run { LinearProgressIndicator(Modifier.fillMaxWidth()); return@ToolScaffold }
        val s = session
        if (s == null || pos >= s.size) {
            val due = Flashcards.dueCards(p, today).size; val fresh = Flashcards.newCards(p, today).size
            ElevatedCard(Modifier.fillMaxWidth(), colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.flash_today), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    Text("${due + fresh}", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.flash_today_detail, due, fresh), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.flash_learned, p.states.size, Flashcards.deck.size), style = MaterialTheme.typography.bodySmall)
                }
            }
            if (s != null && reviewed > 0) Text(stringResource(R.string.flash_session_done, reviewed), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Button(onClick = { session = Flashcards.queue(p, today); pos = 0; shown = false; reviewed = 0 }, enabled = due + fresh > 0, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Style, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.flash_start))
            }
            Text(stringResource(R.string.flash_about, Flashcards.NEW_PER_DAY), style = MaterialTheme.typography.bodySmall)
            return@ToolScaffold
        }
        val card = s[pos]
        val (front, back) = cardFaces(card)
        Text(stringResource(R.string.quiz_question_of, pos + 1, s.size), style = MaterialTheme.typography.labelLarge)
        LinearProgressIndicator(progress = { pos.toFloat() / s.size }, modifier = Modifier.fillMaxWidth())
        ElevatedCard(Modifier.fillMaxWidth().heightIn(min = 200.dp).clickable(role = Role.Button, onClickLabel = stringResource(R.string.flash_show)) { shown = true }) {
            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(if (card.isFormula) R.string.flash_kind_formula else R.string.flash_kind_constant), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(front, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
                AnimatedContent(shown, label = "flip") { open ->
                    if (open) Ltr { Text(back, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center) }
                    else Text(stringResource(R.string.flash_tap_to_show), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (!shown) Button(onClick = { shown = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.flash_show)) }
        else {
            val preview = Sm2.preview(p.states[card.id] ?: CardState(), today)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Grade.entries.forEach { g ->
                    val days = preview.getValue(g)
                    FilledTonalButton(onClick = {
                        scope.launch { env.container.flash.update { Flashcards.answer(it, card, g, today) } }
                        // a failed card comes back at the end of this session
                        if (g == Grade.AGAIN) session = s + card
                        pos++; shown = false; reviewed++
                    }, modifier = Modifier.weight(1f).heightIn(min = 56.dp), contentPadding = PaddingValues(4.dp)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(gradeLabel(g)), maxLines = 1)
                            Text(if (days == 0) stringResource(R.string.flash_again_now) else stringResource(R.string.flash_days, days), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

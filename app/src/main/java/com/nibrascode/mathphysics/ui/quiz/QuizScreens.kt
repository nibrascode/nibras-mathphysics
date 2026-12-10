package com.nibrascode.mathphysics.ui.quiz

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.physics.FormulaLibrary
import com.nibrascode.mathphysics.engine.quiz.*
import com.nibrascode.mathphysics.engine.science.MoleculeShape
import com.nibrascode.mathphysics.engine.three.SolidKind
import com.nibrascode.mathphysics.ui.common.*
import com.nibrascode.mathphysics.ui.i18n.L10n
import com.nibrascode.mathphysics.ui.physics.equationText
import com.nibrascode.mathphysics.ui.science.moleculeName
import com.nibrascode.mathphysics.ui.science.shapeName
import kotlinx.coroutines.launch
import java.time.LocalDate

fun topicLabel(t: QuizTopic): Int = when (t) {
    QuizTopic.MATH -> R.string.quiz_topic_math; QuizTopic.PHYSICS -> R.string.quiz_topic_physics
    QuizTopic.CHEMISTRY -> R.string.quiz_topic_chemistry; QuizTopic.GEOMETRY -> R.string.quiz_topic_geometry
    QuizTopic.MIXED -> R.string.quiz_topic_mixed
}

private fun topicIcon(t: QuizTopic): ImageVector = when (t) {
    QuizTopic.MATH -> Icons.Default.Functions; QuizTopic.PHYSICS -> Icons.Default.Science; QuizTopic.CHEMISTRY -> Icons.Default.Biotech
    QuizTopic.GEOMETRY -> Icons.Default.ChangeHistory; QuizTopic.MIXED -> Icons.Default.Shuffle
}

private fun badgeIcon(b: Badge): ImageVector = when (b) {
    Badge.FIRST_CORRECT -> Icons.Default.EmojiEvents; Badge.TEN_CORRECT, Badge.FIFTY_CORRECT -> Icons.Default.MilitaryTech
    Badge.RUN_5, Badge.RUN_10 -> Icons.Default.Bolt; Badge.PERFECT -> Icons.Default.Star
    Badge.DAYS_3, Badge.DAYS_7 -> Icons.Default.LocalFireDepartment; Badge.XP_500, Badge.XP_2000 -> Icons.Default.WorkspacePremium
    Badge.ALL_TOPICS -> Icons.Default.Explore
}

@Composable
fun QuizHome() {
    val env = LocalEnv.current
    val p by env.container.quiz.progress.collectAsState(initial = QuizProgress())
    ToolScaffold(stringResource(R.string.quiz_title)) {
        Text(stringResource(R.string.quiz_subtitle), style = MaterialTheme.typography.bodyMedium)
        LevelCard(p)
        ElevatedCard(onClick = { env.navigate("exam") }, modifier = Modifier.fillMaxWidth(), colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Timer, null); Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) { Text(stringResource(R.string.exam_title), style = MaterialTheme.typography.titleMedium); Text(stringResource(R.string.exam_subtitle), style = MaterialTheme.typography.bodySmall) }
            }
        }
        SectionTitle(stringResource(R.string.quiz_choose_topic))
        QuizTopic.entries.forEach { t ->
            ElevatedCard(onClick = { env.navigate("quiz/${t.name}") }, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(topicIcon(t), null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(16.dp))
                    Text(stringResource(topicLabel(t)), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text(stringResource(R.string.quiz_n_questions, 10), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        SectionTitle(stringResource(R.string.quiz_badges) + "  ${p.badges.size}/${Badge.entries.size}")
        Badge.entries.forEach { b -> BadgeRow(b, b in p.badges) }
        Text(stringResource(R.string.quiz_local_note), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun LevelCard(p: QuizProgress) {
    val next = Gamification.levelStart(p.level + 1); val start = Gamification.levelStart(p.level)
    ElevatedCard(Modifier.fillMaxWidth(), colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.quiz_level, p.level), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.quiz_xp, p.xp), style = MaterialTheme.typography.titleMedium)
            }
            LinearProgressIndicator(progress = { ((p.xp - start).toFloat() / (next - start)).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.quiz_to_next, next - p.xp, p.level + 1), style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.LocalFireDepartment, null, tint = MaterialTheme.colorScheme.tertiary)
                Text(stringResource(R.string.quiz_day_streak, p.dayStreak))
                Icon(Icons.Default.Bolt, null, tint = MaterialTheme.colorScheme.tertiary)
                Text(stringResource(R.string.quiz_best_run, p.bestRun))
            }
            Text(stringResource(R.string.quiz_stats, p.answered, p.accuracy), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun BadgeRow(b: Badge, earned: Boolean) {
    val name = stringResource(badgeName(b))
    ListItem(
        headlineContent = { Text(name) },
        supportingContent = { Text(stringResource(badgeDesc(b))) },
        leadingContent = { Icon(badgeIcon(b), null, tint = if (earned) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline) },
        trailingContent = { if (earned) Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary) else Icon(Icons.Default.Lock, null, tint = MaterialTheme.colorScheme.outline) },
        modifier = Modifier.alpha(if (earned) 1f else 0.6f)
    )
}

fun badgeName(b: Badge): Int = when (b) {
    Badge.FIRST_CORRECT -> R.string.badge_FIRST_CORRECT; Badge.TEN_CORRECT -> R.string.badge_TEN_CORRECT; Badge.FIFTY_CORRECT -> R.string.badge_FIFTY_CORRECT
    Badge.RUN_5 -> R.string.badge_RUN_5; Badge.RUN_10 -> R.string.badge_RUN_10; Badge.PERFECT -> R.string.badge_PERFECT
    Badge.DAYS_3 -> R.string.badge_DAYS_3; Badge.DAYS_7 -> R.string.badge_DAYS_7; Badge.XP_500 -> R.string.badge_XP_500
    Badge.XP_2000 -> R.string.badge_XP_2000; Badge.ALL_TOPICS -> R.string.badge_ALL_TOPICS
}

fun badgeDesc(b: Badge): Int = when (b) {
    Badge.FIRST_CORRECT -> R.string.badgedesc_FIRST_CORRECT; Badge.TEN_CORRECT -> R.string.badgedesc_TEN_CORRECT; Badge.FIFTY_CORRECT -> R.string.badgedesc_FIFTY_CORRECT
    Badge.RUN_5 -> R.string.badgedesc_RUN_5; Badge.RUN_10 -> R.string.badgedesc_RUN_10; Badge.PERFECT -> R.string.badgedesc_PERFECT
    Badge.DAYS_3 -> R.string.badgedesc_DAYS_3; Badge.DAYS_7 -> R.string.badgedesc_DAYS_7; Badge.XP_500 -> R.string.badgedesc_XP_500
    Badge.XP_2000 -> R.string.badgedesc_XP_2000; Badge.ALL_TOPICS -> R.string.badgedesc_ALL_TOPICS
}

/** The question sentence in the user's language. */
@Composable
fun questionText(q: QuizQuestion): String {
    val res = LocalResources.current
    fun mol(id: String?) = id?.let { res.getString(moleculeName(it)) } ?: ""
    return when (q.kind) {
        QKind.LINEAR -> stringResource(R.string.qk_linear)
        QKind.QUADRATIC -> stringResource(R.string.qk_quadratic)
        QKind.DERIVATIVE -> stringResource(R.string.qk_derivative, q.arg ?: "")
        QKind.FORMULA -> {
            val f = FormulaLibrary.byId[q.ref]
            val name = f?.let { L10n.formula(it.id)?.let { id -> res.getString(id) } } ?: q.ref.orEmpty()
            stringResource(R.string.qk_formula, name, q.arg ?: "") + (f?.let { "\n" + equationText(it) } ?: "")
        }
        QKind.MOLAR_MASS -> stringResource(R.string.qk_molar_mass, mol(q.ref))
        QKind.BOND_ANGLE -> stringResource(R.string.qk_bond_angle, q.arg ?: "", mol(q.ref))
        QKind.SHAPE -> stringResource(R.string.qk_shape, mol(q.ref))
        QKind.VOLUME -> stringResource(R.string.qk_volume, SolidKind.entries.firstOrNull { it.name == q.ref }?.let { res.getString(L10n.solid(it)) } ?: "")
        QKind.PYTHAGORAS -> stringResource(R.string.qk_pythagoras)
        QKind.CURATED -> q.ref?.let { L10n.quizQuestion(it) }?.let { res.getString(it) } ?: q.ref.orEmpty()
    }
}

@Composable
internal fun optionText(q: QuizQuestion, o: String): String =
    if (q.shapeOptions) MoleculeShape.entries.firstOrNull { it.name == o }?.let { stringResource(shapeName(it)) } ?: o else o

@Composable
fun QuizRunScreen(topicName: String) {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    val topic = QuizTopic.entries.firstOrNull { it.name == topicName } ?: QuizTopic.MIXED
    var seed by rememberSaveable { mutableStateOf(System.nanoTime()) }
    val questions = remember(seed) { QuizBank.quiz(topic, 10, seed) }
    var index by rememberSaveable(seed) { mutableStateOf(0) }
    var picked by rememberSaveable(seed) { mutableStateOf(-1) }
    var score by rememberSaveable(seed) { mutableStateOf(0) }
    var gained by rememberSaveable(seed) { mutableStateOf(0) }
    var lastXp by rememberSaveable(seed) { mutableStateOf(0) }
    var newBadges by remember(seed) { mutableStateOf(emptySet<Badge>()) }
    var done by rememberSaveable(seed) { mutableStateOf(false) }
    val progress by env.container.quiz.progress.collectAsState(initial = QuizProgress())

    ToolScaffold(stringResource(topicLabel(topic))) {
        if (done) {
            ResultCard(stringResource(R.string.quiz_result_title)) {
                Text(stringResource(R.string.quiz_result, score, questions.size), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.quiz_gained, gained), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                if (score == questions.size) Text(stringResource(R.string.quiz_perfect_bonus, Gamification.PERFECT_BONUS))
                if (newBadges.isNotEmpty()) {
                    Text(stringResource(R.string.quiz_new_badges), style = MaterialTheme.typography.titleSmall)
                    newBadges.forEach { b -> Row(verticalAlignment = Alignment.CenterVertically) { Icon(badgeIcon(b), null, tint = MaterialTheme.colorScheme.tertiary); Spacer(Modifier.width(8.dp)); Text(stringResource(badgeName(b))) } }
                }
            }
            LevelCard(progress)
            Button(onClick = { seed = System.nanoTime() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.quiz_again)) }
            OutlinedButton(onClick = { env.back() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.quiz_back)) }
            return@ToolScaffold
        }
        val q = questions.getOrNull(index) ?: return@ToolScaffold
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.quiz_question_of, index + 1, questions.size), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.quiz_score, score), style = MaterialTheme.typography.labelLarge)
        }
        LinearProgressIndicator(progress = { index.toFloat() / questions.size }, modifier = Modifier.fillMaxWidth())
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(questionText(q), style = MaterialTheme.typography.titleMedium)
                if (q.math.isNotEmpty()) MathText(q.math, big = true)
            }
        }
        q.options.forEachIndexed { i, o ->
            val answered = picked >= 0
            val isRight = i == q.correct
            val colors = when {
                answered && isRight -> ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                answered && i == picked -> ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                else -> ButtonDefaults.outlinedButtonColors()
            }
            OutlinedButton(
                onClick = {
                    if (picked >= 0) return@OutlinedButton
                    picked = i
                    val ok = i == q.correct
                    if (ok) score++
                    scope.launch {
                        var before = QuizProgress()
                        val after = env.container.quiz.update { before = it; Gamification.answer(it, q.topic, ok, LocalDate.now().toEpochDay()) }
                        lastXp = after.xp - before.xp; gained += lastXp
                        newBadges = newBadges + (after.badges - before.badges)
                    }
                },
                colors = colors, border = BorderStroke(1.dp, if (answered && isRight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) { Ltr { Text(optionText(q, o), style = MaterialTheme.typography.bodyLarge) } }
        }
        if (picked >= 0) {
            val ok = picked == q.correct
            Card(colors = CardDefaults.cardColors(containerColor = if (ok) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (ok) stringResource(R.string.quiz_correct, lastXp) else stringResource(R.string.quiz_wrong, optionText(q, q.options[q.correct])), fontWeight = FontWeight.Bold)
                    if (q.explanation.isNotEmpty()) MathText(q.explanation)
                }
            }
            Button(onClick = {
                if (index + 1 < questions.size) { index++; picked = -1 } else {
                    scope.launch {
                        var before = QuizProgress()
                        val after = env.container.quiz.update { before = it; Gamification.finish(it, score, questions.size) }
                        gained += after.xp - before.xp; newBadges = newBadges + (after.badges - before.badges); done = true
                    }
                }
            }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(if (index + 1 < questions.size) R.string.quiz_next else R.string.quiz_finish)) }
        }
    }
}

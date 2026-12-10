package com.nibrascode.mathphysics.ui.quiz

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.quiz.*
import com.nibrascode.mathphysics.ui.common.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

fun difficultyLabel(d: Difficulty): Int = when (d) { Difficulty.EASY -> R.string.exam_easy; Difficulty.MEDIUM -> R.string.exam_medium; Difficulty.HARD -> R.string.exam_hard }

/** Exam setup: topic, difficulty, number of questions and time limit, plus the history of past exams. */
@Composable
fun ExamHome() {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    var topic by rememberSaveable { mutableStateOf(QuizTopic.MIXED) }
    var diff by rememberSaveable { mutableStateOf(Difficulty.MEDIUM) }
    var count by rememberSaveable { mutableStateOf(10f) }
    var minutes by rememberSaveable { mutableStateOf(10f) }
    val history by env.container.quiz.exams.collectAsState(initial = emptyList())
    ToolScaffold(stringResource(R.string.exam_title)) {
        Text(stringResource(R.string.exam_subtitle), style = MaterialTheme.typography.bodyMedium)
        SectionTitle(stringResource(R.string.quiz_choose_topic))
        ChipRow(QuizTopic.entries, topic, { stringResource(topicLabel(it)) }) { topic = it }
        SectionTitle(stringResource(R.string.exam_difficulty))
        ChipRow(Difficulty.entries, diff, { stringResource(difficultyLabel(it)) }) { diff = it }
        LabeledSlider(stringResource(R.string.exam_questions), count, 5f..40f, count.toInt().toString(), steps = 34) { count = it }
        LabeledSlider(stringResource(R.string.exam_minutes), minutes, 1f..60f, minutes.toInt().toString(), steps = 58) { minutes = it }
        Button(onClick = { env.navigate("exam/run/${topic.name}/${diff.name}/${count.toInt()}/${minutes.toInt()}") }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Timer, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.exam_start))
        }
        SectionTitle(stringResource(R.string.exam_history))
        if (history.isEmpty()) Text(stringResource(R.string.exam_no_history), style = MaterialTheme.typography.bodySmall)
        history.forEach { r ->
            ListItem(
                headlineContent = { Text("${r.percent}% · ${r.correct}/${r.total} · ${stringResource(topicLabel(r.topic))}") },
                supportingContent = { Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(r.time)) + " · " + stringResource(difficultyLabel(r.difficulty)) + " · " + Exams.clock(r.secondsUsed) + " / " + Exams.clock(r.minutes * 60)) },
            )
        }
        if (history.isNotEmpty()) TextButton(onClick = { scope.launch { env.container.quiz.clearExams() } }) { Text(stringResource(R.string.exam_clear_history)) }
        Text(stringResource(R.string.quiz_local_note), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun ExamRunScreen(topicName: String, diffName: String, count: Int, minutes: Int) {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    val topic = QuizTopic.entries.firstOrNull { it.name == topicName } ?: QuizTopic.MIXED
    val diff = Difficulty.entries.firstOrNull { it.name == diffName } ?: Difficulty.MEDIUM
    val seed by rememberSaveable { mutableStateOf(System.nanoTime()) }
    val cfg = remember(seed) { ExamConfig(topic, diff, count.coerceIn(ExamConfig.COUNTS), minutes.coerceIn(ExamConfig.MINUTES), seed) }
    val questions = remember(cfg) { Exams.build(cfg) }
    var answers by rememberSaveable { mutableStateOf(List(questions.size) { -1 }) }
    var index by rememberSaveable { mutableStateOf(0) }
    var left by rememberSaveable { mutableStateOf(cfg.minutes * 60) }
    var result by remember { mutableStateOf<ExamResult?>(null) }
    var confirm by remember { mutableStateOf(false) }
    fun finish(timedOut: Boolean) {
        if (result != null) return
        val r = Exams.grade(cfg, questions, answers, cfg.minutes * 60 - left, timedOut, System.currentTimeMillis())
        result = r
        scope.launch { env.container.quiz.addExam(r) }
    }
    LaunchedEffect(result == null) {
        while (result == null && left > 0) { delay(1000); left-- }
        if (result == null && left <= 0) finish(true)
    }
    ToolScaffold(stringResource(R.string.exam_title)) {
        val r = result
        if (r != null) { ExamResults(r, questions, answers); return@ToolScaffold }
        val q = questions.getOrNull(index) ?: return@ToolScaffold
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.quiz_question_of, index + 1, questions.size), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Icon(Icons.Default.Timer, null, tint = if (left < 60) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(4.dp))
            // announce only the last minute to TalkBack so the countdown does not talk over the questions
            Text(Exams.clock(left), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                color = if (left < 60) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                modifier = if (left in 1..60 && left % 15 == 0) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier)
        }
        LinearProgressIndicator(progress = { answers.count { it >= 0 }.toFloat() / questions.size }, modifier = Modifier.fillMaxWidth())
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(questionText(q), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                if (q.math.isNotEmpty()) MathText(q.math, big = true)
            }
        }
        q.options.forEachIndexed { i, o ->
            val sel = answers[index] == i
            OutlinedButton(onClick = { answers = answers.toMutableList().also { it[index] = i } }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                colors = if (sel) ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer) else ButtonDefaults.outlinedButtonColors(),
                border = BorderStroke(if (sel) 2.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)) {
                Ltr { Text(optionText(q, o), style = MaterialTheme.typography.bodyLarge) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { index-- }, enabled = index > 0, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.exam_prev)) }
            if (index + 1 < questions.size) Button(onClick = { index++ }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.quiz_next)) }
            else Button(onClick = { confirm = true }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.exam_submit)) }
        }
        TextButton(onClick = { confirm = true }) { Text(stringResource(R.string.exam_submit)) }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.exam_submit)) },
        text = { Text(stringResource(R.string.exam_submit_confirm, answers.count { it < 0 })) },
        confirmButton = { TextButton(onClick = { confirm = false; finish(false) }) { Text(stringResource(R.string.exam_submit)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.action_cancel)) } })
}

@Composable
private fun ExamResults(r: ExamResult, questions: List<QuizQuestion>, answers: List<Int>) {
    val env = LocalEnv.current
    ResultCard(stringResource(R.string.exam_results)) {
        Text("${r.percent}%", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.quiz_result, r.correct, r.total), style = MaterialTheme.typography.titleMedium)
        ValueRow(stringResource(R.string.exam_time_used), Exams.clock(r.secondsUsed) + " / " + Exams.clock(r.minutes * 60))
        ValueRow(stringResource(R.string.exam_unanswered), r.unanswered.toString())
        if (r.timedOut) Text(stringResource(R.string.exam_timed_out), color = MaterialTheme.colorScheme.error)
    }
    ResultCard(stringResource(R.string.exam_by_topic)) {
        r.perTopic.forEach { (t, s) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(topicLabel(t)), modifier = Modifier.weight(1f)); Text("${s.correct}/${s.total} · ${s.percent}%")
            }
            LinearProgressIndicator(progress = { s.percent / 100f }, modifier = Modifier.fillMaxWidth())
        }
    }
    val wrong = questions.indices.filter { answers.getOrElse(it) { -1 } != questions[it].correct }
    if (wrong.isNotEmpty()) {
        SectionTitle(stringResource(R.string.exam_review))
        wrong.forEach { i ->
            val q = questions[i]
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${i + 1}. " + questionText(q), style = MaterialTheme.typography.bodyMedium)
                    if (q.math.isNotEmpty()) MathText(q.math)
                    Text(stringResource(R.string.quiz_wrong, optionText(q, q.options[q.correct])), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
    Button(onClick = { env.back() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.quiz_back)) }
}

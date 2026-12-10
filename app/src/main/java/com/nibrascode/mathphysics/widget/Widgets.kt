package com.nibrascode.mathphysics.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.material3.ColorProviders
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.nibrascode.mathphysics.MainActivity
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.widget.FormulaOfTheDay
import com.nibrascode.mathphysics.engine.widget.QuickCalc
import com.nibrascode.mathphysics.privacy.Privacy
import com.nibrascode.mathphysics.ui.i18n.L10n
import com.nibrascode.mathphysics.ui.theme.DarkScheme
import com.nibrascode.mathphysics.ui.theme.LightScheme
import java.time.LocalDate

/** Widget colours: the app's own light/dark schemes; the launcher picks the one matching the system theme. */
private val WidgetColors = ColorProviders(light = LightScheme, dark = DarkScheme)

/** Opens the app, optionally at [route] (validated by MainActivity). */
internal fun openAppIntent(context: Context, route: String? = null): Intent =
    Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .apply { if (route != null) putExtra(MainActivity.EXTRA_ROUTE, route) }

@Composable
private fun ConsentNeeded(context: Context) {
    Box(GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(20.dp).padding(12.dp)
        .clickable(actionStartActivity(openAppIntent(context))), contentAlignment = Alignment.Center) {
        Text(context.getString(R.string.widget_need_consent), style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp, textAlign = TextAlign.Center))
    }
}

// ------------------------------------------------------------------ formula of the day

class FormulaOfTheDayWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val f = FormulaOfTheDay.forEpochDay(LocalDate.now().toEpochDay())
        val name = L10n.formula(f.id)?.let { context.getString(it) } ?: f.id
        val topic = context.getString(L10n.topic(f.topic))
        val equation = FormulaOfTheDay.equationText(f)
        val consented = Privacy.hasConsent(context)
        provideContent {
            GlanceTheme(colors = WidgetColors) {
                if (!consented) ConsentNeeded(context) else Column(
                    GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(20.dp).padding(14.dp)
                        .clickable(actionStartActivity(openAppIntent(context, "formula/${f.id}"))),
                ) {
                    Text(context.getString(R.string.widget_fotd_title), style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium))
                    Spacer(GlanceModifier.height(6.dp))
                    Text(name, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = 2)
                    Spacer(GlanceModifier.height(8.dp))
                    Box(GlanceModifier.fillMaxWidth().background(GlanceTheme.colors.primaryContainer).cornerRadius(12.dp).padding(10.dp)) {
                        Text(equation, style = TextStyle(color = GlanceTheme.colors.onPrimaryContainer, fontSize = 18.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
                            modifier = GlanceModifier.fillMaxWidth(), maxLines = 2)
                    }
                    Spacer(GlanceModifier.height(6.dp))
                    Text(topic, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp), maxLines = 1)
                }
            }
        }
    }
}

class FormulaOfTheDayReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FormulaOfTheDayWidget()
}

// ------------------------------------------------------------------ quick calculator

internal object CalcKeys {
    val EXPR = stringPreferencesKey("expr")
    val RESULT = stringPreferencesKey("result")
    val ERROR = booleanPreferencesKey("error")
    val KEY = ActionParameters.Key<String>("key")

    fun read(p: Preferences) = QuickCalc.State(p[EXPR] ?: "", p[RESULT], p[ERROR] ?: false)
}

class QuickCalcWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val consented = Privacy.hasConsent(context)
        provideContent {
            GlanceTheme(colors = WidgetColors) {
                if (!consented) ConsentNeeded(context) else CalcContent(context, CalcKeys.read(currentState()))
            }
        }
    }

    @Composable
    private fun CalcContent(context: Context, s: QuickCalc.State) {
        Column(GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(20.dp).padding(8.dp)) {
            // display: expression (small) and value (large); tapping it opens the full calculator
            Column(GlanceModifier.fillMaxWidth().background(GlanceTheme.colors.surfaceVariant).cornerRadius(12.dp).padding(horizontal = 10.dp, vertical = 6.dp)
                .clickable(actionStartActivity(openAppIntent(context, "calc"))), horizontalAlignment = Alignment.End) {
                Text(if (s.result != null || s.error) s.expr else " ", style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp, textAlign = TextAlign.End), maxLines = 1)
                Text(if (s.error) context.getString(R.string.widget_calc_error) else s.display,
                    style = TextStyle(color = if (s.error) GlanceTheme.colors.error else GlanceTheme.colors.onSurface, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End), maxLines = 1)
            }
            Spacer(GlanceModifier.height(6.dp))
            QuickCalc.KEYS.chunked(4).forEach { row ->
                Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                    row.forEachIndexed { i, k ->
                        val (bg, fg) = when (k) {
                            "=" -> GlanceTheme.colors.primary to GlanceTheme.colors.onPrimary
                            "C", "⌫" -> GlanceTheme.colors.errorContainer to GlanceTheme.colors.onErrorContainer
                            "÷", "×", "−", "+", "(", ")" -> GlanceTheme.colors.secondaryContainer to GlanceTheme.colors.onSecondaryContainer
                            else -> GlanceTheme.colors.surface to GlanceTheme.colors.onSurface
                        }
                        Box(GlanceModifier.defaultWeight().fillMaxSize().padding(2.dp)) {
                            Box(GlanceModifier.fillMaxSize().background(bg).cornerRadius(10.dp)
                                .clickable(actionRunCallback<CalcKeyAction>(actionParametersOf(CalcKeys.KEY to k))), contentAlignment = Alignment.Center) {
                                Text(k, style = TextStyle(color = fg, fontSize = 18.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center))
                            }
                        }
                    }
                }
            }
        }
    }
}

class CalcKeyAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val key = parameters[CalcKeys.KEY] ?: return
        if (!Privacy.hasConsent(context)) return
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { p ->
            p.toMutablePreferences().apply {
                val n = QuickCalc.press(CalcKeys.read(p), key)
                this[CalcKeys.EXPR] = n.expr
                if (n.result != null) this[CalcKeys.RESULT] = n.result else remove(CalcKeys.RESULT)
                this[CalcKeys.ERROR] = n.error
            }
        }
        QuickCalcWidget().update(context, glanceId)
    }
}

class QuickCalcReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickCalcWidget()
}

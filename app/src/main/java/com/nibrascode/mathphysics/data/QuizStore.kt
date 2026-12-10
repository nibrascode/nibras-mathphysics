package com.nibrascode.mathphysics.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nibrascode.mathphysics.engine.quiz.Gamification
import com.nibrascode.mathphysics.engine.quiz.QuizProgress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.quizStore by preferencesDataStore(name = "quiz")

/** Quiz XP, streaks and badges; kept on the device only. */
class QuizStore(private val context: Context) {
    private val key = stringPreferencesKey("progress")
    val progress: Flow<QuizProgress> = context.quizStore.data.map { Gamification.decode(it[key]) }
    /** Applies [change] atomically and returns the new progress. */
    suspend fun update(change: (QuizProgress) -> QuizProgress): QuizProgress {
        var out = QuizProgress()
        context.quizStore.edit { p -> out = change(Gamification.decode(p[key])); p[key] = Gamification.encode(out) }
        return out
    }
    suspend fun reset() { context.quizStore.edit { it.remove(key) } }
}

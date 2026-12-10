package com.nibrascode.mathphysics.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nibrascode.mathphysics.engine.learn.FlashProgress
import com.nibrascode.mathphysics.engine.learn.Flashcards
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.flashStore by preferencesDataStore(name = "flashcards")

/** Spaced-repetition progress; kept on the device only. */
class FlashStore(private val context: Context) {
    private val key = stringPreferencesKey("progress")
    val progress: Flow<FlashProgress> = context.flashStore.data.map { Flashcards.decode(it[key]) }
    suspend fun update(change: (FlashProgress) -> FlashProgress) { context.flashStore.edit { it[key] = Flashcards.encode(change(Flashcards.decode(it[key]))) } }
    suspend fun reset() { context.flashStore.edit { it.remove(key) } }
}

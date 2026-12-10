package com.nibrascode.mathphysics.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.*
import com.nibrascode.mathphysics.BuildConfig
import com.nibrascode.mathphysics.engine.core.AngleMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// ------------------------------------------------------------------ settings (DataStore)
enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** Dark theme only: pure-black backgrounds (saves power on OLED screens). */
    val pureBlack: Boolean = false,
    /** Text size chosen in Settings, multiplied with the system font size (see A11y.FONT_SCALES). */
    val fontScale: Float = 1f,
    val angle: AngleMode = AngleMode.RAD,
    val precision: Int = 10,
    val memory: Double = 0.0,
    val premiumPurchased: Boolean = false
)

private val Context.store by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {
    private object K {
        val theme = stringPreferencesKey("theme")
        val pureBlack = booleanPreferencesKey("pure_black")
        val fontScale = floatPreferencesKey("font_scale")
        val angle = stringPreferencesKey("angle")
        val precision = intPreferencesKey("precision")
        val memory = doublePreferencesKey("memory")
        val premium = booleanPreferencesKey("premium")
        val favorites = stringPreferencesKey("favorites")
    }

    /** Starred screens in the order they were added (see [Favorites]). */
    val favorites: Flow<List<String>> = context.store.data.map { Favorites.decode(it[K.favorites]) }
    suspend fun toggleFavorite(id: String) = context.store.edit { it[K.favorites] = Favorites.encode(Favorites.toggle(Favorites.decode(it[K.favorites]), id)) }

    val settings: Flow<AppSettings> = context.store.data.map { p ->
        AppSettings(
            theme = p[K.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            pureBlack = p[K.pureBlack] ?: false,
            fontScale = p[K.fontScale] ?: 1f,
            angle = p[K.angle]?.let { runCatching { AngleMode.valueOf(it) }.getOrNull() } ?: AngleMode.RAD,
            precision = p[K.precision] ?: 10,
            memory = p[K.memory] ?: 0.0,
            premiumPurchased = p[K.premium] ?: false
        )
    }

    suspend fun setTheme(t: ThemeMode) = context.store.edit { it[K.theme] = t.name }
    suspend fun setPureBlack(v: Boolean) = context.store.edit { it[K.pureBlack] = v }
    suspend fun setFontScale(v: Float) = context.store.edit { it[K.fontScale] = v.coerceIn(0.85f, 2f) }
    suspend fun setAngle(a: AngleMode) = context.store.edit { it[K.angle] = a.name }
    suspend fun setPrecision(n: Int) = context.store.edit { it[K.precision] = n.coerceIn(4, 16) }
    suspend fun setMemory(v: Double) = context.store.edit { it[K.memory] = v }
    suspend fun setPremium(v: Boolean) = context.store.edit { it[K.premium] = v }
}

// ------------------------------------------------------------------ history & constants (Room)
@Entity(tableName = "history")
data class HistoryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Tool id, e.g. "calc", "equation", "formula:ohm". */
    val tool: String,
    val input: String,
    val result: String,
    val time: Long = System.currentTimeMillis()
)

@Entity(tableName = "constants")
data class CustomConstant(@PrimaryKey val name: String, val value: Double, val note: String = "")

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY time DESC LIMIT :limit")
    fun recent(limit: Int): Flow<List<HistoryEntry>>
    @Insert suspend fun insert(e: HistoryEntry): Long
    @Query("DELETE FROM history WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM history") suspend fun clear()
    @Query("DELETE FROM history WHERE id NOT IN (SELECT id FROM history ORDER BY time DESC LIMIT :keep)") suspend fun trim(keep: Int)
}

@Dao
interface ConstantDao {
    @Query("SELECT * FROM constants ORDER BY name") fun all(): Flow<List<CustomConstant>>
    @Upsert suspend fun upsert(c: CustomConstant)
    @Query("DELETE FROM constants WHERE name = :name") suspend fun delete(name: String)
}

@Database(entities = [HistoryEntry::class, CustomConstant::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun history(): HistoryDao
    abstract fun constants(): ConstantDao
}

// ------------------------------------------------------------------ premium
/**
 * Free vs premium gating. Basic features are never gated. Purchases need Google Play Billing, which is
 * not integrated yet (see README → Premium); until then [BuildConfig.PREMIUM_ENFORCED] is false and
 * everything is unlocked so that no feature is advertised that cannot be bought.
 */
object Premium {
    const val FREE_HISTORY_LIMIT = 50
    fun unlocked(s: AppSettings) = !BuildConfig.PREMIUM_ENFORCED || s.premiumPurchased
}

class AppContainer(context: Context) {
    val settings = SettingsRepository(context)
    val quiz = QuizStore(context)
    val flash = FlashStore(context)
    val db: AppDatabase = Room.databaseBuilder(context, AppDatabase::class.java, "nibras.db").build()
}

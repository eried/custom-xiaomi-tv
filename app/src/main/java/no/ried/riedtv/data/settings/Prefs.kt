package no.ried.riedtv.data.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import no.ried.riedtv.data.apps.DefaultPins
import no.ried.riedtv.data.photos.BgSource

// A corrupt settings file must never crash-loop HOME: start from defaults instead.
private val Context.store by preferencesDataStore(
    name = "riedtv",
    corruptionHandler = androidx.datastore.core.handlers.ReplaceFileCorruptionHandler { androidx.datastore.preferences.core.emptyPreferences() },
)

/** All launcher settings in one DataStore. Secrets (Stremio auth) stay on the device only. */
class Prefs(private val context: Context) {
    private object K {
        val PINNED = stringPreferencesKey("pinned_apps")
        val BG_SOURCES = stringPreferencesKey("bg_sources")
        val BG_INTERVAL = intPreferencesKey("bg_interval_min")
        val KEY_MAP = stringPreferencesKey("key_map")
        val KEY_CODES = stringPreferencesKey("key_codes")
        val STREMIO_AUTH = stringPreferencesKey("stremio_auth")
        // Suggestion Machine keys: stay on the TV, never logged.
        val OMDB_KEY = stringPreferencesKey("omdb_key")
        val TMDB_KEY = stringPreferencesKey("tmdb_key")
        val SUGGEST_ON_HOME = androidx.datastore.preferences.core.booleanPreferencesKey("suggest_on_home")
        val SUGGEST_FILTER = stringPreferencesKey("suggest_filter")
        val STREMIO_USER = stringPreferencesKey("stremio_email")
        val LAST_INTRO_BOOT = intPreferencesKey("last_intro_boot")
        val SEARCH_HISTORY = stringPreferencesKey("search_history")
        val MACHINE_PIN_MIGRATED = androidx.datastore.preferences.core.booleanPreferencesKey("machine_pin_migrated")
        /** Last Stremio "continue watching" list (titles/links only, no credentials), shown at once after a restart. */
        val LIBRARY = stringPreferencesKey("stremio_library_cache")
        val SOUNDS =androidx.datastore.preferences.core.booleanPreferencesKey("ui_sounds")
        val FOLLOW_WAKER = androidx.datastore.preferences.core.booleanPreferencesKey("follow_waker_input")
        val IDLE_SLEEP = intPreferencesKey("idle_sleep_min")
        val HOLD_BACK = androidx.datastore.preferences.core.booleanPreferencesKey("hold_back_panel")
    }

    private val data: Flow<Preferences> get() = context.store.data.catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }

    val pinned: Flow<List<String>> = data.map { p -> p[K.PINNED]?.split(',')?.filter { it.isNotBlank() } ?: DefaultPins.list }
    suspend fun setPinned(list: List<String>) = context.store.edit { it[K.PINNED] = list.joinToString(",") }

    val bgSources: Flow<Set<BgSource>> = data.map { p ->
        p[K.BG_SOURCES]?.split(',')?.mapNotNull { s -> BgSource.entries.firstOrNull { it.name == s } }?.toSet()
            ?: setOf(BgSource.COMMONS, BgSource.FOLDER)
    }
    suspend fun setBgSources(s: Set<BgSource>) = context.store.edit { it[K.BG_SOURCES] = s.joinToString(",") { it.name } }

    val bgIntervalMin: Flow<Int> = data.map { it[K.BG_INTERVAL] ?: 5 }
    suspend fun setBgIntervalMin(m: Int) = context.store.edit { it[K.BG_INTERVAL] = m }

    val keyMap: Flow<String?> = data.map { it[K.KEY_MAP] }
    suspend fun setKeyMap(raw: String) = context.store.edit { it[K.KEY_MAP] = raw }

    val keyCodes: Flow<String?> = data.map { it[K.KEY_CODES] }
    suspend fun setKeyCodes(raw: String) = context.store.edit { it[K.KEY_CODES] = raw }

    val stremioAuth: Flow<String?> = data.map { it[K.STREMIO_AUTH] }
    // A key pasted on the phone page wins; otherwise the one built in from secrets.properties (if any).
    val omdbKey: Flow<String?> = data.map { it[K.OMDB_KEY] ?: no.ried.riedtv.BuildConfig.OMDB_KEY.ifBlank { null } }
    val tmdbKey: Flow<String?> = data.map { it[K.TMDB_KEY] ?: no.ried.riedtv.BuildConfig.TMDB_KEY.ifBlank { null } }
    /** null = keep the current key. */
    suspend fun setSuggestKeys(omdb: String?, tmdb: String?) = context.store.edit {
        omdb?.let { k -> it[K.OMDB_KEY] = k }; tmdb?.let { k -> it[K.TMDB_KEY] = k }
    }
    val suggestOnHome: Flow<Boolean> = data.map { it[K.SUGGEST_ON_HOME] ?: true }
    suspend fun setSuggestOnHome(on: Boolean) = context.store.edit { it[K.SUGGEST_ON_HOME] = on }
    /** Movie Roulette's filter panel choices ([no.ried.riedtv.data.suggest.FilmFilter] as JSON). */
    val suggestFilter: Flow<String?> = data.map { it[K.SUGGEST_FILTER] }
    suspend fun setSuggestFilter(json: String) = context.store.edit { it[K.SUGGEST_FILTER] = json }
    val stremioUser: Flow<String?> = data.map { it[K.STREMIO_USER] }
    suspend fun setStremio(auth: String?, user: String?) = context.store.edit {
        if (auth == null) it.remove(K.STREMIO_AUTH) else it[K.STREMIO_AUTH] = auth
        if (user == null) it.remove(K.STREMIO_USER) else it[K.STREMIO_USER] = user
    }

    val sounds: Flow<Boolean> = data.map { it[K.SOUNDS] ?: true }
    suspend fun setSounds(on: Boolean) = context.store.edit { it[K.SOUNDS] = on }

    /** When another HDMI device (e.g. an Xbox) turns the TV on and the box wakes with it, hand the screen back to that device. */
    val followWaker: Flow<Boolean> = data.map { it[K.FOLLOW_WAKER] ?: true }
    suspend fun setFollowWaker(on: Boolean) = context.store.edit { it[K.FOLLOW_WAKER] = on }

    /** Minutes without a remote button press before the box sleeps (0 = never). Replaces the box's own inactivity sleep. */
    val idleSleepMin: Flow<Int> = data.map { it[K.IDLE_SLEEP] ?: 60 }
    suspend fun setIdleSleepMin(m: Int) = context.store.edit { it[K.IDLE_SLEEP] = m }

    /** Holding Back opens the left panel over any app; off leaves Back to the apps. */
    val holdBack: Flow<Boolean> = data.map { it[K.HOLD_BACK] ?: true }
    suspend fun setHoldBack(on: Boolean) = context.store.edit { it[K.HOLD_BACK] = on }

    val searchHistory: Flow<List<String>> = data.map { no.ried.riedtv.data.search.decodeHistory(it[K.SEARCH_HISTORY]) }
    suspend fun addSearch(q: String) = context.store.edit {
        it[K.SEARCH_HISTORY] = no.ried.riedtv.data.search.encodeHistory(
            no.ried.riedtv.data.search.addToHistory(no.ried.riedtv.data.search.decodeHistory(it[K.SEARCH_HISTORY]), q))
    }
    /** Pins the Suggestion Machine once on installs that saved their pins before it existed. */
    suspend fun migrateMachinePin() = context.store.edit {
        val pinned = it[K.PINNED]?.split(',')?.filter { s -> s.isNotBlank() }
        if (pinned != null) no.ried.riedtv.data.apps.migratePins(pinned, it[K.MACHINE_PIN_MIGRATED] == true)?.let { l -> it[K.PINNED] = l.joinToString(",") }
        it[K.MACHINE_PIN_MIGRATED] = true
    }

    suspend fun clearSearchHistory() = context.store.edit { it.remove(K.SEARCH_HISTORY) }

    suspend fun cachedLibrary(): List<no.ried.riedtv.data.stremio.ContinueItem> = no.ried.riedtv.data.stremio.decodeLibrary(data.first()[K.LIBRARY])
    suspend fun setCachedLibrary(items: List<no.ried.riedtv.data.stremio.ContinueItem>?) = context.store.edit {
        if (items == null) it.remove(K.LIBRARY) else it[K.LIBRARY] = no.ried.riedtv.data.stremio.encodeLibrary(items)
    }

    suspend fun lastIntroBoot(): Int? = data.first()[K.LAST_INTRO_BOOT]
    suspend fun setLastIntroBoot(n: Int) = context.store.edit { it[K.LAST_INTRO_BOOT] = n }
}

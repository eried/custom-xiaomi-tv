package no.ried.riedtv.data.suggest

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A film with the day (epoch day) its OMDb scores and RT audience score were last fetched. */
@Serializable
data class CachedFilm(val film: Film, val omdbDay: Long, val audienceDay: Long? = null) {
    /** Older than a week, or saved before genre/cast were kept (fetch those once). */
    fun omdbStale(today: Long) = today - omdbDay > 7 || (film.genre == null && film.cast == null)
    /** Audience lookups: found scores keep 7 days; failures are retried after a day. */
    fun audienceStale(today: Long) = audienceDay == null || today - audienceDay > (if (film.audience != null) 7 else 1)
}

/**
 * Everything the machine keeps on the TV (one JSON file): scored films, TMDB→IMDb ids ("" = none), the current
 * window's films in popularity order, shown ids (no-repeat), the current deal, today's OMDb budget, the last rebuild
 * day, and a short tag of the keys (a key change forces a rebuild; the keys themselves are not stored here).
 */
@Serializable
data class SuggestCache(
    val films: Map<String, CachedFilm> = emptyMap(),
    val imdbOf: Map<Int, String> = emptyMap(),
    val window: List<String> = emptyList(),
    val shown: Set<String> = emptySet(),
    val deal: List<String> = emptyList(),
    val budget: Budget = Budget("", 0),
    val lastRebuild: String = "",
    val keysTag: String = "",
    /** Tag of keys a service rejected (HTTP 401): not retried until the keys change. */
    val rejectedTag: String = "",
    /** Films OMDb had no answer for ("Response":"False"), with the epoch day asked: not asked again for a week. */
    val omdbMiss: Map<String, Long> = emptyMap(),
    /** The filter query ([FilmFilter.queryKey]) [window] was looked up for. */
    val windowQuery: String = "",
) {
    /**
     * About how many OMDb calls "Look up films" for [queryKey] would make: for the same genres/years only films not
     * looked up yet or older than a week (plus room for new ones up to [LOOKUP_FILMS]); for new ones a full list.
     */
    fun lookupCost(queryKey: String, today: Long): Int {
        if (queryKey != windowQuery) return LOOKUP_FILMS
        val stale = window.count { id -> films[id]?.omdbStale(today) ?: true }
        return stale + (LOOKUP_FILMS - window.size).coerceAtLeast(0)
    }
    fun rejected(tag: String) = rejectedTag.isNotEmpty() && rejectedTag == tag
    fun omdbMissed(imdbId: String, today: Long) = omdbMiss[imdbId]?.let { today - it <= 7 } ?: false
    /** TMDB often has no IMDb id for a new film yet: such "none yet" answers are not kept, so they're asked again. */
    fun withoutMissingIds() = copy(imdbOf = imdbOf.filterValues { it.isNotEmpty() })

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun decode(raw: String?): SuggestCache = raw?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() } ?: SuggestCache()
    }
}

/** Films one lookup goes through (45 TMDB pages of 20). */
const val LOOKUP_FILMS = 900

/**
 * A rebuild runs for minutes while "Spin again" may change [SuggestCache.shown]/[SuggestCache.deal]:
 * write the rebuild's results into the freshly loaded cache instead of overwriting it with a stale copy. Films and ids
 * saved meanwhile are kept (the rebuild's own win), and today's OMDb count never goes down.
 */
fun mergeRebuild(fresh: SuggestCache, films: Map<String, CachedFilm>, imdbOf: Map<Int, String>, budget: Budget,
                 omdbMiss: Map<String, Long> = emptyMap()): SuggestCache =
    fresh.copy(films = fresh.films + films, imdbOf = fresh.imdbOf + imdbOf, omdbMiss = fresh.omdbMiss + omdbMiss,
        budget = if (budget.day == fresh.budget.day && fresh.budget.used > budget.used) fresh.budget else budget)

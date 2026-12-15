package no.ried.riedtv.data.suggest

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import no.ried.riedtv.data.settings.Prefs
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.time.LocalDate

sealed interface SuggestState {
    data object NoKeys : SuggestState
    /** Building the list: [done] of about [total] films checked so far (0/0 = just starting). */
    data class Loading(val done: Int = 0, val total: Int = 0) : SuggestState
    data class Ready(val deal: List<Film>, val poolSize: Int) : SuggestState
    data object Failed : SuggestState
    /** A service answered 401: the keys need replacing (not retried until they change). */
    data object KeysRejected : SuggestState
}

/** HTTP 401 from TMDB or OMDb: the key is wrong. */
private class Rejected : Exception()
/** OMDb's daily limit is used up (it says so with a 401 too): stop asking it until tomorrow. */
private class LimitReached : Exception()

/**
 * The Suggestion Machine's data. Rebuilds the film list at most once a day (TMDB → IMDb ids → OMDb scores →
 * RT audience, each cached), keeps OMDb under 800 calls a day, and deals three films at a time.
 * Spinning and showing picks never touch the network.
 */
class SuggestionRepository(context: Context, private val http: OkHttpClient, private val prefs: Prefs) {
    private val file = File(context.filesDir, "suggest.json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    @Volatile private var cache: SuggestCache? = null
    @Volatile private var exclude: Set<String> = emptySet()
    private var refreshing: Job? = null
    /** Starting, restarting and checking [refreshing] go through this: two lookups must never run at once. */
    private val jobLock = Mutex()

    /** True while the roulette screen is open: a rebuild finishing then must not swap the cards being read. */
    @Volatile var screenOpen = false
    /** Movie Roulette's last focused cover (0-2): reopening the screen lands there again. */
    @Volatile var lastCover = 0

    private val _state = MutableStateFlow<SuggestState>(SuggestState.Loading())
    val state: StateFlow<SuggestState> = _state

    /** The roulette's filter panel (genres, how recent, minimum scores); saved, applied to every deal. */
    private val _filter = MutableStateFlow(FilmFilter())
    val filter: StateFlow<FilmFilter> = _filter
    // Read once: later changes come through setFilter (a collector re-emitting older saves made the panel flicker).
    @Volatile private var filterSet = false
    init { scope.launch { val saved = FilmFilter.decode(prefs.suggestFilter.first()); if (!filterSet) _filter.value = saved } }

    /** How many saved films [f] lets through (live count in the filter panel; no network). */
    fun matchCount(f: FilmFilter): Int = cache?.let { c -> f.pool(filmsOf(c, c.window), exclude, LocalDate.now()).size } ?: 0

    /** True while films are being looked up in the background (the filter panel says so). */
    private val _fetching = MutableStateFlow(false)
    val fetching: StateFlow<Boolean> = _fetching

    /**
     * New filter: saved, and three new films dealt from what it lets through. New genres or years mean TMDB must be
     * asked again: that lookup starts now in the background (films already known are reused; OMDb budget applies).
     */
    fun setFilter(f: FilmFilter) {
        val newQuery = f.queryKey != _filter.value.queryKey
        filterSet = true
        _filter.value = f
        scope.launch {
            prefs.setSuggestFilter(f.encode())
            if (newQuery) startRefresh(force = true, restart = true)
        }
        spin()
    }

    /** Called when the home screen or the machine appears: shows the saved deal at once, rebuilds once a day. */
    fun ensureFresh(force: Boolean = false) { scope.launch { startRefresh(force, restart = false) } }

    /** Starts a lookup unless one runs; [restart] stops a running one first (new filter, "Look up films"). */
    private suspend fun startRefresh(force: Boolean, restart: Boolean) = jobLock.withLock {
        refreshing?.let { if (it.isActive) { if (!restart) return@withLock; it.cancel(); it.join() } }
        refreshing = scope.launch {
            try { refresh(force) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) {
                Log.w(TAG, "refresh failed: ${e.javaClass.simpleName}")
                if (_state.value !is SuggestState.Ready) _state.value = SuggestState.Failed // never "Finding…" forever
            }
        }
    }

    /** A new deal of three from the saved list (no network). */
    fun spin() {
        scope.launch {
            lock.withLock {
                val c = load()
                val pool = poolOf(c)
                val (picks, shown) = dealPreferring(_filter.value.prefer, pool, c.shown, LocalDate.now(), avoid = c.deal.toSet())
                save(c.copy(shown = shown, deal = picks.map { it.imdbId }))
                // Also leaves "Finding…"/"Couldn't reach" when the new filter matches saved films.
                val st = _state.value
                if (st is SuggestState.Ready || (picks.isNotEmpty() && (st is SuggestState.Loading || st is SuggestState.Failed)))
                    _state.value = SuggestState.Ready(picks, pool.size)
            }
        }
    }

    /** Replaces only the card at [index] (no network). */
    fun spinOne(index: Int) {
        scope.launch {
            lock.withLock {
                val c = load()
                val pool = poolOf(c)
                val (deal, shown) = replaceOne(pool, c.deal, c.shown, index, LocalDate.now(), prefer = _filter.value.prefer)
                save(c.copy(shown = shown, deal = deal))
                if (_state.value is SuggestState.Ready) _state.value = SuggestState.Ready(deal.mapNotNull { c.films[it]?.film }, pool.size)
            }
        }
    }

    /** "Look up films" in the filter panel: a new lookup now (even if one already ran today), for the saved filter. */
    fun refetch() { scope.launch { startRefresh(force = true, restart = true) } }

    /** About how many OMDb calls looking up films for [f] would use now ([SuggestCache.lookupCost]), at most what's left. */
    fun lookupEstimate(f: FilmFilter): Int = minOf(cache?.lookupCost(f.queryKey, LocalDate.now().toEpochDay()) ?: LOOKUP_FILMS, OMDB_DAILY - omdbUsedToday())

    /** OMDb calls used today, of the 950 RIEDTV allows itself (free plan: 1,000). */
    fun omdbUsedToday(): Int = cache?.budget?.takeIf { it.day == LocalDate.now().toString() }?.used ?: 0

    private suspend fun refresh(force: Boolean = false) {
        val omdb = prefs.omdbKey.first(); val tmdb = prefs.tmdbKey.first()
        val filter = FilmFilter.decode(prefs.suggestFilter.first()).also { _filter.value = it }
        if (omdb == null || tmdb == null) { _state.value = SuggestState.NoKeys; return }
        exclude = prefs.cachedLibrary().map { it.id }.filter { it.startsWith("tt") }.toSet()
        val today = LocalDate.now()
        // QUERY_VERSION: bump when the film query changes, so today's list is rebuilt with it.
        val tag = (omdb + "|" + tmdb + "|" + QUERY_VERSION + "|" + filter.queryKey).hashCode().toString(16)
        lock.withLock {
            val c = load()
            if (c.rejected(tag)) { _state.value = SuggestState.KeysRejected; return }
            if (!showDeal(c)) dealIfAny(c) // nothing dealt yet (the last deal was empty): saved films that match, if any
            if (!force && c.lastRebuild == today.toString() && c.keysTag == tag && c.window.isNotEmpty()) {
                // Already looked up today and nothing matches: say so (with the filter panel), never "Finding…" forever.
                if (_state.value !is SuggestState.Ready) _state.value = SuggestState.Ready(emptyList(), 0)
                return
            }
        }
        if (_state.value !is SuggestState.Ready) _state.value = SuggestState.Loading()
        try {
            _fetching.value = true
            rebuild(omdb, tmdb, today, tag, filter)
        } catch (e: Rejected) {
            lock.withLock { save(load().copy(rejectedTag = tag)) }
            _state.value = SuggestState.KeysRejected
        } finally {
            _fetching.value = false
        }
    }

    private suspend fun rebuild(omdbKey: String, tmdbKey: String, today: LocalDate, tag: String, filter: FilmFilter) {
        // Own copies of what the rebuild changes; merged into the freshly loaded cache on each save, so a
        // "Spin again" during the minutes a rebuild takes is never overwritten.
        var c = lock.withLock { load() }
        var miss = emptyMap<String, Long>() // OMDb had no answer: not asked again for a week
        var omdbCalls = 0
        val window = LinkedHashSet<String>()
        // Each save also adds the films found so far to the list deals come from (new genres show up during the
        // lookup, not only minutes later when it ends), and deals three if nothing was showing for want of films.
        fun persist() {
            var m = mergeRebuild(load(), c.films, c.imdbOf, c.budget, miss)
            if (window.isNotEmpty()) m = m.copy(window = (m.window + window).distinct())
            val s = _state.value
            if (s is SuggestState.Loading || (s is SuggestState.Ready && s.deal.isEmpty())) dealIfAny(m)?.let { m = it }
            save(m)
        }
        var discoverOk = false
        // The filter's genres and release years, most popular first, ~900 films (45 pages of 20). A range reaching
        // the last two years is split so new films get their share: the last 12 months (15 pages), the 12 before
        // (12), the rest (18); a range with only one or two of those parts shares the 45 pages between them.
        // New films cost one OMDb call each (~950/day budget); scores are refreshed weekly.
        val (fromYear, toYear) = filter.yearRange(today)
        val from = LocalDate.of(fromYear, 1, 1)
        val to = minOf(today, LocalDate.of(toYear, 12, 31))
        val parts = listOf(today.minusMonths(12) to to, today.minusMonths(24) to minOf(to, today.minusMonths(12)), from to minOf(to, today.minusMonths(24)))
            .map { (a, b) -> maxOf(a, from) to b }.zip(listOf(15, 12, 18)).filter { (r, _) -> !r.first.isAfter(r.second) }
        val share = 45.0 / parts.sumOf { it.second }
        val bands = parts.map { (r, p) -> Triple(r.first, r.second, maxOf(1, Math.round(p * share).toInt())) }
        val genreIds = filter.genres.map { it.tmdbId }.toSet()
        val total = bands.sumOf { it.third } * 20
        var done = 0
        try {
        for ((bandFrom, bandTo, pages) in bands) {
            for (page in 1..pages) {
                val body = get(discoverUrl(tmdbKey, bandFrom, bandTo, page, digitalBy = today, genres = genreIds), keyed = true) ?: break
                discoverOk = true
                val candidates = parseDiscover(body)
                for (cand in candidates) {
                    kotlinx.coroutines.yield() // a new filter stops this lookup
                    // Counted first: films skipped (no IMDb id, over today's OMDb budget) move the progress bar too.
                    if (done > 0 && done % 20 == 0) lock.withLock { persist() } // every 20 films: a crash loses little (not ~900 file writes)
                    done++
                    if (_state.value is SuggestState.Loading) _state.value = SuggestState.Loading(done, total)
                    // TMDB often has no IMDb id for a new film yet: only found ids are kept, so a missing one is asked again.
                    val imdbId = c.imdbOf[cand.tmdbId]?.takeIf { it.isNotEmpty() } ?: get(externalIdsUrl(tmdbKey, cand.tmdbId))?.let { parseImdbId(it) }
                        ?.also { id -> c = c.copy(imdbOf = c.imdbOf + (cand.tmdbId to id)) } ?: continue
                    window += imdbId
                    val known = c.films[imdbId]
                    if (known == null && (c.omdbMissed(imdbId, today.toEpochDay()) || imdbId in miss)) continue // OMDb had no answer lately
                    if (known == null || known.omdbStale(today.toEpochDay())) {
                        if (!c.budget.canCall(today.toString())) continue // over today's OMDb budget: tomorrow
                        c = c.copy(budget = c.budget.spend(today.toString())); omdbCalls++
                        val body = try { get(omdbUrl(omdbKey, imdbId), keyed = true) } catch (e: LimitReached) {
                            // OMDb counts its own day: when it says the limit is reached, believe it — no more calls today.
                            c = c.copy(budget = Budget(today.toString(), 950)); null
                        }
                        val s = body?.let { parseOmdb(it) }
                        if (s == null) { if (body != null) miss = miss + (imdbId to today.toEpochDay()); continue } // answered "no such film": skip for a week
                        val film = Film(imdbId, cand.title, cand.year, s.plot ?: cand.overview, cand.posterUrl ?: s.poster,
                            s.imdb, s.tomatometer, known?.film?.audience, cand.releaseDate, s.genre, s.actors, s.runtime)
                        c = c.copy(films = c.films + (imdbId to CachedFilm(film, today.toEpochDay(), known?.audienceDay)))
                    }
                    c = withAudience(c, imdbId, today.toEpochDay())
                }
                if (candidates.size < 20) break // last page
            }
        }
        } catch (e: Throwable) {
            // Stopped (new filter, rejected key, any error): keep what was looked up and the OMDb calls counted.
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { lock.withLock { persist() } }
            throw e
        }
        if (!discoverOk) { // TMDB unreachable: keep what we have
            lock.withLock {
                persist()
                val c = load()
                // Films are saved but none match: say so, with the filter panel (a looser filter may show them).
                if (!showDeal(c) && dealIfAny(c) == null)
                    _state.value = if (c.films.isEmpty()) SuggestState.Failed else SuggestState.Ready(emptyList(), 0)
            }
            return
        }
        lock.withLock {
            c = mergeRebuild(load(), c.films, c.imdbOf, c.budget, miss).copy(window = window.toList(), windowQuery = filter.queryKey, lastRebuild = today.toString(), keysTag = tag, rejectedTag = "")
            val pool = poolOf(c)
            val onScreen = c.deal.mapNotNull { id -> c.films[id]?.film }
            val (picks, shown) = if (screenOpen && onScreen.isNotEmpty()) onScreen to c.shown
                else dealPreferring(_filter.value.prefer, pool, c.shown, today, avoid = c.deal.toSet()) // fresh deal each day, so home doesn't show the same three for days
            c = c.copy(shown = shown, deal = picks.map { it.imdbId })
            save(c)
            _state.value = SuggestState.Ready(picks, pool.size)
            Log.i(TAG, "rebuilt: window=${window.size} pool=${pool.size} omdbCalls=$omdbCalls usedToday=${c.budget.used}")
        }
    }

    /** RT audience score, only for films that could pass (saves requests); best effort, failures retried tomorrow. */
    private fun withAudience(c: SuggestCache, imdbId: String, today: Long): SuggestCache {
        val cf = c.films[imdbId] ?: return c
        val f = cf.film
        if ((f.imdb ?: 0f) < RELAXED_IMDB || (f.tomatometer ?: 0) < MIN_TOMATO || !cf.audienceStale(today)) return c
        val score = get(rtSearchUrl(f.title), browser = true)?.let { parseRtMovieUrl(it, f.title, f.year) }
            ?.let { get(it, browser = true) }?.let { parseAudienceScore(it) }
        return c.copy(films = c.films + (imdbId to cf.copy(film = f.copy(audience = score ?: f.audience), audienceDay = today)))
    }

    private fun filmsOf(c: SuggestCache, ids: Collection<String>) = ids.mapNotNull { c.films[it]?.film }
    private fun poolOf(c: SuggestCache) = _filter.value.pool(filmsOf(c, c.window), exclude, LocalDate.now())

    /** Deals three from [c]'s films that pass the filter, shows and saves them; null (nothing changed) when none pass. */
    private fun dealIfAny(c: SuggestCache): SuggestCache? {
        val pool = poolOf(c)
        if (pool.isEmpty()) return null
        val (picks, shown) = dealPreferring(_filter.value.prefer, pool, c.shown, LocalDate.now())
        return c.copy(shown = shown, deal = picks.map { it.imdbId }).also { save(it); _state.value = SuggestState.Ready(picks, pool.size) }
    }

    /** Shows the saved deal (if any); returns whether something is showing. */
    private fun showDeal(c: SuggestCache): Boolean {
        val picks = c.deal.mapNotNull { c.films[it]?.film }
        if (picks.isEmpty()) return false
        _state.value = SuggestState.Ready(picks, poolOf(c).size)
        return true
    }

    /** Body, or null on any failure. [keyed] calls throw [Rejected] on HTTP 401 (wrong key), [LimitReached] on OMDb's daily limit. */
    private fun get(url: String, browser: Boolean = false, keyed: Boolean = false): String? {
        val req = Request.Builder().url(url).apply { if (browser) header("User-Agent", "Mozilla/5.0 (Linux; Android 14) RIEDTV") }.build()
        val (code, body) = runCatching { http.newCall(req).execute().use { r -> r.code to r.body?.string() } }
            .getOrNull() ?: return null
        if (keyed && code == 401) throw if (omdbLimitReached(code, body)) LimitReached() else Rejected()
        return body.takeIf { code in 200..299 }
    }

    private fun load(): SuggestCache = cache ?: SuggestCache.decode(runCatching { file.readText() }.getOrNull()).withoutMissingIds().let { c ->
        // Films saved before OMDb text was decoded ("O&apos;Brien"): clean them once.
        c.copy(films = c.films.mapValues { (_, cf) ->
            val f = cf.film
            cf.copy(film = f.copy(title = unescapeHtml(f.title), brief = unescapeHtml(f.brief), cast = f.cast?.let(::unescapeHtml)))
        })
    }.also { cache = it }
    private fun save(c: SuggestCache) { cache = c; runCatching { file.writeText(c.encode()) } }

    private companion object { const val TAG = "RiedSuggest"; const val QUERY_VERSION = 5 }
}

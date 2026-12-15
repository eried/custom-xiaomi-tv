package no.ried.riedtv.data.suggest

import kotlin.math.ceil
import kotlin.math.max
import kotlin.random.Random

/** A scored film ready to suggest. Scores null = unknown. */
@kotlinx.serialization.Serializable
data class Film(
    val imdbId: String, val title: String, val year: Int?, val brief: String, val posterUrl: String?,
    val imdb: Float?, val tomatometer: Int?, val audience: Int?, val releaseDate: String,
    val genre: String? = null, val cast: String? = null, val runtime: Int? = null,
)

const val MIN_IMDB = 6.5f
const val RELAXED_IMDB = 6.0f
const val MIN_TOMATO = 70
const val MIN_AUDIENCE = 70
const val MIN_POOL = 9

/** Good enough to suggest: IMDb and critics both pass; the audience must pass too when its score is known. */
fun eligible(films: List<Film>, exclude: Set<String>, minImdb: Float = MIN_IMDB): List<Film> = films.filter { f ->
    f.imdbId !in exclude &&
        (f.imdb ?: 0f) >= minImdb &&
        (f.tomatometer ?: -1) >= MIN_TOMATO &&
        (f.audience == null || f.audience >= MIN_AUDIENCE) &&
        // TMDB's genre tags are loose (it called Marty Supreme a thriller): OMDb's genres must agree when known.
        (f.genre == null || f.genre.contains("Horror") || f.genre.contains("Thriller"))
}

/** Eligible films; when fewer than [MIN_POOL] pass, IMDb ≥ 6.0 is accepted too (so a strict filter still leaves enough to pick from). */
fun pickPool(films: List<Film>, exclude: Set<String>): List<Film> =
    eligible(films, exclude).takeIf { it.size >= MIN_POOL } ?: eligible(films, exclude, RELAXED_IMDB)

/** Loved by people first: audience % when known, else critics %, then IMDb. */
fun rank(films: List<Film>): List<Film> =
    films.sortedWith(compareByDescending<Film> { it.audience ?: it.tomatometer ?: 0 }.thenByDescending { it.imdb ?: 0f })

/**
 * Three films not shown before, drawn at random from the best of the rest (top ⌈max(9, size/3)⌉ of the ranked
 * [pool]), so each spin is fresh but stays high quality. Returns the picks and the new shown set; when fewer than
 * [n] unshown films remain, the shown set starts over.
 */
fun deal(pool: List<Film>, shown: Set<String>, n: Int = 3, random: Random = Random.Default): Pair<List<Film>, Set<String>> {
    var seen = shown
    var rest = pool.filter { it.imdbId !in seen }
    if (rest.size < n) { seen = emptySet(); rest = pool }
    val top = rest.take(max(MIN_POOL, ceil(rest.size / 3.0).toInt()))
    val picks = top.shuffled(random).take(n).sortedBy { top.indexOf(it) }
    return picks to (seen + picks.map { it.imdbId })
}

/** Recency band of a film's original release: 0 = last year, 1 = last 2 years, 2 = older (up to 5 years). */
fun band(f: Film, today: java.time.LocalDate): Int {
    val d = runCatching { java.time.LocalDate.parse(f.releaseDate) }.getOrNull() ?: return 2
    return when {
        !d.isBefore(today.minusMonths(12)) -> 0
        !d.isBefore(today.minusMonths(24)) -> 1
        else -> 2
    }
}

/**
 * Newest first: a deal is drawn from the newest band that still has unshown films, topped up from the next older
 * bands when it runs short (each band: random among its best). When everything has been shown, it starts over.
 */
fun dealByRecency(pool: List<Film>, shown: Set<String>, today: java.time.LocalDate, n: Int = 3, random: Random = Random.Default,
                  avoid: Set<String> = emptySet()): Pair<List<Film>, Set<String>> {
    // [avoid] (the films on screen now) never come straight back, even when the list starts over — unless the
    // pool is too small to deal anything else.
    val skip = if (pool.count { it.imdbId !in avoid } >= n) avoid else emptySet()
    fun pick(seen: Set<String>): List<Film> {
        val out = mutableListOf<Film>()
        for (b in 0..2) {
            val rest = rank(pool.filter { band(it, today) == b && it.imdbId !in seen && it.imdbId !in skip })
            val need = n - out.size
            out += if (rest.size <= need) rest else rest.take(max(MIN_POOL, ceil(rest.size / 3.0).toInt())).shuffled(random).take(need)
            if (out.size >= n) break
        }
        return out
    }
    var seen = shown
    var picks = pick(seen)
    if (picks.size < n && pool.size - skip.size > picks.size) { seen = emptySet(); picks = pick(seen) }
    return picks to (seen + picks.map { it.imdbId })
}

/**
 * Replaces only the film at [index] (the small spin button on one card): newest first like a full deal, never a film
 * already on screen. Returns the new deal (imdb ids) and shown set.
 */
fun replaceOne(pool: List<Film>, deal: List<String>, shown: Set<String>, index: Int, today: java.time.LocalDate,
               random: Random = Random.Default, prefer: Prefer = Prefer.NEWEST): Pair<List<String>, Set<String>> {
    val others = deal.filterIndexed { i, _ -> i != index }.toSet()
    val candidates = pool.filter { it.imdbId !in others && it.imdbId != deal.getOrNull(index) }
    var (pick, newShown) = dealPreferring(prefer, candidates, shown, today, n = 1, random = random)
    if (pick.isEmpty()) return deal to shown
    val out = deal.toMutableList().apply { if (index in indices) set(index, pick[0].imdbId) else add(pick[0].imdbId) }
    return out to (newShown + others)
}

/** OMDb calls used today (free plan: 1,000/day; RIEDTV stops at 950, leaving room for key checks). [day] is the local date, yyyy-MM-dd. */
@kotlinx.serialization.Serializable
data class Budget(val day: String, val used: Int) {
    fun canCall(today: String, limit: Int = 950): Boolean = today != day || used < limit
    fun spend(today: String): Budget = if (today != day) Budget(today, 1) else copy(used = used + 1)
}

/** RIEDTV's own daily OMDb cap (the free plan allows 1,000). */
const val OMDB_DAILY = 950

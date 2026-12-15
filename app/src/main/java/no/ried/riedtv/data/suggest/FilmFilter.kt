package no.ried.riedtv.data.suggest

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Which films the random draw leans towards (it stays random: a tilt, not an order). */
@Serializable
enum class Prefer(val label: String) { NEWEST("Newest"), TOP("Best rated"), MIX("Mix"), OLDEST("Oldest") }

/**
 * Deals [n] films not shown before (and never the ones on screen, [avoid]), drawn at random with a tilt by [prefer]:
 * the films are lined up newest / best rated / oldest first, and each one's chance halves every ~fifth of the line
 * (MIX: all equal). When everything has been shown, it starts over.
 */
fun dealPreferring(prefer: Prefer, pool: List<Film>, shown: Set<String>, today: java.time.LocalDate, n: Int = 3,
                   random: kotlin.random.Random = kotlin.random.Random.Default, avoid: Set<String> = emptySet()): Pair<List<Film>, Set<String>> {
    val skip = if (pool.count { it.imdbId !in avoid } >= n) avoid else emptySet()
    var seen = shown
    var rest = pool.filter { it.imdbId !in seen && it.imdbId !in skip }
    if (rest.size < n && pool.count { it.imdbId !in skip } > rest.size) { seen = emptySet(); rest = pool.filter { it.imdbId !in skip } }
    val line = when (prefer) {
        Prefer.NEWEST -> rest.sortedByDescending { it.releaseDate }
        Prefer.OLDEST -> rest.sortedBy { it.releaseDate }
        Prefer.TOP, Prefer.MIX -> rank(rest)
    }
    val half = maxOf(3.0, line.size / 5.0)
    val weights = line.indices.map { i -> if (prefer == Prefer.MIX) 1.0 else Math.pow(0.5, i / half) }.toMutableList()
    val left = line.toMutableList()
    val picks = mutableListOf<Film>()
    while (picks.size < n && left.isNotEmpty()) {
        var r = random.nextDouble() * weights.sum()
        var k = 0
        while (k < left.lastIndex && r >= weights[k]) { r -= weights[k]; k++ }
        picks += left.removeAt(k); weights.removeAt(k)
    }
    return picks to (seen + picks.map { it.imdbId })
}

/** Every TMDB movie genre (TV Movie left out), with OMDb's name for it. */
@Serializable
enum class Genre(val label: String, val tmdbId: Int, val omdb: String) {
    HORROR("Horror", 27, "Horror"), THRILLER("Thriller", 53, "Thriller"), MYSTERY("Mystery", 9648, "Mystery"),
    SCIFI("Sci-Fi", 878, "Sci-Fi"), CRIME("Crime", 80, "Crime"), ACTION("Action", 28, "Action"),
    ADVENTURE("Adventure", 12, "Adventure"), DRAMA("Drama", 18, "Drama"), COMEDY("Comedy", 35, "Comedy"),
    ROMANCE("Romance", 10749, "Romance"), FANTASY("Fantasy", 14, "Fantasy"), ANIMATION("Animation", 16, "Animation"),
    FAMILY("Family", 10751, "Family"), WAR("War", 10752, "War"), HISTORY("History", 36, "History"),
    WESTERN("Western", 37, "Western"), MUSIC("Music", 10402, "Music"), DOCUMENTARY("Documentary", 99, "Documentary"),
}

/** [FilmFilter.noCriticsImdb] value meaning "never": films without a critics score don't pass. */
const val NEVER = 11f

/** The oldest the "Released" range goes: this year − 106 (1920 in 2026). */
const val MAX_AGO = 106

/**
 * Movie Roulette's filter panel. [genres] and the release years decide what TMDB is asked for ([queryKey]); the
 * score ranges (min … max; a minimum of 0 also lets unknown scores through) and [prefer] only pick among what was
 * found. Release years are calendar years kept relative to this year ([oldestAgo] … [newestAgo] years ago), so
 * "the last 5 years" stays that. The default is the original bar: horror or thriller, the last 5 years, IMDb 6.5
 * (6.0 when fewer than [MIN_POOL] pass), critics 70 %, audience 70 % when known.
 */
@Serializable
data class FilmFilter(
    val genres: Set<Genre> = setOf(Genre.HORROR, Genre.THRILLER),
    val oldestAgo: Int = 5,
    val newestAgo: Int = 0,
    val minImdb: Float = MIN_IMDB,
    val maxImdb: Float = 10f,
    val minTomato: Int = MIN_TOMATO,
    val maxTomato: Int = 100,
    val minAudience: Int = MIN_AUDIENCE,
    val maxAudience: Int = 100,
    val prefer: Prefer = Prefer.NEWEST,
    /** New films have no critics score for weeks: they pass when IMDb is at least this ([NEVER] = never). */
    val noCriticsImdb: Float = 7f,
) {
    /** What TMDB is asked for: a change here needs a new lookup; score changes don't. */
    val queryKey: String get() = genres.map { it.tmdbId }.sorted().joinToString(",") + "/" + oldestAgo + "-" + newestAgo

    /** The release years as calendar years: oldest to newest. */
    fun yearRange(today: java.time.LocalDate): Pair<Int, Int> = (today.year - oldestAgo) to (today.year - newestAgo)

    /** Films that pass, best first. */
    fun pool(films: List<Film>, exclude: Set<String>, today: java.time.LocalDate): List<Film> {
        val passing = passes(films, exclude, today, minImdb)
        // The original bar relaxes IMDb to 6.0 when too few films pass; a chosen value is kept as chosen.
        val relaxed = if (passing.size < MIN_POOL && minImdb == MIN_IMDB) passes(films, exclude, today, RELAXED_IMDB) else passing
        return rank(relaxed)
    }

    private fun passes(films: List<Film>, exclude: Set<String>, today: java.time.LocalDate, imdbFrom: Float): List<Film> {
        val (fromYear, toYear) = yearRange(today)
        fun <T : Comparable<T>> inRange(v: T?, min: T, max: T, any: T, top: T) =
            if (v == null) min == any else v >= min && (max == top || v <= max)
        return films.filter { f ->
            f.imdbId !in exclude &&
                inRange(f.imdb, imdbFrom, maxImdb, 0f, 10f) &&
                (if (f.tomatometer == null) minTomato == 0 || (f.imdb ?: 0f) >= noCriticsImdb
                 else inRange(f.tomatometer, minTomato, maxTomato, 0, 100)) &&
                // Audience scores are often missing (best effort): unknown passes.
                (f.audience == null || inRange(f.audience, minAudience, maxAudience, 0, 100)) &&
                // OMDb's genres decide when known (TMDB's tags are loose); unknown passes (TMDB found it by genre).
                (f.genre == null || f.genre.split(",").map { it.trim() }.let { g -> genres.any { it.omdb in g } }) && // exact names: "Music" is not "Musical"
                ((runCatching { java.time.LocalDate.parse(f.releaseDate).year }.getOrNull() ?: f.year)?.let { it in fromYear..toYear } ?: true)
        }
    }

    fun encode(): String = Json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
        fun decode(text: String?): FilmFilter =
            text?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() }?.takeIf { it.genres.isNotEmpty() } ?: FilmFilter()
    }
}

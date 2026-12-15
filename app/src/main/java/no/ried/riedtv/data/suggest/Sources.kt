package no.ried.riedtv.data.suggest

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLEncoder
import java.time.LocalDate

/** A film from TMDB's discover list (before scores are known). */
data class Candidate(val tmdbId: Int, val title: String, val year: Int?, val releaseDate: String, val overview: String, val posterUrl: String?)

/** IMDb rating, Rotten Tomatoes critics' %, plot and poster from OMDb (null = not available). */
data class Scores(val imdb: Float?, val tomatometer: Int?, val plot: String?, val poster: String?,
    val genre: String? = null, val actors: String? = null, val runtime: Int? = null)

private val json = Json { ignoreUnknownKeys = true }
private fun JsonObject.str(k: String) = this[k]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }?.takeUnless { it.isBlank() || it == "N/A" }
    ?.let(::unescapeHtml)

/** OMDb sends some text HTML-escaped ("O&apos;Brien"). */
internal fun unescapeHtml(s: String): String = if ('&' !in s) s else s
    .replace("&apos;", "'").replace("&#39;", "'").replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

/**
 * Horror or thriller films (sci-fi qualifies only through these: `27|53` is OR) first released between [from] and
 * [to] that already have a digital or physical release (`4|5`) by [to], most popular first. The window is on the
 * original release: filtering the digital date instead let 4K/streaming re-releases of old films in (Fight Club).
 */
/** TMDB discover: [genres] are TMDB genre ids (any of them; every genre chosen = no genre limit). */
fun discoverUrl(key: String, from: LocalDate, to: LocalDate, page: Int, digitalBy: LocalDate = to, genres: Set<Int> = setOf(27, 53)): String =
    "https://api.themoviedb.org/3/discover/movie?api_key=$key" +
        (if (genres.isEmpty() || genres.containsAll(Genre.entries.map { it.tmdbId })) "" else "&with_genres=${enc(genres.joinToString("|"))}") +
        "&with_release_type=${enc("4|5")}" +
        "&primary_release_date.gte=$from&primary_release_date.lte=$to&release_date.lte=$digitalBy&sort_by=popularity.desc&vote_count.gte=40&include_adult=false&page=$page"

fun externalIdsUrl(key: String, tmdbId: Int) = "https://api.themoviedb.org/3/movie/$tmdbId/external_ids?api_key=$key"
fun omdbUrl(key: String, imdbId: String) = "https://www.omdbapi.com/?apikey=$key&i=$imdbId"

fun parseDiscover(body: String): List<Candidate> = runCatching {
    json.parseToJsonElement(body).jsonObject["results"]!!.jsonArray.mapNotNull { e ->
        val o = e.jsonObject
        val id = o["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
        val title = o.str("title") ?: return@mapNotNull null
        val date = o.str("release_date").orEmpty()
        Candidate(id, title, date.take(4).toIntOrNull(), date, o.str("overview").orEmpty(),
            o.str("poster_path")?.let { "https://image.tmdb.org/t/p/w342$it" })
    }
}.getOrDefault(emptyList())

fun parseImdbId(body: String): String? = runCatching { json.parseToJsonElement(body).jsonObject.str("imdb_id") }.getOrNull()?.takeIf { it.startsWith("tt") }

fun parseOmdb(body: String): Scores? = runCatching {
    val o = json.parseToJsonElement(body).jsonObject
    if (o.str("Response") != "True") return null
    val rt = o["Ratings"]?.jsonArray?.firstOrNull { it.jsonObject.str("Source") == "Rotten Tomatoes" }?.jsonObject?.str("Value")
    Scores(o.str("imdbRating")?.toFloatOrNull(), rt?.removeSuffix("%")?.toIntOrNull(), o.str("Plot"), o.str("Poster"),
        o.str("Genre"), o.str("Actors"), o.str("Runtime")?.substringBefore(' ')?.toIntOrNull())
}.getOrNull()

fun rtSearchUrl(title: String) = "https://www.rottentomatoes.com/search?search=${enc(title)}"

private fun norm(s: String) = s.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

/** The Rotten Tomatoes film page from a search page: the row with the same title and release year (±1). */
fun parseRtMovieUrl(searchHtml: String, title: String, year: Int?): String? {
    val rows = Regex("<search-page-media-row(.*?)</search-page-media-row>", RegexOption.DOT_MATCHES_ALL).findAll(searchHtml)
    return rows.mapNotNull { m ->
        val row = m.value
        val rowYear = Regex("release-year=\"(\\d{4})\"").find(row)?.groupValues?.get(1)?.toIntOrNull()
        val link = Regex("<a href=\"(https://www\\.rottentomatoes\\.com/m/[^\"]+)\"[^>]*slot=\"title\"[^>]*>([^<]*)</a>").find(row)
            ?: return@mapNotNull null
        val sameTitle = norm(link.groupValues[2]) == norm(title)
        val sameYear = year == null || (rowYear != null && kotlin.math.abs(rowYear - year) <= 1)
        link.groupValues[1].takeIf { sameTitle && sameYear }
    }.firstOrNull()
}

/** The audience score ("Popcornmeter") on a Rotten Tomatoes film page; null when it has none yet. */
fun parseAudienceScore(html: String): Int? =
    Regex("\"audienceScore\":\\{[^}]*?\"scorePercent\":\"(\\d{1,3})%\"").find(html)?.groupValues?.get(1)?.toIntOrNull()

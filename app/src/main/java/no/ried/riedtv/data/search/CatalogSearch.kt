package no.ried.riedtv.data.search

import android.content.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

/**
 * Real search results from the two apps that have public catalogues:
 *  - Stremio via Cinemeta (the catalogue Stremio itself uses), opening the title in Stremio;
 *  - NRK TV via psapi.nrk.no, opening the series/programme in the NRK app.
 * YouTube has no public search API, so it stays a "Search in …" shortcut (Netflix has no search link at all).
 */
object CatalogSearch {
    private const val MAX = 10
    private val json = Json { ignoreUnknownKeys = true }

    fun parseCinemeta(body: String, type: String): List<SearchResult> = runCatching {
        json.parseToJsonElement(body).jsonObject["metas"]!!.jsonArray.mapNotNull { el ->
            val m = el.jsonObject
            val id = m.str("id") ?: return@mapNotNull null
            val name = m.str("name") ?: return@mapNotNull null
            val year = m.str("releaseInfo")
            SearchResult(
                title = name,
                subtitle = listOfNotNull("Stremio", if (type == "series") "Series" else "Movie", year).joinToString(" · "),
                intent = IntentSpec(Intent.ACTION_VIEW, "stremio:///detail/$type/$id", "com.stremio.one"),
                imageUrl = m.str("poster"),
            )
        }.take(MAX)
    }.getOrDefault(emptyList())

    fun parseNrk(body: String): List<SearchResult> = runCatching {
        json.parseToJsonElement(body).jsonObject["hits"]!!.jsonArray.mapNotNull { el ->
            val o = el.jsonObject
            val type = o.str("type")
            if (type != "serie" && type != "program") return@mapNotNull null
            val hit = o["hit"]?.jsonObject ?: return@mapNotNull null
            val title = hit.str("title") ?: return@mapNotNull null
            val url = hit.str("url") ?: return@mapNotNull null
            val image = runCatching {
                hit["image"]!!.jsonObject["webImages"]!!.jsonArray.last().jsonObject.str("imageUrl")
            }.getOrNull()
            SearchResult(
                title = title,
                subtitle = "NRK TV · " + if (type == "serie") "Series" else "Programme",
                intent = IntentSpec(Intent.ACTION_VIEW, "https://tv.nrk.no/$url", "no.nrk.tv"),
                imageUrl = image,
            )
        }.distinctBy { it.title }.take(MAX)
    }.getOrDefault(emptyList())

    /** Fetches all sources in parallel; any failing source just contributes nothing. */
    suspend fun search(client: OkHttpClient, query: String): List<SearchResult> = coroutineScope {
        val q = URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
        val series = async { get(client, "https://v3-cinemeta.strem.io/catalog/series/top/search=$q.json")?.let { parseCinemeta(it, "series") }.orEmpty() }
        val movies = async { get(client, "https://v3-cinemeta.strem.io/catalog/movie/top/search=$q.json")?.let { parseCinemeta(it, "movie") }.orEmpty() }
        val nrk = async { get(client, "https://psapi.nrk.no/search?q=$q&pageSize=20")?.let(::parseNrk).orEmpty() }
        // Interleave Stremio series/movies so the best match of each shows early.
        val stremio = series.await().zip(movies.await()).flatMap { listOf(it.first, it.second) } +
            series.await().drop(movies.await().size) + movies.await().drop(series.await().size)
        interleave(stremio.take(MAX), nrk.await())
    }

    /** Alternate two result lists so Norwegian NRK hits show up next to Stremio ones, not only at the end. */
    fun interleave(a: List<SearchResult>, b: List<SearchResult>): List<SearchResult> =
        (0 until maxOf(a.size, b.size)).flatMap { i -> listOfNotNull(a.getOrNull(i), b.getOrNull(i)) }

    private suspend fun get(client: OkHttpClient, url: String): String? = withContext(Dispatchers.IO) {
        runCatching { client.newCall(Request.Builder().url(url).build()).execute().use { if (it.isSuccessful) it.body?.string() else null } }.getOrNull()
    }

    private fun JsonObject.str(k: String) = this[k]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
}

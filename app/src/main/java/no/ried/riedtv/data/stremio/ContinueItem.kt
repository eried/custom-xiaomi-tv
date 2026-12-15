package no.ried.riedtv.data.stremio

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLEncoder

data class ContinueItem(
    val id: String,
    val type: String,
    val title: String,
    val subtitle: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val progress: Float,
    val deepLink: String,
    val source: String = "Stremio",
)

private const val MAX_ITEMS = 4

/** Last library, saved so a restarted home screen shows it at once while the fresh one loads. */
fun encodeLibrary(items: List<ContinueItem>): String = kotlinx.serialization.json.buildJsonArray {
    items.forEach { i ->
        add(kotlinx.serialization.json.buildJsonObject {
            put("id", kotlinx.serialization.json.JsonPrimitive(i.id)); put("type", kotlinx.serialization.json.JsonPrimitive(i.type))
            put("title", kotlinx.serialization.json.JsonPrimitive(i.title)); put("subtitle", kotlinx.serialization.json.JsonPrimitive(i.subtitle))
            put("poster", kotlinx.serialization.json.JsonPrimitive(i.posterUrl)); put("backdrop", kotlinx.serialization.json.JsonPrimitive(i.backdropUrl))
            put("progress", kotlinx.serialization.json.JsonPrimitive(i.progress)); put("link", kotlinx.serialization.json.JsonPrimitive(i.deepLink))
            put("source", kotlinx.serialization.json.JsonPrimitive(i.source))
        })
    }
}.toString()

fun decodeLibrary(raw: String?): List<ContinueItem> = runCatching {
    Json.parseToJsonElement(raw ?: return emptyList()).jsonArray.map { e ->
        val o = e.jsonObject
        fun str(k: String) = o[k]?.jsonPrimitive?.contentOrNull
        ContinueItem(str("id")!!, str("type")!!, str("title")!!, str("subtitle").orEmpty(), str("poster"), str("backdrop"),
            o["progress"]?.jsonPrimitive?.doubleOrNull?.toFloat() ?: 0f, str("link")!!, str("source") ?: "Stremio")
    }
}.getOrDefault(emptyList())

/**
 * When to ask Stremio again: soon after a network error, every 15 min when fine (1 min after coming back home,
 * as Stremio may not have saved the last play yet), never when signed out/expired.
 */
fun stremioNextMs(r: StremioResult, failures: Int = 1, justReturned: Boolean = false): Long? = when (r) {
    // Quick retries first (right after a restart the Wi-Fi is often not ready yet), then once a minute.
    StremioResult.Network -> listOf(3_000L, 10_000L, 30_000L, 60_000L)[(failures - 1).coerceIn(0, 3)]
    is StremioResult.Items -> if (justReturned) 60_000L else 15 * 60_000L
    StremioResult.AuthExpired, StremioResult.NoAccount -> null
}
private const val FINISHED = 0.95
private val json = Json { ignoreUnknownKeys = true }

/** Stremio `datastoreGet` (libraryItem) response → in-progress items, newest first, at most 4. */
fun mapLibrary(body: String): List<ContinueItem> = try {
    val arr = json.parseToJsonElement(body).jsonObject["result"]?.jsonArray ?: emptyList()
    arr.mapNotNull { el ->
        val o = el.jsonObject
        // Stremio's own Continue Watching rule: in the library, or temporary (played without adding it, which
        // Stremio stores as removed + temp), and not "other". Skipping temp hid what was just watched.
        if (o.bool("removed") && !o.bool("temp")) return@mapNotNull null
        if (o.str("type") == "other") return@mapNotNull null
        val st = o["state"]?.jsonObject ?: return@mapNotNull null
        val offset = st.num("timeOffset"); val duration = st.num("duration")
        if (offset <= 0 || (duration > 0 && offset / duration > FINISHED)) return@mapNotNull null
        val id = o.str("_id") ?: return@mapNotNull null
        val type = o.str("type") ?: "movie"
        val videoId = st.str("video_id")?.takeIf { it.isNotBlank() } ?: id
        val left = if (duration > 0) formatLeft(((duration - offset) / 60_000).toLong()) else null
        // Real library items often leave season/episode at 0; the video id is "<imdb>:<season>:<episode>".
        val fromId = videoId.split(':').takeIf { it.size >= 3 }?.let { it[it.size - 2].toIntOrNull() to it.last().toIntOrNull() }
        val season = (st["season"]?.jsonPrimitive?.intOrNull ?: 0).takeIf { it > 0 } ?: fromId?.first ?: 0
        val episode = (st["episode"]?.jsonPrimitive?.intOrNull ?: 0).takeIf { it > 0 } ?: fromId?.second ?: 0
        val subtitle = listOfNotNull(
            if (type == "series" && episode > 0) "S$season · E$episode" else null,
            left?.let { "$it left" },
        ).joinToString(" · ")
        // Newest of last played / last changed (ISO times compare as text).
        val sortKey = listOfNotNull(st.str("lastWatched"), o.str("_mtime")).maxOrNull() ?: ""
        sortKey to ContinueItem(
            id = id, type = type, title = o.str("name") ?: id, subtitle = subtitle,
            posterUrl = o.str("poster"),
            backdropUrl = if (id.startsWith("tt")) "https://images.metahub.space/background/medium/$id/img" else null,
            progress = if (duration > 0) (offset / duration).toFloat() else 0f,
            deepLink = "stremio:///detail/$type/${enc(id)}/${enc(if (type == "series") videoId else id)}",
        )
    }.sortedByDescending { it.first }.map { it.second }.take(MAX_ITEMS)
} catch (e: Exception) { emptyList() }

/** "28 min" or "1 h 12 min". */
fun formatLeft(minutes: Long): String = if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"

private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
private fun JsonObject.str(k: String) = this[k]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
private fun JsonObject.bool(k: String) = this[k]?.let { runCatching { it.jsonPrimitive.booleanOrNull }.getOrNull() } ?: false
private fun JsonObject.num(k: String) = this[k]?.let { runCatching { it.jsonPrimitive.doubleOrNull }.getOrNull() } ?: 0.0

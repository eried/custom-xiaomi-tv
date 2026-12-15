package no.ried.riedtv.data.photos

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

/** Tromsø aurora photos from Wikimedia Commons (free licences only). */
object CommonsSource {
    const val QUERY_URL = "https://commons.wikimedia.org/w/api.php?action=query&format=json" +
        "&generator=search&gsrnamespace=6&gsrsearch=aurora%20borealis%20Troms%C3%B8&gsrlimit=50" +
        "&prop=imageinfo&iiprop=url|size|extmetadata&iiurlwidth=1920&iiextmetadatafilter=Artist|LicenseShortName"

    private const val MIN_WIDTH = 1500
    private val FREE = listOf("CC BY", "CC0", "Public domain")
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(body: String): List<Photo> = try {
        val pages = json.parseToJsonElement(body).jsonObject["query"]?.jsonObject?.get("pages")?.jsonObject ?: return emptyList()
        pages.values.mapNotNull { page ->
            val info = page.jsonObject["imageinfo"]?.jsonArray?.firstOrNull()?.jsonObject ?: return@mapNotNull null
            val w = info["width"]?.jsonPrimitive?.int ?: return@mapNotNull null
            val h = info["height"]?.jsonPrimitive?.int ?: return@mapNotNull null
            val ratio = w.toFloat() / h
            if (w < MIN_WIDTH || ratio < 1.3f || ratio > 2.0f) return@mapNotNull null
            val meta = info["extmetadata"]?.jsonObject
            val licence = meta.value("LicenseShortName")
            if (FREE.none { licence.startsWith(it, ignoreCase = true) }) return@mapNotNull null
            val url = (info["thumburl"] ?: info["url"])?.jsonPrimitive?.content ?: return@mapNotNull null
            val artist = cleanText(meta.value("Artist"))
            Photo(url, listOf(artist, licence).filter { it.isNotBlank() }.joinToString(" · "))
        }
    } catch (e: Exception) { emptyList() }

    fun fetch(client: OkHttpClient): List<Photo>? = try {
        client.newCall(Request.Builder().url(QUERY_URL).header("User-Agent", "riedtv-launcher/0.1").build())
            .execute().use { r -> if (r.isSuccessful) parse(r.body?.string().orEmpty()) else null }
    } catch (e: Exception) { null }

    private fun JsonObject?.value(key: String): String =
        this?.get(key)?.jsonObject?.get("value")?.jsonPrimitive?.content.orEmpty()

    internal fun cleanText(html: String): String = html
        .replace(Regex("<[^>]+>"), "")
        .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
        .replace(Regex("""\s+"""), " ").trim()
}

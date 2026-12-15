package no.ried.riedtv.data.search

import android.content.Intent
import android.net.Uri
import no.ried.riedtv.data.stremio.ContinueItem
import java.net.URLEncoder
import java.text.Normalizer

/** Plain description of an Intent so search results stay unit-testable. */
data class IntentSpec(val action: String, val data: String?, val pkg: String?, val extras: Map<String, String> = emptyMap()) {
    fun toIntent(): Intent {
        val spec = this
        return Intent(spec.action).apply {
            spec.data?.let { setData(Uri.parse(it)) }
            spec.pkg?.let { setPackage(it) }
            spec.extras.forEach { (k, v) -> putExtra(k, v) }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}

data class SearchResult(val title: String, val subtitle: String, val intent: IntentSpec, val imageUrl: String? = null)

private fun fold(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase().trim()
// Spaces as %20, not "+": the YouTube TV and Stremio apps take "+" literally ("stranger+things").
private fun enc(q: String) = URLEncoder.encode(q, "UTF-8").replace("+", "%20")

/** Library matches first (accent/case-insensitive), then "search in" entries for each app, in a fixed order. */
fun searchTargets(query: String, library: List<ContinueItem>): List<SearchResult> {
    val q = query.trim()
    if (q.isEmpty()) return emptyList()
    val fq = fold(q)
    val matches = library.filter { fold(it.title).contains(fq) || fq.contains(fold(it.title)) }.map {
        SearchResult(it.title, "Continue on ${it.source}" + (if (it.subtitle.isNotBlank()) " · ${it.subtitle}" else ""),
            IntentSpec(Intent.ACTION_VIEW, it.deepLink, "com.stremio.one"))
    }
    val apps = listOf(
        SearchResult(q, "Search in YouTube", IntentSpec(Intent.ACTION_VIEW, "https://www.youtube.com/results?search_query=${enc(q)}", "com.google.android.youtube.tv")),
        SearchResult(q, "Search in Stremio", IntentSpec(Intent.ACTION_VIEW, "stremio:///search?search=${enc(q)}", "com.stremio.one")),
        // No Netflix: it has no search link (tested: /search, even sent to its activity directly, just shows home).
        SearchResult(q, "Search in NRK TV", IntentSpec(Intent.ACTION_VIEW, "https://tv.nrk.no/sok?q=${enc(q)}", "no.nrk.tv")),
    )
    return matches + apps
}

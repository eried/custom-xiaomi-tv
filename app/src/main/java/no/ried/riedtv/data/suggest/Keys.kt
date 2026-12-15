package no.ried.riedtv.data.suggest

import java.net.URLDecoder

const val OMDB_SIGNUP = "https://www.omdbapi.com/apikey.aspx"
const val TMDB_SIGNUP = "https://www.themoviedb.org/signup"

private val KEY = Regex("[A-Za-z0-9]{1,64}")

/**
 * The phone page's form body (`omdb=…&tmdb=…`, url-encoded). Returns (omdb, tmdb); null = not given / invalid
 * (keys are plain letters and digits, so anything else is a paste mistake or junk and is ignored).
 */
fun parseKeyForm(body: String): Pair<String?, String?> {
    if (body.length > 4096) return null to null
    val fields = body.split('&').mapNotNull { kv ->
        val (k, v) = kv.split('=', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
        k to runCatching { URLDecoder.decode(v, "UTF-8").trim() }.getOrNull()
    }.toMap()
    fun key(name: String) = fields[name]?.takeIf { KEY.matches(it) }
    return key("omdb") to key("tmdb")
}

/** The page served to the phone: where to get the keys + a form posting back to the one-time [token] path. */
fun keysPage(token: String, omdbSet: Boolean, tmdbSet: Boolean, saved: Boolean = false): String {
    fun state(set: Boolean) = if (set) "<span class=ok>saved on the TV ✓</span>" else "<span class=no>not set</span>"
    return """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>RIEDTV · Suggestion keys</title>
<style>body{font-family:system-ui,sans-serif;background:#05090c;color:#eaf2f5;margin:0;padding:20px;max-width:560px}
h1{font-size:22px;letter-spacing:2px}a{color:#3ddc97}ol{padding-left:20px;line-height:1.6}
label{display:block;margin:18px 0 6px;font-weight:600}input{width:100%;box-sizing:border-box;padding:12px;font-size:16px;
border-radius:10px;border:1px solid #2a3640;background:#0e161c;color:#eaf2f5}button{margin-top:22px;width:100%;padding:14px;
font-size:17px;font-weight:700;border:0;border-radius:12px;background:#3ddc97;color:#05090c}.ok{color:#3ddc97}.no{color:#8a98a0}
.done{background:#123d33;padding:12px;border-radius:10px}</style></head><body>
<h1>SUGGESTION KEYS</h1>
${if (saved) "<p class=done>Sent to the TV. Check the TV screen: it tests each key.</p>" else ""}
<ol><li>OMDb (IMDb + Rotten Tomatoes scores): <a href="$OMDB_SIGNUP">get a free key</a>. Choose FREE; the key arrives by email, click its activation link.</li>
<li>TMDB (when films reach streaming): <a href="$TMDB_SIGNUP">sign up</a>, then Settings → API → Create → Developer, and copy the <b>API Key</b> (32 characters).</li></ol>
<form method="post" action="/$token">
<label for=omdb>OMDb key · ${state(omdbSet)}</label><input id=omdb name=omdb autocomplete=off autocapitalize=off spellcheck=false placeholder="leave empty to keep">
<label for=tmdb>TMDB API key · ${state(tmdbSet)}</label><input id=tmdb name=tmdb autocomplete=off autocapitalize=off spellcheck=false placeholder="leave empty to keep">
<button type=submit>Save on the TV</button></form></body></html>"""
}

/** One cheap call per key to check it works (the TV shows ✓ / ✗). */
fun omdbCheckUrl(key: String) = "https://www.omdbapi.com/?apikey=$key&i=tt0111161"
fun tmdbCheckUrl(key: String) = "https://api.themoviedb.org/3/configuration?api_key=$key"

/** OMDb answers "daily limit reached" with HTTP 401 too ({"Error":"Request limit reached!"}): not a wrong key. */
fun omdbLimitReached(code: Int, body: String?): Boolean = code == 401 && body?.contains("limit", ignoreCase = true) == true

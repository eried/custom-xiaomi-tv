package no.ried.riedtv.data.stremio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class LinkCode(val code: String, val link: String, val qrUrl: String)

sealed interface StremioResult {
    data class Items(val items: List<ContinueItem>) : StremioResult
    data object NoAccount : StremioResult
    data object AuthExpired : StremioResult
    data object Network : StremioResult
}

/**
 * Stremio account API. Login uses the link-code flow (works for Facebook accounts):
 * create a code → owner approves it at link.stremio.com while logged in → read returns the authKey.
 */
class StremioApi(private val client: OkHttpClient) {

    suspend fun createLink(): LinkCode? = get("https://link.stremio.com/api/v2/create?type=Create")?.let(::parseCreate)

    /** null while the owner has not approved yet (or the code expired). */
    suspend fun readLink(code: String): String? = get("https://link.stremio.com/api/v2/read?type=Read&code=$code")?.let(::parseRead)

    suspend fun library(authKey: String?): StremioResult {
        if (authKey.isNullOrBlank()) return StremioResult.NoAccount
        val body = buildJsonObject {
            put("authKey", authKey); put("collection", "libraryItem"); put("all", true); putJsonArray("ids") {}
        }.toString()
        val (code, res) = post("https://api.strem.io/api/datastoreGet", body) ?: return StremioResult.Network
        return interpret(code, res)
    }

    private suspend fun get(url: String): String? = withContext(Dispatchers.IO) {
        runCatching { client.newCall(Request.Builder().url(url).build()).execute().use { it.body?.string() } }.getOrNull()
    }

    private suspend fun post(url: String, json: String): Pair<Int, String>? = withContext(Dispatchers.IO) {
        runCatching {
            client.newCall(Request.Builder().url(url).post(json.toRequestBody("application/json".toMediaType())).build())
                .execute().use { it.code to (it.body?.string() ?: "") }
        }.getOrNull()
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        private fun result(body: String): JsonObject? =
            runCatching { json.parseToJsonElement(body).jsonObject["result"]?.jsonObject }.getOrNull()

        fun parseCreate(body: String): LinkCode? = result(body)?.let { r ->
            val code = r["code"]?.jsonPrimitive?.contentOrNull ?: return null
            LinkCode(code, r["link"]?.jsonPrimitive?.contentOrNull ?: "https://link.stremio.com/$code",
                r["qrcode"]?.jsonPrimitive?.contentOrNull ?: "")
        }

        /** HTTP status + body of datastoreGet → result. 401/403 or an auth error body means "sign in again". */
        fun interpret(code: Int, body: String): StremioResult = when {
            code == 401 || code == 403 -> StremioResult.AuthExpired
            code !in 200..499 -> StremioResult.Network
            isAuthError(body) -> StremioResult.AuthExpired
            else -> StremioResult.Items(mapLibrary(body))
        }

        fun parseRead(body: String): String? = result(body)?.get("authKey")?.jsonPrimitive?.contentOrNull

        fun isAuthError(body: String): Boolean = runCatching {
            val err = json.parseToJsonElement(body).jsonObject["error"] ?: return false
            // Whole words only ("Session does not exist", "auth key invalid"), not "authority" etc.
            Regex("""(?i)\b(session|auth|authkey|unauthori[sz]ed|login)\b""").containsMatchIn(err.toString())
        }.getOrDefault(false)
    }
}

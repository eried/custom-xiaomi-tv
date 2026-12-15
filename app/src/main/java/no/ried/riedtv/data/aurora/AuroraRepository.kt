package no.ried.riedtv.data.aurora

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.OkHttpClient
import okhttp3.Request

/** Offline (e.g. Wi-Fi not up yet after boot) retries quickly so the chip recovers on its own. */
fun nextPollMs(ui: AuroraUi, periodMs: Long): Long = if (ui == AuroraUi.Offline) 20_000L else periodMs

class AuroraRepository(
    private val client: OkHttpClient,
    private val url: String = "https://check.ried.no/",
) {
    /** Polls while collected; emits Offline on any network/parse failure and keeps polling. */
    fun observe(periodMs: Long = 120_000): Flow<AuroraUi> = flow {
        while (true) {
            val ui = fetch().toUi()
            emit(ui)
            delay(nextPollMs(ui, periodMs))
        }
    }.flowOn(Dispatchers.IO)

    private fun fetch(): AuroraStatus? = try {
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (r.isSuccessful) AuroraStatus.parse(r.body?.string().orEmpty()) else null
        }
    } catch (e: Exception) { null }
}

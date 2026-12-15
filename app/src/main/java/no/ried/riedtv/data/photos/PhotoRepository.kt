package no.ried.riedtv.data.photos

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/** User photos from a folder on the box (e.g. /sdcard/RIEDTV/backgrounds). */
class FolderSource(private val dir: File) {
    fun list(): List<Photo> = dir.listFiles().orEmpty()
        .filter { it.isFile && it.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp") }
        .sortedBy { it.name }
        .map { Photo(it.toURI().toString(), "") }
}

/**
 * Background photo list. Emits the cached list first (instant start / offline), refreshes Commons when the
 * cache is older than a day, and — if there is nothing to show yet (e.g. first boot without Wi-Fi) —
 * keeps retrying every [retryMs] until the network comes back.
 */
class PhotoRepository(
    private val cacheFile: File,
    private val folder: FolderSource,
    private val fetchCommons: () -> List<Photo>?,
    private val now: () -> Long = System::currentTimeMillis,
    private val retryMs: Long = 30_000,
) {
    private val serializer = ListSerializer(Photo.serializer())

    fun photos(sources: Set<BgSource>): Flow<List<Photo>> = flow {
        val own = if (BgSource.FOLDER in sources) folder.list() else emptyList()
        if (BgSource.COMMONS !in sources) { emit(own); return@flow }
        val cached = readCache()
        emit((own + cached).shuffled())
        val stale = !cacheFile.exists() || now() - cacheFile.lastModified() > DAY_MS
        if (!stale) return@flow
        while (true) {
            val fresh = runCatching { fetchCommons() }.getOrNull()
            if (!fresh.isNullOrEmpty()) {
                writeCache(fresh)
                if (cached.isEmpty()) emit((own + fresh).shuffled())
                return@flow
            }
            if (cached.isNotEmpty() || own.isNotEmpty()) return@flow // something is on screen; try again tomorrow
            delay(retryMs)
        }
    }.flowOn(Dispatchers.IO)

    private fun readCache(): List<Photo> = try {
        Json.decodeFromString(serializer, cacheFile.readText())
    } catch (e: Exception) { emptyList() }

    private fun writeCache(list: List<Photo>) {
        runCatching { cacheFile.writeText(Json.encodeToString(serializer, list)) }
    }

    companion object { const val DAY_MS = 24L * 60 * 60 * 1000 }
}

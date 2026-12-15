package no.ried.riedtv.data.hdmi

import android.content.Context
import android.util.Log
import dadb.AdbKeyPair
import dadb.Dadb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Runs shell commands on this box through its own network debugging (127.0.0.1:5555), for the few things only the
 * shell may do (HDMI input switching). The first time, the TV asks "Allow debugging?" for RIEDTV's key; tick
 * "Always allow". The key stays in RIEDTV's private files.
 */
class AdbShell(context: Context) {
    private val dir = context.filesDir
    private val lock = Mutex()
    private var conn: Dadb? = null

    private fun keys(): AdbKeyPair {
        val priv = File(dir, "adbkey"); val pub = File(dir, "adbkey.pub")
        if (!priv.exists() || !pub.exists()) AdbKeyPair.generate(priv, pub)
        return AdbKeyPair.read(priv, pub)
    }

    /** Output of [command], or null when the box's debugging isn't reachable or wasn't allowed. */
    suspend fun run(command: String): String? = withContext(Dispatchers.IO) {
        lock.withLock {
            repeat(2) { attempt ->
                try {
                    val c = conn ?: Dadb.create("127.0.0.1", 5555, keys()).also { conn = it }
                    return@withContext c.shell(command).allOutput
                } catch (e: Exception) {
                    Log.w(TAG, "shell failed (attempt ${attempt + 1}): ${e.javaClass.simpleName}")
                    runCatching { conn?.close() }; conn = null
                }
            }
            null
        }
    }

    private companion object { const val TAG = "RiedShell" }
}

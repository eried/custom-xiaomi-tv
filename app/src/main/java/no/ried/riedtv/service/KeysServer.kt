package no.ried.riedtv.service

import no.ried.riedtv.data.suggest.keysPage
import no.ried.riedtv.data.suggest.parseKeyForm
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom

/**
 * Tiny LAN web page for pasting the suggestion keys from a phone. Runs only while Settings → Suggestion keys is open;
 * answers only on a random one-time path (`/<token>`), everything else is 404. Bodies over 4 KB are refused.
 * Each connection gets its own thread and at most [DEADLINE_MS] in all (a few at once), so a slow or silent client on
 * the network can't block the phone's request.
 */
class KeysServer(
    private val port: Int = 8765,
    private val status: () -> Pair<Boolean, Boolean>,
    private val onKeys: (omdb: String?, tmdb: String?) -> Unit,
) {
    @Volatile private var socket: ServerSocket? = null
    var token: String = ""; private set

    /** Starts listening; returns the token. Safe to call again (restarts with a new token). */
    fun start(bindIp: String? = null): String {
        stop()
        token = randomToken()
        // Only on the address shown in the QR code (the Wi-Fi), when known.
        val s = ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(bindIp?.let(InetAddress::getByName), port)) }
        socket = s
        val slots = java.util.concurrent.Semaphore(MAX_CLIENTS)
        Thread({
            while (!s.isClosed) {
                val c = runCatching { s.accept() }.getOrNull() ?: break
                if (!slots.tryAcquire()) { runCatching { c.close() }; continue } // too many at once: drop this one
                Thread({
                    val deadline = Thread({ runCatching { Thread.sleep(DEADLINE_MS); c.close() } }).apply { isDaemon = true; start() }
                    try { runCatching { c.use { handle(it) } } } finally { deadline.interrupt(); slots.release() }
                }, "riedtv-keys-client").apply { isDaemon = true }.start()
            }
        }, "riedtv-keys").apply { isDaemon = true }.start()
        return token
    }

    fun stop() { runCatching { socket?.close() }; socket = null }

    private fun handle(c: Socket) {
        c.soTimeout = 5000
        val input = BufferedInputStream(c.getInputStream())
        val head = readHead(input) ?: return respond(c, 400, "")
        val requestLine = head.lineSequence().firstOrNull().orEmpty().split(' ')
        val method = requestLine.getOrNull(0); val path = requestLine.getOrNull(1)
        if (path != "/$token") return respond(c, 404, "")
        when (method) {
            "GET" -> { val (o, t) = status(); respond(c, 200, keysPage(token, o, t)) }
            "POST" -> {
                val len = Regex("(?im)^content-length:\\s*(\\d+)").find(head)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                if (len > 4096) return respond(c, 413, "")
                val body = ByteArray(len); var read = 0
                while (read < len) { val n = input.read(body, read, len - read); if (n < 0) break; read += n }
                val (omdb, tmdb) = parseKeyForm(String(body, 0, read, Charsets.UTF_8))
                if (omdb != null || tmdb != null) onKeys(omdb, tmdb)
                val (o, t) = status()
                respond(c, 200, keysPage(token, o || omdb != null, t || tmdb != null, saved = omdb != null || tmdb != null))
            }
            else -> respond(c, 405, "")
        }
    }

    /** Headers up to the blank line (max 8 KB). */
    private fun readHead(input: BufferedInputStream): String? {
        val out = ByteArrayOutputStream(); var last4 = 0
        while (out.size() < 8192) {
            val b = input.read(); if (b < 0) return null
            out.write(b); last4 = (last4 shl 8) or b
            if (last4 == 0x0D0A0D0A) return out.toString(Charsets.ISO_8859_1.name())
        }
        return null
    }

    private fun respond(c: Socket, code: Int, html: String) {
        val bytes = html.toByteArray(Charsets.UTF_8)
        val reason = mapOf(200 to "OK", 400 to "Bad Request", 404 to "Not Found", 405 to "Method Not Allowed", 413 to "Too Large")[code] ?: ""
        c.getOutputStream().apply {
            write(("HTTP/1.1 $code $reason\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\n" +
                "Cache-Control: no-store\r\nConnection: close\r\n\r\n").toByteArray(Charsets.ISO_8859_1))
            write(bytes); flush()
        }
    }

    private companion object { const val MAX_CLIENTS = 4; const val DEADLINE_MS = 10_000L }

    private fun randomToken(): String {
        val chars = "abcdefghijkmnpqrstuvwxyz23456789"
        val r = SecureRandom()
        return (1..16).map { chars[r.nextInt(chars.length)] }.joinToString("")
    }
}

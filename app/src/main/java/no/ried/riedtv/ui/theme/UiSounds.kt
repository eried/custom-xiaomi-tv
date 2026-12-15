package no.ried.riedtv.ui.theme

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * Subtle, relaxing UI sounds generated at runtime (soft sine blips with a smooth attack and decay — no clicks,
 * no sound assets): a quiet tick when the cursor moves, a rising two-note chime on OK, a falling one on Back.
 */
class UiSounds(context: Context) {
    enum class Kind { MOVE, SELECT, BACK, SPIN, SPIN_ONE }

    @Volatile var enabled = true
    private val pool = SoundPool.Builder().setMaxStreams(4)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private val ids = java.util.concurrent.ConcurrentHashMap<Kind, Int>()
    private var lastMove = 0L

    // Loaded off the main thread: synthesising (first run only; later the cached files are used) takes a moment.
    init { Thread({ loadAll(context) }, "ui-sounds").apply { isDaemon = true }.start() }

    private fun loadAll(context: Context) {
        val dir = File(context.cacheDir, "ui-sounds").apply { mkdirs() }
        // [pcm] runs only when the sound isn't cached yet.
        fun loadPcm(kind: Kind, name: String = "pebble", pcm: () -> ShortArray) {
            val f = File(dir, "$name-${kind.name.lowercase()}.wav") // new names: old cached sounds are not reused
            if (!f.exists()) writeWav(f, pcm())
            ids[kind] = pool.load(f.path, 1)
        }
        fun load(kind: Kind, notes: List<Pair<Double, Double>>, ms: Int, gain: Double) = loadPcm(kind) { synth(notes, ms, gain, decayPerSec = 10.0, harmonic = 0.1) }
        // "Pebble" (chosen in the sound lab): a small stone tapped on stone — triangle tone + a little noise,
        // low-passed at 2 kHz. Move 640 Hz; OK 480 Hz; Back 360 Hz (OK/Back deliberately quieter than move).
        loadPcm(Kind.MOVE) { pebble(640.0, noise = 0.25, decaySec = 0.010, ms = 50) }
        loadPcm(Kind.SELECT) { pebble(480.0, noise = 0.20, decaySec = 0.030, ms = 120) }
        loadPcm(Kind.BACK) { pebble(360.0, noise = 0.20, decaySec = 0.030, ms = 120) }
        // Movie Roulette: "Major-7th bloom" (chosen in the third sound page) — a soft chord that materialises note by
        // note as the cards spin and land. SPIN = all three, SPIN_ONE = one card.
        loadPcm(Kind.SPIN, name = "maj7bloom1") { toPcm(maj7Bloom(full = true)) }
        loadPcm(Kind.SPIN_ONE, name = "maj7bloom1") { toPcm(maj7Bloom(full = false)) }
    }

    /** [pan] −1 = left … 0 = centre … 1 = right (the side of the card being changed). */
    fun play(kind: Kind, pan: Float = 0f) {
        if (!enabled) return
        val id = ids[kind] ?: return
        if (kind == Kind.MOVE) { // holding an arrow repeats fast: don't machine-gun the tick
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastMove < 70) return
            lastMove = now
        }
        // Blips quiet (OK/Back below move); the roulette spin clearly audible, all three a bit louder than one.
        val v = when (kind) { Kind.MOVE -> 0.14f; Kind.SELECT -> 0.08f; Kind.BACK -> 0.08f; Kind.SPIN -> 0.24f; Kind.SPIN_ONE -> 0.17f }
        val l = v * (if (pan > 0) 1f - 0.75f * pan else 1f)
        val r = v * (if (pan < 0) 1f + 0.75f * pan else 1f)
        pool.play(id, l, r, 1, 0, 1f)
    }

    companion object {
        private const val RATE = 44_100
        /** Movie Roulette's timing, shared by the spin animation and its sound: one card spins this long … */
        const val ROULETTE_SPIN_S = 1.9
        /** … and with all three, each next card lands this much later. */
        const val ROULETTE_STAGGER_S = 0.28

        /** Seeded PRNG (mulberry32), identical to the proposals page's prng(), so a sound is the same everywhere. */
        internal class Mulberry32(seed: Int) {
            private var s = seed
            fun next(): Double {
                s += 0x6D2B79F5
                var t = s
                t = (t xor (t ushr 15)) * (t or 1)
                t = t xor (t + (t xor (t ushr 7)) * (t or 61))
                return ((t xor (t ushr 14)).toLong() and 0xFFFFFFFFL).toDouble() / 4294967296.0
            }
        }

        // ---- "Major-7th bloom" (chosen in the third sound page; the page's genMaj7Bloom, line for line) ----

        /** sin² fade-in over [aN] samples and sin² fade-out over the last [rN] of [total]. */
        private fun fadeEnv(n: Int, total: Int, aN: Int, rN: Int): Double {
            var a = 1.0
            if (n < aN) { val x = sin(0.5 * PI * n / aN); a = x * x }
            val r = total - n
            if (r < rN) { val x = sin(0.5 * PI * r / rN); a *= x * x }
            return a
        }

        /** A held tone from [start] to [end] that fades in and out; partials (ratio, gain) a few thousandths apart shimmer. */
        private fun addPad(buf: DoubleArray, start: Double, end: Double, freq: Double, amp: Double, fadeIn: Double, fadeOut: Double,
                           partials: List<Pair<Double, Double>>) {
            val i0 = maxOf(0, Math.round(start * RATE).toInt())
            val n = minOf(buf.size, Math.round(end * RATE).toInt()) - i0
            val aN = maxOf(1, Math.round(fadeIn * RATE).toInt()); val rN = maxOf(1, Math.round(fadeOut * RATE).toInt())
            for ((ratio, gain) in partials) {
                val w = 2 * PI * freq * ratio / RATE
                for (k in 0 until n) buf[i0 + k] += amp * gain * fadeEnv(k, n, aN, rN) * sin(w * k)
            }
        }

        /** One-pole low-pass, in place. */
        private fun lowpass(buf: DoubleArray, cutoff: Double) {
            val a = 1 - exp(-2 * PI * cutoff / RATE)
            var y = 0.0
            for (i in buf.indices) { y += a * (buf[i] - y); buf[i] = y }
        }

        /** Feedback delay-line echo, in place. */
        private fun echo(buf: DoubleArray, delay: Double, feedback: Double, mix: Double) {
            val d = Math.round(delay * RATE).toInt(); val line = DoubleArray(d)
            var p = 0
            for (i in buf.indices) {
                val out = line[p]; val x = buf[i]
                line[p] = x + out * feedback
                buf[i] = x + out * mix
                p = (p + 1) % d
            }
        }

        /** Fade the last 10 ms, then scale so the loudest sample is exactly 1. */
        private fun normalize(buf: DoubleArray): DoubleArray {
            val fade = minOf(buf.size, Math.round(0.01 * RATE).toInt())
            for (i in 0 until fade) buf[buf.size - 1 - i] *= i.toDouble() / fade
            val m = buf.maxOf { kotlin.math.abs(it) }
            if (m > 0) for (i in buf.indices) buf[i] /= m
            return buf
        }

        /** Peak-normalized samples → 16-bit PCM at 95 % of full scale. */
        internal fun toPcm(buf: DoubleArray): ShortArray = ShortArray(buf.size) { (buf[it] * 0.95 * Short.MAX_VALUE).toInt().toShort() }

        /**
         * "Major-7th bloom": C, E, G, B (and a faint E above) materialise one after another from the bottom up, each a
         * shimmering chorus of slightly detuned sines, softened (low-pass 2.2 kHz) with a gentle echo; the top notes
         * appear as the cards land. [full] = all three cards.
         */
        internal fun maj7Bloom(full: Boolean): DoubleArray {
            val end = if (full) 4.0 else 3.4 // ~1.5 s past the last landing (1.9 s spin; +2 × 0.28 s with all three)
            val chorus = listOf(1.0 to 1.0, 1.0028 to 0.6, 0.9978 to 0.5, 2.0015 to 0.05)
            val buf = DoubleArray(Math.ceil(end * RATE).toInt())
            // (frequency, start s, fade-in s, amplitude)
            val notes = if (full) listOf(doubleArrayOf(262.0, 0.0, 1.6, 0.26), doubleArrayOf(330.0, 0.5, 1.4, 0.2), doubleArrayOf(392.0, 1.4, 0.6, 0.18),
                    doubleArrayOf(494.0, 1.68, 0.6, 0.15), doubleArrayOf(659.0, 1.96, 0.6, 0.07))
                else listOf(doubleArrayOf(262.0, 0.0, 1.4, 0.26), doubleArrayOf(330.0, 0.4, 1.2, 0.2), doubleArrayOf(392.0, 0.9, 1.0, 0.18),
                    doubleArrayOf(494.0, 1.4, 0.6, 0.15))
            for ((f, start, fadeIn, amp) in notes) addPad(buf, start, end, f, amp, fadeIn, 1.3, chorus)
            lowpass(buf, 2200.0)
            echo(buf, 0.161, 0.38, 0.3)
            return normalize(buf)
        }

        /** One glass note: partials (ratio, gain, decay multiplier), sin² swell over [attack] s, then exp decay. */
        private fun addNote(buf: DoubleArray, start: Double, freq: Double, amp: Double, attack: Double, decay: Double,
                            partials: List<Triple<Double, Double, Double>>) {
            val i0 = maxOf(0, Math.round(start * RATE).toInt())
            val aN = maxOf(1, Math.round(attack * RATE).toInt())
            for ((ratio, gain, dMul) in partials) {
                val f = freq * ratio
                if (f > RATE * 0.45) continue
                val w = 2 * PI * f / RATE
                val k = exp(-decay * dMul / RATE)
                var env = 1.0
                var n = 0
                while (i0 + n < buf.size) {
                    val a = if (n < aN) { val x = sin(0.5 * PI * n / aN); x * x } else { env *= k; env }
                    if (n >= aN && a < 1e-4) break
                    buf[i0 + n] += amp * gain * a * sin(w * n)
                    n++
                }
            }
        }

        /**
         * "Glass glows, slower" (chosen in the second proposals page, the page's genGlassGlow stretched): a few
         * glass tones swell in slowly at random moments while the cards spin (a 1.0007 partial beats against the
         * fundamental: a slow shimmer), then a soft C + G glow as the last card lands. [full] = all three cards.
         */
        internal fun glassGlow(full: Boolean): ShortArray {
            val rnd = Mulberry32(if (full) 1201 else 1202)
            val pitches = doubleArrayOf(330.0, 392.0, 494.0, 587.0, 659.0, 784.0) // an octave under the page's (less shrill)
            val glow = listOf(Triple(1.0, 1.0, 1.0), Triple(1.0007, 0.6, 1.1), Triple(2.0, 0.04, 1.6), Triple(3.0, 0.012, 2.2))
            val land = ROULETTE_SPIN_S + if (full) 2 * ROULETTE_STAGGER_S else 0.0 // the last card lands
            val buf = DoubleArray(Math.round((land + (if (full) 1.54 else 1.5)) * RATE).toInt())
            val count = if (full) 6 else 4
            val span = land - 0.45
            for (i in 0 until count) {
                val t = (i + rnd.next() * 0.7) / count * span
                val f = pitches[(rnd.next() * pitches.size).toInt()]
                // Slower than the page: about twice the swell, ~60 % of the decay rate.
                addNote(buf, t, f, 0.22 + rnd.next() * 0.12, 0.25 + rnd.next() * 0.3, (2.6 + rnd.next()) * 0.6, glow)
            }
            addNote(buf, land - 0.1, 523.0, 0.3, 0.12, 2.4 * 0.6, glow)
            addNote(buf, land - 0.1, 784.0, 0.16, 0.16, 2.8 * 0.6, glow)
            // Fade the last 10 ms, scale the loudest sample to 0.95 of full scale.
            val fade = minOf(buf.size, (0.01 * RATE).toInt())
            for (i in 0 until fade) buf[buf.size - 1 - i] *= i.toDouble() / fade
            val peak = buf.maxOf { kotlin.math.abs(it) }.takeIf { it > 0 } ?: 1.0
            return ShortArray(buf.size) { i -> (buf[i] / peak * 0.95 * Short.MAX_VALUE).toInt().toShort() }
        }

        /** Each note: (frequency Hz, start offset s). Soft 6 ms attack, exponential decay, a touch of 2nd harmonic. */
        internal fun synth(notes: List<Pair<Double, Double>>, ms: Int, gain: Double, decayPerSec: Double = 28.0, harmonic: Double = 0.12): ShortArray {
            val n = RATE * ms / 1000
            val out = DoubleArray(n)
            for ((freq, start) in notes) {
                val s0 = (start * RATE).toInt()
                for (i in s0 until n) {
                    val t = (i - s0).toDouble() / RATE
                    val attack = min(1.0, t / 0.006)
                    val decay = exp(-t * decayPerSec)
                    out[i] += attack * decay * (sin(2 * PI * freq * t) + harmonic * sin(4 * PI * freq * t))
                }
            }
            // Overlapping notes can sum past full scale: scale the whole sound down instead of clipping (distortion).
            val peak = out.maxOf { kotlin.math.abs(it) }
            if (peak > 1.0) for (i in out.indices) out[i] /= peak
            val fadeOut = (RATE * 0.008).toInt() // last 8 ms to silence → no click at the end
            return ShortArray(n) { i ->
                val tail = if (i > n - fadeOut) (n - i).toDouble() / fadeOut else 1.0
                (out[i].coerceIn(-1.0, 1.0) * gain * tail * Short.MAX_VALUE).toInt().toShort()
            }
        }

        /** Muffled click: 50 ms of noise, 1 ms attack, ~12 ms decay, one-pole low-pass at 1.8 kHz. Seeded → same every time. */
        internal fun feltClick(): ShortArray {
            val n = RATE * 50 / 1000
            val rnd = java.util.Random(7)
            val a = 1.0 - exp(-2 * PI * 1800.0 / RATE)
            var y = 0.0
            val fadeOut = (RATE * 0.008).toInt()
            return ShortArray(n) { i ->
                val t = i.toDouble() / RATE
                val env = min(1.0, t / 0.001) * exp(-t / 0.012)
                y += a * ((rnd.nextDouble() * 2 - 1) - y)
                val tail = if (i > n - fadeOut) (n - i).toDouble() / fadeOut else 1.0
                (y * env * 0.5 * tail * Short.MAX_VALUE).toInt().toShort()
            }
        }

        /** Pebble tap: triangle at [freq] + [noise] white noise, 1 ms attack, exponential decay, one-pole low-pass 2 kHz. */
        internal fun pebble(freq: Double, noise: Double, decaySec: Double, ms: Int): ShortArray {
            val n = RATE * ms / 1000
            val rnd = java.util.Random(11)
            val a = 1.0 - exp(-2 * PI * 2000.0 / RATE)
            var y = 0.0
            val fadeOut = (RATE * 0.008).toInt()
            return ShortArray(n) { i ->
                val t = i.toDouble() / RATE
                val phase = (t * freq) % 1.0
                val tri = 4 * kotlin.math.abs(phase - 0.5) - 1
                val env = min(1.0, t / 0.001) * exp(-t / decaySec)
                y += a * ((tri + noise * (rnd.nextDouble() * 2 - 1)) - y)
                val tail = if (i > n - fadeOut) (n - i).toDouble() / fadeOut else 1.0
                (y * env * 0.6 * tail * Short.MAX_VALUE).toInt().toShort()
            }
        }

        private fun writeWav(f: File, pcm: ShortArray) {
            val data = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN).apply { pcm.forEach { putShort(it) } }.array()
            val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray()); putInt(36 + data.size); put("WAVE".toByteArray())
                put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(1); putInt(RATE); putInt(RATE * 2); putShort(2); putShort(16)
                put("data".toByteArray()); putInt(data.size)
            }.array()
            // Written aside, then renamed: a write cut short never leaves a truncated (silent) sound that's reused forever.
            val tmp = File(f.path + ".tmp")
            FileOutputStream(tmp).use { it.write(h); it.write(data) }
            if (!tmp.renameTo(f)) tmp.delete()
        }
    }
}

/** Maps a remote key-down to a UI sound (MOVE for arrows, SELECT for OK, BACK for Back), or null. */
fun soundFor(keyCode: Int, repeatCount: Int): UiSounds.Kind? = when (keyCode) {
    android.view.KeyEvent.KEYCODE_DPAD_UP, android.view.KeyEvent.KEYCODE_DPAD_DOWN,
    android.view.KeyEvent.KEYCODE_DPAD_LEFT, android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> UiSounds.Kind.MOVE
    android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER -> if (repeatCount == 0) UiSounds.Kind.SELECT else null
    android.view.KeyEvent.KEYCODE_BACK -> if (repeatCount == 0) UiSounds.Kind.BACK else null
    else -> null
}

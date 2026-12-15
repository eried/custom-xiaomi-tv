package no.ried.riedtv.ui.home

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

/**
 * The D-pad's one-position buffer: right after a move from A to B, the opposite key takes you back to A, whatever
 * lies geometrically in that direction (Down then Up from the Aurora chip lands on the Aurora chip again). Any other
 * move is Android's normal geometric search: the nearest element in line in that direction.
 *
 * [key] is called for each D-pad press before focus moves; [focused] whenever focus lands on an element.
 */
class NavBuffer<T : Any> {
    enum class Dir {
        Up, Down, Left, Right;
        val opposite: Dir get() = when (this) { Up -> Down; Down -> Up; Left -> Right; Right -> Left }
    }

    private var current: T? = null
    private var from: T? = null       // where the last move started …
    private var lastDir: Dir? = null  // … and its direction
    private var pending: Dir? = null  // a key whose landing hasn't been reported yet
    private var pendingFrom: T? = null

    /** A D-pad press. Returns where to go when it undoes the previous move; null = move normally. */
    fun key(d: Dir): T? {
        if (pending != null) { from = null; lastDir = null } // the previous key moved nothing: no way back
        val back = from.takeIf { lastDir == d.opposite }
        pending = d; pendingFrom = current
        return back
    }

    /** Focus landed on [t]: by the pending key (remember the way back), or by something else (forget it). */
    fun focused(t: T) {
        val p = pending; val start = pendingFrom
        if (p != null && start != null && start != t) { from = start; lastDir = p } else { from = null; lastDir = null }
        pending = null; pendingFrom = null; current = t
    }

    /** Forget the way back (an overlay opened, the screen changed). */
    fun reset() { from = null; lastDir = null; pending = null; pendingFrom = null }
}

/** An element's bounds on screen (px, root coordinates). */
data class NavRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val cx: Float get() = (left + right) / 2
    val cy: Float get() = (top + bottom) / 2
}

/** Half-angles (degrees) the search cone widens through: first a near-straight line, then ever wider. */
val CONE_STEPS = listOf(1f, 10f, 20f, 30f, 45f, 60f, 75f)

/**
 * Home's D-pad search. A ray goes out from the centre of [from] in direction [dir]; it widens into a cone (two lines,
 * [steps] degrees either side) step by step. At the first step that touches anything, the nearest element touched
 * wins. Only elements lying beyond [from] in that direction count ([tolerance] px for focus scaling). Null = nothing
 * (Right then opens quick settings).
 */
fun <T> coneSearch(from: NavRect, dir: NavBuffer.Dir, candidates: List<Pair<T, NavRect>>,
                   steps: List<Float> = CONE_STEPS, tolerance: Float = 16f): T? {
    val (dx, dy) = when (dir) {
        NavBuffer.Dir.Up -> 0f to -1f; NavBuffer.Dir.Down -> 0f to 1f
        NavBuffer.Dir.Left -> -1f to 0f; NavBuffer.Dir.Right -> 1f to 0f
    }
    val ahead = candidates.filter { (_, c) ->
        when (dir) {
            NavBuffer.Dir.Up -> c.bottom <= from.top + tolerance
            NavBuffer.Dir.Down -> c.top >= from.bottom - tolerance
            NavBuffer.Dir.Left -> c.right <= from.left + tolerance
            NavBuffer.Dir.Right -> c.left >= from.right - tolerance
        }
    }
    // Step 1 — straight rays: parallel lines across the whole button (centre, halfway, both edges, and everything in
    // between), straight in [dir]. Of everything they touch, the nearest wins.
    val vertical = dir == NavBuffer.Dir.Up || dir == NavBuffer.Dir.Down
    val straight = ahead.filter { (_, c) ->
        if (vertical) c.right > from.left && c.left < from.right else c.bottom > from.top && c.top < from.bottom
    }
    straight.minByOrNull { (_, c) ->
        when (dir) {
            NavBuffer.Dir.Up -> from.top - c.bottom; NavBuffer.Dir.Down -> c.top - from.bottom
            NavBuffer.Dir.Left -> from.left - c.right; NavBuffer.Dir.Right -> c.left - from.right
        }
    }?.let { return it.first }
    // Step 2 — nothing straight ahead: rays from the centre open into a wider and wider angle.
    for (deg in steps) {
        val best = ahead.mapNotNull { (t, c) -> coneHit(from.cx, from.cy, dx, dy, deg, c)?.let { t to it } }.minByOrNull { it.second }
        if (best != null) return best.first
    }
    return null
}

/** Distance from the apex to the nearest point of [c] inside the cone (axis [dx],[dy], half-angle [deg]); null = no touch. */
internal fun coneHit(ax: Float, ay: Float, dx: Float, dy: Float, deg: Float, c: NavRect): Float? {
    val cosMax = kotlin.math.cos(Math.toRadians(deg.toDouble())).toFloat()
    val pts = ArrayList<Pair<Float, Float>>(16)
    // The nearest point of the cone ∩ rectangle is one of: the rectangle's closest point, a corner, the closest point
    // of an edge, or where a cone line (or the axis) enters the rectangle.
    pts += ax.coerceIn(c.left, c.right) to ay.coerceIn(c.top, c.bottom)
    val corners = listOf(c.left to c.top, c.right to c.top, c.right to c.bottom, c.left to c.bottom)
    pts += corners
    for (i in 0..3) {
        val (x1, y1) = corners[i]; val (x2, y2) = corners[(i + 1) % 4]
        val ex = x2 - x1; val ey = y2 - y1; val len2 = ex * ex + ey * ey
        val s = if (len2 == 0f) 0f else (((ax - x1) * ex + (ay - y1) * ey) / len2).coerceIn(0f, 1f)
        pts += (x1 + s * ex) to (y1 + s * ey)
    }
    val rad = Math.toRadians(deg.toDouble())
    for (a in listOf(rad, -rad, 0.0)) {
        val ux = (dx * kotlin.math.cos(a) - dy * kotlin.math.sin(a)).toFloat()
        val uy = (dx * kotlin.math.sin(a) + dy * kotlin.math.cos(a)).toFloat()
        rayEntry(ax, ay, ux, uy, c)?.let { s -> pts += (ax + s * ux) to (ay + s * uy) }
    }
    var best: Float? = null
    for ((px, py) in pts) {
        val vx = px - ax; val vy = py - ay
        val len = kotlin.math.sqrt(vx * vx + vy * vy)
        val inside = len < 1e-3f || (vx * dx + vy * dy) / len >= cosMax - 1e-4f
        if (inside && (best == null || len < best)) best = len
    }
    return best
}

/** Where the ray (ox,oy)+s·(ux,uy), s ≥ 0, enters [c]; null if it misses. */
private fun rayEntry(ox: Float, oy: Float, ux: Float, uy: Float, c: NavRect): Float? {
    var tMin = 0f; var tMax = Float.MAX_VALUE
    for ((o, u, lo, hi) in listOf(listOf(ox, ux, c.left, c.right), listOf(oy, uy, c.top, c.bottom))) {
        if (kotlin.math.abs(u) < 1e-6f) { if (o < lo || o > hi) return null }
        else {
            var t1 = (lo - o) / u; var t2 = (hi - o) / u
            if (t1 > t2) { val t = t1; t1 = t2; t2 = t }
            tMin = maxOf(tMin, t1); tMax = minOf(tMax, t2)
            if (tMin > tMax) return null
        }
    }
    return tMin
}

/**
 * Right with nothing further right opens quick settings — but only on a fresh press: holding Right walks to the last
 * app and stops there (like Google TV / Fire TV), so Settings never pops up just because the key was held too long.
 */
fun edgeOpensSettings(dir: NavBuffer.Dir, repeatCount: Int): Boolean = dir == NavBuffer.Dir.Right && repeatCount == 0

/** Left with nothing further left opens the quick panel (TV inputs, running apps), again only on a fresh press. */
fun edgeOpensQuick(dir: NavBuffer.Dir, repeatCount: Int): Boolean = dir == NavBuffer.Dir.Left && repeatCount == 0

/** Up past the top or Down past the bottom shows the remote-key badges on the app tiles for a moment. */
fun edgeShowsBadges(dir: NavBuffer.Dir): Boolean = dir == NavBuffer.Dir.Up || dir == NavBuffer.Dir.Down

/**
 * HOME's whole D-pad routine: (1) the opposite of the last move goes back (buffer); (2) otherwise [coneSearch] over
 * every home element; (3) nothing found: a fresh Right press opens quick settings ([onRightEdge]), a fresh Left
 * press the quick panel ([onLeftEdge]), else stay put.
 */
fun Modifier.homeNav(memory: () -> FocusMemory, enabled: () -> Boolean, onRightEdge: () -> Unit, onLeftEdge: () -> Unit = {}, onVerticalEdge: () -> Unit = {}): Modifier = onPreviewKeyEvent { e ->
    if (e.type != KeyEventType.KeyDown || !enabled()) return@onPreviewKeyEvent false
    val d = when (e.key) {
        Key.DirectionUp -> NavBuffer.Dir.Up
        Key.DirectionDown -> NavBuffer.Dir.Down
        Key.DirectionLeft -> NavBuffer.Dir.Left
        Key.DirectionRight -> NavBuffer.Dir.Right
        else -> return@onPreviewKeyEvent false
    }
    val m = memory()
    m.buffer.key(d)?.let { back -> if (runCatching { back.requestFocus() }.isSuccess) return@onPreviewKeyEvent true }
    val current = m.last
    // The focused element may have just left the screen (Resume crossfading): search from where it was.
    val from = current?.let { m.bounds[it] } ?: m.lastRect ?: return@onPreviewKeyEvent false // nothing known yet: Android's own search
    val target = coneSearch(from, d, m.bounds.entries.filter { it.key != current }.map { it.key to it.value })
    when {
        target != null -> runCatching { target.requestFocus() }
        edgeOpensSettings(d, e.nativeKeyEvent.repeatCount) -> onRightEdge()
        edgeOpensQuick(d, e.nativeKeyEvent.repeatCount) -> onLeftEdge()
        edgeShowsBadges(d) -> onVerticalEdge()
    }
    true
}

/** Applies [memory]'s buffer to D-pad presses under this element (put it on the screen's root). */
fun Modifier.navBuffer(memory: () -> FocusMemory): Modifier = onPreviewKeyEvent { e ->
    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
    val d = when (e.key) {
        Key.DirectionUp -> NavBuffer.Dir.Up
        Key.DirectionDown -> NavBuffer.Dir.Down
        Key.DirectionLeft -> NavBuffer.Dir.Left
        Key.DirectionRight -> NavBuffer.Dir.Right
        else -> return@onPreviewKeyEvent false
    }
    val back = memory().buffer.key(d) ?: return@onPreviewKeyEvent false
    // The way back may be gone (that element left the screen): then it's a normal move.
    runCatching { back.requestFocus() }.isSuccess
}

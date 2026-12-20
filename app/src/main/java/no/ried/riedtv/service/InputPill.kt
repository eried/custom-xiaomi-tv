package no.ried.riedtv.service

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The TV-input pill at the top of the screen, over any app (needs the accessibility service's context).
 * One pill whose words change in place: "Switching to X" with a spinner → "No answer · retrying" (amber) →
 * it just fades when the TV moved, or says "Couldn't switch to X" and fades. Main thread only.
 */
object InputPill {
    private const val TEAL = 0xFF3FD6D0.toInt()
    private const val AMBER = 0xFFFFB347.toInt()

    private var root: LinearLayout? = null
    private var wm: WindowManager? = null
    private var icon: View? = null
    private var label: TextView? = null
    private val main = Handler(Looper.getMainLooper())

    fun switching(ctx: Context, name: String) = show(ctx, Icon.SPIN, TEAL, "Switching to $name", hideAfter = 10_000)
    fun retrying(ctx: Context) = show(ctx, Icon.SPIN, AMBER, "No answer · retrying", hideAfter = 10_000)
    fun failed(ctx: Context, name: String) = show(ctx, Icon.WARN, AMBER, "Couldn't switch to $name", hideAfter = 3_000)
    /** Plain words, no icon (e.g. "Sleeping in 5 mins"); call again to change them. */
    fun note(ctx: Context, text: String) = show(ctx, Icon.NONE, TEAL, text, hideAfter = 60_000)

    /** The switch worked: the window goes, and the system fades it out. */
    fun done() = dismiss()

    fun dismiss() {
        main.removeCallbacksAndMessages(null)
        (icon as? Spinner)?.stop()
        root?.let { v -> runCatching { wm?.removeView(v) } }
        root = null; icon = null; label = null
    }

    /** Called off with a button press: gone on the next frame, no fade. */
    fun vanish() {
        val v = root ?: return
        val w = wm
        main.removeCallbacksAndMessages(null)
        (icon as? Spinner)?.stop()
        root = null; icon = null; label = null
        // Hide the window first; removing it right away would still play the fade it was added with
        val lp = v.layoutParams as WindowManager.LayoutParams
        lp.alpha = 0f; lp.windowAnimations = 0
        runCatching { w?.updateViewLayout(v, lp) }
        // The view's own queue, not [main]: the next pill clears that one, and this window must still go
        v.postDelayed({ runCatching { w?.removeView(v) } }, 100)
    }

    private enum class Icon { SPIN, WARN, NONE }

    private fun show(ctx: Context, kind: Icon, color: Int, text: String, hideAfter: Long) {
        main.removeCallbacksAndMessages(null)
        fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics).toInt()
        val r = root ?: add(ctx, ::dp) ?: return
        // Keep the spinner turning across text changes; only swap the icon when its kind changes
        val old = icon
        val same = (kind == Icon.SPIN && old is Spinner) || (kind == Icon.WARN && old is Warn) || (kind == Icon.NONE && old == null)
        if (same) {
            (old as? Spinner)?.setColor(color)
        } else {
            (old as? Spinner)?.stop()
            old?.let { r.removeView(it) }
            icon = null
            val v = when (kind) { Icon.SPIN -> Spinner(ctx, color).also { it.start() }; Icon.WARN -> Warn(ctx); Icon.NONE -> null }
            if (v != null) { r.addView(v, 0, LinearLayout.LayoutParams(dp(20f), dp(20f)).apply { marginEnd = dp(12f) }); icon = v }
        }
        label?.text = text
        main.postDelayed({ if (root === r) dismiss() }, hideAfter)
    }

    private fun add(ctx: Context, dp: (Float) -> Int): LinearLayout? {
        val w = ctx.getSystemService(WindowManager::class.java) ?: return null
        InputToast.hide(ctx)
        val t = TextView(ctx).apply { setTextColor(Color.WHITE); setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f); maxLines = 1 }
        val v = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20f), dp(11f), dp(24f), dp(12f))
            background = GradientDrawable().apply { setColor(0xEE10161A.toInt()); cornerRadius = dp(24f).toFloat(); setStroke(dp(1f), 0x55FFFFFF) }
            addView(t)
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(36f); windowAnimations = android.R.style.Animation_Toast }
        if (runCatching { w.addView(v, lp) }.isFailure) return null
        wm = w; root = v; label = t
        return v
    }

    /** A small turning arc on a faint ring. */
    private class Spinner(ctx: Context, tint: Int) : View(ctx) {
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0x33FFFFFF }
        private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; color = tint }
        private val box = RectF()
        private var angle = 0f
        private val turn = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 900; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
            addUpdateListener { angle = it.animatedValue as Float; invalidate() }
        }
        fun start() = turn.start()
        fun stop() = turn.cancel()
        fun setColor(c: Int) { arc.color = c; invalidate() }
        override fun onDraw(c: Canvas) {
            val s = width / 24f
            ring.strokeWidth = 2.6f * s; arc.strokeWidth = 2.6f * s
            val inset = 2f * s
            box.set(inset, inset, width - inset, height - inset)
            c.drawOval(box, ring)
            c.drawArc(box, angle - 90f, 100f, false, arc)
        }
    }

    /** An amber "!" in a filled circle. */
    private class Warn(ctx: Context) : View(ctx) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AMBER }
        private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0B1218.toInt(); style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
        }
        override fun onDraw(c: Canvas) {
            val s = width / 24f
            ink.strokeWidth = 2.6f * s
            c.drawCircle(width / 2f, height / 2f, width / 2f, fill)
            c.drawLine(12 * s, 6.5f * s, 12 * s, 13.5f * s, ink); c.drawPoint(12 * s, 17 * s, ink)
        }
    }
}

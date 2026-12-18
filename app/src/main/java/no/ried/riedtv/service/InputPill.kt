package no.ried.riedtv.service

import android.animation.ObjectAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The TV-input pill at the top of the screen, over any app (needs the accessibility service's context).
 * Choosing (the inputs as chips, a line filling while it waits for more presses) → sending (teal line) →
 * one retry (amber line) → done (green check, fades) or gave up (amber mark). Main thread only.
 */
object InputPill {
    private const val TEAL = 0xFF3FD6D0.toInt()
    private const val AMBER = 0xFFFFB347.toInt()
    private const val GREEN = 0xFF5DFFB0.toInt()
    private const val DIM = 0xFFB8C4CA.toInt()

    private var root: FrameLayout? = null
    private var wm: WindowManager? = null
    private val main = Handler(Looper.getMainLooper())
    private var line: ObjectAnimator? = null

    fun choosing(ctx: Context, names: List<String>, current: Int, pick: Int, ms: Long) {
        val stay = pick == current
        show(ctx, Mark.NONE, null, names.mapIndexed { i, n -> Triple(n, i == pick, i == current) }, if (stay) "Stay on" else "Switch to", TEAL, ms, hideAfter = 8_000)
    }

    fun sending(ctx: Context, name: String) = show(ctx, Mark.NONE, "TV input → $name", null, null, TEAL, 3_000, hideAfter = 8_000)
    fun retry(ctx: Context, name: String) = show(ctx, Mark.NONE, "No answer · trying $name again", null, null, AMBER, 3_000, hideAfter = 8_000)
    fun done(ctx: Context, name: String) = show(ctx, Mark.CHECK, "On $name", null, null, null, 0, hideAfter = 1_400)
    fun failed(ctx: Context, name: String) = show(ctx, Mark.WARN, "$name didn't answer. Is it on?", null, null, null, 0, hideAfter = 4_000)

    fun dismiss() {
        main.removeCallbacksAndMessages(null)
        line?.cancel(); line = null
        root?.let { v -> runCatching { wm?.removeView(v) } }
        root = null
    }

    private enum class Mark { NONE, CHECK, WARN }

    private fun show(ctx: Context, mark: Mark, text: String?, chips: List<Triple<String, Boolean, Boolean>>?, lead: String?,
                     lineColor: Int?, lineMs: Long, hideAfter: Long) {
        main.removeCallbacksAndMessages(null)
        line?.cancel(); line = null
        fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics).toInt()
        val r = root ?: add(ctx, ::dp) ?: return
        r.removeAllViews()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(22f), dp(11f), dp(22f), dp(12f))
        }
        fun gap() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(10f) }
        if (mark != Mark.NONE) row.addView(MarkView(ctx, mark == Mark.CHECK), LinearLayout.LayoutParams(dp(20f), dp(20f)).apply { marginEnd = dp(10f) })
        lead?.let { row.addView(label(ctx, it, DIM, 16f), gap()) }
        text?.let { row.addView(label(ctx, it, Color.WHITE, 18f)) }
        chips?.forEach { (name, picked, now) ->
            val t = SpannableStringBuilder(name)
            if (now && !picked) {
                val s = t.length; t.append("  NOW")
                t.setSpan(ForegroundColorSpan(GREEN), s, t.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                t.setSpan(RelativeSizeSpan(0.62f), s, t.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            row.addView(TextView(ctx).apply {
                this.text = t; setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f); typeface = android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(if (picked) 0xFF0B1218.toInt() else DIM)
                setPadding(dp(13f), dp(5f), dp(13f), dp(5f))
                if (picked) background = GradientDrawable().apply { setColor(0xFFEEF2F4.toInt()); cornerRadius = dp(16f).toFloat() }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(4f) })
        }
        r.addView(row, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        if (lineColor != null && lineMs > 0) {
            val bar = View(ctx).apply { setBackgroundColor(lineColor); pivotX = 0f; scaleX = 0f }
            r.addView(bar, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(3f), Gravity.BOTTOM))
            line = ObjectAnimator.ofFloat(bar, View.SCALE_X, 0f, 1f).apply {
                duration = lineMs; interpolator = AccelerateDecelerateInterpolator(); start()
            }
        }
        // Removing the window lets the system fade it out (toast animation), smoother than fading the view by hand
        main.postDelayed({ if (root === r) dismiss() }, hideAfter)
    }

    private fun add(ctx: Context, dp: (Float) -> Int): FrameLayout? {
        val w = ctx.getSystemService(WindowManager::class.java) ?: return null
        InputToast.hide(ctx)
        val v = FrameLayout(ctx).apply {
            background = GradientDrawable().apply { setColor(0xEE10161A.toInt()); cornerRadius = dp(24f).toFloat(); setStroke(dp(1f), 0x55FFFFFF) }
            outlineProvider = ViewOutlineProvider.BACKGROUND; clipToOutline = true
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(36f); windowAnimations = android.R.style.Animation_Toast }
        if (runCatching { w.addView(v, lp) }.isFailure) return null
        wm = w; root = v
        return v
    }

    private fun label(ctx: Context, t: String, color: Int, sp: Float) = TextView(ctx).apply {
        text = t; setTextColor(color); setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); maxLines = 1
    }

    /** A green check or an amber "!" in a filled circle; the check pops in. */
    private class MarkView(ctx: Context, private val check: Boolean) : View(ctx) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (check) GREEN else AMBER }
        private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0B1218.toInt(); style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        init { if (check) { scaleX = 0.6f; scaleY = 0.6f; animate().scaleX(1f).scaleY(1f).setDuration(350).start() } }
        override fun onDraw(c: Canvas) {
            val s = width / 24f
            ink.strokeWidth = 2.6f * s
            c.drawCircle(width / 2f, height / 2f, width / 2f, fill)
            if (check) c.drawPath(Path().apply { moveTo(7 * s, 12.5f * s); lineTo(10.2f * s, 15.7f * s); lineTo(17 * s, 9 * s) }, ink)
            else { c.drawLine(12 * s, 6.5f * s, 12 * s, 13.5f * s, ink); c.drawPoint(12 * s, 17 * s, ink) }
        }
    }
}

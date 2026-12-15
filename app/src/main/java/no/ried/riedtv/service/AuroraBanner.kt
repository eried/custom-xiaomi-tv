package no.ried.riedtv.service

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import no.ried.riedtv.data.aurora.AuroraUi

/**
 * "Aurora is active" for a few seconds in the top-right corner, over whatever is playing. Shown by the remote-button
 * service in a TYPE_ACCESSIBILITY_OVERLAY window: no overlay permission, never takes focus or keys.
 */
object AuroraBanner {
    private const val SHOW_MS = 8_000L
    private var current: View? = null

    fun show(context: Context, ui: AuroraUi.Active) {
        val wm = context.getSystemService(WindowManager::class.java) ?: return
        dismiss(wm)
        fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, context.resources.displayMetrics).toInt()
        val view = TextView(context).apply {
            text = android.text.SpannableString("●  Aurora is active now  ·  intensity ${ui.intensity}").apply {
                setSpan(android.text.style.ForegroundColorSpan(0xFF4BE3A0.toInt()), 0, 1, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setPadding(dp(22f), dp(12f), dp(26f), dp(12f))
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xF0103A2C.toInt(), 0xF01C1236.toInt())).apply {
                cornerRadius = dp(28f).toFloat(); setStroke(dp(2f), 0xFF4BE3A0.toInt())
            }
            alpha = 0f
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.END; x = dp(48f); y = dp(40f) }
        runCatching { wm.addView(view, lp) }.onFailure { return }
        current = view
        view.animate().alpha(1f).setDuration(400).start()
        Handler(Looper.getMainLooper()).postDelayed({
            if (current === view) view.animate().alpha(0f).setDuration(600).withEndAction { dismiss(wm) }.start()
        }, SHOW_MS)
    }

    private fun dismiss(wm: WindowManager) { current?.let { runCatching { wm.removeView(it) } }; current = null }
}

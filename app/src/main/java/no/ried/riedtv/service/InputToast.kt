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

/** A short note at the top of the screen over any app ("TV input → XBOX"), from the remote-button service. */
object InputToast {
    private var current: View? = null
    private val main = Handler(Looper.getMainLooper())

    /** Takes away a note still showing (the input pill replaces it). */
    fun hide(context: Context) {
        val wm = context.getSystemService(WindowManager::class.java) ?: return
        current?.let { runCatching { wm.removeView(it) } }; current = null
    }

    fun show(context: Context, text: String, ms: Long = 2_500) {
        InputPill.dismiss()
        val wm = context.getSystemService(WindowManager::class.java) ?: return
        current?.let { runCatching { wm.removeView(it) } }; current = null
        fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, context.resources.displayMetrics).toInt()
        val view = TextView(context).apply {
            this.text = text; setTextColor(Color.WHITE); setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setPadding(dp(22f), dp(12f), dp(22f), dp(12f))
            background = GradientDrawable().apply { setColor(0xEE10161A.toInt()); cornerRadius = dp(24f).toFloat(); setStroke(dp(1f), 0x55FFFFFF) }
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(36f); windowAnimations = android.R.style.Animation_Toast }
        if (runCatching { wm.addView(view, lp) }.isFailure) return
        current = view
        main.postDelayed({ if (current === view) { runCatching { wm.removeView(view) }; current = null } }, ms)
    }
}

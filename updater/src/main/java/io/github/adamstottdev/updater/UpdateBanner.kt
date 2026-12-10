package io.github.adamstottdev.updater

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast

/** A short message at the top of the screen that never takes focus from what's playing. Main thread only. */
internal object UpdateBanner {
    private const val SHOW_MS = 12_000L
    private val main = Handler(Looper.getMainLooper())
    private var view: View? = null
    private val remove = Runnable { hide() }

    fun show(context: Context, text: String) {
        val app = context.applicationContext
        if (!Settings.canDrawOverlays(app)) {
            Toast.makeText(app, text, Toast.LENGTH_LONG).show()
            return
        }
        hide()
        val dp = app.resources.displayMetrics.density
        val v = TextView(app).apply {
            this.text = text
            setTextColor(Color.WHITE)
            textSize = 18f
            setPadding((20 * dp).toInt(), (14 * dp).toInt(), (20 * dp).toInt(), (14 * dp).toInt())
            background = GradientDrawable().apply {
                setColor(0xEE1F2A44.toInt())
                cornerRadius = 12 * dp
            }
            maxWidth = (app.resources.displayMetrics.widthPixels * 0.6f).toInt()
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = (32 * dp).toInt()
            title = "Update available"
        }
        try {
            (app.getSystemService(Context.WINDOW_SERVICE) as WindowManager).addView(v, lp)
            view = v
            main.postDelayed(remove, SHOW_MS)
        } catch (e: Exception) {
            Toast.makeText(app, text, Toast.LENGTH_LONG).show()
        }
    }

    fun hide() {
        main.removeCallbacks(remove)
        view?.let { v -> runCatching { (v.context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v) } }
        view = null
    }
}

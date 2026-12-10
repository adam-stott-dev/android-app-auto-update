package io.github.adamstottdev.updater

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView

/**
 * The update screen, made for a TV remote: big text, one focused button at a time,
 * Up and Down scroll the release notes, Back means "Later".
 */
class UpdateActivity : Activity() {
    companion object {
        private const val EXTRA_CHECK = "check"

        @Volatile
        internal var isVisible = false
            private set

        internal fun intent(context: Context, check: Boolean) = Intent(context, UpdateActivity::class.java)
            .putExtra(EXTRA_CHECK, check)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private lateinit var titleView: TextView
    private lateinit var message: TextView
    private lateinit var progress: ProgressBar
    private lateinit var notesScroll: ScrollView
    private lateinit var notes: TextView
    private lateinit var detail: TextView
    private lateinit var buttons: LinearLayout
    private var dp = 1f

    private val listener: (UpdateState) -> Unit = { render(it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dp = resources.displayMetrics.density
        setContentView(buildViews())
        if (savedInstanceState == null) start(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        start(intent)
    }

    private fun start(intent: Intent) {
        if (intent.getBooleanExtra(EXTRA_CHECK, false)) AppUpdater.checkInteractive(this)
        else AppUpdater.showKnown(this)
    }

    override fun onStart() {
        super.onStart()
        isVisible = true
        AppUpdater.addListener(listener)
        render(AppUpdater.state)
    }

    override fun onResume() {
        super.onResume()
        // Back from the "allow installs" screen: carry on if it's now allowed.
        val s = AppUpdater.state
        if (s is UpdateState.NeedsPermission && AppUpdater.canInstall(this)) AppUpdater.startUpdate(this, s.release)
    }

    override fun onStop() {
        AppUpdater.removeListener(listener)
        isVisible = false
        super.onStop()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (AppUpdater.state is UpdateState.Downloading) AppUpdater.cancel()
            else AppUpdater.later()
            finish()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    // ---- Showing each state -------------------------------------------------------------------

    private fun render(s: UpdateState) {
        if (isFinishing) return
        progress.visibility = View.GONE
        notesScroll.visibility = View.GONE
        detail.visibility = View.GONE
        buttons.removeAllViews()
        when (s) {
            UpdateState.Idle -> finish()
            UpdateState.Checking -> {
                titleView.setText(R.string.updater_checking)
                message.text = ""
                showSpinner()
                addButton(R.string.updater_close) { finish() }
            }
            is UpdateState.UpToDate -> {
                titleView.setText(R.string.updater_up_to_date)
                message.text = getString(R.string.updater_up_to_date_detail, s.installedVersion)
                addButton(R.string.updater_ok) { finish() }
            }
            is UpdateState.Available -> {
                titleView.setText(R.string.updater_available)
                message.text = getString(R.string.updater_available_detail, s.release.version, s.installedVersion)
                if (s.release.notes.isNotBlank()) {
                    notes.text = s.release.notes
                    notesScroll.scrollTo(0, 0)
                    notesScroll.visibility = View.VISIBLE
                }
                addButton(R.string.updater_update_now) { AppUpdater.startUpdate(this, s.release) }
                addButton(R.string.updater_later) { AppUpdater.later(); finish() }
                addButton(R.string.updater_skip) { AppUpdater.skip(this, s.release); finish() }
            }
            is UpdateState.Downloading -> {
                titleView.text = getString(R.string.updater_downloading, s.release.version)
                if (s.total > 0) {
                    val pct = (s.done * 100 / s.total).toInt().coerceIn(0, 100)
                    message.text = getString(R.string.updater_downloading_detail, pct, mb(s.done), mb(s.total))
                    progress.isIndeterminate = false
                    progress.progress = pct
                } else {
                    message.text = getString(R.string.updater_downloading_unknown, mb(s.done))
                    progress.isIndeterminate = true
                }
                progress.visibility = View.VISIBLE
                addButton(R.string.updater_cancel) { AppUpdater.cancel() }
            }
            is UpdateState.NeedsPermission -> {
                titleView.setText(R.string.updater_permission)
                message.setText(R.string.updater_permission_detail)
                detail.text = getString(R.string.updater_permission_adb, AppUpdater.adbGrantCommand(this))
                detail.visibility = View.VISIBLE
                addButton(R.string.updater_open_settings) {
                    if (!AppUpdater.openInstallPermissionScreen(this)) {
                        message.setText(R.string.updater_permission_no_screen)
                    }
                }
                addButton(R.string.updater_later) { AppUpdater.later(); finish() }
            }
            is UpdateState.Installing -> {
                titleView.text = getString(R.string.updater_installing, s.release.version)
                message.setText(R.string.updater_installing_detail)
                showSpinner()
            }
            is UpdateState.Failed -> {
                titleView.setText(R.string.updater_failed)
                message.text = s.message
                val r = s.release
                if (r != null) addButton(R.string.updater_try_again) { AppUpdater.startUpdate(this, r) }
                else addButton(R.string.updater_try_again) { AppUpdater.checkInteractive(this) }
                addButton(R.string.updater_close) { AppUpdater.later(); finish() }
            }
        }
        buttons.getChildAt(0)?.requestFocus()
    }

    private fun showSpinner() {
        progress.isIndeterminate = true
        progress.visibility = View.VISIBLE
    }

    private fun mb(bytes: Long) = "%.1f".format(bytes / 1_048_576.0)

    // ---- Views --------------------------------------------------------------------------------

    private fun buildViews(): View {
        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels
        val root = FrameLayout(this).apply { setBackgroundColor(0xCC000000.toInt()) }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(36), px(28), px(36), px(28))
            background = GradientDrawable().apply {
                setColor(0xFF1E1F24.toInt())
                cornerRadius = px(16).toFloat()
            }
        }
        root.addView(card, FrameLayout.LayoutParams(
            (screenW * 0.6f).toInt().coerceAtLeast(px(420)).coerceAtMost(screenW - px(32)),
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER,
        ))

        titleView = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
        }
        card.addView(titleView)

        message = TextView(this).apply {
            setTextColor(0xFFD0D3DA.toInt())
            textSize = 18f
            setPadding(0, px(10), 0, 0)
        }
        card.addView(message)

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = ColorStateList.valueOf(0xFF42A5F5.toInt())
            visibility = View.GONE
        }
        card.addView(progress, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(12)).apply {
            topMargin = px(18)
        })

        notes = TextView(this).apply {
            setTextColor(0xFFB8BCC6.toInt())
            textSize = 16f
            setLineSpacing(0f, 1.15f)
        }
        notesScroll = MaxHeightScrollView(this, (screenH * 0.4f).toInt()).apply {
            isFocusable = true
            isVerticalScrollBarEnabled = true
            setPadding(px(14), px(10), px(14), px(10))
            background = focusable(normal = 0xFF26282F.toInt(), focused = 0xFF2F3340.toInt(), stroke = 0xFF42A5F5.toInt())
            addView(notes)
            visibility = View.GONE
        }
        card.addView(notesScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = px(18)
        })

        detail = TextView(this).apply {
            setTextColor(0xFFB8BCC6.toInt())
            textSize = 15f
            setTextIsSelectable(false)
            setPadding(0, px(14), 0, 0)
            visibility = View.GONE
        }
        card.addView(detail)

        buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        card.addView(buttons, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = px(24)
        })
        return root
    }

    private fun addButton(text: Int, onClick: () -> Unit) {
        val b = Button(this).apply {
            setText(text)
            isAllCaps = false
            textSize = 18f
            setTextColor(Color.WHITE)
            minWidth = px(140)
            setPadding(px(24), px(12), px(24), px(12))
            background = focusable(normal = 0xFF33363F.toInt(), focused = 0xFF1E88E5.toInt(), stroke = Color.WHITE)
            stateListAnimator = null
            isFocusable = true
            setOnClickListener { onClick() }
            setOnFocusChangeListener { v, has ->
                v.animate().scaleX(if (has) 1.06f else 1f).scaleY(if (has) 1.06f else 1f).setDuration(120).start()
            }
        }
        buttons.addView(b, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginEnd = px(16)
        })
    }

    private fun focusable(normal: Int, focused: Int, stroke: Int) = StateListDrawable().apply {
        val r = px(10).toFloat()
        addState(intArrayOf(android.R.attr.state_focused), GradientDrawable().apply {
            setColor(focused); cornerRadius = r; setStroke(px(2), stroke)
        })
        addState(intArrayOf(android.R.attr.state_pressed), GradientDrawable().apply { setColor(focused); cornerRadius = r })
        addState(intArrayOf(), GradientDrawable().apply { setColor(normal); cornerRadius = r })
    }

    private fun px(v: Int) = (v * dp).toInt()

    /** A ScrollView that stops growing at [maxHeight] and scrolls instead. */
    private class MaxHeightScrollView(context: Context, private val maxHeight: Int) : ScrollView(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            super.onMeasure(widthMeasureSpec, View.MeasureSpec.makeMeasureSpec(maxHeight, View.MeasureSpec.AT_MOST))
        }
    }
}

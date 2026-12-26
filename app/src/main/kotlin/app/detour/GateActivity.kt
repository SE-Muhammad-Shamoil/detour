package app.detour

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.window.OnBackInvokedDispatcher

/**
 * Shown over a restricted app.
 *
 * Open half hour: switching to a swap app is instant (and locks the half hour: one way only).
 *                 Continuing to the restricted app needs the countdown first.
 * Swapped half hour: the only way forward is the swap app that won the roll.
 */
class GateActivity : Activity() {

    private lateinit var settings: Settings
    private var pair: AppPair? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        edgeToEdge()
        settings = Settings(this)
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { leave() }
        }
        load(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        load(intent)
    }

    @Deprecated("Back before Android 13")
    @Suppress("DEPRECATION")
    override fun onBackPressed() = leave()

    private fun load(i: Intent) {
        val pkg = i.getStringExtra(EXTRA_PKG)
        pair = pkg?.let { p -> settings.pairs.firstOrNull { it.target == p && it.isComplete } }
        if (pair == null) { finish(); return }
        render()
    }

    private fun render() {
        val pair = pair ?: return
        val now = System.currentTimeMillis()
        val o = Schedule.outcome(settings, pair, now)
        val until = Schedule.formatTime(Schedule.blockEnd(now))
        val t = appLabel(this, pair.target)

        val root = column(Gravity.CENTER_HORIZONTAL).apply { setPadding(dp(24), dp(24), dp(24), dp(24)) }
        val top = column(Gravity.CENTER_HORIZONTAL).apply {
            addView(caption("Detour").apply { setTextColor(C.TEXT3); gravity = Gravity.CENTER }, LinearLayout.LayoutParams(-1, -2))
        }
        val center = column(Gravity.CENTER_HORIZONTAL)
        val actions = column()

        if (o.open) {
            center.addView(appIconView(pair.target, 56))
            center.add(headline("$t is open until $until").centered(), 20)
            center.addView(body("Take a breath first.\nYou can still pick something else.").narrow(), narrowParams(8))
            val ring = RingView(this)
            center.addView(ring, LinearLayout.LayoutParams(dp(160), dp(160)).apply { topMargin = dp(36) })

            // Swap apps, highest share first. The first is the main action.
            pair.swaps.sortedByDescending { it.share }.forEachIndexed { i, sw ->
                val label = appLabel(this, sw.pkg)
                actions.add(swapButton(sw.pkg, if (i == 0) "Open $label instead" else "Open $label", i == 0) {
                    switchTo(sw.pkg, lock = true)
                }, if (i == 0) 0 else 10)
            }
            actions.add(caption("$t stays locked until $until if you switch.").centered(), 10)
            val cont = actions.add(button("Continue to $t", Btn.TEXT) { continueToTarget() }, 4)
            cont.setEnabledLook(false)
            ring.start(settings.waitSeconds) { cont.setEnabledLook(true); cont.setTextColor(C.TEXT) }
        } else {
            val s = appLabel(this, o.swap)
            // Lead with what this half hour is for. No faded icon, no lock, no countdown.
            center.addView(appIconView(o.swap, 56))
            center.add(headline(if (o.locked) "You chose $s" else "This half hour is for $s").centered(), 20)
            center.addView(body("$t is taking a break\nuntil $until.").narrow(), narrowParams(8))

            actions.add(swapButton(o.swap!!, "Open $s", primary = true) { switchTo(o.swap, lock = false) })
            actions.add(button("Go to home screen", Btn.TEXT) { leave() }, 8)
        }

        root.add(top)
        root.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        root.add(center)
        root.addView(View(this), LinearLayout.LayoutParams(1, 0, 1.3f))
        root.add(actions)
        // Scrolls when the screen is short (landscape); otherwise fills it and stays centred.
        val scroll = android.widget.ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(root)
            padForSystemBars()
        }
        setContentView(scroll)
    }

    /** Text-only option: the big icon at the top already says which app this is. */
    @Suppress("UNUSED_PARAMETER")
    private fun swapButton(pkg: String, label: String, primary: Boolean, onClick: () -> Unit) =
        button(label, if (primary) Btn.FILLED else Btn.TONAL, onClick)

    private fun TextView.centered() = apply { gravity = Gravity.CENTER }

    /** Supporting line under the headline: centred, wrapped to a short measure. */
    private fun TextView.narrow() = apply { gravity = Gravity.CENTER; maxWidth = dp(300) }

    private fun narrowParams(topDp: Int) =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(topDp); gravity = Gravity.CENTER_HORIZONTAL
        }

    private fun continueToTarget() {
        val pair = pair ?: return
        // Re-check in case the half hour rolled over while the gate was open.
        if (!Schedule.outcome(settings, pair).open) { render(); return }
        settings.bump(Settings.STAT_CONTINUED)
        Session.passPkg = pair.target
        launchApp(this, pair.target)
        finish()
    }

    private fun switchTo(pkg: String?, lock: Boolean) {
        val pair = pair ?: return
        if (lock && pkg != null) {
            settings.lock(pair.id, Schedule.blockIndex(), pkg)
            settings.bump(Settings.STAT_SWITCHED)
        } else {
            settings.bump(Settings.STAT_REDIRECTED)
        }
        Session.passPkg = null
        if (!launchApp(this, pkg)) goHome(this)
        finish()
    }

    private fun leave() {
        Session.passPkg = null
        goHome(this)
        finish()
    }

    companion object {
        private const val EXTRA_PKG = "pkg"

        fun intent(c: Context, targetPkg: String) =
            Intent(c, GateActivity::class.java).putExtra(EXTRA_PKG, targetPkg)

        fun preview(c: Context, targetPkg: String) = intent(c, targetPkg)
    }
}

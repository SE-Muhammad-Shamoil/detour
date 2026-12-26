package app.detour

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.window.OnBackInvokedDispatcher
import kotlin.random.Random

/**
 * First run: welcome, how it works, first pair (app, swaps, shares), permissions, done.
 * Ends in the main app, which then runs the walkthrough.
 */
class OnboardingActivity : Activity() {

    private enum class Step { WELCOME, HOW, TARGET, SWAPS, SHARES, PERMISSIONS, DONE }

    private lateinit var settings: Settings
    private var step = Step.WELCOME
    private var draft = AppPair()
    private var editor: ShareEditor? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        edgeToEdge()
        settings = Settings(this)
        // Restore the step and picks if Android recreated this screen (e.g. after closing it in the background).
        savedInstanceState?.let { st ->
            st.getString(KEY_STEP)?.let { step = Step.valueOf(it) }
            st.getString(KEY_DRAFT)?.let { draft = AppPair.fromJson(org.json.JSONObject(it)) }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { back() }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_STEP, step.name)
        outState.putString(KEY_DRAFT, draft.toJson().toString())
    }

    override fun onResume() {
        super.onResume()
        render() // permissions may have changed in system Settings
    }

    @Deprecated("Back before Android 13")
    @Suppress("DEPRECATION")
    override fun onBackPressed() = back()

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        render()
    }

    @Deprecated("Framework result API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val pkg = data?.getStringExtra(AppPickerActivity.EXTRA_PKG) ?: return
        when (requestCode) {
            REQ_TARGET -> setTarget(pkg)
            REQ_SWAP -> addSwap(pkg)
        }
        render()
    }

    private fun setTarget(pkg: String) {
        draft.target = pkg
        draft.swaps.removeAll { it.pkg == pkg }
        rebalance()
    }

    private fun addSwap(pkg: String) {
        if (pkg == draft.target || draft.swaps.any { it.pkg == pkg }) return
        draft.swaps.add(Swap(pkg, 0))
        rebalance()
    }

    /** Default split: the restricted app keeps half, the swaps share the rest evenly. */
    private fun rebalance() {
        if (draft.swaps.isEmpty()) { draft.targetShare = 100; return }
        val v = IntArray(draft.swaps.size + 1) { if (it == 0) 50 else 50 / draft.swaps.size }
        Shares.normalize(v)
        draft.targetShare = v[0]
        draft.swaps.forEachIndexed { i, s -> s.share = v[i + 1] }
    }

    private fun back() {
        if (step == Step.WELCOME) finish() else { step = Step.values()[step.ordinal - 1]; render() }
    }

    private fun next() { step = Step.values()[step.ordinal + 1]; render() }

    // ------------------------------------------------------------------ layout

    private fun render() {
        val root = column()

        // Top: back + progress (not on the welcome screen)
        if (step != Step.WELCOME) {
            root.add(rowLayout().apply {
                setPadding(dp(4), 0, dp(20), 0)
                minimumHeight = dp(56)
                addView(iconButton(R.drawable.ic_back, "Back", C.TEXT) { back() })
                addView(progress(), LinearLayout.LayoutParams(0, dp(4), 1f).apply { marginStart = dp(8) })
            })
        }

        val body = column().apply { setPadding(dp(16), dp(8), dp(16), dp(24)) }
        val actions = column().apply { setPadding(dp(16), dp(8), dp(16), dp(16)) }

        when (step) {
            Step.WELCOME -> welcome(body, actions)
            Step.HOW -> how(body, actions)
            Step.TARGET -> target(body, actions)
            Step.SWAPS -> swaps(body, actions)
            Step.SHARES -> shares(body, actions)
            Step.PERMISSIONS -> permissions(body, actions)
            Step.DONE -> done(body, actions)
        }

        root.addView(ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = true
            addView(body)
        }, LinearLayout.LayoutParams(-1, 0, 1f))
        root.add(actions)
        root.padForSystemBars()
        setContentView(root)
    }

    /** Segmented progress for the five steps after the welcome screen. */
    private fun progress() = rowLayout().apply {
        val total = Step.values().size - 2 // excluding WELCOME and DONE
        val current = step.ordinal // HOW = 1
        for (i in 1..total) {
            addView(View(context).apply { background = rounded(if (i <= current) C.ACCENT else C.LINE, 2) },
                LinearLayout.LayoutParams(0, dp(4), 1f).apply { if (i > 1) marginStart = dp(6) })
        }
    }

    private fun title(into: LinearLayout, title: String, sub: String?) {
        into.add(txt(title, 26f, medium = true).apply { letterSpacing = -0.01f }, 16)
        if (sub != null) into.add(body(sub), 8)
    }

    // ------------------------------------------------------------------ steps

    private fun welcome(body: LinearLayout, actions: LinearLayout) {
        body.gravity = Gravity.CENTER_VERTICAL
        val tile = FrameLayout(this).apply {
            background = rounded(C.ACCENT_SOFT, 32)
            addView(ImageView(context).apply { setImageResource(R.drawable.ic_mark) },
                FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER))
        }
        body.add(column(Gravity.CENTER_HORIZONTAL).apply { addView(tile, LinearLayout.LayoutParams(dp(104), dp(104))) })
        body.add(txt("Scroll less,\nwithout quitting cold", 28f, medium = true).apply {
            gravity = Gravity.CENTER; letterSpacing = -0.01f
        }, 36)
        body.add(body("Detour swaps the apps you overuse for ones you'd rather spend time on, half an hour at a time.")
            .apply { gravity = Gravity.CENTER }, 12)
        actions.add(button("Get started") { next() })
    }

    private fun how(body: LinearLayout, actions: LinearLayout) {
        title(body, "How it works", null)
        listOf(
            "Every half hour, Detour rolls" to
                "It picks the app you restrict or one of its swap apps, using odds you set.",
            "An open half hour" to
                "The app opens after a short pause. You can switch to a swap app instead, but you can't switch back.",
            "A swapped half hour" to
                "The app stays closed. If you want to scroll, it's the swap app or nothing.",
        ).forEachIndexed { i, (h, b) ->
            body.add(rowLayout().apply {
                gravity = Gravity.TOP
                addView(txt("${i + 1}", 15f, C.ACCENT, medium = true).apply {
                    gravity = Gravity.CENTER
                    background = rounded(C.ACCENT_SOFT, 16)
                }, LinearLayout.LayoutParams(dp(32), dp(32)).apply { marginEnd = dp(16) })
                addView(column().apply {
                    addView(txt(h, 17f, medium = true))
                    addView(body(b).apply { setPadding(0, dp(4), 0, 0) })
                }, LinearLayout.LayoutParams(0, -2, 1f))
            }, 28)
        }
        actions.add(button("Next") { next() })
    }

    private fun target(body: LinearLayout, actions: LinearLayout) {
        title(body, "Which app do you want to scroll less?", "You can add more later.")
        val installed = SUGGESTED.filter { isInstalled(it) && it != draft.target }
        val g = group()
        draft.target?.let { t ->
            g.addRow(listRow(appLabel(this, t), "Selected", leading = appIconView(t, 40),
                trailing = icon(R.drawable.ic_check, C.ACCENT, 22)), 70)
        }
        installed.forEach { pkg ->
            g.addRow(listRow(appLabel(this, pkg), leading = appIconView(pkg, 40)) { setTarget(pkg); render() }, 70)
        }
        g.addRow(listRow(if (installed.isEmpty() && draft.target == null) "Choose an app" else "Another app",
            leading = icon(R.drawable.ic_plus, C.ACCENT, 22), titleColor = C.ACCENT, chevron = true) {
            AppPickerActivity.open(this, REQ_TARGET, "App to restrict", emptyList())
        }, 70)
        body.add(g, 24)
        actions.add(button("Next") { next() }.apply { setEnabledLook(draft.target != null) })
    }

    private fun swaps(body: LinearLayout, actions: LinearLayout) {
        val t = appLabel(this, draft.target)
        title(body, "What should replace $t?", "Pick one or more apps you'd rather use: reading, learning, anything.")
        val g = group()
        draft.swaps.toList().forEach { sw ->
            g.addRow(listRow(appLabel(this, sw.pkg), leading = appIconView(sw.pkg, 40),
                trailing = iconButton(R.drawable.ic_close, "Remove", C.TEXT3) {
                    draft.swaps.removeAll { it.pkg == sw.pkg }; rebalance(); render()
                }), 70)
        }
        g.addRow(listRow(if (draft.swaps.isEmpty()) "Add a swap app" else "Add another",
            leading = icon(R.drawable.ic_plus, C.ACCENT, 22), titleColor = C.ACCENT, chevron = true) {
            AppPickerActivity.open(this, REQ_SWAP, "Swap app", listOf(draft.target) + draft.swaps.map { it.pkg })
        }, 70)
        body.add(g, 24)
        actions.add(button("Next") { next() }.apply { setEnabledLook(draft.swaps.isNotEmpty()) })
    }

    private fun shares(body: LinearLayout, actions: LinearLayout) {
        title(body, "How often should each app win?",
            "Every half hour Detour picks one app with these odds. You can change them later.")
        val e = ShareEditor(this, draft, editable = true, onAddSwap = {
            AppPickerActivity.open(this, REQ_SWAP, "Swap app", listOf(draft.target) + draft.swaps.map { it.pkg })
        })
        editor = e
        body.add(e.view, 24)
        actions.add(button("Next") { next() })
    }

    private fun permissions(body: LinearLayout, actions: LinearLayout) {
        title(body, "Two permissions, then you're set",
            "Accessibility is optional, so banking apps keep working.")
        permissionSections(body)
        val ok = Perms.required(this)
        actions.add(button("Continue") { next() }.apply { setEnabledLook(ok) })
        if (!ok) actions.add(button("I'll do this later", Btn.TEXT) { next() }, 4)
    }

    private fun done(body: LinearLayout, actions: LinearLayout) {
        body.gravity = Gravity.CENTER_VERTICAL
        title(body, "You're set", null)
        body.add(surface().apply {
            add(rowLayout().apply {
                addView(appIconView(draft.target, 44))
                addView(icon(R.drawable.ic_arrow, C.TEXT3, 20).apply {
                    (layoutParams as LinearLayout.LayoutParams).apply { marginStart = dp(12); marginEnd = dp(12) }
                })
                draft.swaps.take(4).forEach { addView(appIconView(it.pkg, 36).apply {
                    (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(8)
                }) }
            })
            add(SharesBar(context).apply {
                set(listOf(draft.targetShare.toFloat() to SegmentColors.TARGET) +
                    draft.swaps.mapIndexed { i, s -> s.share.toFloat() to SegmentColors.swap(i) })
            }, 18)
            add(body("${appLabel(context, draft.target)} opens ${draft.targetShare}% of the time. " +
                "The rest goes to ${draft.swaps.joinToString(", ") { appLabel(context, it.pkg) }}."), 12)
        }, 20)
        val ready = Perms.required(this)
        if (!ready) body.add(caption("Allow the two required permissions in Settings before starting.")
            .apply { setPadding(dp(16), dp(12), dp(16), 0) })
        actions.add(button(if (ready) "Start Detour" else "Go to Detour") { finishOnboarding(start = ready) })
    }

    private fun finishOnboarding(start: Boolean) {
        settings.save(draft)
        settings.onboarded = true
        settings.walkthroughDone = false
        if (start) {
            if (settings.startedAt == 0L) {
                settings.startedAt = System.currentTimeMillis()
                settings.seed = Random.nextLong()
            }
            settings.enabled = true
            WatcherService.start(this)
        }
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private fun isInstalled(pkg: String) = try {
        packageManager.getApplicationInfo(pkg, 0); packageManager.getLaunchIntentForPackage(pkg) != null
    } catch (_: PackageManager.NameNotFoundException) { false }

    companion object {
        private const val KEY_STEP = "step"
        private const val KEY_DRAFT = "draft"
        private const val REQ_TARGET = 20
        private const val REQ_SWAP = 21

        /** Common scroll apps, shown as one-tap choices if installed. */
        private val SUGGESTED = listOf(
            "com.instagram.android", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
            "com.google.android.youtube", "com.twitter.android", "com.reddit.frontpage",
            "com.facebook.katana", "com.snapchat.android", "com.instagram.barcelona",
        )
    }
}

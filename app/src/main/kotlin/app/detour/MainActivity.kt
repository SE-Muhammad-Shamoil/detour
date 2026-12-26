package app.detour

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import kotlin.random.Random

/** The main app: Today, Pairs and Settings tabs, plus the first-run walkthrough. */
class MainActivity : Activity() {

    enum class Tab(val label: String, val icon: Int) {
        TODAY("Today", R.drawable.ic_tab_today),
        PAIRS("Pairs", R.drawable.ic_tab_pairs),
        SETTINGS("Settings", R.drawable.ic_tab_settings),
    }

    private lateinit var settings: Settings
    private var tab = Tab.TODAY
    private lateinit var content: FrameLayout
    private lateinit var nav: LinearLayout
    private val navItems = HashMap<Tab, View>()
    private var firstPairCard: View? = null
    private var walkthroughShowing = false
    private var coach: CoachMarks? = null

    private val handler = Handler(Looper.getMainLooper())
    private val refresher = object : Runnable {
        override fun run() { if (tab == Tab.TODAY) showTab(tab); handler.postDelayed(this, 30_000) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        if (!settings.onboarded) {
            startActivity(Intent(this, OnboardingActivity::class.java))
            finish()
            return
        }
        edgeToEdge()
        WatcherService.createChannel(this)
        tab = savedInstanceState?.getString("tab")?.let { Tab.valueOf(it) } ?: Tab.TODAY
        buildShell()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("tab", tab.name)
    }

    override fun onResume() {
        super.onResume()
        if (!settings.onboarded) return
        showTab(tab) // pairs or permissions may have changed on another screen
        handler.postDelayed(refresher, 30_000)
        if (!settings.walkthroughDone && !walkthroughShowing) {
            walkthroughShowing = true
            content.post { startWalkthrough() }
        }
    }

    /** Rotation doesn't rebuild the screen (see the manifest); views reflow on their own. */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        window.decorView.postDelayed({ coach?.relayout() }, 200)
    }

    override fun onPause() {
        handler.removeCallbacks(refresher)
        super.onPause()
    }

    // ------------------------------------------------------------------ shell

    private fun buildShell() {
        val root = column()
        content = FrameLayout(this)
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))

        nav = rowLayout().apply {
            setBackgroundColor(C.SURFACE)
            setPadding(dp(8), dp(12), dp(8), dp(12))
        }
        Tab.values().forEach { t ->
            val item = column(Gravity.CENTER_HORIZONTAL).apply {
                val pill = FrameLayout(context).apply {
                    addView(icon(t.icon, C.TEXT2, 24), FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
                }
                addView(pill, LinearLayout.LayoutParams(dp(64), dp(32)))
                addView(txt(t.label, 12.5f, C.TEXT2, medium = true).apply {
                    setPadding(0, dp(4), 0, 0)
                    gravity = Gravity.CENTER
                }, LinearLayout.LayoutParams(-1, -2))
                isClickable = true
                contentDescription = t.label
                setOnClickListener { if (tab != t) { tab = t; showTab(t) } }
            }
            navItems[t] = item
            nav.addView(item, LinearLayout.LayoutParams(0, -2, 1f))
        }
        val hairline = View(this).apply { setBackgroundColor(C.LINE) }
        root.addView(hairline, LinearLayout.LayoutParams(-1, 1))
        root.addView(nav)

        // Status bar inset goes to the content, nav bar inset to the bottom navigation.
        root.setOnApplyWindowInsetsListener { _, ins ->
            @Suppress("DEPRECATION")
            content.setPadding(ins.systemWindowInsetLeft, ins.systemWindowInsetTop, ins.systemWindowInsetRight, 0)
            @Suppress("DEPRECATION")
            nav.setPadding(dp(8), dp(12), dp(8), dp(12) + ins.systemWindowInsetBottom)
            ins
        }
        setContentView(root)
    }

    private fun showTab(t: Tab) {
        navItems.forEach { (key, item) ->
            val selected = key == t
            val pill = (item as LinearLayout).getChildAt(0) as FrameLayout
            pill.background = if (selected) rounded(C.ACCENT_SOFT, 16) else null
            (pill.getChildAt(0) as android.widget.ImageView).imageTintList =
                android.content.res.ColorStateList.valueOf(if (selected) C.ACCENT else C.TEXT2)
            (item.getChildAt(1) as TextView).setTextColor(if (selected) C.TEXT else C.TEXT2)
        }
        val page = column().apply { setPadding(dp(16), dp(8), dp(16), dp(28)) }
        when (t) {
            Tab.TODAY -> today(page)
            Tab.PAIRS -> pairsTab(page)
            Tab.SETTINGS -> settingsTab(page)
        }
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(page)
        }
        content.removeAllViews()
        content.addView(scroll)
    }

    private fun pageTitle(page: LinearLayout, title: String, subtitle: String? = null) {
        page.add(largeTitle(title).apply { setPadding(0, dp(24), 0, 0) })
        if (subtitle != null) page.add(body(subtitle).apply { setPadding(0, dp(4), 0, 0) })
        page.add(space(12))
    }

    // ------------------------------------------------------------------ Today

    private fun today(page: LinearLayout) {
        val now = System.currentTimeMillis()
        val active = settings.activePairs()
        firstPairCard = null

        pageTitle(page, "Today",
            java.text.DateFormat.getDateInstance(java.text.DateFormat.FULL).format(java.util.Date(now)))

        if (!Perms.required(this)) {
            page.add(noticeRow(C.WARN, "Finish setup", "Detour needs two permissions to see which app is open.", "Fix") {
                startActivity(Intent(this, PermissionsActivity::class.java))
            }, 12)
        }

        if (settings.pairs.isEmpty()) {
            page.add(surface().apply {
                add(headline("No pairs yet"))
                add(body("A pair is an app you want to scroll less, and the apps that can replace it."), 4)
                add(button("Add a pair") { startActivity(PairEditActivity.intent(this@MainActivity, null)) }, 16)
            }, 12)
            return
        }

        page.add(heroCard(active, now), 12)

        page.add(sectionLabel("Right now"))
        if (!settings.enabled) {
            page.add(surface().apply {
                add(headline("Detour is paused"))
                add(body("Your apps open normally until you start again."), 4)
                add(button("Start Detour") { start() }.apply { setEnabledLook(canStart()) }, 16)
            })
        }
        active.forEachIndexed { i, pair ->
            val card = pairCard(pair, now)
            if (i == 0) firstPairCard = card
            page.add(card, if (i == 0 && settings.enabled) 0 else 12)
        }

        if (Perms.required(this)) {
            page.add(sectionLabel("Detection"))
            page.add(detectionNotice())
        }

        page.add(sectionLabel("All time"))
        page.add(statsRow())
    }

    /**
     * The day at a glance: what share of today's half hours went to better apps,
     * and a strip of all 48 half hours, one row per pair.
     */
    private fun heroCard(active: List<AppPair>, now: Long) = surface().apply {
        val dayStart = java.util.Calendar.getInstance().apply {
            timeInMillis = now
            set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val since = maxOf(dayStart, settings.startedAt)
        val currentIdx = ((now - dayStart) / Schedule.BLOCK_MS).toInt()
        var counted = 0
        var swapped = 0
        val strips = active.take(3).map { pair ->
            val colors = IntArray(48) { i ->
                val start = dayStart + i * Schedule.BLOCK_MS
                val end = start + Schedule.BLOCK_MS
                if (!settings.enabled || settings.startedAt == 0L || i > currentIdx || end <= since) C.LINE
                else {
                    val o = Schedule.outcome(settings, pair, start + 1)
                    counted++
                    if (!o.open) { swapped++; SegmentColors.swap(pair.swaps.indexOfFirst { it.pkg == o.swap }.coerceAtLeast(0)) }
                    else SegmentColors.TARGET
                }
            }
            pair to colors
        }

        add(caption("Half hours that went to better apps"))
        add(rowLayout().apply {
            gravity = Gravity.BOTTOM
            addView(txt(if (counted == 0) "–" else "${Math.round(swapped * 100f / counted)}%", 48f, C.TEXT).apply {
                typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                includeFontPadding = false
            })
            addView(txt(if (counted == 0) "Nothing yet today" else "$swapped of $counted today", 15f, C.TEXT2).apply {
                setPadding(dp(12), 0, 0, dp(6))
            })
        }, 8)

        strips.forEach { (pair, colors) ->
            add(rowLayout().apply {
                addView(appIconView(pair.target, 20).apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(8) })
                addView(DayStrip(context).apply { set(colors, if (settings.enabled) currentIdx else -1) },
                    LinearLayout.LayoutParams(0, -2, 1f))
            }, 16)
        }
        // Time axis, aligned with the strip (after the 20dp icon + 8dp gap).
        add(rowLayout().apply {
            setPadding(dp(28), 0, 0, 0)
            listOf("12 AM", "6 AM", "12 PM", "6 PM").forEach { label ->
                addView(txt(label, 12f, C.TEXT3), LinearLayout.LayoutParams(0, -2, 1f))
            }
        }, 8)
        // Legend
        add(rowLayout().apply {
            addView(dot(SegmentColors.TARGET, 8))
            addView(caption("Open").apply { setPadding(dp(8), 0, dp(16), 0) })
            addView(dot(SegmentColors.swap(0), 8))
            addView(caption("Swapped").apply { setPadding(dp(8), 0, 0, 0) })
        }, 12)
    }

    /** Instant detection status, as a quiet settings-style row. Off explains the tradeoff in one line. */
    private fun detectionNotice(): View =
        if (Perms.accessibility(this)) noticeRow(C.ACCENT, "Instant detection is on",
            "Usage access stays on as a backup.", null, null)
        else noticeRow(C.DANGER, "Instant detection is off",
            "Restricted apps can show for a moment before Detour steps in.", "Turn on") {
            Perms.openAccessibility(this)
        }

    /**
     * One pair, framed around what this half hour is for rather than what's taken away.
     * Top: the app and until when. Middle: one line about the restricted app. Bottom: one action.
     */
    private fun pairCard(pair: AppPair, now: Long) = surface().apply {
        val o = Schedule.outcome(settings, pair, now)
        val running = settings.enabled
        val t = appLabel(context, pair.target)
        val lead = if (running && !o.open) o.swap else pair.target
        val alternative = if (running && !o.open) o.swap else pair.swaps.maxByOrNull { it.share }?.pkg

        // Icon on the left; everything else in one text column so all lines share the same left edge.
        add(rowLayout().apply {
            gravity = Gravity.TOP
            addView(appIconView(lead, 44).apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(16) })
            addView(column().apply {
                addView(rowLayout().apply {
                    addView(caption(if (running) "This half hour" else "Paused"), LinearLayout.LayoutParams(0, -2, 1f))
                    if (running) addView(caption("until ${Schedule.formatTime(Schedule.blockEnd(now))}"))
                })
                addView(headline(appLabel(context, lead)).apply { setPadding(0, dp(2), 0, 0) })
                add(rowLayout().apply {
                    addView(appIconView(pair.target, 16).apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(8) })
                    addView(txt(when {
                        !running -> "$t opens ${Schedule.openChance(settings, pair)}% of the time once you start"
                        o.open -> "Opens after a ${settings.waitSeconds} second pause"
                        o.locked -> "You picked ${appLabel(context, o.swap)} over $t"
                        else -> "$t is taking a break"
                    }, 14f, C.TEXT2), LinearLayout.LayoutParams(0, -2, 1f))
                }, 8)
            }, LinearLayout.LayoutParams(0, -2, 1f))
        })

        if (running && alternative != null) {
            val label = appLabel(context, alternative)
            add(button(if (o.open) "Use $label instead" else "Open $label", Btn.TONAL) {
                launchApp(this@MainActivity, alternative)
            }.apply { minHeight = dp(48) }, 16)
        }
        isClickable = true
        setOnClickListener { startActivity(PairEditActivity.intent(this@MainActivity, pair.id)) }
    }

    private fun statsRow() = surface(padDp = 0).apply {
        orientation = LinearLayout.HORIZONTAL
        setPadding(0, dp(16), 0, dp(16))
        listOf(
            Settings.STAT_SWITCHED to "Switched",
            Settings.STAT_REDIRECTED to "Redirected",
            Settings.STAT_CONTINUED to "Opened anyway",
        ).forEach { (key, label) ->
            addView(column(Gravity.CENTER_HORIZONTAL).apply {
                addView(txt(settings.stat(key).toString(), 26f, C.TEXT).apply { gravity = Gravity.CENTER },
                    LinearLayout.LayoutParams(-1, -2))
                addView(caption(label).apply { gravity = Gravity.CENTER; setPadding(0, dp(4), 0, 0) },
                    LinearLayout.LayoutParams(-1, -2))
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }
    }

    // ------------------------------------------------------------------ Pairs

    private fun pairsTab(page: LinearLayout) {
        pageTitle(page, "Pairs", "Each app you restrict, and the apps that can take its place.")
        val pairs = settings.pairs
        if (pairs.isNotEmpty()) {
            page.add(group().apply {
                pairs.forEach { pair ->
                    val swaps = pair.swaps.joinToString(", ") { appLabel(context, it.pkg) }
                    addRow(pairRow(pair, swaps), 72)
                }
            })
        }
        page.add(button("Add a pair", Btn.TONAL) {
            startActivity(PairEditActivity.intent(this, null))
        }, if (pairs.isEmpty()) 0 else 16)
        if (settings.enabled && pairs.isNotEmpty()) {
            page.add(footnote("To edit an existing pair, pause Detour first."))
        }
    }

    /** Pair list row: icon, name, the split as a full-width bar, and who it swaps with. */
    private fun pairRow(pair: AppPair, swaps: String) = rowLayout().apply {
        minimumHeight = dp(72)
        setPadding(dp(16), dp(16), dp(16), dp(16))
        gravity = Gravity.TOP
        addView(appIconView(pair.target, 40).apply {
            if (!pair.enabled) alpha = 0.4f
            (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(16)
        })
        addView(column().apply {
            addView(rowLayout().apply {
                addView(txt(appLabel(context, pair.target), 16f), LinearLayout.LayoutParams(0, -2, 1f))
                addView(txt(when {
                    !pair.isComplete -> "Not finished"
                    !pair.enabled -> "Off"
                    else -> "${pair.targetShare}% open"
                }, 13.5f, C.TEXT2))
            })
            add(SharesBar(context).apply {
                set(listOf(pair.targetShare.toFloat() to SegmentColors.TARGET) +
                    pair.swaps.mapIndexed { i, s -> s.share.toFloat() to SegmentColors.swap(i) })
                alpha = if (pair.enabled) 1f else 0.4f
            }, 8)
            add(txt("Swaps with $swaps", 13.5f, C.TEXT2), 8)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        addView(icon(R.drawable.ic_chevron, C.TEXT3, 18).apply {
            (layoutParams as LinearLayout.LayoutParams).apply { marginStart = dp(8); topMargin = dp(11) }
        })
        foreground = android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(C.PRESSED), null, android.graphics.drawable.ColorDrawable(C.TEXT))
        isClickable = true
        setOnClickListener { startActivity(PairEditActivity.intent(this@MainActivity, pair.id)) }
    }

    // ------------------------------------------------------------------ Settings

    private fun settingsTab(page: LinearLayout) {
        pageTitle(page, "Settings")
        val running = settings.enabled

        page.add(group().apply {
            addRow(listRow("Detour", if (running) "Running" else "Paused",
                trailing = toggle(running) { on -> if (on) start() else confirmPause() }.apply {
                    isEnabled = running || canStart()
                }))
        })
        if (!running && !canStart()) {
            page.add(footnote(if (settings.activePairs().isEmpty()) "Add a pair to start." else "Allow the required permissions to start."))
        }

        page.add(sectionLabel("Rules"))
        page.add(group().apply {
            addRow(ruleRow("Pause before opening", "In an open half hour", "${settings.waitSeconds} s") {
                ruleSheet("Pause before opening",
                    "How long you wait before you can continue to a restricted app.",
                    0, 30, settings.waitSeconds, " s") { settings.waitSeconds = it }
            })
            addRow(ruleRow("Ease off", "Restricted apps lose share daily", "${settings.easeOffPerDay} pts/day") {
                ruleSheet("Ease off",
                    "Each day, every restricted app's share drops by this much. The swap apps get the difference.",
                    0, 10, settings.easeOffPerDay, " pts") { settings.easeOffPerDay = it }
            })
            addRow(ruleRow("Never lower than", null, "${settings.easeOffFloor}%") {
                ruleSheet("Never lower than", "Easing off stops at this share.",
                    0, 50, settings.easeOffFloor, "%") { settings.easeOffFloor = it }
            })
        })
        if (running) page.add(footnote("Pause Detour to change the rules."))

        page.add(sectionLabel("Detection"))
        val a11y = Perms.accessibility(this)
        page.add(group().apply {
            addRow(listRow("Instant detection",
                "Uses Accessibility. Optional.",
                trailing = statusValue(if (a11y) C.ACCENT else C.DANGER, if (a11y) "On" else "Off"),
                chevron = true) {
                if (a11y) startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
                else Perms.openAccessibility(this@MainActivity)
            })
        })
        page.add(footnote("Usage access stays on as a backup, so Detour keeps working if Accessibility is turned off."))

        page.add(sectionLabel("Setup"))
        val missing = Perms.missingCount(this)
        page.add(group().apply {
            addRow(listRow("Permissions",
                trailing = if (missing == 0) valueText("All allowed") else statusValue(C.WARN, "$missing missing"),
                chevron = true) { startActivity(Intent(this@MainActivity, PermissionsActivity::class.java)) })
            settings.activePairs().firstOrNull()?.let { first ->
                addRow(listRow("Preview the gate screen", chevron = true) {
                    startActivity(GateActivity.preview(this@MainActivity, first.target!!))
                })
            }
            addRow(listRow("Show the walkthrough again", chevron = true) {
                tab = Tab.TODAY; showTab(tab); content.post { startWalkthrough() }
            })
        })

        page.add(sectionLabel("About"))
        page.add(group().apply {
            addRow(listRow("Version", trailing = valueText(packageManager.getPackageInfo(packageName, 0).versionName ?: "")))
        })
    }

    private fun ruleRow(title: String, subtitle: String?, value: String, onClick: () -> Unit): View {
        val locked = settings.enabled
        return listRow(title, subtitle, trailing = valueText(value), chevron = !locked, enabled = !locked) {
            if (!locked) onClick()
        }
    }

    // ------------------------------------------------------------------ rule sheet

    private fun ruleSheet(title: String, help: String, min: Int, max: Int, value: Int, unit: String, save: (Int) -> Unit) {
        val dialog = Dialog(this)
        var current = value
        val valueView = txt("$value$unit", 40f, C.TEXT).apply {
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        }
        val handle = View(this).apply { background = rounded(C.LINE, 2) }
        val sheet = column().apply {
            background = rounded(C.SURFACE, 28)
            setPadding(dp(24), dp(12), dp(24), dp(24))
            addView(handle, LinearLayout.LayoutParams(dp(36), dp(4)).apply { gravity = Gravity.CENTER_HORIZONTAL })
            add(headline(title), 20)
            add(body(help), 6)
            add(valueView, 20)
            add(SeekBar(context).apply {
                this.min = min; this.max = max; progress = value
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) {
                        current = p; valueView.text = "$p$unit"
                    }
                    override fun onStartTrackingTouch(sb: SeekBar) {}
                    override fun onStopTrackingTouch(sb: SeekBar) {}
                })
            }, 8)
            add(button("Done") { save(current); dialog.dismiss(); showTab(tab) }, 24)
        }
        dialog.setContentView(sheet)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(0))
            setGravity(Gravity.BOTTOM)
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            decorView.setPadding(dp(8), 0, dp(8), dp(12))
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.3f)
        }
        dialog.show()
    }

    // ------------------------------------------------------------------ start / pause

    private fun canStart() = Perms.required(this) && settings.activePairs().isNotEmpty()

    private fun start() {
        if (!canStart()) { showTab(tab); return }
        if (settings.startedAt == 0L) {
            settings.startedAt = System.currentTimeMillis() // easing off counts from today
            settings.seed = Random.nextLong()
        }
        settings.enabled = true
        WatcherService.start(this)
        showTab(tab)
    }

    private fun confirmPause() {
        AlertDialog.Builder(this)
            .setTitle("Pause Detour?")
            .setMessage("Your restricted apps will open normally until you start again.")
            .setNegativeButton("Keep going") { _, _ -> showTab(tab) }
            .setOnCancelListener { showTab(tab) }
            .setPositiveButton("Pause") { _, _ ->
                settings.enabled = false
                WatcherService.stop(this)
                showTab(tab)
            }
            .show()
    }

    // ------------------------------------------------------------------ walkthrough

    private fun startWalkthrough() {
        val steps = mutableListOf<CoachMarks.Step>()
        firstPairCard?.let {
            steps += CoachMarks.Step(it, "This half hour",
                "Each card shows which app this half hour is for, and when Detour rolls again.")
        }
        navItems[Tab.PAIRS]?.let {
            steps += CoachMarks.Step(it, "Your pairs",
                "Add apps to restrict, give each one several swap apps, and set how often each gets the half hour.")
        }
        navItems[Tab.SETTINGS]?.let {
            steps += CoachMarks.Step(it, "Settings",
                "Pause Detour, change the wait before opening, and check permissions.")
        }
        steps += CoachMarks.Step(null, "That's it",
            "Open one of your restricted apps when you're ready. Detour steps in from there.")
        coach = CoachMarks(this, steps) {
            settings.walkthroughDone = true
            walkthroughShowing = false
            coach = null
        }.also { it.show() }
    }
}

package app.detour

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.window.OnBackInvokedDispatcher

/** Create or edit one pair: the restricted app, its swap apps, and their shares. */
class PairEditActivity : Activity() {

    private lateinit var settings: Settings
    private lateinit var draft: AppPair
    private lateinit var original: String
    private var existing = false
    private var locked = false
    private var editor: ShareEditor? = null
    private lateinit var saveButton: android.widget.TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        edgeToEdge()
        settings = Settings(this)
        val saved = settings.pair(intent.getStringExtra(EXTRA_ID))
        existing = saved != null
        draft = saved?.copyDeep() ?: AppPair()
        original = draft.toJson().toString()
        // Editing a running pair mid-block could re-roll it, so existing pairs are locked while Detour runs.
        locked = existing && settings.enabled
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { close() }
        }
        render()
    }

    @Deprecated("Back before Android 13")
    @Suppress("DEPRECATION")
    override fun onBackPressed() = close()

    @Deprecated("Framework result API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val pkg = data?.getStringExtra(AppPickerActivity.EXTRA_PKG) ?: return
        when (requestCode) {
            REQ_TARGET -> { draft.target = pkg; draft.swaps.removeAll { it.pkg == pkg }; render() }
            REQ_SWAP -> { editor?.addSwap(pkg); updateSave() }
        }
    }

    private fun dirty() = draft.toJson().toString() != original

    private fun render() {
        val title = if (existing) appLabel(this, draft.target) else "New pair"
        val root = column()
        root.add(topBar(title) { close() })

        val body = column().apply { setPadding(dp(16), 0, dp(16), dp(24)) }

        if (locked) {
            body.add(column().apply {
                background = rounded(C.WARN_SOFT, 16)
                setPadding(dp(16), dp(14), dp(16), dp(14))
                addView(txt("Pause Detour to change this pair", 15f, C.WARN, medium = true))
                addView(txt("Changing shares in the middle of a half hour could re-roll it.", 14f, C.WARN))
            }, 4)
        }

        body.add(sectionLabel("App to restrict"))
        body.add(group().apply {
            addRow(listRow(
                if (draft.target != null) appLabel(context, draft.target) else "Choose an app",
                subtitle = if (draft.target != null) null else "The app you want to scroll less",
                leading = if (draft.target != null) appIconView(draft.target, 40) else icon(R.drawable.ic_plus, C.ACCENT, 22),
                titleColor = if (draft.target != null) C.TEXT else C.ACCENT,
                chevron = !locked,
                enabled = !locked,
            ) {
                if (!locked) AppPickerActivity.open(this@PairEditActivity, REQ_TARGET, "App to restrict",
                    settings.pairs.filter { it.id != draft.id }.map { it.target })
            })
        })

        body.add(sectionLabel("Who gets the half hour"))
        if (draft.target == null) {
            body.add(caption("Choose the app to restrict first.").apply { setPadding(dp(4), 0, dp(4), 0) })
        } else {
            body.add(caption("Every 30 minutes Detour picks one of these, using these odds.")
                .apply { setPadding(dp(4), 0, dp(4), dp(12)) })
            val e = ShareEditor(this, draft, editable = !locked, onAddSwap = {
                AppPickerActivity.open(this, REQ_SWAP, "Swap app", listOf(draft.target) + draft.swaps.map { it.pkg })
            }, onChanged = { updateSave() })
            editor = e
            body.add(e.view)
            if (settings.easeOffPerDay > 0 && draft.swaps.isNotEmpty()) {
                body.add(caption("${appLabel(this, draft.target)}'s share also drops ${settings.easeOffPerDay} points a day, " +
                    "down to ${settings.easeOffFloor}%. Change this in Settings.").apply { setPadding(dp(4), dp(10), dp(4), 0) })
            }
        }

        if (existing) {
            body.add(sectionLabel("Status"))
            body.add(group().apply {
                addRow(listRow("Active", "Turn off to let ${appLabel(context, draft.target)} open normally.",
                    trailing = toggle(draft.enabled) { draft.enabled = it; updateSave() }.apply { isEnabled = !locked },
                    enabled = !locked))
            })
            if (!locked) body.add(button("Delete pair", Btn.TEXT) { confirmDelete() }.apply { setTextColor(C.DANGER) }, 20)
        }

        val scroll = ScrollView(this).apply { clipToPadding = false; addView(body) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        saveButton = button(if (existing) "Save changes" else "Save pair") { save() }
        if (!locked) root.addView(saveButton, LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(dp(16), dp(8), dp(16), dp(12))
        })
        root.padForSystemBars()
        setContentView(root)
        updateSave()
    }

    private fun updateSave() {
        if (::saveButton.isInitialized) saveButton.setEnabledLook(draft.isComplete && (dirty() || !existing))
    }

    private fun save() {
        if (!draft.isComplete) return
        settings.save(draft)
        finish()
    }

    private fun close() {
        if (!locked && dirty()) {
            AlertDialog.Builder(this)
                .setTitle("Discard changes?")
                .setNegativeButton("Keep editing", null)
                .setPositiveButton("Discard") { _, _ -> finish() }
                .show()
        } else finish()
    }

    private fun confirmDelete() {
        AlertDialog.Builder(this)
            .setTitle("Delete this pair?")
            .setMessage("${appLabel(this, draft.target)} will open normally.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete") { _, _ -> settings.delete(draft.id); finish() }
            .show()
    }

    companion object {
        private const val EXTRA_ID = "id"
        private const val REQ_TARGET = 10
        private const val REQ_SWAP = 11

        fun intent(c: Context, id: String?) = Intent(c, PairEditActivity::class.java).putExtra(EXTRA_ID, id)
    }
}

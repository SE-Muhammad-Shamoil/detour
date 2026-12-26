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
        // Unsaved edits survive Android recreating the screen.
        val restored = savedInstanceState?.getString(KEY_DRAFT)?.let { AppPair.fromJson(org.json.JSONObject(it)) }
        draft = restored ?: saved?.copyDeep() ?: AppPair()
        original = savedInstanceState?.getString(KEY_ORIGINAL) ?: draft.toJson().toString()
        // Editing a running pair mid-block could re-roll it, so existing pairs are locked while Detour runs.
        locked = existing && settings.enabled
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { close() }
        }
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_DRAFT, draft.toJson().toString())
        outState.putString(KEY_ORIGINAL, original)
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
            body.add(rowLayout().apply {
                setPadding(dp(16), dp(4), dp(16), 0)
                addView(icon(R.drawable.ic_lock, C.TEXT2, 16))
                addView(caption("Locked while Detour runs. Pause it in Settings to edit.").apply {
                    setPadding(dp(8), 0, 0, 0)
                })
            })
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
            body.add(caption("Choose the app to restrict first.").apply { setPadding(dp(16), 0, dp(16), 0) })
        } else {
            body.add(caption("Every 30 minutes Detour picks one, using these odds.")
                .apply { setPadding(dp(16), 0, dp(16), dp(12)) })
            val e = ShareEditor(this, draft, editable = !locked, onAddSwap = {
                AppPickerActivity.open(this, REQ_SWAP, "Swap app", listOf(draft.target) + draft.swaps.map { it.pkg })
            }, onChanged = { updateSave() })
            editor = e
            body.add(e.view)
            if (settings.easeOffPerDay > 0 && draft.swaps.isNotEmpty()) {
                body.add(footnote("${appLabel(this, draft.target)} loses ${settings.easeOffPerDay} points a day, down to ${settings.easeOffFloor}%."))
            }
        }

        if (existing) {
            body.add(sectionLabel("Status"))
            body.add(group().apply {
                addRow(listRow("Active", "Turn off to let ${appLabel(context, draft.target)} open normally.",
                    trailing = toggle(draft.enabled) { draft.enabled = it; updateSave() }.apply { isEnabled = !locked },
                    enabled = !locked))
            })
            if (!locked) body.add(button("Delete pair", Btn.TEXT) { confirmDelete() }.apply { setTextColor(C.DANGER) }, 24)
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
        private const val KEY_DRAFT = "draft"
        private const val KEY_ORIGINAL = "original"
        private const val REQ_TARGET = 10
        private const val REQ_SWAP = 11

        fun intent(c: Context, id: String?) = Intent(c, PairEditActivity::class.java).putExtra(EXTRA_ID, id)
    }
}

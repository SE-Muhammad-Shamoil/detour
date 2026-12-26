package app.detour

import android.app.Activity
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import java.util.concurrent.Executors

/** Full-screen, searchable list of launchable apps. Returns the chosen package. */
class AppPickerActivity : Activity() {

    private data class App(val pkg: String, val label: String)

    private var all: List<App> = emptyList()
    private var shown: List<App> = emptyList()
    private val icons = HashMap<String, Drawable?>()
    private lateinit var adapter: Adapter
    private lateinit var search: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        edgeToEdge()
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "Choose an app"
        val exclude = intent.getStringArrayExtra(EXTRA_EXCLUDE)?.toSet() ?: emptySet()

        val root = column()
        root.add(topBar(title))

        search = EditText(this).apply {
            hint = "Search apps"
            textSize = 16f
            setTextColor(C.TEXT)
            setHintTextColor(C.TEXT3)
            background = rounded(0xFFECEAE5.toInt(), 24)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            isSingleLine = true
            setCompoundDrawablesRelativeWithIntrinsicBounds(
                getDrawable(R.drawable.ic_search)?.mutate()?.apply { setTint(C.TEXT3) }, null, null, null
            )
            compoundDrawablePadding = dp(10)
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) = filter(s?.toString().orEmpty())
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        savedInstanceState?.getString(KEY_QUERY)?.let { search.setText(it); search.setSelection(it.length) }
        root.addView(search, LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(dp(16), dp(4), dp(16), dp(12))
        })

        adapter = Adapter()
        val list = ListView(this).apply {
            divider = null
            selector = getDrawable(android.R.color.transparent)
            this.adapter = this@AppPickerActivity.adapter
            setOnItemClickListener { _, _, pos, _ ->
                setResult(RESULT_OK, Intent().putExtra(EXTRA_PKG, shown[pos].pkg))
                finish()
            }
        }
        root.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        root.padForSystemBars()
        setContentView(root)

        // Load labels off the main thread; there can be a few hundred apps.
        Executors.newSingleThreadExecutor().execute {
            val pm = packageManager
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = pm.queryIntentActivities(launcher, 0)
                .map { App(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
                .filter { it.pkg != packageName && it.pkg !in exclude }
                .distinctBy { it.pkg }
                .sortedBy { it.label.lowercase() }
            runOnUiThread { all = apps; filter(search.text.toString()) }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_QUERY, search.text.toString())
    }

    private fun filter(q: String) {
        shown = if (q.isBlank()) all else all.filter { it.label.contains(q.trim(), ignoreCase = true) }
        adapter.notifyDataSetChanged()
    }

    private inner class Adapter : BaseAdapter() {
        override fun getCount() = shown.size
        override fun getItem(position: Int) = shown[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row = (convertView as? LinearLayout) ?: rowLayout().apply {
                minimumHeight = dp(64)
                setPadding(dp(20), dp(10), dp(20), dp(10))
                addView(ImageView(context), LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(16) })
                addView(txt("", 16f))
                background = android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(C.PRESSED), null,
                    android.graphics.drawable.ColorDrawable(C.TEXT)
                )
            }
            val app = shown[position]
            (row.getChildAt(0) as ImageView).setImageDrawable(icons.getOrPut(app.pkg) { appIcon(this@AppPickerActivity, app.pkg) })
            (row.getChildAt(1) as TextView).text = app.label
            return row
        }
    }

    companion object {
        private const val KEY_QUERY = "query"
        const val EXTRA_TITLE = "title"
        const val EXTRA_EXCLUDE = "exclude"
        const val EXTRA_PKG = "pkg"

        @Suppress("DEPRECATION")
        fun open(from: Activity, requestCode: Int, title: String, exclude: Collection<String?>) =
            from.startActivityForResult(
                Intent(from, AppPickerActivity::class.java)
                    .putExtra(EXTRA_TITLE, title)
                    .putExtra(EXTRA_EXCLUDE, exclude.filterNotNull().toTypedArray()),
                requestCode
            )
    }
}

package app.detour

import android.app.Activity
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

/**
 * Edits how a pair's half hours split between its apps.
 * Moving one slider rescales the others so the total stays at 100%.
 * Used by onboarding and the pair screen.
 */
class ShareEditor(
    private val activity: Activity,
    private val pair: AppPair,
    private val editable: Boolean,
    private val onAddSwap: () -> Unit,
    private val onChanged: () -> Unit = {},
) {
    val view: LinearLayout = activity.column()
    private val bar = SharesBar(activity)
    private val percentViews = mutableListOf<TextView>()
    private val sliders = mutableListOf<SeekBar>()
    private var syncing = false

    init { rebuild() }

    private fun values() = IntArray(pair.swaps.size + 1) { if (it == 0) pair.targetShare else pair.swaps[it - 1].share }

    private fun write(v: IntArray) {
        pair.targetShare = v[0]
        pair.swaps.forEachIndexed { i, s -> s.share = v[i + 1] }
    }

    private fun color(i: Int) = if (i == 0) SegmentColors.TARGET else SegmentColors.swap(i - 1)

    /** Adds a swap app and gives it an even share. */
    fun addSwap(pkg: String) {
        if (pkg == pair.target || pair.swaps.any { it.pkg == pkg }) return
        pair.swaps.add(Swap(pkg, 0))
        val v = values()
        Shares.set(v, v.size - 1, 100 / v.size)
        write(v)
        rebuild(); onChanged()
    }

    private fun removeSwap(i: Int) {
        pair.swaps.removeAt(i)
        val v = values()
        Shares.normalize(v)
        write(v)
        rebuild(); onChanged()
    }

    fun rebuild() = with(activity) {
        view.removeAllViews()
        percentViews.clear(); sliders.clear()

        view.add(bar)
        val g = group()
        val apps = listOf(pair.target) + pair.swaps.map { it.pkg }
        apps.forEachIndexed { i, pkg ->
            g.addRow(shareRow(i, pkg))
        }
        if (editable) {
            g.addRow(listRow(
                if (pair.swaps.isEmpty()) "Add a swap app" else "Add another swap app",
                leading = icon(R.drawable.ic_plus, C.ACCENT, 22),
                titleColor = C.ACCENT,
            ) { onAddSwap() })
        }
        view.add(g, 14)
        refresh()
    }

    private fun shareRow(i: Int, pkg: String?) = with(activity) {
        column().apply {
            setPadding(dp(16), dp(14), dp(8), dp(6))
            add(rowLayout().apply {
                addView(dot(color(i)))
                addView(appIconView(pkg, 32).apply {
                    (layoutParams as LinearLayout.LayoutParams).apply { marginStart = dp(12); marginEnd = dp(12) }
                })
                addView(column().apply {
                    addView(txt(appLabel(context, pkg), 16f))
                    addView(caption(if (i == 0) "The app you're restricting" else "Swap app"))
                }, LinearLayout.LayoutParams(0, -2, 1f))
                val pct = txt("", 17f, C.TEXT, medium = true).apply { gravity = Gravity.END; minWidth = dp(52) }
                percentViews += pct
                addView(pct)
                if (editable && i > 0) addView(iconButton(R.drawable.ic_close, "Remove", C.TEXT3) { removeSwap(i - 1) })
                else addView(android.view.View(context), LinearLayout.LayoutParams(dp(12), 1))
            })
            val slider = SeekBar(context).apply {
                max = 100
                isEnabled = editable && pair.swaps.isNotEmpty()
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) {
                        if (!fromUser || syncing) return
                        val v = values()
                        Shares.set(v, i, p)
                        write(v)
                        refresh()
                    }
                    override fun onStartTrackingTouch(sb: SeekBar) {}
                    override fun onStopTrackingTouch(sb: SeekBar) = onChanged()
                })
            }
            sliders += slider
            add(slider, 4)
        }
    }

    /** Push the current numbers into the bar, labels and sliders. */
    private fun refresh() {
        val v = values()
        syncing = true
        v.forEachIndexed { i, share ->
            percentViews.getOrNull(i)?.text = "$share%"
            sliders.getOrNull(i)?.progress = share
        }
        syncing = false
        bar.set(v.mapIndexed { i, share -> share.toFloat() to color(i) })
    }
}

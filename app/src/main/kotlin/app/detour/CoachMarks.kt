package app.detour

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout

/**
 * A short guided tour: dims the screen, spotlights one view at a time,
 * and shows a card with what it's for. A step with no target shows the card centred.
 */
class CoachMarks(
    private val activity: Activity,
    private val steps: List<Step>,
    private val onDone: () -> Unit,
) {
    data class Step(val target: View?, val title: String, val body: String)

    private val overlay = Overlay()
    private var index = 0

    fun show() {
        val decor = activity.window.decorView as ViewGroup
        decor.addView(overlay, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        overlay.alpha = 0f
        overlay.animate().alpha(1f).setDuration(180).start()
        go(0)
    }

    private fun go(i: Int) {
        index = i
        val step = steps[i]
        overlay.spot = step.target?.let { t ->
            val loc = IntArray(2).also { t.getLocationInWindow(it) }
            val pad = activity.dpf(6f)
            RectF(loc[0] - pad, loc[1] - pad, loc[0] + t.width + pad, loc[1] + t.height + pad)
        }
        overlay.setCard(card(step, i))
    }

    /** Re-measure the spotlight after the screen changes size (rotation, split screen). */
    fun relayout() {
        if (overlay.parent != null) go(index)
    }

    private fun dismiss() {
        overlay.animate().alpha(0f).setDuration(150).withEndAction {
            (overlay.parent as? ViewGroup)?.removeView(overlay)
            onDone()
        }.start()
    }

    private fun card(step: Step, i: Int) = with(activity) {
        val last = i == steps.size - 1
        column().apply {
            background = rounded(C.SURFACE, 20)
            setPadding(dp(20), dp(18), dp(20), dp(12))
            elevation = dpf(8f)
            add(caption("${i + 1} of ${steps.size}").apply { setTextColor(C.TEXT3) })
            add(headline(step.title), 6)
            add(body(step.body), 6)
            add(rowLayout().apply {
                if (!last) addView(button("Skip", Btn.TEXT) { dismiss() }.apply { minHeight = dp(44) })
                addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
                addView(button(if (last) "Got it" else "Next") { if (last) dismiss() else go(i + 1) }.apply {
                    minHeight = dp(44); setPadding(dp(22), 0, dp(22), 0)
                })
            }, 14)
        }
    }

    /** Full-screen layer: dim everywhere except a rounded spotlight; swallows touches. */
    private inner class Overlay : FrameLayout(activity) {
        var spot: RectF? = null
            set(v) { field = v; invalidate() }
        private val dim = Paint().apply { color = 0x99121212.toInt() }
        private val clear = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = activity.dpf(2f); color = 0xFFFFFFFF.toInt()
        }
        private var card: View? = null

        init {
            setWillNotDraw(false)
            setLayerType(LAYER_TYPE_HARDWARE, null)
            isClickable = true
            isFocusable = true
        }

        fun setCard(v: View) {
            card?.let { removeView(it) }
            card = v
            val margin = activity.dp(16)
            addView(v, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                setMargins(margin, 0, margin, 0)
                gravity = Gravity.TOP
            })
            v.alpha = 0f
            v.post { place(v); v.animate().alpha(1f).setDuration(160).start() }
        }

        /** Put the card below the spotlight if it's in the top half, otherwise above it. */
        private fun place(v: View) {
            val s = spot
            val gap = activity.dpf(14f)
            v.y = when {
                s == null -> (height - v.height) / 2f
                s.centerY() < height / 2f -> s.bottom + gap
                else -> s.top - gap - v.height
            }.coerceIn(activity.dpf(24f), (height - v.height - activity.dpf(24f)).coerceAtLeast(0f))
        }

        override fun onDraw(canvas: Canvas) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dim)
            spot?.let {
                val r = activity.dpf(20f)
                canvas.drawRoundRect(it, r, r, clear)
                canvas.drawRoundRect(it, r, r, ring)
            }
        }
    }
}

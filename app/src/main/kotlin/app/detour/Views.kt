package app.detour

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.ceil
import kotlin.math.min

/** Thin progress line showing how much of the current block has passed. */
class BarView(context: Context) : View(context) {
    var progress = 0f
        set(v) { field = v.coerceIn(0f, 1f); invalidate() }
    var color = C.ACCENT
        set(v) { field = v; invalidate() }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    override fun onMeasure(w: Int, h: Int) =
        setMeasuredDimension(MeasureSpec.getSize(w), context.dp(4))

    override fun onDraw(canvas: Canvas) {
        val r = height / 2f
        paint.color = C.LINE
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(rect, r, r, paint)
        paint.color = color
        rect.right = width * progress
        if (rect.right > 0) canvas.drawRoundRect(rect, r, r, paint)
    }
}

/** Countdown ring for the gate. Drains smoothly, then shows a check. */
class RingView(context: Context) : View(context) {
    private var fraction = 0f      // 0 = full time left, 1 = done
    private var seconds = 0
    private var animator: ValueAnimator? = null

    private val stroke = context.dpf(6f)
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = stroke; color = C.LINE
    }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = stroke; color = C.ACCENT; strokeCap = Paint.Cap.ROUND
    }
    private val number = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = C.TEXT; textAlign = Paint.Align.CENTER
        textSize = context.dpf(44f)
        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    }
    private val unit = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = C.TEXT3; textAlign = Paint.Align.CENTER; textSize = context.dpf(13f)
    }
    private val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = context.dpf(4f); color = C.ACCENT
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val oval = RectF()
    private val check = Path()

    fun start(totalSeconds: Int, onDone: () -> Unit) {
        animator?.cancel()
        seconds = totalSeconds
        if (totalSeconds <= 0) { fraction = 1f; invalidate(); onDone(); return }
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = totalSeconds * 1000L
            interpolator = LinearInterpolator()
            addUpdateListener { fraction = it.animatedValue as Float; invalidate() }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: android.animation.Animator) { fraction = 1f; invalidate(); onDone() }
            })
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val size = min(width, height).toFloat()
        val cx = width / 2f; val cy = height / 2f
        val r = size / 2f - stroke
        oval.set(cx - r, cy - r, cx + r, cy + r)
        canvas.drawOval(oval, track)
        if (fraction < 1f) {
            canvas.drawArc(oval, -90f, 360f * (1f - fraction), false, arc)
            val left = ceil(seconds * (1f - fraction)).toInt().coerceAtLeast(1)
            canvas.drawText(left.toString(), cx, cy + number.textSize * 0.25f, number)
            canvas.drawText("seconds", cx, cy + number.textSize * 0.25f + unit.textSize * 1.8f, unit)
        } else {
            canvas.drawOval(oval, arc)
            val s = r * 0.32f
            check.reset()
            check.moveTo(cx - s, cy + s * 0.05f)
            check.lineTo(cx - s * 0.3f, cy + s * 0.7f)
            check.lineTo(cx + s, cy - s * 0.6f)
            canvas.drawPath(check, tick)
        }
    }
}

/** Stacked bar showing how the half hours split between the apps of a pair. */
class SharesBar(context: Context) : View(context) {
    private var parts: List<kotlin.Pair<Float, Int>> = emptyList()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val clip = Path()
    private val gap = context.dpf(2f)

    /** [shares] as (share, colour). */
    fun set(shares: List<kotlin.Pair<Float, Int>>) { parts = shares; invalidate() }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), context.dp(12))

    override fun onDraw(canvas: Canvas) {
        val total = parts.sumOf { it.first.toDouble() }.toFloat()
        val r = height / 2f
        clip.reset()
        clip.addRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clip)
        if (total <= 0f) {
            paint.color = C.LINE; canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        } else {
            var x = 0f
            val visible = parts.filter { it.first > 0f }
            visible.forEachIndexed { i, (share, color) ->
                val w = width * share / total
                paint.color = color
                rect.set(x, 0f, x + w - if (i < visible.size - 1) gap else 0f, height.toFloat())
                canvas.drawRect(rect, paint)
                x += w
            }
        }
        canvas.restore()
    }
}

/** Switch drawn to match the design system: solid track, white knob, short slide animation. */
class ToggleView(context: Context, checked: Boolean, private val onChange: (Boolean) -> Unit) : View(context) {
    var checked = checked
        private set
    private var pos = if (checked) 1f else 0f
    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.SURFACE }
    private val rect = RectF()

    init {
        isClickable = true
        isFocusable = true
        contentDescription = "Toggle"
        setOnClickListener { set(!this.checked, notify = true) }
    }

    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        alpha = if (enabled) 1f else 0.4f
    }

    fun set(value: Boolean, notify: Boolean = false) {
        checked = value
        ValueAnimator.ofFloat(pos, if (value) 1f else 0f).apply {
            duration = 160
            addUpdateListener { pos = it.animatedValue as Float; invalidate() }
            start()
        }
        if (notify) onChange(value)
    }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(context.dp(48), context.dp(28))

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat(); val w = width.toFloat()
        track.color = blend(0xFFCFCBC4.toInt(), C.ACCENT, pos)
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, h / 2, h / 2, track)
        val inset = context.dpf(3f)
        val r = h / 2 - inset
        val cx = inset + r + (w - 2 * (inset + r)) * pos
        canvas.drawCircle(cx, h / 2, r, knob)
    }

    private fun blend(a: Int, b: Int, t: Float): Int {
        fun ch(shift: Int) = (((a shr shift) and 0xFF) * (1 - t) + ((b shr shift) and 0xFF) * t).toInt()
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }
}

/**
 * Today's 48 half hours as a row of bars. Each bar is coloured by what that half hour went to;
 * the current one is outlined; future ones stay blank so the schedule can't be planned around.
 */
class DayStrip(context: Context) : View(context) {
    private var colors: IntArray = IntArray(48) { C.LINE }
    private var current = -1
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = context.dpf(1.5f); color = C.TEXT
    }
    private val rect = RectF()

    fun set(colors: IntArray, current: Int) { this.colors = colors; this.current = current; invalidate() }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), context.dp(24))

    override fun onDraw(canvas: Canvas) {
        val n = colors.size
        val gap = context.dpf(2f)
        val bw = (width - gap * (n - 1)) / n
        val r = context.dpf(2f)
        for (i in 0 until n) {
            val x = i * (bw + gap)
            rect.set(x, 0f, x + bw, height.toFloat())
            paint.color = colors[i]
            canvas.drawRoundRect(rect, r, r, paint)
            if (i == current) {
                rect.inset(-context.dpf(1.5f), -context.dpf(1.5f))
                canvas.drawRoundRect(rect, r + 1, r + 1, ring)
            }
        }
    }
}

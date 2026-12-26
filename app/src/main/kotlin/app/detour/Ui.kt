package app.detour

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Design system. Light only.
 * Warm off-white page, white grouped surfaces, one accent, medium-weight type.
 */
object C {
    val BG = 0xFFF6F5F2.toInt()
    val SURFACE = 0xFFFFFFFF.toInt()
    val TEXT = 0xFF1B1B1A.toInt()
    val TEXT2 = 0xFF66645F.toInt()
    val TEXT3 = 0xFF9C9A94.toInt()
    val LINE = 0xFFE8E5DF.toInt()
    val ACCENT = 0xFF1F6B52.toInt()
    val ACCENT_SOFT = 0xFFE4EFEA.toInt()
    val WARN = 0xFF8A5300.toInt()
    val WARN_SOFT = 0xFFFAEFD9.toInt()
    val PRESSED = 0x14000000
    val DANGER = 0xFFB3261E.toInt()
    val DANGER_SOFT = 0xFFFCEBE9.toInt()
    val GOOD_SOFT = 0xFFE4EFEA.toInt()
}

private val MEDIUM: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
fun Context.dpf(v: Float): Float = v * resources.displayMetrics.density

fun Context.txt(s: CharSequence, size: Float = 16f, color: Int = C.TEXT, medium: Boolean = false) =
    TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        if (medium) typeface = MEDIUM
        setLineSpacing(0f, 1.15f)
    }

// ---- Type scale
fun Context.largeTitle(s: String) = txt(s, 28f, medium = true).apply { letterSpacing = -0.01f }
fun Context.headline(s: String) = txt(s, 20f, medium = true)
fun Context.body(s: String) = txt(s, 15f, C.TEXT2)
fun Context.caption(s: String) = txt(s, 13f, C.TEXT2)
fun Context.sectionLabel(s: String) = txt(s, 13f, C.TEXT2, medium = true).apply {
    setPadding(dp(16), dp(24), dp(16), dp(8))
}

fun Context.rounded(color: Int, radiusDp: Int, strokeColor: Int? = null) = GradientDrawable().apply {
    cornerRadius = dpf(radiusDp.toFloat())
    setColor(color)
    if (strokeColor != null) setStroke(dp(1), strokeColor)
}

private fun Context.ripple(content: Drawable?, mask: Drawable? = content) =
    RippleDrawable(ColorStateList.valueOf(C.PRESSED), content, mask)

// ---- Buttons
enum class Btn { FILLED, TONAL, TEXT }

fun Context.button(label: String, style: Btn = Btn.FILLED, onClick: () -> Unit): TextView =
    txt(label, 16f, medium = true).apply {
        gravity = Gravity.CENTER
        minHeight = dp(52)
        setPadding(dp(20), 0, dp(20), 0)
        val (bg, fg) = when (style) {
            Btn.FILLED -> C.ACCENT to C.SURFACE
            Btn.TONAL -> C.ACCENT_SOFT to C.ACCENT
            Btn.TEXT -> android.graphics.Color.TRANSPARENT to C.TEXT2
        }
        setTextColor(fg)
        background = ripple(rounded(bg, 26), rounded(C.TEXT, 26))
        isClickable = true
        setOnClickListener { if (isEnabled) onClick() }
    }

fun View.setEnabledLook(enabled: Boolean) {
    isEnabled = enabled
    alpha = if (enabled) 1f else 0.38f
}

// ---- Icons
fun Context.icon(res: Int, tint: Int = C.TEXT3, sizeDp: Int = 20) = ImageView(this).apply {
    setImageResource(res)
    imageTintList = ColorStateList.valueOf(tint)
    layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
}

fun Context.appIconView(pkg: String?, sizeDp: Int) = ImageView(this).apply {
    setImageDrawable(appIcon(this@appIconView, pkg))
    layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
}

fun appIcon(context: Context, pkg: String?): Drawable? = try {
    pkg?.let { context.packageManager.getApplicationIcon(it) }
} catch (_: PackageManager.NameNotFoundException) {
    null
}

// ---- Layout
fun Context.column(gravity: Int = Gravity.NO_GRAVITY) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    this.gravity = gravity
}

fun Context.rowLayout() = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
}

fun Context.space(dp: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(dp)) }

/** Adds [v] full-width with a top margin. */
fun <T : View> LinearLayout.add(v: T, topDp: Int = 0): T {
    val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    lp.topMargin = context.dp(topDp)
    addView(v, lp)
    return v
}

/** White rounded surface. */
fun Context.surface(padDp: Int = 16) = column().apply {
    background = rounded(C.SURFACE, 20)
    setPadding(dp(padDp), dp(padDp), dp(padDp), dp(padDp))
}

/** A grouped list, like a settings section. Use [addRow] to fill it. */
fun Context.group() = column().apply {
    background = rounded(C.SURFACE, 20)
    clipToOutline = true
}

fun LinearLayout.addRow(row: View, dividerInsetDp: Int = 16) {
    if (childCount > 0) {
        val line = View(context).apply { setBackgroundColor(C.LINE) }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
        lp.marginStart = context.dp(dividerInsetDp)
        addView(line, lp)
    }
    add(row)
}

/** A list row: optional leading view, title + subtitle, optional trailing view, optional chevron. */
fun Context.listRow(
    title: String,
    subtitle: String? = null,
    leading: View? = null,
    trailing: View? = null,
    chevron: Boolean = false,
    enabled: Boolean = true,
    titleColor: Int = C.TEXT,
    onClick: (() -> Unit)? = null,
) = rowLayout().apply {
    minimumHeight = dp(56)
    setPadding(dp(16), dp(12), dp(16), dp(12))
    if (leading != null) {
        addView(leading)
        (leading.layoutParams as LinearLayout.LayoutParams).marginEnd = dp(14)
    }
    val labels = column().apply {
        addView(txt(title, 16f, titleColor))
        if (subtitle != null) addView(txt(subtitle, 13.5f, C.TEXT2).apply { setPadding(0, dp(2), 0, 0) })
    }
    addView(labels, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    if (trailing != null) {
        addView(trailing)
        (trailing.layoutParams as? LinearLayout.LayoutParams)?.marginStart = dp(12)
    }
    if (chevron) addView(icon(R.drawable.ic_chevron, C.TEXT3, 18).apply {
        (layoutParams as LinearLayout.LayoutParams).marginStart = dp(6)
    })
    if (onClick != null) {
        foreground = ripple(null, android.graphics.drawable.ColorDrawable(C.TEXT))
        isClickable = enabled
        setOnClickListener { onClick() }
    }
    if (!enabled) alpha = 0.45f
}

/**
 * Spacing grid (all multiples of 4dp):
 * - page margin 16; large titles sit on that edge
 * - card padding 16, so text inside cards starts 32 from the screen edge
 * - section labels and footnotes are inset 16, so they line up with that text
 */
fun Context.footnote(s: String) = caption(s).apply { setPadding(dp(16), dp(8), dp(16), 0) }

/**
 * A status line in the style of system settings: a small coloured dot, a short title,
 * one plain sentence, and an optional text action. Used instead of coloured warning boxes.
 */
fun Context.noticeRow(dotColor: Int, title: String, text: String, action: String?, onAction: (() -> Unit)?) =
    group().apply {
        addRow(rowLayout().apply {
            minimumHeight = dp(56)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            gravity = Gravity.TOP
            addView(dot(dotColor, 8).apply {
                (layoutParams as LinearLayout.LayoutParams).apply { topMargin = dp(7); marginEnd = dp(12) }
            })
            addView(column().apply {
                addView(txt(title, 16f))
                addView(txt(text, 13.5f, C.TEXT2).apply { setPadding(0, dp(2), 0, 0) })
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (action != null) addView(txt(action, 15f, C.ACCENT, medium = true).apply {
                setPadding(dp(12), dp(2), 0, dp(2))
            })
            if (onAction != null) {
                foreground = RippleDrawable(ColorStateList.valueOf(C.PRESSED), null, android.graphics.drawable.ColorDrawable(C.TEXT))
                isClickable = true
                setOnClickListener { onAction() }
            }
        })
    }

/** Trailing "status" for list rows: a small dot plus plain text, instead of a coloured pill. */
fun Context.statusValue(dotColor: Int, text: String) = rowLayout().apply {
    addView(dot(dotColor, 8))
    addView(txt(text, 15f, C.TEXT2).apply { setPadding(dp(8), 0, 0, 0) })
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
}

/** Right-aligned value text for list rows. */
fun Context.valueText(s: String, color: Int = C.TEXT2) = txt(s, 15f, color).apply {
    maxLines = 1
    ellipsize = TextUtils.TruncateAt.END
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
}

/** Small pill, e.g. "Allowed" or "Allow". */
fun Context.pill(label: String, bg: Int, fg: Int) = txt(label, 13.5f, fg, medium = true).apply {
    background = rounded(bg, 14)
    setPadding(dp(12), dp(6), dp(12), dp(6))
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
}

/** Top bar with a back arrow and a title, for secondary screens. */
fun Activity.topBar(title: String, onBack: () -> Unit = { finish() }) = rowLayout().apply {
    minimumHeight = dp(56)
    setPadding(dp(4), 0, dp(16), 0)
    addView(iconButton(R.drawable.ic_back, "Back", C.TEXT) { onBack() })
    addView(txt(title, 20f, medium = true).apply {
        setPadding(dp(8), 0, 0, 0)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    })
}

/** 48dp round touch target holding a 24dp icon, with a bounded ripple. */
fun Context.iconButton(res: Int, description: String, tint: Int = C.TEXT2, onClick: () -> Unit) =
    FrameLayout(this).apply {
        addView(icon(res, tint, 24), FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
        background = RippleDrawable(
            ColorStateList.valueOf(C.PRESSED), null,
            android.graphics.drawable.ShapeDrawable(android.graphics.drawable.shapes.OvalShape())
        )
        isClickable = true
        contentDescription = description
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
    }

/** Switch in the design system's style. */
fun Context.toggle(checked: Boolean, onChange: (Boolean) -> Unit) = ToggleView(this, checked, onChange).apply {
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
}

/** Colours for share segments: the restricted app is warm grey, swaps get greens and blues. */
object SegmentColors {
    val TARGET = 0xFFCFCAC1.toInt()
    private val SWAPS = intArrayOf(
        0xFF1F6B52.toInt(), 0xFF5E9E85.toInt(), 0xFF2F5878.toInt(), 0xFF8FBFAA.toInt(), 0xFF6D8FAE.toInt(),
    )
    fun swap(i: Int) = SWAPS[i % SWAPS.size]
}

fun Context.dot(color: Int, sizeDp: Int = 10) = View(this).apply {
    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }
    layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
}

/** Pads [this] by the system bars so content never sits under them (edge-to-edge safe). */
fun View.padForSystemBars() {
    val l = paddingLeft; val t = paddingTop; val r = paddingRight; val b = paddingBottom
    setOnApplyWindowInsetsListener { v, ins ->
        @Suppress("DEPRECATION")
        v.setPadding(
            l + ins.systemWindowInsetLeft, t + ins.systemWindowInsetTop,
            r + ins.systemWindowInsetRight, b + ins.systemWindowInsetBottom,
        )
        ins
    }
    requestApplyInsets()
}

// ---- App helpers
fun appLabel(context: Context, pkg: String?): String {
    if (pkg == null) return "Not chosen"
    return try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        pkg
    }
}

fun launchApp(context: Context, pkg: String?): Boolean {
    val intent = pkg?.let { context.packageManager.getLaunchIntentForPackage(it) } ?: return false
    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    return true
}

fun goHome(context: Context) {
    context.startActivity(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

fun minutesLeftLabel(now: Long = System.currentTimeMillis()): String {
    val mins = ((Schedule.blockEnd(now) - now) / 60_000L).toInt() + 1
    return if (mins <= 1) "Under a minute left" else "$mins min left"
}

/** Draw behind the status and navigation bars with dark icons; content pads itself via [padForSystemBars]. */
@Suppress("DEPRECATION")
fun Activity.edgeToEdge() {
    window.statusBarColor = android.graphics.Color.TRANSPARENT
    window.navigationBarColor = android.graphics.Color.TRANSPARENT
    if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
    window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR)
}

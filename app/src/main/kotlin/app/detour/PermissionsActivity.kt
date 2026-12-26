package app.detour

import android.app.Activity
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView

/** Each permission, why it's needed, and a way to allow it. */
class PermissionsActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        edgeToEdge()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        render()
    }

    private fun render() {
        val root = column()
        root.add(topBar("Permissions"))
        val body = column().apply { setPadding(dp(16), 0, dp(16), dp(32)) }
        body.add(body("Accessibility is optional, so banking apps keep working.")
            .apply { setPadding(dp(16), dp(4), dp(16), 0) })
        permissionSections(body)
        root.addView(ScrollView(this).apply { clipToPadding = false; addView(body) }, LinearLayout.LayoutParams(-1, 0, 1f))
        root.padForSystemBars()
        setContentView(root)
    }
}

/** The permission groups, shared by onboarding and the Permissions screen. */
fun Activity.permissionSections(into: LinearLayout) {
    fun row(title: String, why: String, granted: Boolean, allow: () -> Unit) = listRow(
        title, why,
        trailing = if (granted) icon(R.drawable.ic_check, C.ACCENT, 20)
            else txt("Allow", 15f, C.ACCENT, medium = true).apply {
                layoutParams = LinearLayout.LayoutParams(-2, -2)
            },
        onClick = if (granted) null else allow,
    )

    into.add(sectionLabel("Required"))
    into.add(group().apply {
        addRow(row("Usage access", "Lets Detour see which app is open.", Perms.usage(context)) { Perms.openUsage(this@permissionSections) })
        addRow(row("Display over other apps", "Lets Detour show its screen over the app you restricted.",
            Perms.overlay(context)) { Perms.openOverlay(this@permissionSections) })
    })

    into.add(sectionLabel("Recommended"))
    into.add(group().apply {
        addRow(row("Notifications", "Shows the current half hour, so you don't open the app to check.",
            Perms.notifications(context)) { Perms.openNotifications(this@permissionSections) })
        addRow(row("Unrestricted battery", "Stops the phone from closing Detour in the background.",
            Perms.battery(context)) { Perms.openBattery(this@permissionSections) })
    })

    into.add(sectionLabel("Optional"))
    into.add(group().apply {
        addRow(row("Instant detection", "Uses Accessibility so the app never shows before Detour. " +
            "Usage access takes over if you turn it off.", Perms.accessibility(context)) {
            Perms.openAccessibility(this@permissionSections)
        })
    })

    if (Perms.isXiaomi) {
        into.add(sectionLabel("Xiaomi settings"))
        into.add(group().apply {
            addRow(listRow("Autostart", "Lets Detour restart after a reboot.", chevron = true) {
                Perms.openXiaomiAutostart(this@permissionSections)
            })
            addRow(listRow("Pop-ups in the background",
                "Turn on \"Display pop-up windows while running in the background\".", chevron = true) {
                Perms.openXiaomiPermissions(this@permissionSections)
            })
        })
        into.add(footnote("Detour can't check these two, so make sure both are on."))
    }
}

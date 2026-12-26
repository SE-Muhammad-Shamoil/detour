package app.detour

import android.Manifest
import android.app.Activity
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings as SysSettings

/** Permission checks and the screens that grant them. */
object Perms {
    @Suppress("DEPRECATION")
    fun usage(c: Context) = c.getSystemService(AppOpsManager::class.java).unsafeCheckOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName
    ) == AppOpsManager.MODE_ALLOWED

    fun overlay(c: Context) = SysSettings.canDrawOverlays(c)

    fun notifications(c: Context) = Build.VERSION.SDK_INT < 33 ||
        c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun battery(c: Context) =
        c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

    /** Optional instant detection: is our Accessibility service turned on? */
    fun accessibility(c: Context): Boolean {
        val enabled = SysSettings.Secure.getString(c.contentResolver, SysSettings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val me = ComponentName(c, DetourAccessibilityService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    /** Explain exactly what Accessibility is used for before sending the user to turn it on. */
    fun openAccessibility(a: Activity) {
        android.app.AlertDialog.Builder(a)
            .setTitle("Turn on instant detection?")
            .setMessage(
                "Detour uses Accessibility only to notice which app is in front, so it can step in the moment " +
                    "you open an app you restricted.\n\nIt never reads what's on screen, types, or taps anything.\n\n" +
                    "Some banking apps ask you to turn Accessibility off. If you do, Detour keeps working with Usage access, " +
                    "just a split second slower.\n\nOn the next screen, find \"Detour instant detection\" and turn it on."
            )
            .setNegativeButton("Not now", null)
            .setPositiveButton("Open settings") { _, _ ->
                a.startActivity(Intent(SysSettings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            .show()
    }

    /** The two Detour can't work without. */
    fun required(c: Context) = usage(c) && overlay(c)

    fun missingCount(c: Context) = listOf(usage(c), overlay(c), notifications(c), battery(c)).count { !it }

    val isXiaomi: Boolean
        get() = Build.MANUFACTURER.equals("xiaomi", true) ||
            Build.BRAND.lowercase().let { it == "redmi" || it == "poco" || it == "xiaomi" }

    private fun pkgUri(c: Context) = Uri.parse("package:${c.packageName}")

    fun openUsage(a: Activity) = a.startActivity(Intent(SysSettings.ACTION_USAGE_ACCESS_SETTINGS))

    fun openOverlay(a: Activity) =
        a.startActivity(Intent(SysSettings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri(a)))

    fun openNotifications(a: Activity) {
        if (Build.VERSION.SDK_INT >= 33) {
            a.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        } else {
            a.startActivity(
                Intent(SysSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(SysSettings.EXTRA_APP_PACKAGE, a.packageName)
            )
        }
    }

    fun openBattery(a: Activity) =
        a.startActivity(Intent(SysSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkgUri(a)))

    /** MIUI: "Display pop-up windows while running in the background" lives here. */
    fun openXiaomiPermissions(a: Activity) = tryOrAppInfo(a,
        Intent("miui.intent.action.APP_PERM_EDITOR")
            .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
            .putExtra("extra_pkgname", a.packageName)
    )

    fun openXiaomiAutostart(a: Activity) = tryOrAppInfo(a,
        Intent().setComponent(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
        )
    )

    private fun tryOrAppInfo(a: Activity, intent: Intent) {
        try {
            a.startActivity(intent)
        } catch (_: Exception) {
            a.startActivity(Intent(SysSettings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri(a)))
        }
    }
}

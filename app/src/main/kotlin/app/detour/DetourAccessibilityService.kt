package app.detour

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Optional instant detection. Listens only for "a new window came to the front"
 * and reads the package name. It never reads screen content, types or taps.
 *
 * If the user turns it off (some banking apps ask for that) and forgets to turn it back on,
 * [WatcherService] keeps detecting apps with Usage Access, just slightly slower.
 */
class DetourAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        running = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        Gatekeeper.onForeground(this, pkg)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        running = false
        super.onDestroy()
    }

    companion object {
        /** True while the system has the service bound. */
        @Volatile var running = false
    }
}

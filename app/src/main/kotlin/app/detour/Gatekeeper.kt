package app.detour

import android.content.Context
import android.content.Intent

/**
 * Decides whether to show the gate when an app comes to the front.
 * Fed by either detector: the Accessibility service (instant, optional)
 * or the Usage Access poller (always available fallback).
 */
object Gatekeeper {
    private const val DEBOUNCE_MS = 1_500L
    @Volatile private var lastGateLaunch = 0L

    fun onForeground(context: Context, fg: String) {
        if (fg == context.packageName) return // our own gate or settings screen
        val settings = Settings(context)
        if (!settings.enabled) return

        // Left the app they waited for: the next open goes through the gate again.
        if (fg != Session.passPkg) Session.passPkg = null

        val pair = settings.pairFor(fg) ?: return
        val now = System.currentTimeMillis()
        if (Schedule.outcome(settings, pair, now).open && Session.passPkg == fg) return
        if (now - lastGateLaunch < DEBOUNCE_MS) return

        lastGateLaunch = now
        Session.passPkg = null
        context.startActivity(
            GateActivity.intent(context, fg)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        )
    }
}

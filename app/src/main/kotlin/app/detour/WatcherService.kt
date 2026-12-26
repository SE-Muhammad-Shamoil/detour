package app.detour

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager

/**
 * Watches which app is in front using Usage Access (no Accessibility service),
 * and brings up the gate when the restricted app opens.
 */
class WatcherService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var settings: Settings
    private lateinit var usm: UsageStatsManager
    private lateinit var power: PowerManager

    private var lastForeground: String? = null
    private var notifiedKey = ""

    private val tick = object : Runnable {
        override fun run() {
            val interactive = power.isInteractive
            if (interactive) check()
            // Poll fast only while the screen is on, to keep battery use low.
            val fast = interactive && !DetourAccessibilityService.running
            handler.postDelayed(this, if (fast) POLL_MS else IDLE_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        usm = getSystemService(USAGE_STATS_SERVICE) as UsageStatsManager
        power = getSystemService(POWER_SERVICE) as PowerManager
        createChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || !settings.enabled) {
            stopSelf()
            return START_NOT_STICKY
        }
        val n = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
        handler.removeCallbacks(tick)
        handler.post(tick)
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun check() {
        val now = System.currentTimeMillis()
        refreshNotificationIfNeeded(now)
        // With Accessibility on, that service reports apps instantly; polling is only the fallback.
        if (DetourAccessibilityService.running) return
        val fg = currentForeground(now) ?: return
        Gatekeeper.onForeground(this, fg)
    }

    /** The package of the most recently resumed activity, from usage events. */
    private fun currentForeground(now: Long): String? {
        val events = usm.queryEvents(now - LOOKBACK_MS, now)
        val e = UsageEvents.Event()
        var latest: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) latest = e.packageName
        }
        if (latest != null) lastForeground = latest
        return lastForeground
    }

    private fun refreshNotificationIfNeeded(now: Long) {
        // Re-post when the half hour changes or any pair's outcome changes (e.g. a lock).
        val key = Schedule.blockIndex(now).toString() + settings.activePairs().joinToString { p ->
            Schedule.outcome(settings, p, now).let { "${p.id}:${it.open}:${it.swap}:${it.locked}" }
        }
        if (key == notifiedKey) return
        notifiedKey = key
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val now = System.currentTimeMillis()
        val until = Schedule.formatTime(Schedule.blockEnd(now))
        val lines = settings.activePairs().map { p ->
            val o = Schedule.outcome(settings, p, now)
            val t = appLabel(this, p.target)
            if (o.open) "$t is open" else "${appLabel(this, o.swap)} time · $t is taking a break"
        }
        val title = when (lines.size) {
            0 -> "No active pairs"
            1 -> lines[0] + " until $until"
            else -> "Until $until"
        }
        val text = if (lines.size <= 1) "Next roll at $until." else lines.joinToString(" · ")
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val style = if (lines.size > 1) Notification.InboxStyle().also { st -> lines.forEach { st.addLine(it) } }
        else Notification.BigTextStyle().bigText(text)
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(style)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    companion object {
        const val ACTION_STOP = "app.detour.STOP"
        private const val CHANNEL_ID = "status"
        private const val NOTIF_ID = 1
        private const val POLL_MS = 600L
        private const val IDLE_MS = 5_000L
        private const val LOOKBACK_MS = 10_000L

        fun start(context: Context) {
            context.startForegroundService(Intent(context, WatcherService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WatcherService::class.java))
        }

        fun createChannel(context: Context) {
            val ch = NotificationChannel(CHANNEL_ID, "Current block", NotificationManager.IMPORTANCE_LOW)
            ch.description = "Shows whether each app is open or swapped this half hour."
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }
}

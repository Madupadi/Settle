package app.nudge

import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.Process

/** User choices that aren't part of a note. */
object Options {
    private const val LOCK_SCREEN = "lockScreen"
    fun lockScreen(c: Context) = ReminderStore.prefs(c).getBoolean(LOCK_SCREEN, false)
    fun setLockScreen(c: Context, on: Boolean) = ReminderStore.prefs(c).edit().putBoolean(LOCK_SCREEN, on).apply()
}

/**
 * Keeps an eye out for good moments to pop up a due note: right after the phone is unlocked, and
 * (with Usage access) whenever the person lands back on the home screen after closing an app.
 */
object Watch {
    private const val POLL_MS = 1_500L
    private val main = Handler(Looper.getMainLooper())
    private var polling = false
    private var lastQuery = 0L
    private var foreground: String? = null

    val isRunning get() = WatchService.running

    fun start(context: Context) {
        runCatching {
            context.startForegroundService(Intent(context, WatchService::class.java))
        } // Android may refuse from the background; alarms still cover delivery.
    }

    fun hasUsageAccess(c: Context): Boolean {
        val ops = c.getSystemService(AppOpsManager::class.java)
        val mode = if (Build.VERSION.SDK_INT >= 29)
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        else @Suppress("DEPRECATION") ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun homePackages(c: Context): Set<String> =
        c.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY,
        ).map { it.activityInfo.packageName }.toSet()

    private fun foregroundPackage(c: Context): String? {
        val now = System.currentTimeMillis()
        val from = if (lastQuery == 0L) now - 6 * 3_600_000L else lastQuery
        val events = c.getSystemService(UsageStatsManager::class.java).queryEvents(from, now)
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) foreground = e.packageName
        }
        lastQuery = now
        return foreground
    }

    /** True when the home screen (or Nudge itself) is showing, or when we can't tell (no Usage access). */
    fun onHomeOrNudge(c: Context): Boolean {
        if (!hasUsageAccess(c)) return true
        val fg = foregroundPackage(c) ?: return true
        return fg == c.packageName || fg in homePackages(c)
    }

    /** A note is due but another app is open: check every moment until the person goes home. */
    fun kick(c: Context) {
        if (polling || !isRunning) return
        polling = true
        main.post(object : Runnable {
            override fun run() {
                val app = c.applicationContext
                if (Popper.isShowing() || LockNoteActivity.showing || !Delivery.screenFree(app) || !Delivery.hasWaiting(app)) {
                    polling = false
                    return
                }
                if (onHomeOrNudge(app)) {
                    polling = false
                    Delivery.deliverDue(app)
                    return
                }
                main.postDelayed(this, POLL_MS)
            }
        })
    }
}

class WatchService : Service() {
    companion object {
        var running = false
            private set
        private const val CHANNEL = "watch"
        private const val ID = 3
    }

    private val events = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_USER_PRESENT -> Delivery.deliverDue(applicationContext, anywhere = true)
                Intent.ACTION_SCREEN_ON ->
                    if (!getSystemService(KeyguardManager::class.java).isKeyguardLocked) Delivery.deliverDue(applicationContext, anywhere = true)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Ready to pop up", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Lets Nudge pop up right after you unlock or go back home. You can hide this."
                setShowBadge(false)
            }
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Your notes are ready to surprise you")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(ID, n)
        registerReceiver(events, IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_ON)
        })
        running = true
        if (getSystemService(PowerManager::class.java).isInteractive) Delivery.deliverDue(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    override fun onDestroy() {
        running = false
        runCatching { unregisterReceiver(events) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

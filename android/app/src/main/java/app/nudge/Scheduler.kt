package app.nudge

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Keeps one alarm set for the earliest reminder that may pop up. A 10-minute window needs no exact-alarm
 * permission, and unlike plain inexact alarms it isn't pushed back by up to 75% of the wait.
 */
object Scheduler {
    private const val RETRY_MS = 10 * 60_000L
    private const val WINDOW_MS = 10 * 60_000L

    private fun effectiveDue(r: Reminder, now: Long): Long? {
        if (r.paused || r.archived || r.text.isBlank()) return null
        val due = r.nextDueAt ?: return null
        return if (due > now) due else Schedule.fitIntoWindow(r, now)
    }

    fun nextAlarmAt(context: Context, now: Long = System.currentTimeMillis()): Long? {
        val t = ReminderStore.all(context).mapNotNull { effectiveDue(it, now) }.minOrNull() ?: return null
        return maxOf(t, Delivery.lastDismissAt(context) + Delivery.COOLDOWN_MS, now + 1_000)
    }

    fun reschedule(context: Context) {
        val at = nextAlarmAt(context)
        if (at == null) alarms(context).cancel(intent(context)) else set(context, at)
    }

    /**
     * Something was due but couldn't be shown right now: try again later. The watcher normally catches the
     * unlock or the return home first, so the backup alarm can be rare while it runs.
     */
    fun retryLater(context: Context) =
        set(context, System.currentTimeMillis() + if (Watch.isRunning) 6 * RETRY_MS else RETRY_MS)

    private fun set(context: Context, at: Long) =
        alarms(context).setWindow(AlarmManager.RTC_WAKEUP, at, WINDOW_MS, intent(context))

    private fun alarms(context: Context) = context.getSystemService(AlarmManager::class.java)

    private fun intent(context: Context) = PendingIntent.getBroadcast(
        context, 0, Intent(context, AlarmReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!Watch.isRunning) Watch.start(context)
        Delivery.deliverDue(context)
    }
}

/** Alarms are cleared on reboot, update, or clock changes, so set them again. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Scheduler.reschedule(context)
        Watch.start(context)
    }
}

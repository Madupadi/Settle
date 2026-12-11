package app.nudge

import android.content.Context

/** All reminder changes go through here so the next pop-up alarm stays in sync. */
object Actions {
    fun save(context: Context, r: Reminder, scheduleChanged: Boolean) {
        val next = if (scheduleChanged || r.nextDueAt == null) Schedule.nextDueAt(r, first = true) else r.nextDueAt
        ReminderStore.upsert(context, r.copy(nextDueAt = next))
        Scheduler.reschedule(context)
    }

    fun setPaused(context: Context, r: Reminder, paused: Boolean) {
        val next = if (!paused && (r.nextDueAt ?: 0) < System.currentTimeMillis()) Schedule.nextDueAt(r, first = true) else r.nextDueAt
        ReminderStore.upsert(context, r.copy(paused = paused, nextDueAt = next))
        Scheduler.reschedule(context)
    }

    fun delete(context: Context, id: String) {
        ReminderStore.delete(context, id)
        Scheduler.reschedule(context)
    }

    fun markShown(context: Context, id: String, at: Long = System.currentTimeMillis()) {
        val r = ReminderStore.get(context, id) ?: return
        ReminderStore.upsert(context, r.copy(lastShownAt = at, nextDueAt = Schedule.nextDueAt(r, at)))
        Scheduler.reschedule(context)
    }
}

package app.nudge

import android.content.Context

/** All reminder changes go through here so the next pop-up alarm stays in sync. */
object Actions {
    fun save(context: Context, r: Reminder, scheduleChanged: Boolean) {
        val next = if (scheduleChanged || r.nextDueAt == null) Schedule.nextDueAt(r, first = true) else r.nextDueAt
        ReminderStore.upsert(context, r.copy(nextDueAt = next))
        Scheduler.reschedule(context)
    }

    /** Archived notes are kept but never pop up; restoring picks a fresh time if the old one has passed. */
    fun setArchived(context: Context, r: Reminder, archived: Boolean) {
        val next = if (!archived && (r.nextDueAt ?: 0) < System.currentTimeMillis()) Schedule.nextDueAt(r, first = true) else r.nextDueAt
        ReminderStore.upsert(context, r.copy(archived = archived, nextDueAt = next))
        Scheduler.reschedule(context)
    }

    fun delete(context: Context, id: String) {
        ReminderStore.delete(context, id)
        Scheduler.reschedule(context)
    }

    fun markShown(context: Context, id: String, at: Long = System.currentTimeMillis()) {
        val r = ReminderStore.get(context, id) ?: return
        val cursor = if (r.questions.isEmpty()) 0 else (r.cursor + r.perPop.coerceAtLeast(1)) % r.questions.size
        ReminderStore.upsert(context, r.copy(lastShownAt = at, nextDueAt = Schedule.nextDueAt(r, at), cursor = cursor))
        Scheduler.reschedule(context)
    }
}

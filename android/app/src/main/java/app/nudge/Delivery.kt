package app.nudge

import android.app.KeyguardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PowerManager

/** Decides which due reminder to show next and where. */
object Delivery {
    const val COOLDOWN_MS = 2 * 60_000L
    private const val QUEUE_GAP_MS = 3_000L
    private const val LAST_DISMISS = "lastDismissAt"
    private const val LAST_SHOWN = "lastShownId"
    private val main = Handler(Looper.getMainLooper())

    fun lastDismissAt(context: Context) = ReminderStore.prefs(context).getLong(LAST_DISMISS, 0)
    private fun lastShownId(context: Context) = ReminderStore.prefs(context).getString(LAST_SHOWN, null)

    fun dueQueue(context: Context, now: Long = System.currentTimeMillis()): List<Reminder> {
        val due = ReminderStore.all(context).filter { Schedule.isDue(it, now) }.sortedBy { it.nextDueAt }.toMutableList()
        if (due.size > 1 && due[0].id == lastShownId(context)) due.add(due.removeAt(0))
        return due
    }

    fun screenFree(context: Context): Boolean {
        val pm = context.getSystemService(PowerManager::class.java)
        val km = context.getSystemService(KeyguardManager::class.java)
        return pm.isInteractive && !km.isKeyguardLocked
    }

    fun hasWaiting(context: Context) = dueQueue(context).isNotEmpty()

    /**
     * Shows the longest-waiting due note; after it's dismissed the next due one follows 3s later.
     * Pops up on the home screen (or in Nudge); [anywhere] is set right after unlocking.
     */
    fun deliverDue(context: Context, queued: Boolean = false, anywhere: Boolean = false) {
        val app = context.applicationContext
        if (Popper.isShowing()) return
        val sinceDismiss = System.currentTimeMillis() - lastDismissAt(app)
        if (!queued && sinceDismiss < COOLDOWN_MS) {
            Scheduler.reschedule(app)
            return
        }
        val r = dueQueue(app).firstOrNull()
        if (r == null) {
            Scheduler.reschedule(app)
            return
        }
        when {
            // Locked or screen off: wait for the unlock.
            !screenFree(app) -> Scheduler.retryLater(app)
            !anywhere && !Watch.onHomeOrNudge(app) -> {
                // Another app is open: wait until the person goes back to the home screen.
                Watch.kick(app)
                Scheduler.retryLater(app)
            }
            !Popper.show(app, r.text, r.character) { onDismissed(app, r.id) } -> Scheduler.retryLater(app)
        }
    }

    fun onDismissed(context: Context, id: String) {
        val now = System.currentTimeMillis()
        ReminderStore.prefs(context).edit().putLong(LAST_DISMISS, now).putString(LAST_SHOWN, id).apply()
        Actions.markShown(context, id, now)
        main.postDelayed({ deliverDue(context, queued = true) }, QUEUE_GAP_MS)
    }

    /** "Try it now": a pal pops up a few seconds later, even over the home screen. */
    fun tryNow(context: Context, delayMs: Long = 5_000): Boolean {
        val app = context.applicationContext
        if (!Popper.canOverlay(app)) return false
        val mine = ReminderStore.all(app).filter { !it.paused && !it.archived }
        val text = if (mine.isNotEmpty() && Math.random() < 0.5) mine.random().text else Lines.SAMPLES.random()
        main.postDelayed({ Popper.show(app, text, "random") {} }, delayMs)
        return true
    }
}

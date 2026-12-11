package app.nudge

import java.util.Calendar
import kotlin.random.Random

object Schedule {
    private const val MINUTE = 60_000L
    private const val DAY = 24 * 60 * MINUTE

    fun inRange(m: Int, start: Int, end: Int) =
        if (start == end) true else if (start < end) m in start until end else m >= start || m < end

    fun minuteAllowed(r: Reminder, m: Int): Boolean {
        if (!inRange(m, r.windowStart, r.windowEnd)) return false
        val qs = r.quietStart
        val qe = r.quietEnd
        if (qs != null && qe != null && qs != qe && inRange(m, qs, qe)) return false
        return true
    }

    fun minuteOfDay(t: Long): Int = Calendar.getInstance().run {
        timeInMillis = t
        get(Calendar.HOUR_OF_DAY) * 60 + get(Calendar.MINUTE)
    }

    fun allowedAt(r: Reminder, t: Long) = minuteAllowed(r, minuteOfDay(t))

    /** Average gap between pop-ups, e.g. 2 times every 1 year = ~182 days. */
    fun slotMs(r: Reminder): Long =
        (r.every.coerceAtLeast(1) * r.unit.days * DAY / r.times.coerceAtLeast(1)).toLong()

    /** Moves t to a random allowed minute at or after t (searches up to 8 days ahead). */
    fun fitIntoWindow(r: Reminder, t: Long, rnd: Random = Random): Long? {
        if (allowedAt(r, t)) return t
        val cal = Calendar.getInstance().apply { timeInMillis = t }
        val startMinute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        for (day in 0..8) {
            val from = if (day == 0) startMinute + 1 else 0
            val options = (from until 24 * 60).filter { minuteAllowed(r, it) }
            if (options.isNotEmpty()) {
                val m = options[rnd.nextInt(options.size)]
                return cal.timeInMillis + m * MINUTE + rnd.nextLong(MINUTE)
            }
            cal.add(Calendar.DAY_OF_MONTH, 1)
        }
        return null
    }

    /** A random time for the next pop-up: roughly one slot after [from], jittered, inside the window. */
    fun nextDueAt(r: Reminder, from: Long = System.currentTimeMillis(), first: Boolean = false, rnd: Random = Random): Long? {
        val slot = slotMs(r)
        val gap = if (first) (slot * rnd.nextDouble(0.05, 1.0)).toLong()
        else (slot * rnd.nextDouble(0.6, 1.4)).toLong()
        return fitIntoWindow(r, from + gap.coerceAtLeast(MINUTE), rnd)
    }

    fun isDue(r: Reminder, now: Long = System.currentTimeMillis()): Boolean {
        val due = r.nextDueAt ?: return false
        return !r.paused && !r.archived && r.text.isNotBlank() && due <= now && allowedAt(r, now)
    }

    fun describe(r: Reminder): String {
        val freq = when {
            r.times == 1 && r.every == 1 -> "Once a ${r.unit.label}"
            r.times == 1 -> "Once every ${r.every} ${r.unit.plural}"
            r.every == 1 -> "${timesWord(r.times)} a ${r.unit.label}"
            else -> "${timesWord(r.times)} every ${r.every} ${r.unit.plural}"
        }
        val window = if (r.windowStart == r.windowEnd) "any time" else "${hhmm(r.windowStart)}–${hhmm(r.windowEnd)}"
        val quiet = if (r.quietStart != null && r.quietEnd != null) " · quiet ${hhmm(r.quietStart)}–${hhmm(r.quietEnd)}" else ""
        return "$freq · $window$quiet"
    }

    private fun timesWord(n: Int) = when (n) { 2 -> "Twice"; else -> "$n times" }

    fun hhmm(m: Int) = "%02d:%02d".format(m / 60, m % 60)

    fun ago(t: Long?, now: Long = System.currentTimeMillis()): String {
        if (t == null) return "Not shown yet"
        val mins = (now - t) / MINUTE
        return when {
            mins < 1 -> "Shown just now"
            mins < 60 -> "Shown $mins min ago"
            mins < 24 * 60 -> "Shown ${mins / 60} h ago"
            else -> "Shown ${mins / (24 * 60)} days ago"
        }
    }

    fun until(t: Long?, now: Long = System.currentTimeMillis()): String {
        if (t == null) return ""
        val mins = (t - now) / MINUTE
        return when {
            mins <= 0 -> "due now"
            mins < 60 -> "next in ~$mins min"
            mins < 24 * 60 -> "next in ~${mins / 60} h"
            else -> "next in ~${mins / (24 * 60)} days"
        }
    }
}

package app.nudge

import java.util.Calendar
import kotlin.random.Random

object Schedule {
    private const val MINUTE = 60_000L
    private const val DAY = 24 * 60 * MINUTE

    fun inRange(m: Int, start: Int, end: Int) =
        if (start == end) true else if (start < end) m in start until end else m >= start || m < end

    fun minuteAllowed(r: Reminder, m: Int): Boolean =
        r.mode == Mode.SET_TIMES || inRange(m, r.windowStart, r.windowEnd)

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
        midnight(cal)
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

    private fun midnight(cal: Calendar) {
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
    }

    /** The next of the day's set times strictly after [from]. */
    fun nextSetTime(r: Reminder, from: Long): Long? {
        if (r.setTimes.isEmpty()) return null
        val cal = Calendar.getInstance().apply { timeInMillis = from }
        midnight(cal)
        for (day in 0..1) {
            r.setTimes.sorted().forEach { m ->
                val t = cal.timeInMillis + m * MINUTE
                if (t > from) return t
            }
            cal.add(Calendar.DAY_OF_MONTH, 1)
        }
        return null
    }

    /** When it pops next: the next set time, or a random moment roughly one slot after [from] inside the window. */
    fun nextDueAt(r: Reminder, from: Long = System.currentTimeMillis(), first: Boolean = false, rnd: Random = Random): Long? {
        if (r.mode == Mode.SET_TIMES) return nextSetTime(r, from)
        val slot = slotMs(r)
        val gap = if (first) (slot * rnd.nextDouble(0.05, 1.0)).toLong()
        else (slot * rnd.nextDouble(0.6, 1.4)).toLong()
        return fitIntoWindow(r, from + gap.coerceAtLeast(MINUTE), rnd)
    }

    fun isDue(r: Reminder, now: Long = System.currentTimeMillis()): Boolean {
        val due = r.nextDueAt ?: return false
        return !r.archived && r.ready && due <= now && allowedAt(r, now)
    }

    fun frequency(r: Reminder): String = when {
        r.every == 1 -> "${r.times}× a ${r.unit.label}"
        else -> "${r.times}× every ${r.every} ${r.unit.plural}"
    }

    /** e.g. "1× a week · 9:00 AM to 9:00 PM" or "Every day at 9:00 AM, 6:30 PM". */
    fun describe(r: Reminder): String = if (r.mode == Mode.SET_TIMES) {
        "Every day at " + r.setTimes.sorted().joinToString(", ") { clock(it) }
    } else {
        val window = if (r.windowStart == r.windowEnd) "any time" else "${clock(r.windowStart)} to ${clock(r.windowEnd)}"
        "${frequency(r)} · $window"
    }

    /** "3 pops a day." / "1 pop every 2 weeks." */
    fun summary(r: Reminder): String {
        val pops = if (r.times == 1) "1 pop" else "${r.times} pops"
        return if (r.every == 1) "$pops a ${r.unit.label}." else "$pops every ${r.every} ${r.unit.plural}."
    }

    fun clock(m: Int): String {
        val h = (m / 60) % 24
        return "%d:%02d %s".format(if (h % 12 == 0) 12 else h % 12, m % 60, if (h < 12) "AM" else "PM")
    }

    fun clockPadded(m: Int): String {
        val h = (m / 60) % 24
        return "%02d:%02d %s".format(if (h % 12 == 0) 12 else h % 12, m % 60, if (h < 12) "AM" else "PM")
    }
}

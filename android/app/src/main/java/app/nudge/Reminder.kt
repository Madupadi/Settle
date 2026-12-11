package app.nudge

import org.json.JSONObject
import java.util.UUID

enum class Period(val label: String, val plural: String, val days: Double) {
    DAY("day", "days", 1.0),
    WEEK("week", "weeks", 7.0),
    MONTH("month", "months", 30.44),
    YEAR("year", "years", 365.25),
}

data class Reminder(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "",
    val character: String = "random",
    val times: Int = 1,
    val every: Int = 1,
    val unit: Period = Period.DAY,
    val windowStart: Int = 9 * 60,
    val windowEnd: Int = 21 * 60,
    val quietStart: Int? = null,
    val quietEnd: Int? = null,
    val paused: Boolean = false,
    val archived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val lastShownAt: Long? = null,
    val nextDueAt: Long? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("text", text)
        put("character", character)
        put("times", times)
        put("every", every)
        put("unit", unit.name)
        put("windowStart", windowStart)
        put("windowEnd", windowEnd)
        quietStart?.let { put("quietStart", it) }
        quietEnd?.let { put("quietEnd", it) }
        put("paused", paused)
        put("archived", archived)
        put("createdAt", createdAt)
        lastShownAt?.let { put("lastShownAt", it) }
        nextDueAt?.let { put("nextDueAt", it) }
    }

    companion object {
        fun fromJson(o: JSONObject) = Reminder(
            id = o.getString("id"),
            text = o.getString("text"),
            character = o.optString("character", "random"),
            times = o.optInt("times", 1),
            every = o.optInt("every", 1),
            unit = runCatching { Period.valueOf(o.getString("unit")) }.getOrDefault(Period.DAY),
            windowStart = o.optInt("windowStart", 9 * 60),
            windowEnd = o.optInt("windowEnd", 21 * 60),
            quietStart = if (o.has("quietStart")) o.getInt("quietStart") else null,
            quietEnd = if (o.has("quietEnd")) o.getInt("quietEnd") else null,
            paused = o.optBoolean("paused", false),
            archived = o.optBoolean("archived", false),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            lastShownAt = if (o.has("lastShownAt")) o.getLong("lastShownAt") else null,
            nextDueAt = if (o.has("nextDueAt")) o.getLong("nextDueAt") else null,
        )
    }
}

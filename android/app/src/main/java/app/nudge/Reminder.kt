package app.nudge

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class Period(val label: String, val plural: String, val days: Double) {
    DAY("day", "days", 1.0),
    WEEK("week", "weeks", 7.0),
    MONTH("month", "months", 30.44),
    YEAR("year", "years", 365.25),
}

enum class Kind { NOTE, QUIZ }

/** SET_TIMES pops every day at fixed times; RANDOM pops [Reminder.times] times per period at surprise moments. */
enum class Mode { SET_TIMES, RANDOM }

data class Question(val q: String, val options: List<String>, val answer: Int, val explain: String = "") {
    fun toJson(): JSONObject = JSONObject().apply {
        put("q", q)
        put("options", JSONArray(options))
        put("answer", answer)
        put("explain", explain)
    }

    companion object {
        fun fromJson(o: JSONObject): Question {
            val opts = o.getJSONArray("options")
            return Question(
                o.getString("q"),
                (0 until opts.length()).map { opts.getString(it) },
                o.optInt("answer", 0),
                o.optString("explain", ""),
            )
        }
    }
}

data class Reminder(
    val id: String = UUID.randomUUID().toString(),
    val kind: Kind = Kind.NOTE,
    val title: String = "",
    val text: String = "",
    val mode: Mode = Mode.SET_TIMES,
    val setTimes: List<Int> = listOf(9 * 60),
    val times: Int = 1,
    val every: Int = 1,
    val unit: Period = Period.DAY,
    val windowStart: Int = 9 * 60,
    val windowEnd: Int = 21 * 60,
    val archived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val lastShownAt: Long? = null,
    val nextDueAt: Long? = null,
    val tag: String = "",
    val perPop: Int = 1,
    val questions: List<Question> = emptyList(),
    val cursor: Int = 0,
) {
    val isQuiz get() = kind == Kind.QUIZ

    /** What the card and the pop-up lead with. */
    val heading: String
        get() = when {
            title.isNotBlank() -> title
            isQuiz -> tag.ifBlank { text }.ifBlank { "Pop quiz" }
            else -> text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
        }

    val ready get() = if (isQuiz) questions.isNotEmpty() else text.isNotBlank() || title.isNotBlank()

    /** The questions the next pop asks, starting at [cursor]. */
    fun nextQuestions(): List<Question> {
        if (questions.isEmpty()) return emptyList()
        return (0 until perPop.coerceIn(1, questions.size)).map { questions[(cursor + it) % questions.size] }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("kind", kind.name)
        put("title", title)
        put("text", text)
        put("mode", mode.name)
        put("setTimes", JSONArray(setTimes))
        put("times", times)
        put("every", every)
        put("unit", unit.name)
        put("windowStart", windowStart)
        put("windowEnd", windowEnd)
        put("archived", archived)
        put("createdAt", createdAt)
        lastShownAt?.let { put("lastShownAt", it) }
        nextDueAt?.let { put("nextDueAt", it) }
        put("tag", tag)
        put("perPop", perPop)
        put("questions", JSONArray().apply { questions.forEach { put(it.toJson()) } })
        put("cursor", cursor)
    }

    companion object {
        fun fromJson(o: JSONObject): Reminder {
            val st = o.optJSONArray("setTimes")
            val qs = o.optJSONArray("questions")
            return Reminder(
                id = o.getString("id"),
                kind = runCatching { Kind.valueOf(o.getString("kind")) }.getOrDefault(Kind.NOTE),
                title = o.optString("title", ""),
                text = o.optString("text", ""),
                // Notes saved before set times existed were all random.
                mode = runCatching { Mode.valueOf(o.getString("mode")) }.getOrDefault(Mode.RANDOM),
                setTimes = st?.let { a -> (0 until a.length()).map { a.getInt(it) } }?.ifEmpty { null } ?: listOf(9 * 60),
                times = o.optInt("times", 1),
                every = o.optInt("every", 1),
                unit = runCatching { Period.valueOf(o.getString("unit")) }.getOrDefault(Period.DAY),
                windowStart = o.optInt("windowStart", 9 * 60),
                windowEnd = o.optInt("windowEnd", 21 * 60),
                // Paused notes from older versions live in the archive now.
                archived = o.optBoolean("archived", false) || o.optBoolean("paused", false),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                lastShownAt = if (o.has("lastShownAt")) o.getLong("lastShownAt") else null,
                nextDueAt = if (o.has("nextDueAt")) o.getLong("nextDueAt") else null,
                tag = o.optString("tag", ""),
                perPop = o.optInt("perPop", 1),
                questions = qs?.let { a -> (0 until a.length()).mapNotNull { runCatching { Question.fromJson(a.getJSONObject(it)) }.getOrNull() } }.orEmpty(),
                cursor = o.optInt("cursor", 0),
            )
        }
    }
}

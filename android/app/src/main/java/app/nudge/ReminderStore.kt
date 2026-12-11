package app.nudge

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray

object ReminderStore {
    private const val PREFS = "nudge"
    private const val KEY = "reminders"
    private val state = MutableStateFlow<List<Reminder>>(emptyList())
    private var loaded = false

    fun flow(context: Context): StateFlow<List<Reminder>> {
        all(context)
        return state
    }

    @Synchronized
    fun all(context: Context): List<Reminder> {
        if (!loaded) {
            val raw = prefs(context).getString(KEY, "[]") ?: "[]"
            val arr = JSONArray(raw)
            state.value = (0 until arr.length()).mapNotNull {
                runCatching { Reminder.fromJson(arr.getJSONObject(it)) }.getOrNull()
            }
            loaded = true
        }
        return state.value
    }

    fun get(context: Context, id: String) = all(context).find { it.id == id }

    @Synchronized
    fun upsert(context: Context, r: Reminder) {
        val list = all(context)
        save(context, if (list.any { it.id == r.id }) list.map { if (it.id == r.id) r else it } else list + r)
    }

    @Synchronized
    fun delete(context: Context, id: String) = save(context, all(context).filter { it.id != id })

    private fun save(context: Context, list: List<Reminder>) {
        val arr = JSONArray().apply { list.forEach { put(it.toJson()) } }
        prefs(context).edit().putString(KEY, arr.toString()).apply()
        state.value = list
    }

    fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

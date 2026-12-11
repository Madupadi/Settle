package app.nudge

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow

/** A colour theme for the whole app, the pop-up note and the spirits' light. */
data class Palette(
    val id: String,
    val label: String,
    val dark: Boolean,
    val bg: Int,
    val surface: Int,
    val surfaceHigh: Int,
    val text: Int,
    val muted: Int,
    val accent: Int,
    val onAccent: Int,
    val outline: Int,
    val glow: Int,
    val glowLight: Int,
    val glowDeep: Int,
)

object Themes {
    private const val KEY = "theme"
    private fun c(v: Long) = v.toInt()

    val ALL = listOf(
        Palette(
            "ember", "Ember", true, c(0xFF0D0608), c(0xFF1A0B0F), c(0xFF26121A), c(0xFFF6ECE6), c(0xFFB39A9F),
            c(0xFFC21B3A), c(0xFFFFFFFF), c(0xFF3A1D25), c(0xFFB0122E), c(0xFFFF7A88), c(0xFF6E0A1A),
        ),
        Palette(
            "sand", "Sand", false, c(0xFFF6F1EA), c(0xFFFFFFFF), c(0xFFEFE7DC), c(0xFF2B2420), c(0xFF7D716A),
            c(0xFFC4673F), c(0xFFFFFFFF), c(0xFFE2D6C8), c(0xFFC4673F), c(0xFFF2A47F), c(0xFF8A3B1E),
        ),
        Palette(
            "royal", "Royal", false, c(0xFFF4F6FB), c(0xFFFFFFFF), c(0xFFE8ECF7), c(0xFF141A2E), c(0xFF5D6580),
            c(0xFF1E3FAE), c(0xFFFFFFFF), c(0xFFD3DAEE), c(0xFF2347C4), c(0xFF7D97F0), c(0xFF0F2470),
        ),
    )

    val flow = MutableStateFlow(ALL[0])
    val current get() = flow.value

    fun load(c: Context): Palette {
        val id = ReminderStore.prefs(c).getString(KEY, null)
        flow.value = ALL.firstOrNull { it.id == id } ?: ALL[0]
        return flow.value
    }

    fun set(c: Context, p: Palette) {
        ReminderStore.prefs(c).edit().putString(KEY, p.id).apply()
        flow.value = p
    }
}

package app.nudge

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import java.io.File

class NudgeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        context = applicationContext
        Thread { removeOldModel() }.start()
    }

    /** Earlier versions downloaded an on-phone quiz model (1–2.6 GB); quizzes are made online now. */
    private fun removeOldModel() {
        val prefs = ReminderStore.prefs(this)
        val id = prefs.getLong("model_download", -1)
        if (id >= 0) {
            runCatching { getSystemService(DownloadManager::class.java).remove(id) }
            prefs.edit().remove("model_download").apply()
        }
        File(getExternalFilesDir(null), "models").deleteRecursively()
        File(filesDir, "models").deleteRecursively()
    }

    companion object {
        lateinit var context: Context
            private set
    }
}

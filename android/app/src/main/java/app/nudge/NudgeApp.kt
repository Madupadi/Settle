package app.nudge

import android.app.Application
import android.content.Context

class NudgeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        context = applicationContext
    }

    companion object {
        lateinit var context: Context
            private set
    }
}

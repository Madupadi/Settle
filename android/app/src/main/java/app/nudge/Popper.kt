package app.nudge

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.WindowManager

/** Shows one NoteView at a time as a system overlay on top of the home screen or any app. */
object Popper {
    private var current: NoteView? = null

    fun isShowing() = current != null

    fun canOverlay(context: Context) = Settings.canDrawOverlays(context)

    fun show(context: Context, text: String, character: String, onDismissed: () -> kotlin.Unit): Boolean {
        if (current != null || !canOverlay(context)) return false
        val app = context.applicationContext
        val wm = app.getSystemService(WindowManager::class.java)
        lateinit var view: NoteView
        view = NoteView(app, text, Characters.resolve(character), onGone = {
            runCatching { wm.removeView(view) }
            current = null
            onDismissed()
        }, onOpen = { MainActivity.openNotes(app) })
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_DIM_BEHIND,
            PixelFormat.TRANSLUCENT,
        ).apply {
            dimAmount = 0.2f
            if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            if (Build.VERSION.SDK_INT >= 31 && wm.isCrossWindowBlurEnabled) {
                flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                blurBehindRadius = 60
            } else {
                dimAmount = 0.45f
            }
        }
        wm.addView(view, params)
        current = view
        return true
    }
}

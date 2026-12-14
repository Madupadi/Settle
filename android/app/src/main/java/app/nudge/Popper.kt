package app.nudge

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/** Gives the overlay's ComposeView the lifecycle an activity would normally provide. */
private class OverlayOwner : SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry get() = saved.savedStateRegistry

    fun start() {
        saved.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun stop() {
        registry.currentState = Lifecycle.State.DESTROYED
    }
}

/** Shows one pop-up at a time as a system overlay on top of the home screen, with the screen blurred behind it. */
object Popper {
    private var current: ComposeView? = null

    fun isShowing() = current != null

    fun canOverlay(context: Context) = Settings.canDrawOverlays(context)

    fun show(context: Context, content: PopContent, onDismissed: () -> Unit): Boolean {
        if (current != null || !canOverlay(context)) return false
        val app = context.applicationContext
        val wm = app.getSystemService(WindowManager::class.java)
        val owner = OverlayOwner()
        val view = ComposeView(app)
        view.setViewTreeLifecycleOwner(owner)
        view.setViewTreeSavedStateRegistryOwner(owner)
        fun gone() {
            runCatching { wm.removeView(view) }
            owner.stop()
            current = null
            onDismissed()
        }
        view.setContent {
            MaterialTheme(colorScheme = scheme, typography = appTypography()) {
                Box(
                    Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.18f))
                        // taps beside the card never dismiss it
                        .clickable(remember { MutableInteractionSource() }, null) {},
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.widthIn(max = 380.dp).padding(horizontal = 28.dp)) { PopCard(content, ::gone) }
                }
            }
        }
        owner.start()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_DIM_BEHIND,
            PixelFormat.TRANSLUCENT,
        ).apply {
            dimAmount = 0.12f
            if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            if (Build.VERSION.SDK_INT >= 31 && wm.isCrossWindowBlurEnabled) {
                flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                blurBehindRadius = 60
            } else {
                dimAmount = 0.4f
            }
        }
        wm.addView(view, params)
        current = view
        return true
    }
}

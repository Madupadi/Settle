package app.nudge

import android.content.Context
import android.graphics.Canvas
import android.os.SystemClock
import android.view.View

/** A softly animated light-spirit mascot. */
class SpiritView(context: Context, val character: String) : View(context) {
    private val start = SystemClock.uptimeMillis()

    override fun onDraw(canvas: Canvas) {
        Characters.draw(canvas, character, width.toFloat(), height.toFloat(), (SystemClock.uptimeMillis() - start) / 1000f)
        if (isAttachedToWindow && visibility == VISIBLE) postInvalidateOnAnimation()
    }
}

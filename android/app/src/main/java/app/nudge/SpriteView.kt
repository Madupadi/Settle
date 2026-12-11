package app.nudge

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View

/** Draws a 16x16 pixel character with hard edges. */
class SpriteView(context: Context, character: String, expression: String = "happy") : View(context) {
    private val paint = Paint().apply { isAntiAlias = false; style = Paint.Style.FILL }
    private var px = Characters.pixels(character, expression)
    var character = character
        private set

    fun set(character: String = this.character, expression: String) {
        this.character = character
        px = Characters.pixels(character, expression)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val cell = width / 16f
        for (y in 0 until 16) for (x in 0 until 16) {
            val c = px[y][x]
            if (c == 0) continue
            paint.color = c
            canvas.drawRect(x * cell, y * cell, (x + 1) * cell + 0.5f, (y + 1) * cell + 0.5f, paint)
        }
    }
}

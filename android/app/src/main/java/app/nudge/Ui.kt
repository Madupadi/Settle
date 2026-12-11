package app.nudge

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val Pixel = FontFamily(Font(R.font.vt323))
val Ink = Color(0xFF2B2238)
val Cream = Color(0xFFFFF6EE)
val Peach = Color(0xFFFFE8D6)
val Rose = Color(0xFFFF8FAB)
val Lilac = Color(0xFF7A6AA8)

@Composable
fun PixelSprite(id: String, expr: String = "happy", size: Dp = 48.dp, modifier: Modifier = Modifier) {
    val px = remember(id, expr) { Characters.pixels(id, expr) }
    Canvas(modifier.size(size)) {
        val cell = this.size.width / 16f
        for (y in 0 until 16) for (x in 0 until 16) {
            val c = px[y][x]
            if (c != 0) drawRect(Color(c), Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
        }
    }
}

@file:OptIn(ExperimentalTextApi::class)

package app.nudge

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val Display = FontFamily(Font(R.font.cinzel))
val Body = FontFamily(
    Font(R.font.cormorant, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
)

val Night = Color(0xFF0D0608)
val Velvet = Color(0xFF1C0B10)
val Crimson = Color(0xFFB0122E)
val Ember = Color(0xFFE2475B)
val Ivory = Color(0xFFF6E9DC)
val Gold = Color(0xFFD9B779)
val Mist = Color(0xFFB09097)

/** An animated light-spirit mascot. */
@Composable
fun Spirit(id: String, size: Dp = 48.dp, modifier: Modifier = Modifier, faint: Boolean = false) {
    val t by rememberInfiniteTransition(label = "spirit").animateFloat(
        0f, 120f, infiniteRepeatable(tween(120_000, easing = LinearEasing)), label = "t",
    )
    Canvas(modifier.size(size)) {
        drawIntoCanvas { Characters.draw(it.nativeCanvas, id, this.size.width, this.size.height, t, if (faint) 0.45f else 1f) }
    }
}

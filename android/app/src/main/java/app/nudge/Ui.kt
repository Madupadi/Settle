@file:OptIn(ExperimentalTextApi::class)

package app.nudge

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private fun manrope(w: Int) =
    Font(R.font.manrope, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))

val Body = FontFamily(manrope(400), manrope(500), manrope(600), manrope(700), manrope(800))
val Display = FontFamily(manrope(700))

val LocalPalette = staticCompositionLocalOf { Themes.ALL[0] }

val Bg @Composable get() = MaterialTheme.colorScheme.background
val CardBg @Composable get() = MaterialTheme.colorScheme.surfaceVariant
val Accent @Composable get() = MaterialTheme.colorScheme.primary
val Ink @Composable get() = MaterialTheme.colorScheme.onBackground
val Muted @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
val Danger @Composable get() = MaterialTheme.colorScheme.error

fun Palette.scheme(): ColorScheme {
    val accent = Color(accent)
    val surface = Color(surface)
    val tint = accent.copy(alpha = 0.18f).compositeOver(surface)
    return if (dark) darkColorScheme(
        primary = accent, onPrimary = Color(onAccent), secondary = accent, onSecondary = Color(onAccent),
        background = Color(bg), onBackground = Color(text), surface = surface, onSurface = Color(text),
        surfaceVariant = Color(surfaceHigh), onSurfaceVariant = Color(muted), outline = Color(outline), outlineVariant = Color(outline),
        secondaryContainer = tint, onSecondaryContainer = Color(text),
        surfaceContainer = surface, surfaceContainerLow = surface, surfaceContainerHigh = Color(surfaceHigh),
        surfaceContainerHighest = Color(surfaceHigh), surfaceContainerLowest = Color(bg), error = Color(0xFFFF8A80),
    ) else lightColorScheme(
        primary = accent, onPrimary = Color(onAccent), secondary = accent, onSecondary = Color(onAccent),
        background = Color(bg), onBackground = Color(text), surface = surface, onSurface = Color(text),
        surfaceVariant = Color(surfaceHigh), onSurfaceVariant = Color(muted), outline = Color(outline), outlineVariant = Color(outline),
        secondaryContainer = tint, onSecondaryContainer = Color(text),
        surfaceContainer = surface, surfaceContainerLow = surface, surfaceContainerHigh = surface,
        surfaceContainerHighest = Color(surfaceHigh), surfaceContainerLowest = surface, error = Color(0xFFB3261E),
    )
}

fun appTypography() = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = Display), displayMedium = displayMedium.copy(fontFamily = Display),
        displaySmall = displaySmall.copy(fontFamily = Display), headlineLarge = headlineLarge.copy(fontFamily = Display),
        headlineMedium = headlineMedium.copy(fontFamily = Display), headlineSmall = headlineSmall.copy(fontFamily = Display),
        titleLarge = titleLarge.copy(fontFamily = Display), titleMedium = titleMedium.copy(fontFamily = Body, fontWeight = FontWeight.SemiBold),
        titleSmall = titleSmall.copy(fontFamily = Body, fontWeight = FontWeight.SemiBold),
        bodyLarge = bodyLarge.copy(fontFamily = Body), bodyMedium = bodyMedium.copy(fontFamily = Body), bodySmall = bodySmall.copy(fontFamily = Body),
        labelLarge = labelLarge.copy(fontFamily = Body, fontWeight = FontWeight.SemiBold),
        labelMedium = labelMedium.copy(fontFamily = Body, fontWeight = FontWeight.SemiBold),
        labelSmall = labelSmall.copy(fontFamily = Body, fontWeight = FontWeight.SemiBold),
    )
}

/** An animated light-spirit mascot in the current theme colour. */
@Composable
fun Spirit(id: String, size: Dp = 48.dp, modifier: Modifier = Modifier, faint: Boolean = false, width: Dp = size) {
    val palette = LocalPalette.current
    val t by rememberInfiniteTransition(label = "spirit").animateFloat(
        0f, 120f, infiniteRepeatable(tween(120_000, easing = LinearEasing)), label = "t",
    )
    Canvas(modifier.size(width, size)) {
        drawIntoCanvas { Characters.draw(it.nativeCanvas, id, this.size.width, this.size.height, t, if (faint) 0.45f else 1f, palette) }
    }
}

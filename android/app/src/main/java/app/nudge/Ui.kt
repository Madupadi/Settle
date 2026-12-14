@file:OptIn(ExperimentalTextApi::class)

package app.nudge

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Ink = Color(0xFF111111)
val Paper = Color.White
val Muted = Color(0xFF4A4A4A)
val Faint = Color(0xFF8A8A8A)
val Hairline = Color(0xFFD6D6D6)

private fun fraunces(w: Int, opsz: Float, soft: Float, wonk: Float) = FontFamily(
    Font(
        R.font.fraunces, FontWeight(w),
        variationSettings = FontVariation.Settings(
            FontVariation.weight(w), FontVariation.Setting("opsz", opsz),
            FontVariation.Setting("SOFT", soft), FontVariation.Setting("WONK", wonk),
        ),
    ),
)

private fun inter(w: Int) =
    Font(R.font.inter, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w), FontVariation.Setting("opsz", 14f)))

/** Big soft serif for page titles. */
val SerifDisplay = fraunces(800, 72f, 100f, 1f)
/** Serif for card titles and the wordmark. */
val SerifTitle = fraunces(650, 24f, 60f, 1f)
/** Light reading serif for the pop-up text. */
val SerifRead = fraunces(380, 48f, 0f, 0f)
val Sans = FontFamily(inter(400), inter(500), inter(600), inter(700), inter(800))

fun appTypography() = Typography().run {
    copy(
        bodyLarge = bodyLarge.copy(fontFamily = Sans), bodyMedium = bodyMedium.copy(fontFamily = Sans),
        bodySmall = bodySmall.copy(fontFamily = Sans), labelLarge = labelLarge.copy(fontFamily = Sans),
        labelMedium = labelMedium.copy(fontFamily = Sans), labelSmall = labelSmall.copy(fontFamily = Sans),
        titleMedium = titleMedium.copy(fontFamily = Sans), titleSmall = titleSmall.copy(fontFamily = Sans),
    )
}

val scheme = lightColorScheme(
    primary = Ink, onPrimary = Paper, secondary = Ink, onSecondary = Paper, background = Paper, onBackground = Ink,
    surface = Paper, onSurface = Ink, surfaceVariant = Paper, onSurfaceVariant = Muted, outline = Ink, outlineVariant = Hairline,
    surfaceContainer = Paper, surfaceContainerLow = Paper, surfaceContainerHigh = Paper, surfaceContainerHighest = Paper,
    surfaceContainerLowest = Paper, secondaryContainer = Paper, onSecondaryContainer = Ink, error = Ink,
)

val CardShape = RoundedCornerShape(22.dp)
val FieldShape = RoundedCornerShape(14.dp)

/** The logo: a dot in a rounded square. */
@Composable
fun Logo(size: Dp = 26.dp) {
    Box(
        Modifier.size(size).border(1.6.dp, Ink, RoundedCornerShape(size * 0.3f)),
        contentAlignment = Alignment.Center,
    ) { Box(Modifier.size(size * 0.3f).clip(CircleShape).background(Ink)) }
}

@Composable
fun Header(onHome: () -> Unit, onSettings: () -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = "Home", onClick = onHome).padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Logo()
                Text("nudge", Modifier.padding(start = 10.dp), fontFamily = SerifTitle, fontSize = 19.sp, color = Ink)
            }
            Spacer(Modifier.weight(1f))
            CircleButton(Icons.Outlined.Settings, "Settings", onSettings)
        }
        HorizontalDivider(color = Ink, thickness = 1.dp)
    }
}

@Composable
fun CircleButton(icon: ImageVector, label: String, onClick: () -> Unit, size: Dp = 42.dp, iconSize: Dp = 20.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Paper).border(1.dp, Ink, CircleShape)
            .clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(iconSize), tint = Ink) }
}

@Composable
fun PageTitle(text: String) =
    Text(text, fontFamily = SerifDisplay, fontSize = 34.sp, lineHeight = 40.sp, color = Ink, letterSpacing = (-0.5).sp)

@Composable
fun Caps(text: String, modifier: Modifier = Modifier, color: Color = Muted, size: TextUnit = 11.5.sp) =
    Text(text.uppercase(), modifier, fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = size, letterSpacing = 1.6.sp, color = color)

@Composable
fun Label(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = Ink)

@Composable
fun Body(text: String, modifier: Modifier = Modifier, color: Color = Muted, align: TextAlign? = null) =
    Text(text, modifier, fontFamily = Sans, fontSize = 14.sp, lineHeight = 21.sp, color = color, textAlign = align)

/** Outlined pill button: the app's only button style. */
@Composable
fun Pill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    height: Dp = 46.dp,
    enabled: Boolean = true,
    filled: Boolean = false,
    dashed: Boolean = false,
    fontSize: TextUnit = 14.sp,
    caps: Boolean = false,
    pad: Dp = 16.dp,
) {
    val color = if (!enabled) Faint else if (filled) Paper else Ink
    val shape = RoundedCornerShape(50)
    val base = modifier.height(height).clip(shape)
        .background(if (filled && enabled) Ink else Paper)
    val bordered = if (dashed) base.drawBehind {
        drawRoundRect(
            Faint, cornerRadius = CornerRadius(size.height / 2),
            style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
        )
    } else base.border(1.dp, if (enabled) Ink else Hairline, shape)
    Row(
        bordered.clickable(enabled = enabled, onClick = onClick).padding(horizontal = pad),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(17.dp).padding(end = 0.dp), tint = if (dashed) Muted else color)
        if (icon != null) Spacer(Modifier.width(if (pad < 16.dp) 5.dp else 8.dp))
        if (caps) Caps(text, color = if (dashed) Muted else color, size = 12.sp)
        else Text(text, fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = fontSize, color = color, maxLines = 1, softWrap = false)
    }
}

/** A small outlined caps tag, e.g. "REMINDER". */
@Composable
fun Tag(text: String, icon: ImageVector) {
    Row(
        Modifier.border(1.dp, Ink, RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(13.dp), tint = Ink)
        Spacer(Modifier.width(5.dp))
        Caps(text, color = Ink, size = 11.sp)
    }
}

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    minHeight: Dp = 48.dp,
    singleLine: Boolean = true,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    BasicTextField(
        value, onChange, modifier.fillMaxWidth(),
        singleLine = singleLine,
        interactionSource = source,
        textStyle = TextStyle(fontFamily = Sans, fontSize = 15.sp, lineHeight = 22.sp, color = Ink),
        cursorBrush = SolidColor(Ink),
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().heightIn(min = minHeight)
                    .border(if (focused) 2.dp else 1.dp, Ink, FieldShape)
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
            ) {
                if (value.isEmpty()) Text(placeholder, fontFamily = Sans, fontSize = 15.sp, lineHeight = 22.sp, color = Faint)
                inner()
            }
        },
    )
}

data class SegOption(val label: String, val icon: ImageVector? = null)

/** A row of options in an outlined box; the chosen one sits in its own pill. */
@Composable
fun Segmented(options: List<SegOption>, selected: Int, onSelect: (Int) -> Unit, height: Dp = 46.dp) {
    Row(
        Modifier.fillMaxWidth().height(height).border(1.dp, Ink, RoundedCornerShape(16.dp)).padding(4.dp),
    ) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            Row(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(50))
                    .then(if (on) Modifier.border(1.dp, Ink, RoundedCornerShape(50)) else Modifier)
                    .clickable { onSelect(i) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                o.icon?.let { Icon(it, null, Modifier.size(16.dp), tint = if (on) Ink else Muted); Spacer(Modifier.width(7.dp)) }
                Text(
                    o.label, fontFamily = Sans, fontSize = 13.5.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = if (on) Ink else Muted,
                )
            }
        }
    }
}

@Composable
fun StepperPill(value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(
        Modifier.height(40.dp).border(1.dp, Ink, RoundedCornerShape(50)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepKey("−", value > range.first) { onChange(value - 1) }
        Text("$value", Modifier.widthIn(min = 24.dp), fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Ink, textAlign = TextAlign.Center)
        StepKey("+", value < range.last) { onChange(value + 1) }
    }
}

@Composable
private fun StepKey(sign: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(sign, fontFamily = Sans, fontSize = 18.sp, color = if (enabled) Ink else Hairline) }
}

@Composable
fun TimeField(minutes: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.height(48.dp).clip(FieldShape).border(1.dp, Ink, FieldShape).clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(Schedule.clockPadded(minutes), Modifier.weight(1f), fontFamily = Sans, fontSize = 15.sp, color = Ink)
        Icon(Icons.Outlined.Schedule, null, Modifier.size(17.dp), tint = Ink)
    }
}

/** A white sheet floating over a dimmed screen, like the template's dialogs. */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Paper).border(BorderStroke(1.dp, Hairline), RoundedCornerShape(24.dp)),
        content = content,
    )
}

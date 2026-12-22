package com.example.pixelart.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object CraftPalette {
    // Dynamic customizable accent hue: -1 = default Kawaii Craft (Strawberry/Honey/Cocoa), 0..359 = custom hue
    var accentHue by mutableIntStateOf(-1)

    private val DefaultLightBg = Color(0xFFFFF6EB)
    private val DefaultLightCard = Color(0xFFFFFDF9)
    private val DefaultLightWell = Color(0xFFFFF4E6)
    private val DefaultLightInk = Color(0xFF3F2A28)
    private val DefaultLightMuted = Color(0xFF7D625E)

    private val DefaultDarkBg = Color(0xFF211918)
    private val DefaultDarkCard = Color(0xFF2E2322)
    private val DefaultDarkWell = Color(0xFF3B2D2B)
    private val DefaultDarkInk = Color(0xFFF5D5BC)
    val DarkShadow = Color(0xFF0F0B0A)
    private val DefaultDarkMuted = Color(0xFFCBB2A0)

    private val DefaultBerry = Color(0xFFFF6B8B)
    private val DefaultBerryDark = Color(0xFFD94366)
    private val DefaultHoney = Color(0xFFFFE066)
    val Mint = Color(0xFF2EC4B6)

    // 4 soft pastel washi-tape colors for polaroid cards
    val TapeColors = listOf(
        Color(0xFFFF9EAA),
        Color(0xFF80ED99),
        Color(0xFFFFD166),
        Color(0xFF90E0EF)
    )

    // Helper functions for any hue h (-1 = default) so picker can preview at 60fps without recomposing whole tree
    fun lightBgFor(h: Int): Color = if (h < 0) DefaultLightBg else Color.hsl(h.toFloat(), 0.34f, 0.955f)
    fun lightWellFor(h: Int): Color = if (h < 0) DefaultLightWell else Color.hsl(h.toFloat(), 0.46f, 0.905f)
    fun lightInkFor(h: Int): Color = if (h < 0) DefaultLightInk else Color.hsl(h.toFloat(), 0.26f, 0.19f)
    fun lightMutedFor(h: Int): Color = if (h < 0) DefaultLightMuted else Color.hsl(h.toFloat(), 0.18f, 0.43f)

    fun darkBgFor(h: Int): Color = if (h < 0) DefaultDarkBg else Color.hsl(h.toFloat(), 0.21f, 0.11f)
    fun darkCardFor(h: Int): Color = if (h < 0) DefaultDarkCard else Color.hsl(h.toFloat(), 0.21f, 0.16f)
    fun darkWellFor(h: Int): Color = if (h < 0) DefaultDarkWell else Color.hsl(h.toFloat(), 0.27f, 0.22f)
    fun darkInkFor(h: Int): Color = if (h < 0) DefaultDarkInk else Color.hsl(h.toFloat(), 0.42f, 0.87f)
    fun darkMutedFor(h: Int): Color = if (h < 0) DefaultDarkMuted else Color.hsl(h.toFloat(), 0.26f, 0.70f)

    fun accentFor(h: Int): Color {
        if (h < 0) return DefaultBerry
        val l = if (h in 42..165) 0.49f else 0.62f
        return Color.hsl(h.toFloat(), 0.80f, l)
    }

    fun companionFor(h: Int): Color {
        if (h < 0) return DefaultHoney
        val pillHue = ((h + 40) % 360).toFloat()
        return Color.hsl(pillHue, 0.80f, 0.77f)
    }

    // Light "Stickerbook" palette
    val LightBg: Color get() = lightBgFor(accentHue)
    val LightCard: Color get() = DefaultLightCard
    val LightWell: Color get() = lightWellFor(accentHue)
    val LightInk: Color get() = lightInkFor(accentHue)
    val LightMuted: Color get() = lightMutedFor(accentHue)

    // Dark "Warm Cocoa" palette
    val DarkBg: Color get() = darkBgFor(accentHue)
    val DarkCard: Color get() = darkCardFor(accentHue)
    val DarkWell: Color get() = darkWellFor(accentHue)
    val DarkInk: Color get() = darkInkFor(accentHue)
    val DarkMuted: Color get() = darkMutedFor(accentHue)

    // Dynamic accents
    val Berry: Color get() = accentFor(accentHue)
    val BerryDark: Color
        get() {
            val h = accentHue
            return if (h < 0) DefaultBerryDark else Color.hsl(h.toFloat(), 0.78f, 0.46f)
        }
    val Honey: Color get() = companionFor(accentHue)

    fun dotColor(dark: Boolean): Color {
        val h = accentHue
        if (h < 0) return if (dark) Color(0x14FFD2AF) else Color(0x21B47850)
        return if (dark) {
            Color.hsl(h.toFloat(), 0.45f, 0.82f, alpha = 0.09f)
        } else {
            Color.hsl(h.toFloat(), 0.32f, 0.32f, alpha = 0.11f)
        }
    }

    fun hueLabel(h: Int = accentHue): String {
        if (h < 0) return "Клубника"
        return when {
            h < 18 -> "Алый"
            h < 40 -> "Персик"
            h < 68 -> "Мёд"
            h < 100 -> "Лимон"
            h < 140 -> "Яблоко"
            h < 175 -> "Матча"
            h < 200 -> "Мята"
            h < 232 -> "Небо"
            h < 262 -> "Черника"
            h < 292 -> "Лаванда"
            h < 322 -> "Сирень"
            h < 344 -> "Ягода"
            else -> "Клубника"
        }
    }

    fun ink(dark: Boolean) = if (dark) DarkInk else LightInk
    fun shadow(dark: Boolean) = if (dark) DarkShadow else LightInk
    fun card(dark: Boolean) = if (dark) DarkCard else LightCard
    fun well(dark: Boolean) = if (dark) DarkWell else LightWell
}

// Fast cached dot-paper background: 1 single GPU drawPoints call instead of ~1400 drawCircle calls per frame
fun Modifier.craftPaperBg(dark: Boolean): Modifier = this.drawWithCache {
    val step = 16.dp.toPx()
    val dotDiam = 2.3.dp.toPx()
    val cols = (size.width / step).toInt() + 1
    val rows = (size.height / step).toInt() + 1
    val points = ArrayList<Offset>(cols * rows)
    var y = step / 2f
    while (y < size.height) {
        var x = step / 2f
        while (x < size.width) {
            points.add(Offset(x, y))
            x += step
        }
        y += step
    }
    onDrawBehind {
        drawRect(if (dark) CraftPalette.DarkBg else CraftPalette.LightBg)
        drawPoints(
            points = points,
            pointMode = PointMode.Points,
            color = CraftPalette.dotColor(dark),
            strokeWidth = dotDiam,
            cap = StrokeCap.Round
        )
    }
}

fun Modifier.craftCardChrome(
    dark: Boolean,
    corner: Dp = 20.dp,
    bg: Color = CraftPalette.card(dark),
    borderWidth: Dp = 2.dp,
    shadowOffset: Dp = 3.dp
): Modifier = this.drawBehind {
    val r = corner.toPx()
    val off = shadowOffset.toPx()
    val sw = borderWidth.toPx()
    // Offset solid ink shadow
    if (off > 0f) {
        drawRoundRect(
            color = CraftPalette.shadow(dark),
            topLeft = Offset(off, off),
            size = Size(size.width, size.height),
            cornerRadius = CornerRadius(r, r)
        )
    }
    // Card fill
    drawRoundRect(
        color = bg,
        topLeft = Offset.Zero,
        size = Size(size.width, size.height),
        cornerRadius = CornerRadius(r, r)
    )
    // Crisp ink border
    drawRoundRect(
        color = CraftPalette.ink(dark),
        topLeft = Offset(sw / 2f, sw / 2f),
        size = Size(size.width - sw, size.height - sw),
        cornerRadius = CornerRadius(r, r),
        style = Stroke(width = sw)
    )
}

@Composable
fun PixelArtTheme(
    darkTheme: Boolean = false,
    accentHue: Int = CraftPalette.accentHue,
    content: @Composable () -> Unit
) {
    val colorScheme = remember(darkTheme, accentHue) {
        val accent = CraftPalette.accentFor(accentHue)
        if (darkTheme) {
            darkColorScheme(
                primary = accent,
                onPrimary = Color(0xFF1D1514),
                primaryContainer = CraftPalette.darkWellFor(accentHue),
                onPrimaryContainer = CraftPalette.darkInkFor(accentHue),
                secondary = CraftPalette.Mint,
                onSecondary = Color(0xFF121C1B),
                background = CraftPalette.darkBgFor(accentHue),
                onBackground = Color(0xFFFFF3E6),
                surface = CraftPalette.darkCardFor(accentHue),
                onSurface = Color(0xFFFFF3E6),
                surfaceVariant = CraftPalette.darkWellFor(accentHue),
                onSurfaceVariant = CraftPalette.darkMutedFor(accentHue),
                outline = CraftPalette.darkInkFor(accentHue),
                outlineVariant = CraftPalette.darkMutedFor(accentHue).copy(alpha = 0.4f)
            )
        } else {
            val onAccent = if (accentHue in 42..85) Color(0xFF2C221E) else Color.White
            lightColorScheme(
                primary = accent,
                onPrimary = onAccent,
                primaryContainer = CraftPalette.companionFor(accentHue),
                onPrimaryContainer = CraftPalette.lightInkFor(accentHue),
                secondary = CraftPalette.Mint,
                onSecondary = Color.White,
                background = CraftPalette.lightBgFor(accentHue),
                onBackground = CraftPalette.lightInkFor(accentHue),
                surface = CraftPalette.LightCard,
                onSurface = CraftPalette.lightInkFor(accentHue),
                surfaceVariant = CraftPalette.lightWellFor(accentHue),
                onSurfaceVariant = CraftPalette.lightMutedFor(accentHue),
                outline = CraftPalette.lightInkFor(accentHue),
                outlineVariant = CraftPalette.lightMutedFor(accentHue).copy(alpha = 0.35f)
            )
        }
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}

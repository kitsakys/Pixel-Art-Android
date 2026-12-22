package com.example.pixelart.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object CraftPalette {
    // Dynamic customizable accent hue: -1 = default Kawaii Craft (Strawberry/Honey/Cocoa), 0..359 = custom hue
    var accentHue by mutableIntStateOf(-1)
    var accentVivid by mutableStateOf(false)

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

    private fun sMult(): Float = if (accentVivid) 1.15f else 0.92f

    // Light "Stickerbook" palette (adapts smoothly when accentHue >= 0)
    val LightBg: Color
        get() {
            val h = accentHue
            if (h < 0) return DefaultLightBg
            val s = (0.32f * sMult()).coerceIn(0.18f, 0.48f)
            return Color.hsl(h.toFloat(), s, 0.955f)
        }

    val LightCard: Color
        get() = DefaultLightCard

    val LightWell: Color
        get() {
            val h = accentHue
            if (h < 0) return DefaultLightWell
            val s = (0.45f * sMult()).coerceIn(0.24f, 0.62f)
            return Color.hsl(h.toFloat(), s, 0.905f)
        }

    val LightInk: Color
        get() {
            val h = accentHue
            if (h < 0) return DefaultLightInk
            return Color.hsl(h.toFloat(), 0.26f, 0.19f)
        }

    val LightMuted: Color
        get() {
            val h = accentHue
            if (h < 0) return DefaultLightMuted
            return Color.hsl(h.toFloat(), 0.18f, 0.43f)
        }

    // Dark "Warm Cocoa" palette (adapts smoothly when accentHue >= 0)
    val DarkBg: Color
        get() {
            val h = accentHue
            if (h < 0) return DefaultDarkBg
            val s = (0.20f * sMult()).coerceIn(0.12f, 0.30f)
            return Color.hsl(h.toFloat(), s, 0.11f)
        }

    val DarkCard: Color
        get() {
            val h = accentHue
            if (h < 0) return DefaultDarkCard
            val s = (0.20f * sMult()).coerceIn(0.12f, 0.30f)
            return Color.hsl(h.toFloat(), s, 0.16f)
        }

    val DarkWell: Color
        get() {
            val h = accentHue
            if (h < 0) return DefaultDarkWell
            val s = (0.26f * sMult()).coerceIn(0.16f, 0.38f)
            return Color.hsl(h.toFloat(), s, 0.22f)
        }

    val DarkInk: Color
        get() {
            val h = accentHue
            if (h < 0) return DefaultDarkInk
            return Color.hsl(h.toFloat(), 0.42f, 0.87f)
        }

    val DarkMuted: Color
        get() {
            val h = accentHue
            if (h < 0) return DefaultDarkMuted
            return Color.hsl(h.toFloat(), 0.26f, 0.70f)
        }

    // Dynamic primary accent (replaces Berry everywhere seamlessly)
    val Berry: Color
        get() {
            val h = accentHue
            if (h < 0) return DefaultBerry
            val s = (0.78f * sMult()).coerceIn(0.58f, 0.92f)
            val l = if (h in 42..165) 0.49f else 0.62f
            return Color.hsl(h.toFloat(), s, l)
        }

    val BerryDark: Color
        get() {
            val h = accentHue
            if (h < 0) return DefaultBerryDark
            val s = (0.76f * sMult()).coerceIn(0.55f, 0.90f)
            return Color.hsl(h.toFloat(), s, 0.46f)
        }

    // Harmonious companion pill accent (replaces Honey on active light tabs & chips)
    val Honey: Color
        get() {
            val h = accentHue
            if (h < 0) return DefaultHoney
            val pillHue = ((h + 40) % 360).toFloat()
            return Color.hsl(pillHue, 0.80f, 0.77f)
        }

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

fun Modifier.craftPaperBg(dark: Boolean): Modifier = this.drawBehind {
    drawRect(if (dark) CraftPalette.DarkBg else CraftPalette.LightBg)
    val dotColor = CraftPalette.dotColor(dark)
    val step = 16.dp.toPx()
    val radius = 1.15.dp.toPx()
    var y = step / 2f
    while (y < size.height) {
        var x = step / 2f
        while (x < size.width) {
            drawCircle(color = dotColor, radius = radius, center = Offset(x, y))
            x += step
        }
        y += step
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
    accentVivid: Boolean = CraftPalette.accentVivid,
    content: @Composable () -> Unit
) {
    val colorScheme = remember(darkTheme, accentHue, accentVivid) {
        val accent = CraftPalette.Berry
        if (darkTheme) {
            darkColorScheme(
                primary = accent,
                onPrimary = Color(0xFF1D1514),
                primaryContainer = CraftPalette.DarkWell,
                onPrimaryContainer = CraftPalette.DarkInk,
                secondary = CraftPalette.Mint,
                onSecondary = Color(0xFF121C1B),
                background = CraftPalette.DarkBg,
                onBackground = Color(0xFFFFF3E6),
                surface = CraftPalette.DarkCard,
                onSurface = Color(0xFFFFF3E6),
                surfaceVariant = CraftPalette.DarkWell,
                onSurfaceVariant = CraftPalette.DarkMuted,
                outline = CraftPalette.DarkInk,
                outlineVariant = CraftPalette.DarkMuted.copy(alpha = 0.4f)
            )
        } else {
            val onAccent = if (accentHue in 42..85) Color(0xFF2C221E) else Color.White
            lightColorScheme(
                primary = accent,
                onPrimary = onAccent,
                primaryContainer = CraftPalette.Honey,
                onPrimaryContainer = CraftPalette.LightInk,
                secondary = CraftPalette.Mint,
                onSecondary = Color.White,
                background = CraftPalette.LightBg,
                onBackground = CraftPalette.LightInk,
                surface = CraftPalette.LightCard,
                onSurface = CraftPalette.LightInk,
                surfaceVariant = CraftPalette.LightWell,
                onSurfaceVariant = CraftPalette.LightMuted,
                outline = CraftPalette.LightInk,
                outlineVariant = CraftPalette.LightMuted.copy(alpha = 0.35f)
            )
        }
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}

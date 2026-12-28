package com.focuspet.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 四套主题的配色 / 圆角 / 字体 token（对应新版网页的四主题：
 * quiet 安静计时器 / cassette 磁带未来 / moss 苔藓与栗子 / glass 液态玻璃）。
 */
data class PetPalette(
    val id: String,
    val label: String,
    val desc: String,
    val dark: Boolean,
    val bg: Color,
    val bgGradient: List<Color>? = null,
    val surface: Color,
    val surface2: Color,
    val cardBg: Color,
    val cardBorder: Color,
    val inputBg: Color,
    val paper: Color,
    val onPaper: Color,
    val onPaperMuted: Color,
    val onPaperAccent: Color,
    val onPaperLine: Color,
    val text: Color,
    val muted: Color,
    val line: Color,
    val accent: Color,
    val accentText: Color,
    val accent2: Color,
    val danger: Color,
    val dangerText: Color,
    val focusRing: Color,
    val navBg: Color,
    val navIndicator: Color,
    val chipBg: Color,
    val scrim: Color,
    val cardRadius: Dp,
    val btnRadius: Dp,
    val inputRadius: Dp,
    val cardShadow: Dp,
    val square: Boolean,
    val serifTitles: Boolean,
    val monoNumbers: Boolean,
    val mossStage: Boolean,
    val scanlines: Boolean,
) {
    val headingFont: FontFamily get() = if (serifTitles) FontFamily.Serif else FontFamily.SansSerif
    val numFont: FontFamily get() = if (monoNumbers) FontFamily.Monospace else FontFamily.SansSerif
    val bodyFont: FontFamily get() = FontFamily.SansSerif
}

private val DEFAULT_ACCENT = Color(0xFF5B7A55)

object PetThemes {
    val quiet = PetPalette(
        id = "quiet", label = "安静计时器", desc = "极简主义 · 极简留白", dark = false,
        bg = Color(0xFFF7F6F2), surface = Color(0xFFF7F6F2), surface2 = Color(0xFFFFFFFF),
        cardBg = Color(0xFFF7F6F2), cardBorder = Color(0x1F111111), inputBg = Color(0x00000000),
        paper = Color(0xFFF7F6F2), onPaper = Color(0xFF111111), onPaperMuted = Color(0xFF6B6B67), onPaperAccent = Color(0xFFC93A28), onPaperLine = Color(0x1F111111), text = Color(0xFF111111), muted = Color(0xFF6B6B67),
        line = Color(0x1F111111), accent = Color(0xFFC93A28), accentText = Color(0xFFFFFFFF),
        accent2 = Color(0xFF2F6F5E), danger = Color(0xFFC93A28), dangerText = Color(0xFFC93A28),
        focusRing = Color(0xFF111111), navBg = Color(0xFFF7F6F2), navIndicator = Color(0xFF111111),
        chipBg = Color(0x00000000), scrim = Color(0x80111111),
        cardRadius = 0.dp, btnRadius = 4.dp, inputRadius = 0.dp, cardShadow = 0.dp,
        square = true, serifTitles = false, monoNumbers = true, mossStage = false, scanlines = false,
    )

    val cassette = PetPalette(
        id = "cassette", label = "磁带未来", desc = "复古未来主义 · 像素栗子", dark = true,
        bg = Color(0xFF0B1412), surface = Color(0xFF0B1412), surface2 = Color(0xFF11211C),
        cardBg = Color(0xFF0E1A17), cardBorder = Color(0x426CFF9A), inputBg = Color(0xFF0B1412),
        paper = Color(0xFFF2EBDD), onPaper = Color(0xFF0B1412), onPaperMuted = Color(0xFF4C5A54), onPaperAccent = Color(0xFF1E7A4C), onPaperLine = Color(0x660B1412), text = Color(0xFF6CFF9A), muted = Color(0xFFA9C4B5),
        line = Color(0x426CFF9A), accent = Color(0xFF6CFF9A), accentText = Color(0xFF0B1412),
        accent2 = Color(0xFFFFB000), danger = Color(0xFFD94B3D), dangerText = Color(0xFFFF8A7A),
        focusRing = Color(0xFFFFB000), navBg = Color(0xFF0B1412), navIndicator = Color(0xFF6CFF9A),
        chipBg = Color(0x00000000), scrim = Color(0xB30B1412),
        cardRadius = 0.dp, btnRadius = 0.dp, inputRadius = 0.dp, cardShadow = 0.dp,
        square = true, serifTitles = false, monoNumbers = true, mossStage = false, scanlines = true,
    )

    val moss = PetPalette(
        id = "moss", label = "苔藓与栗子", desc = "自然有机感 · 苔藓场景", dark = false,
        bg = Color(0xFFF1F2EA), surface = Color(0xFFFBFBF6), surface2 = Color(0xFFF5F6EE),
        cardBg = Color(0xFFFBFBF6), cardBorder = Color(0x142C4438), inputBg = Color(0xFFF5F6EE),
        paper = Color(0xFFFBFBF6), onPaper = Color(0xFF2C4438), onPaperMuted = Color(0xFF55675C), onPaperAccent = Color(0xFF5B7A55), onPaperLine = Color(0x1F2C4438), text = Color(0xFF2C4438), muted = Color(0xFF55675C),
        line = Color(0x1F2C4438), accent = Color(0xFF5B7A55), accentText = Color(0xFFFFFFFF),
        accent2 = Color(0xFF7B4B2A), danger = Color(0xFF9A4F3D), dangerText = Color(0xFF9A4F3D),
        focusRing = Color(0xFF2C4438), navBg = Color(0xFFF1F2EA), navIndicator = Color(0x245B7A55),
        chipBg = Color(0x1F5B7A55), scrim = Color(0x662C4438),
        cardRadius = 24.dp, btnRadius = 999.dp, inputRadius = 16.dp, cardShadow = 4.dp,
        square = false, serifTitles = true, monoNumbers = false, mossStage = true, scanlines = false,
    )

    val glass = PetPalette(
        id = "glass", label = "液态玻璃", desc = "毛玻璃浮层 · 松绿金边", dark = false,
        bg = Color(0xFFE7EBE3),
        bgGradient = listOf(Color(0xFFE8EFE4), Color(0xFFF0ECDD), Color(0xFFDDE9E0)),
        surface = Color(0xCCFFFFFF), surface2 = Color(0x80FFFFFF),
        cardBg = Color(0xBFFFFFFF), cardBorder = Color(0x99FFFFFF), inputBg = Color(0x99FFFFFF),
        paper = Color(0xFFF7F8F3), onPaper = Color(0xFF1F3D33), onPaperMuted = Color(0xFF5E6F64), onPaperAccent = Color(0xFF1F3D33), onPaperLine = Color(0x331F3D33), text = Color(0xFF1F3D33), muted = Color(0xFF5E6F64),
        line = Color(0x66FFFFFF), accent = Color(0xFF1F3D33), accentText = Color(0xFFFFFFFF),
        accent2 = Color(0xFFB08A4A), danger = Color(0xFFB3432F), dangerText = Color(0xFFB3432F),
        focusRing = Color(0xFF1F3D33), navBg = Color(0xCCFFFFFF), navIndicator = Color(0xFF1F3D33),
        chipBg = Color(0x66FFFFFF), scrim = Color(0x401F3D33),
        cardRadius = 26.dp, btnRadius = 999.dp, inputRadius = 999.dp, cardShadow = 8.dp,
        square = false, serifTitles = false, monoNumbers = false, mossStage = false, scanlines = false,
    )

    val all: List<PetPalette> = listOf(quiet, cassette, moss, glass)

    fun of(id: String?): PetPalette = all.firstOrNull { it.id == id } ?: moss
}

val LocalPalette = staticCompositionLocalOf { PetThemes.moss }

@Composable
fun FocusPetTheme(themeId: String?, content: @Composable () -> Unit) {
    val p = PetThemes.of(themeId)
    val scheme = if (p.dark) {
        darkColorScheme(
            primary = p.accent, onPrimary = p.accentText, background = p.bg, onBackground = p.text,
            surface = p.cardBg, onSurface = p.text, secondary = p.accent2, outline = p.line, error = p.danger,
        )
    } else {
        lightColorScheme(
            primary = p.accent, onPrimary = p.accentText, background = p.bg, onBackground = p.text,
            surface = p.paper, onSurface = p.text, secondary = p.accent2, outline = p.line, error = p.danger,
        )
    }
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, typography = Typography()) { content() }
    }
}

/** 兜底颜色，避免某些地方 palette 缺省时取不到。 */
val FallbackAccent = DEFAULT_ACCENT

package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable

data class IdePalette(
    val id: String,
    val name: String,
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceOverlay: Color,
    val border: Color,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val editorBackground: Color,
    val gutterBackground: Color,
    val activeLineBackground: Color,
    val selectionBackground: Color,
    val bracketMatchBackground: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val info: Color,
    // Syntax tokens
    val syntaxKeyword: Color,
    val syntaxString: Color,
    val syntaxComment: Color,
    val syntaxNumber: Color,
    val syntaxType: Color,
    val syntaxFunction: Color,
    val syntaxAnnotation: Color,
    val syntaxOperator: Color,
    val syntaxTag: Color,
    val syntaxAttribute: Color
)

@Serializable
data class CustomPaletteConfig(
    val name: String = "Custom Theme",
    val isDark: Boolean = true,
    val backgroundHex: String = "#0B0E14",
    val surfaceHex: String = "#111622",
    val editorBackgroundHex: String = "#0D1117",
    val primaryHex: String = "#38BDF8",
    val secondaryHex: String = "#A78BFA",
    val textPrimaryHex: String = "#E6EDF3",
    val syntaxKeywordHex: String = "#C084FC",
    val syntaxStringHex: String = "#6EE7B7",
    val syntaxCommentHex: String = "#64748B",
    val syntaxFunctionHex: String = "#60A5FA"
) {
    fun toIdePalette(): IdePalette {
        val base = if (isDark) IdeThemes.NovaObsidian else IdeThemes.LightFrost
        val bg = parseHexColor(backgroundHex, base.background)
        val surf = parseHexColor(surfaceHex, base.surface)
        val edBg = parseHexColor(editorBackgroundHex, base.editorBackground)
        val prim = parseHexColor(primaryHex, base.primary)
        val sec = parseHexColor(secondaryHex, base.secondary)
        val txt = parseHexColor(textPrimaryHex, base.textPrimary)
        return base.copy(
            id = "custom_user_theme",
            name = name.ifBlank { "Custom Theme" },
            isDark = isDark,
            background = bg,
            surface = surf,
            surfaceElevated = if (isDark) surf.copy(alpha = 0.9f) else base.surfaceElevated,
            editorBackground = edBg,
            gutterBackground = bg,
            primary = prim,
            secondary = sec,
            textPrimary = txt,
            selectionBackground = prim.copy(alpha = 0.25f),
            bracketMatchBackground = sec.copy(alpha = 0.32f),
            syntaxKeyword = parseHexColor(syntaxKeywordHex, base.syntaxKeyword),
            syntaxString = parseHexColor(syntaxStringHex, base.syntaxString),
            syntaxComment = parseHexColor(syntaxCommentHex, base.syntaxComment),
            syntaxFunction = parseHexColor(syntaxFunctionHex, base.syntaxFunction)
        )
    }
}

fun parseHexColor(hex: String, fallback: Color): Color {
    val clean = hex.trim().removePrefix("#")
    val value = clean.toLongOrNull(16) ?: return fallback
    return when (clean.length) {
        6 -> Color(0xFF000000L or value)
        8 -> Color(value)
        else -> fallback
    }
}

fun Color.toHexRgb(): String {
    val r = (red * 255).toInt().coerceIn(0, 255)
    val g = (green * 255).toInt().coerceIn(0, 255)
    val b = (blue * 255).toInt().coerceIn(0, 255)
    return String.format("#%02X%02X%02X", r, g, b)
}

object IdeThemes {
    val NovaObsidian = IdePalette(
        id = "nova_obsidian",
        name = "Dark (Obsidian)",
        isDark = true,
        background = Color(0xFF0B0E14),
        surface = Color(0xFF111622),
        surfaceElevated = Color(0xFF171D2D),
        surfaceOverlay = Color(0xFF1E263B),
        border = Color(0xFF252E42),
        primary = Color(0xFF38BDF8),
        secondary = Color(0xFFA78BFA),
        tertiary = Color(0xFF34D399),
        textPrimary = Color(0xFFE6EDF3),
        textSecondary = Color(0xFF9FB0C7),
        textMuted = Color(0xFF64748B),
        editorBackground = Color(0xFF0D1117),
        gutterBackground = Color(0xFF0B0E14),
        activeLineBackground = Color(0xFF161D2B),
        selectionBackground = Color(0x4438BDF8),
        bracketMatchBackground = Color(0x55A78BFA),
        success = Color(0xFF34D399),
        warning = Color(0xFFFBBF24),
        error = Color(0xFFF87171),
        info = Color(0xFF38BDF8),
        syntaxKeyword = Color(0xFFC084FC),
        syntaxString = Color(0xFF6EE7B7),
        syntaxComment = Color(0xFF64748B),
        syntaxNumber = Color(0xFFFBBF24),
        syntaxType = Color(0xFF38BDF8),
        syntaxFunction = Color(0xFF60A5FA),
        syntaxAnnotation = Color(0xFFF472B6),
        syntaxOperator = Color(0xFF94A3B8),
        syntaxTag = Color(0xFFF87171),
        syntaxAttribute = Color(0xFFFCD34D)
    )

    val LightFrost = IdePalette(
        id = "light_frost",
        name = "Light",
        isDark = false,
        background = Color(0xFFF8FAFC),
        surface = Color(0xFFFFFFFF),
        surfaceElevated = Color(0xFFF1F5F9),
        surfaceOverlay = Color(0xFFE2E8F0),
        border = Color(0xFFCBD5E1),
        primary = Color(0xFF0284C7),
        secondary = Color(0xFF7C3AED),
        tertiary = Color(0xFF059669),
        textPrimary = Color(0xFF0F172A),
        textSecondary = Color(0xFF475569),
        textMuted = Color(0xFF94A3B8),
        editorBackground = Color(0xFFFFFFFF),
        gutterBackground = Color(0xFFF8FAFC),
        activeLineBackground = Color(0xFFF1F5F9),
        selectionBackground = Color(0x330284C7),
        bracketMatchBackground = Color(0x447C3AED),
        success = Color(0xFF059669),
        warning = Color(0xFFD97706),
        error = Color(0xFFDC2626),
        info = Color(0xFF0284C7),
        syntaxKeyword = Color(0xFF7C3AED),
        syntaxString = Color(0xFF059669),
        syntaxComment = Color(0xFF94A3B8),
        syntaxNumber = Color(0xFFD97706),
        syntaxType = Color(0xFF0284C7),
        syntaxFunction = Color(0xFF2563EB),
        syntaxAnnotation = Color(0xFFDB2777),
        syntaxOperator = Color(0xFF475569),
        syntaxTag = Color(0xFFDC2626),
        syntaxAttribute = Color(0xFFD97706)
    )

    val MidnightAurora = IdePalette(
        id = "midnight_aurora",
        name = "Midnight",
        isDark = true,
        background = Color(0xFF050811),
        surface = Color(0xFF0B1120),
        surfaceElevated = Color(0xFF111A2E),
        surfaceOverlay = Color(0xFF192642),
        border = Color(0xFF223354),
        primary = Color(0xFF2DD4BF),
        secondary = Color(0xFF818CF8),
        tertiary = Color(0xFFF472B6),
        textPrimary = Color(0xFFF1F5F9),
        textSecondary = Color(0xFF94A3B8),
        textMuted = Color(0xFF52637A),
        editorBackground = Color(0xFF070C18),
        gutterBackground = Color(0xFF050811),
        activeLineBackground = Color(0xFF111B30),
        selectionBackground = Color(0x442DD4BF),
        bracketMatchBackground = Color(0x55818CF8),
        success = Color(0xFF2DD4BF),
        warning = Color(0xFFF59E0B),
        error = Color(0xFFFB7185),
        info = Color(0xFF38BDF8),
        syntaxKeyword = Color(0xFF818CF8),
        syntaxString = Color(0xFF2DD4BF),
        syntaxComment = Color(0xFF52637A),
        syntaxNumber = Color(0xFFFBBF24),
        syntaxType = Color(0xFF38BDF8),
        syntaxFunction = Color(0xFFF472B6),
        syntaxAnnotation = Color(0xFFA78BFA),
        syntaxOperator = Color(0xFF94A3B8),
        syntaxTag = Color(0xFFFB7185),
        syntaxAttribute = Color(0xFFFBBF24)
    )

    val Dracula = IdePalette(
        id = "dracula",
        name = "Dracula",
        isDark = true,
        background = Color(0xFF21222C),
        surface = Color(0xFF282A36),
        surfaceElevated = Color(0xFF313442),
        surfaceOverlay = Color(0xFF3B3F51),
        border = Color(0xFF44475A),
        primary = Color(0xFFBD93F9),
        secondary = Color(0xFFFF79C6),
        tertiary = Color(0xFF50FA7B),
        textPrimary = Color(0xFFF8F8F2),
        textSecondary = Color(0xFFBFBFD9),
        textMuted = Color(0xFF6272A4),
        editorBackground = Color(0xFF282A36),
        gutterBackground = Color(0xFF21222C),
        activeLineBackground = Color(0xFF343746),
        selectionBackground = Color(0x5544475A),
        bracketMatchBackground = Color(0x55BD93F9),
        success = Color(0xFF50FA7B),
        warning = Color(0xFFFFB86C),
        error = Color(0xFFFF5555),
        info = Color(0xFF8BE9FD),
        syntaxKeyword = Color(0xFFFF79C6),
        syntaxString = Color(0xFFF1FA8C),
        syntaxComment = Color(0xFF6272A4),
        syntaxNumber = Color(0xFFBD93F9),
        syntaxType = Color(0xFF8BE9FD),
        syntaxFunction = Color(0xFF50FA7B),
        syntaxAnnotation = Color(0xFFFFB86C),
        syntaxOperator = Color(0xFFFF79C6),
        syntaxTag = Color(0xFFFF79C6),
        syntaxAttribute = Color(0xFF50FA7B)
    )

    val Monokai = IdePalette(
        id = "monokai",
        name = "Monokai",
        isDark = true,
        background = Color(0xFF1E1F1C),
        surface = Color(0xFF272822),
        surfaceElevated = Color(0xFF30312B),
        surfaceOverlay = Color(0xFF3E3D32),
        border = Color(0xFF49483E),
        primary = Color(0xFFA6E22E),
        secondary = Color(0xFFF92672),
        tertiary = Color(0xFF66D9EF),
        textPrimary = Color(0xFFF8F8F2),
        textSecondary = Color(0xFFCFCFC2),
        textMuted = Color(0xFF75715E),
        editorBackground = Color(0xFF272822),
        gutterBackground = Color(0xFF1E1F1C),
        activeLineBackground = Color(0xFF34352E),
        selectionBackground = Color(0x5549483E),
        bracketMatchBackground = Color(0x55A6E22E),
        success = Color(0xFFA6E22E),
        warning = Color(0xFFFD971F),
        error = Color(0xFFF92672),
        info = Color(0xFF66D9EF),
        syntaxKeyword = Color(0xFFF92672),
        syntaxString = Color(0xFFE6DB74),
        syntaxComment = Color(0xFF75715E),
        syntaxNumber = Color(0xFFAE81FF),
        syntaxType = Color(0xFF66D9EF),
        syntaxFunction = Color(0xFFA6E22E),
        syntaxAnnotation = Color(0xFFFD971F),
        syntaxOperator = Color(0xFFF92672),
        syntaxTag = Color(0xFFF92672),
        syntaxAttribute = Color(0xFFA6E22E)
    )

    val Nord = IdePalette(
        id = "nord",
        name = "Nord",
        isDark = true,
        background = Color(0xFF242933),
        surface = Color(0xFF2E3440),
        surfaceElevated = Color(0xFF3B4252),
        surfaceOverlay = Color(0xFF434C5E),
        border = Color(0xFF4C566A),
        primary = Color(0xFF88C0D0),
        secondary = Color(0xFF81A1C1),
        tertiary = Color(0xFFA3BE8C),
        textPrimary = Color(0xFFECEFF4),
        textSecondary = Color(0xFFD8DEE9),
        textMuted = Color(0xFF7B88A1),
        editorBackground = Color(0xFF2E3440),
        gutterBackground = Color(0xFF272C36),
        activeLineBackground = Color(0xFF3B4252),
        selectionBackground = Color(0x4488C0D0),
        bracketMatchBackground = Color(0x5581A1C1),
        success = Color(0xFFA3BE8C),
        warning = Color(0xFFEBCB8B),
        error = Color(0xFFBF616A),
        info = Color(0xFF88C0D0),
        syntaxKeyword = Color(0xFF81A1C1),
        syntaxString = Color(0xFFA3BE8C),
        syntaxComment = Color(0xFF616E88),
        syntaxNumber = Color(0xFFB48EAD),
        syntaxType = Color(0xFF8FBCBB),
        syntaxFunction = Color(0xFF88C0D0),
        syntaxAnnotation = Color(0xFFD08770),
        syntaxOperator = Color(0xFF81A1C1),
        syntaxTag = Color(0xFF81A1C1),
        syntaxAttribute = Color(0xFF8FBCBB)
    )

    val SolarizedDark = IdePalette(
        id = "solarized_dark",
        name = "Solarized Dark",
        isDark = true,
        background = Color(0xFF00212B),
        surface = Color(0xFF002B36),
        surfaceElevated = Color(0xFF073642),
        surfaceOverlay = Color(0xFF0D4452),
        border = Color(0xFF194B58),
        primary = Color(0xFF268BD2),
        secondary = Color(0xFF2AA198),
        tertiary = Color(0xFF859900),
        textPrimary = Color(0xFF93A1A1),
        textSecondary = Color(0xFF839496),
        textMuted = Color(0xFF586E75),
        editorBackground = Color(0xFF002B36),
        gutterBackground = Color(0xFF00232C),
        activeLineBackground = Color(0xFF073642),
        selectionBackground = Color(0x44268BD2),
        bracketMatchBackground = Color(0x552AA198),
        success = Color(0xFF859900),
        warning = Color(0xFFB58900),
        error = Color(0xFFDC322F),
        info = Color(0xFF268BD2),
        syntaxKeyword = Color(0xFF859900),
        syntaxString = Color(0xFF2AA198),
        syntaxComment = Color(0xFF586E75),
        syntaxNumber = Color(0xFFD33682),
        syntaxType = Color(0xFFB58900),
        syntaxFunction = Color(0xFF268BD2),
        syntaxAnnotation = Color(0xFFCB4B16),
        syntaxOperator = Color(0xFF839496),
        syntaxTag = Color(0xFF268BD2),
        syntaxAttribute = Color(0xFF93A1A1)
    )

    val builtInThemes = listOf(
        NovaObsidian,
        LightFrost,
        MidnightAurora,
        Dracula,
        Monokai,
        Nord,
        SolarizedDark
    )

    fun byId(id: String): IdePalette =
        builtInThemes.firstOrNull { it.id == id } ?: NovaObsidian
}

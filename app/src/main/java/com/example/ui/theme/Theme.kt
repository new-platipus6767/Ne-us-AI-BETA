package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class ThemeMode {
    SYSTEM, DARK, LIGHT
}

enum class AccentTheme(
    val label: String,
    val swatchHex: Long
) {
    CLASSIC("Clásico", 0xFFFAFAFA),
    ROSE("Rosa", 0xFFFF66A6),
    BLUE("Azul", 0xFF3B82F6),
    EMERALD("Esmeralda", 0xFF10B981),
    VIOLET("Violeta", 0xFF8B5CF6),
    AMBER("Ámbar", 0xFFF59E0B)
}

@Immutable
data class NexusSemanticColors(
    val success: Color,
    val warning: Color,
    val error: Color,
    val codeBackground: Color,
    val codeKeyword: Color,
    val codeString: Color,
    val codeComment: Color,
    val codeNumber: Color,
    val chartPrimary: Color,
    val chartSecondary: Color,
    val chartGrid: Color,
    val isDark: Boolean
)

val LocalNexusColors = staticCompositionLocalOf {
    NexusSemanticColors(
        success = StatusSuccessDark,
        warning = StatusWarningDark,
        error = StatusErrorDark,
        codeBackground = ObsidianSurface,
        codeKeyword = SyntaxKeywordDark,
        codeString = SyntaxStringDark,
        codeComment = SyntaxCommentDark,
        codeNumber = SyntaxNumberDark,
        chartPrimary = PureWhite,
        chartSecondary = AshGrayLight,
        chartGrid = HairlineDark,
        isDark = true
    )
}

private fun accentDarkPalette(accent: AccentTheme): Triple<Color, Color, Color> = when (accent) {
    AccentTheme.CLASSIC -> Triple(PureWhite, ObsidianBlack, ObsidianSurfaceContainer)
    AccentTheme.ROSE -> Triple(RosePrimaryDark, RoseOnPrimaryDark, RoseContainerDark)
    AccentTheme.BLUE -> Triple(BluePrimaryDark, BlueOnPrimaryDark, BlueContainerDark)
    AccentTheme.EMERALD -> Triple(EmeraldPrimaryDark, EmeraldOnPrimaryDark, EmeraldContainerDark)
    AccentTheme.VIOLET -> Triple(VioletPrimaryDark, VioletOnPrimaryDark, VioletContainerDark)
    AccentTheme.AMBER -> Triple(AmberPrimaryDark, AmberOnPrimaryDark, AmberContainerDark)
}

private fun accentLightPalette(accent: AccentTheme): Triple<Color, Color, Color> = when (accent) {
    AccentTheme.CLASSIC -> Triple(InkBlack, ChalkBackground, ChalkSurfaceContainer)
    AccentTheme.ROSE -> Triple(RosePrimaryLight, RoseOnPrimaryLight, RoseContainerLight)
    AccentTheme.BLUE -> Triple(BluePrimaryLight, BlueOnPrimaryLight, BlueContainerLight)
    AccentTheme.EMERALD -> Triple(EmeraldPrimaryLight, EmeraldOnPrimaryLight, EmeraldContainerLight)
    AccentTheme.VIOLET -> Triple(VioletPrimaryLight, VioletOnPrimaryLight, VioletContainerLight)
    AccentTheme.AMBER -> Triple(AmberPrimaryLight, AmberOnPrimaryLight, AmberContainerLight)
}

private fun buildDarkColorScheme(highContrast: Boolean, accent: AccentTheme): ColorScheme {
    val (primary, onPrimary, container) = accentDarkPalette(accent)
    val bg = when (accent) {
        AccentTheme.CLASSIC -> ObsidianBlack
        AccentTheme.ROSE -> Color(0xFF130B10)
        AccentTheme.BLUE -> Color(0xFF0A0F18)
        AccentTheme.EMERALD -> Color(0xFF091310)
        AccentTheme.VIOLET -> Color(0xFF100C1A)
        AccentTheme.AMBER -> Color(0xFF141008)
    }
    val surface = when (accent) {
        AccentTheme.CLASSIC -> ObsidianSurface
        AccentTheme.ROSE -> Color(0xFF1C1017)
        AccentTheme.BLUE -> Color(0xFF111826)
        AccentTheme.EMERALD -> Color(0xFF0F1D18)
        AccentTheme.VIOLET -> Color(0xFF181326)
        AccentTheme.AMBER -> Color(0xFF1E180D)
    }
    val elevated = when (accent) {
        AccentTheme.CLASSIC -> ObsidianSurfaceElevated
        AccentTheme.ROSE -> Color(0xFF281721)
        AccentTheme.BLUE -> Color(0xFF182235)
        AccentTheme.EMERALD -> Color(0xFF162922)
        AccentTheme.VIOLET -> Color(0xFF221B36)
        AccentTheme.AMBER -> Color(0xFF2A2112)
    }
    val outline = when {
        accent == AccentTheme.CLASSIC && highContrast -> HairlineDarkHighContrast
        accent == AccentTheme.CLASSIC -> HairlineDark
        highContrast -> primary.copy(alpha = 0.55f)
        else -> primary.copy(alpha = 0.30f)
    }
    return darkColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = container,
        onPrimaryContainer = PureWhite,
        secondary = if (accent == AccentTheme.CLASSIC) ChalkWhite else primary.copy(alpha = 0.88f),
        onSecondary = onPrimary,
        secondaryContainer = elevated,
        onSecondaryContainer = PureWhite,
        tertiary = AshGrayLight,
        onTertiary = ObsidianBlack,
        background = bg,
        onBackground = PureWhite,
        surface = surface,
        onSurface = ChalkWhite,
        surfaceVariant = elevated,
        onSurfaceVariant = if (highContrast) AshGrayHighContrastLight else AshGrayLight,
        surfaceContainerLowest = bg,
        surfaceContainerLow = surface,
        surfaceContainer = elevated,
        surfaceContainerHigh = container,
        outline = outline,
        outlineVariant = if (accent == AccentTheme.CLASSIC) ObsidianSurfaceContainer else primary.copy(alpha = 0.18f),
        error = StatusErrorDark,
        onError = ObsidianBlack
    )
}

private fun buildLightColorScheme(highContrast: Boolean, accent: AccentTheme): ColorScheme {
    val (primary, onPrimary, container) = accentLightPalette(accent)
    val bg = when (accent) {
        AccentTheme.CLASSIC -> ChalkBackground
        AccentTheme.ROSE -> Color(0xFFFFF7FA)
        AccentTheme.BLUE -> Color(0xFFF5F8FF)
        AccentTheme.EMERALD -> Color(0xFFF4FBF8)
        AccentTheme.VIOLET -> Color(0xFFF8F5FF)
        AccentTheme.AMBER -> Color(0xFFFFFBF2)
    }
    val surface = when (accent) {
        AccentTheme.CLASSIC -> ChalkSurface
        AccentTheme.ROSE -> Color(0xFFFCEEF4)
        AccentTheme.BLUE -> Color(0xFFECF2FD)
        AccentTheme.EMERALD -> Color(0xFFE8F7F0)
        AccentTheme.VIOLET -> Color(0xFFF1ECFD)
        AccentTheme.AMBER -> Color(0xFFFCF3DF)
    }
    val elevated = when (accent) {
        AccentTheme.CLASSIC -> ChalkSurfaceElevated
        AccentTheme.ROSE -> Color(0xFFF8E1EB)
        AccentTheme.BLUE -> Color(0xFFE0EAFC)
        AccentTheme.EMERALD -> Color(0xFFD9F1E6)
        AccentTheme.VIOLET -> Color(0xFFE7DFFA)
        AccentTheme.AMBER -> Color(0xFFF9EBC9)
    }
    val outline = when {
        accent == AccentTheme.CLASSIC && highContrast -> HairlineLightHighContrast
        accent == AccentTheme.CLASSIC -> HairlineLight
        highContrast -> primary.copy(alpha = 0.55f)
        else -> primary.copy(alpha = 0.28f)
    }
    return lightColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = container,
        onPrimaryContainer = InkBlack,
        secondary = if (accent == AccentTheme.CLASSIC) CharcoalInk else primary,
        onSecondary = onPrimary,
        secondaryContainer = elevated,
        onSecondaryContainer = InkBlack,
        tertiary = SlateGrayDark,
        onTertiary = ChalkBackground,
        background = bg,
        onBackground = InkBlack,
        surface = surface,
        onSurface = CharcoalInk,
        surfaceVariant = elevated,
        onSurfaceVariant = if (highContrast) SlateGrayHighContrastDark else SlateGrayDark,
        surfaceContainerLowest = bg,
        surfaceContainerLow = surface,
        surfaceContainer = elevated,
        surfaceContainerHigh = container,
        outline = outline,
        outlineVariant = if (accent == AccentTheme.CLASSIC) ChalkSurfaceContainer else primary.copy(alpha = 0.18f),
        error = StatusErrorLight,
        onError = ChalkBackground
    )
}

private val NexusShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NexusTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    accentTheme: AccentTheme = AccentTheme.CLASSIC,
    fontScaleMultiplier: Float = 1.0f,
    highContrastMode: Boolean = true,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val colorScheme = if (useDark) {
        buildDarkColorScheme(highContrastMode, accentTheme)
    } else {
        buildLightColorScheme(highContrastMode, accentTheme)
    }

    val semanticColors = if (useDark) {
        val (primaryAccent, _, _) = accentDarkPalette(accentTheme)
        NexusSemanticColors(
            success = StatusSuccessDark,
            warning = StatusWarningDark,
            error = StatusErrorDark,
            codeBackground = colorScheme.surface,
            codeKeyword = if (accentTheme == AccentTheme.CLASSIC) SyntaxKeywordDark else primaryAccent,
            codeString = SyntaxStringDark,
            codeComment = SyntaxCommentDark,
            codeNumber = SyntaxNumberDark,
            chartPrimary = primaryAccent,
            chartSecondary = AshGrayLight,
            chartGrid = if (highContrastMode) HairlineDarkHighContrast else HairlineDark,
            isDark = true
        )
    } else {
        val (primaryAccent, _, _) = accentLightPalette(accentTheme)
        NexusSemanticColors(
            success = StatusSuccessLight,
            warning = StatusWarningLight,
            error = StatusErrorLight,
            codeBackground = colorScheme.surface,
            codeKeyword = if (accentTheme == AccentTheme.CLASSIC) SyntaxKeywordLight else primaryAccent,
            codeString = SyntaxStringLight,
            codeComment = SyntaxCommentLight,
            codeNumber = SyntaxNumberLight,
            chartPrimary = primaryAccent,
            chartSecondary = SlateGrayDark,
            chartGrid = if (highContrastMode) HairlineLightHighContrast else HairlineLight,
            isDark = false
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                @Suppress("DEPRECATION")
                window.statusBarColor = Color.Transparent.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor = Color.Transparent.toArgb()
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !useDark
                controller.isAppearanceLightNavigationBars = !useDark
            }
        }
    }

    val baseDensity = LocalDensity.current
    val clampedScale = fontScaleMultiplier.coerceIn(0.8f, 2.0f)
    val scaledDensity = Density(
        density = baseDensity.density,
        fontScale = baseDensity.fontScale * clampedScale
    )

    CompositionLocalProvider(
        LocalNexusColors provides semanticColors,
        LocalDensity provides scaledDensity
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NexusTypography,
            shapes = NexusShapes,
            content = content
        )
    }
}

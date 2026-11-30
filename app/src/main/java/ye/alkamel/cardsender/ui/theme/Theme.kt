package ye.alkamel.cardsender.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

@Immutable
data class AlKamelExtendedColors(
    val success: Color,
    val successContainer: Color,
    val successStroke: Color,
    val warning: Color,
    val warningContainer: Color,
    val warningStroke: Color,
    val danger: Color,
    val dangerContainer: Color,
    val dangerStroke: Color,
    val info: Color,
    val infoContainer: Color,
    val infoStroke: Color,
    val gold: Color,
    val goldContainer: Color,
    val sim1: Color,
    val sim1Container: Color,
    val sim2: Color,
    val sim2Container: Color,
    val surfaceSubtle: Color,
    val cardBorder: Color,
    val cardBorderStrong: Color,
    val textMuted: Color,
    val heroStart: Color,
    val heroEnd: Color,
    // Premium Midnight + Amber-Gold Tokens
    val canvasTop: Color,
    val canvasMid: Color,
    val canvasBottom: Color,
    val dockSurface: Color,
    val amberStart: Color,
    val amberEnd: Color,
    val amberGlow: Color,
    val isDark: Boolean
)

private val LightExtendedColors = AlKamelExtendedColors(
    success = StatusSuccessLight,
    successContainer = StatusSuccessBgLight,
    successStroke = StatusSuccessStrokeLight,
    warning = StatusWarningLight,
    warningContainer = StatusWarningBgLight,
    warningStroke = StatusWarningStrokeLight,
    danger = StatusDangerLight,
    dangerContainer = StatusDangerBgLight,
    dangerStroke = StatusDangerStrokeLight,
    info = StatusInfoLight,
    infoContainer = StatusInfoBgLight,
    infoStroke = StatusInfoStrokeLight,
    gold = BrandGold,
    goldContainer = BrandGoldContainer,
    sim1 = Sim1AccentLight,
    sim1Container = Sim1BgLight,
    sim2 = Sim2AccentLight,
    sim2Container = Sim2BgLight,
    surfaceSubtle = LightSurfaceSubtle,
    cardBorder = LightOutline,
    cardBorderStrong = LightOutlineStrong,
    textMuted = LightOnSurfaceMuted,
    heroStart = BrandNavyDeep,
    heroEnd = BrandNavyMid,
    canvasTop = LightBackground,
    canvasMid = LightBackground,
    canvasBottom = LightSurfaceVariant,
    dockSurface = LightSurface,
    amberStart = AmberGoldStart,
    amberEnd = AmberGoldEnd,
    amberGlow = AmberGoldGlow,
    isDark = false
)

private val DarkExtendedColors = AlKamelExtendedColors(
    success = StatusSuccessDark,
    successContainer = StatusSuccessBgDark,
    successStroke = StatusSuccessStrokeDark,
    warning = StatusWarningDark,
    warningContainer = StatusWarningBgDark,
    warningStroke = StatusWarningStrokeDark,
    danger = StatusDangerDark,
    dangerContainer = StatusDangerBgDark,
    dangerStroke = StatusDangerStrokeDark,
    info = StatusInfoDark,
    infoContainer = StatusInfoBgDark,
    infoStroke = StatusInfoStrokeDark,
    gold = BrandGoldBright,
    goldContainer = BrandGoldContainerDark,
    sim1 = Sim1AccentDark,
    sim1Container = Sim1BgDark,
    sim2 = Sim2AccentDark,
    sim2Container = Sim2BgDark,
    surfaceSubtle = DarkSurfaceSubtle,
    cardBorder = DarkOutline,
    cardBorderStrong = DarkOutlineStrong,
    textMuted = DarkOnSurfaceMuted,
    heroStart = Color(0xFF0A1836),
    heroEnd = Color(0xFF172F5E),
    canvasTop = MidnightCanvasTop,
    canvasMid = MidnightCanvasMid,
    canvasBottom = MidnightCanvasBottom,
    dockSurface = DarkDockSurface,
    amberStart = AmberGoldStart,
    amberEnd = AmberGoldEnd,
    amberGlow = AmberGoldGlow,
    isDark = true
)

val LocalAlKamelColors = staticCompositionLocalOf { DarkExtendedColors }

private val LightColorScheme = lightColorScheme(
    primary = BrandNavy,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEBFF),
    onPrimaryContainer = BrandNavyDeep,
    secondary = AmberGoldEnd,
    onSecondary = Color.White,
    secondaryContainer = BrandGoldContainer,
    onSecondaryContainer = Color(0xFF451A03),
    tertiary = StatusSuccessLight,
    onTertiary = Color.White,
    tertiaryContainer = StatusSuccessBgLight,
    onTertiaryContainer = Color(0xFF064E3B),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceSecondary,
    outline = LightOutline,
    outlineVariant = LightOutlineStrong,
    error = StatusDangerLight,
    onError = Color.White,
    errorContainer = StatusDangerBgLight,
    onErrorContainer = Color(0xFF7F1D1D)
)

private val DarkColorScheme = darkColorScheme(
    primary = AmberGoldStart,
    onPrimary = Color.White,
    primaryContainer = AmberGoldContainerDark,
    onPrimaryContainer = Color(0xFFFFDFB0),
    secondary = BrandCyanBright,
    onSecondary = Color(0xFF04223B),
    secondaryContainer = Color(0xFF12325A),
    onSecondaryContainer = Color(0xFFD9EEFF),
    tertiary = StatusSuccessDark,
    onTertiary = Color(0xFF032E1F),
    tertiaryContainer = StatusSuccessBgDark,
    onTertiaryContainer = Color(0xFFA7F3D0),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceSecondary,
    outline = DarkOutline,
    outlineVariant = DarkOutlineStrong,
    error = StatusDangerDark,
    onError = Color(0xFF3E0A0D),
    errorContainer = StatusDangerBgDark,
    onErrorContainer = Color(0xFFFECACA)
)

/**
 * «الكامل-مبيعات» Professional Edition Theme.
 * Defaults to Luxury Midnight Royal Navy + Luminous Amber-Gold across all devices.
 */
@Composable
fun AlKamelSalesTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalAlKamelColors provides extendedColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AlKamelTypography,
            shapes = AlKamelShapes,
            content = content
        )
    }
}

object AlKamelTheme {
    val colors: AlKamelExtendedColors
        @Composable get() = LocalAlKamelColors.current
}

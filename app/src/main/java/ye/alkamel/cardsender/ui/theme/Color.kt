package ye.alkamel.cardsender.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ============================================================================
// «الكامل-مبيعات» — 3D Bento Tri-Color (Crimson Red / Royal Blue / Vibrant Orange)
// Dark Default (#090D16 / #111827 / #1E293B / #0B1120 / #283548)
// Light Mode   (#F4F6FA / #FFFFFF / #F8FAFC / #E2E8F0 / #CBD5E1)
// ============================================================================

/**
 * Primary Tri-Color 3D Identity & Gradient Registry matching the interactive 3D reference.
 */
object AlkamelColors {
    // Crimson Red — Critical Alerts, Delete/Confirm Borders & Jaib (جيب)
    val BrandRed = Color(0xFFE11D48)
    val BrandRedDark = Color(0xFF9F1239)
    val BrandRedSoft = Color(0xFFFFE4E6)
    val BrandRedSoftDark = Color(0x29E11D48) // rgba(225, 29, 72, 0.16)

    // Royal Blue — Primary Identity, Active Filters, Reports & Jawali (جوالي)
    val BrandBlue = Color(0xFF1D4ED8)
    val BrandBlueBright = Color(0xFF2563EB)
    val BrandBlueSoft = Color(0xFFDBEAFE)
    val BrandBlueSoftDark = Color(0x2E2563EB) // rgba(37, 99, 235, 0.18)

    // Vibrant Orange — Quick Actions, Active Nav Pill, Sales Chart & OneCash (ون كاش)
    val BrandOrange = Color(0xFFEA580C)
    val BrandOrangeBright = Color(0xFFF97316)
    val BrandOrangeSoft = Color(0xFFFFEDD5)
    val BrandOrangeSoftDark = Color(0x2EF97316) // rgba(249, 115, 22, 0.18)

    // Dark Mode Neutrals (Default)
    val DarkBackground = Color(0xFF090D16)
    val DarkSurface = Color(0xFF111827)
    val DarkSurfaceElevated = Color(0xFF1E293B)
    val DarkRecessed = Color(0xFF0B1120)
    val DarkBorder = Color(0xFF283548)
    val DarkTextPrimary = Color(0xFFF8FAFC)
    val DarkTextSecondary = Color(0xFF94A3B8)
    val DarkDockBg = Color(0xF0111827)
    val DarkBevelTop = Color(0x21FFFFFF)    // rgba(255, 255, 255, 0.13)
    val DarkBevelBottom = Color(0xAD000000) // rgba(0, 0, 0, 0.68)

    // Light Mode Neutrals
    val LightBackground = Color(0xFFF4F6FA)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceElevated = Color(0xFFF8FAFC)
    val LightRecessed = Color(0xFFE2E8F0)
    val LightBorder = Color(0xFFCBD5E1)
    val LightTextPrimary = Color(0xFF0F172A)
    val LightTextSecondary = Color(0xFF475569)
    val LightDockBg = Color(0xF5FFFFFF)
    val LightBevelTop = Color(0xF2FFFFFF)    // rgba(255, 255, 255, 0.95)
    val LightBevelBottom = Color(0x240F172A) // rgba(15, 23, 42, 0.14)

    // Signature Tri-Color 3D Gradients
    val TriColorGradient = Brush.linearGradient(
        colors = listOf(BrandRed, BrandOrangeBright, BrandBlueBright)
    )
    val ExecutiveHeroGradient = Brush.linearGradient(
        colorStops = arrayOf(
            0.00f to BrandRed,
            0.48f to BrandOrange,
            1.00f to BrandBlue
        ),
        start = Offset(0f, 0f),
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
    )
    val OrangeRed3DGradient = Brush.linearGradient(
        colors = listOf(BrandOrangeBright, BrandRed),
        start = Offset(0f, 0f),
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
    )
    val RoyalBlue3DGradient = Brush.linearGradient(
        colors = listOf(BrandBlueBright, BrandBlue),
        start = Offset(0f, 0f),
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
    )
    val ProfileAvatar3DGradient = Brush.linearGradient(
        colors = listOf(BrandOrangeBright, BrandBlueBright),
        start = Offset(0f, 0f),
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
    )
    val BlueHeroGradient = Brush.linearGradient(
        colors = listOf(Color(0xFF172554), BrandBlue, BrandBlueBright)
    )
    val RedWalletGradient = Brush.linearGradient(
        colors = listOf(BrandRedDark, BrandRed),
        start = Offset(0f, 0f),
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
    )
    val OrangeWalletGradient = Brush.linearGradient(
        colors = listOf(BrandOrange, BrandOrangeBright),
        start = Offset(0f, 0f),
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
    )
    val BlueWalletGradient = Brush.linearGradient(
        colors = listOf(BrandBlue, BrandBlueBright),
        start = Offset(0f, 0f),
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
    )

    /**
     * Exact wallet color identity from the interactive 3D reference:
     * - ون كاش (OneCash) -> Vibrant Orange (#F97316 / #EA580C -> #F97316)
     * - جوالي (Jawali)  -> Royal Blue     (#2563EB / #1D4ED8 -> #2563EB)
     * - جيب (Jaib)      -> Crimson Red    (#E11D48 / #9F1239 -> #E11D48)
     * - Other wallets   -> Deterministic rotation across Orange / Blue / Red
     */
    fun walletAccent(name: String, fallbackIndex: Int = 0): Color {
        val n = name.lowercase()
        return when {
            n.contains("ون كاش") || n.contains("ونكاش") || n.contains("one") -> BrandOrangeBright
            n.contains("جوال") || n.contains("jawali") -> BrandBlueBright
            n.contains("جيب") || n.contains("jaib") -> BrandRed
            n.contains("بيي") || n.contains("بيو") || n.contains("pay") || n.contains("you") -> BrandBlueBright
            else -> when (fallbackIndex % 3) {
                0 -> BrandOrangeBright
                1 -> BrandBlueBright
                else -> BrandRed
            }
        }
    }

    fun walletGradient(name: String, fallbackIndex: Int = 0): Brush {
        val n = name.lowercase()
        return when {
            n.contains("ون كاش") || n.contains("ونكاش") || n.contains("one") -> OrangeWalletGradient
            n.contains("جوال") || n.contains("jawali") -> BlueWalletGradient
            n.contains("جيب") || n.contains("jaib") -> RedWalletGradient
            n.contains("بيي") || n.contains("بيو") || n.contains("pay") || n.contains("you") -> BlueWalletGradient
            else -> when (fallbackIndex % 3) {
                0 -> OrangeWalletGradient
                1 -> BlueWalletGradient
                else -> RedWalletGradient
            }
        }
    }
}

// ============================================================================
// Legacy-Compatible Semantic Aliases mapped directly to the 3D Tri-Color System
// ============================================================================

val MidnightCanvasTop = AlkamelColors.DarkBackground
val MidnightCanvasMid = Color(0xFF0C1220)
val MidnightCanvasBottom = Color(0xFF0F172A)

val BrandNavy = AlkamelColors.BrandBlue
val BrandNavyDeep = Color(0xFF172554)
val BrandNavyMid = Color(0xFF1E3A8A)
val BrandNavyLight = AlkamelColors.BrandBlueBright
val BrandNavyContainer = AlkamelColors.DarkSurfaceElevated

val AmberGoldStart = AlkamelColors.BrandOrangeBright
val AmberGoldMid = AlkamelColors.BrandOrange
val AmberGoldEnd = Color(0xFFC2410C)
val AmberGoldGlow = Color(0xFFFCD34D)
val AmberGoldContainerDark = Color(0xFF3A1F0D)

val BrandCyan = AlkamelColors.BrandBlue
val BrandCyanBright = AlkamelColors.BrandBlueBright
val BrandCyanContainer = AlkamelColors.BrandBlueSoft

val BrandGold = AlkamelColors.BrandOrange
val BrandGoldBright = AlkamelColors.BrandOrangeBright
val BrandGoldContainer = AlkamelColors.BrandOrangeSoft
val BrandGoldContainerDark = Color(0xFF3A1F0D)

val DarkBackground = AlkamelColors.DarkBackground
val DarkSurface = AlkamelColors.DarkSurface
val DarkSurfaceSubtle = Color(0xFF162033)
val DarkSurfaceVariant = AlkamelColors.DarkSurfaceElevated
val DarkDockSurface = AlkamelColors.DarkDockBg
val DarkOutline = AlkamelColors.DarkBorder
val DarkOutlineStrong = Color(0xFF334155)
val DarkOnSurface = AlkamelColors.DarkTextPrimary
val DarkOnSurfaceSecondary = AlkamelColors.DarkTextSecondary
val DarkOnSurfaceMuted = Color(0xFF94A3B8)

val LightBackground = AlkamelColors.LightBackground
val LightSurface = AlkamelColors.LightSurface
val LightSurfaceSubtle = AlkamelColors.LightSurfaceElevated
val LightSurfaceVariant = AlkamelColors.LightRecessed
val LightOutline = AlkamelColors.LightBorder
val LightOutlineStrong = Color(0xFF94A3B8)
val LightOnSurface = AlkamelColors.LightTextPrimary
val LightOnSurfaceSecondary = AlkamelColors.LightTextSecondary
val LightOnSurfaceMuted = Color(0xFF475569)

// Harmonized Tri-Color KPI Card Gradients
val KpiEmeraldStart = Color(0xFF047857)
val KpiEmeraldEnd = Color(0xFF064E3B)
val KpiEmeraldAccent = Color(0xFF34D399)

val KpiVioletStart = Color(0xFF1E40AF)
val KpiVioletEnd = Color(0xFF172554)
val KpiVioletAccent = Color(0xFF60A5FA)

val KpiSapphireStart = AlkamelColors.BrandBlueBright
val KpiSapphireEnd = AlkamelColors.BrandBlue
val KpiSapphireAccent = Color(0xFF93C5FD)

val KpiAmberStart = AlkamelColors.BrandOrangeBright
val KpiAmberEnd = AlkamelColors.BrandOrange
val KpiAmberAccent = Color(0xFFFDBA74)

val KpiRoseStart = AlkamelColors.BrandRed
val KpiRoseEnd = AlkamelColors.BrandRedDark
val KpiRoseAccent = Color(0xFFFDA4AF)

val KpiIndigoStart = AlkamelColors.BrandBlue
val KpiIndigoEnd = Color(0xFF172554)
val KpiIndigoAccent = Color(0xFF93C5FD)

// Semantic Status — Success
val StatusSuccessLight = Color(0xFF059669)
val StatusSuccessBgLight = Color(0xFFECFDF5)
val StatusSuccessStrokeLight = Color(0xFFA7F3D0)
val StatusSuccessDark = Color(0xFF34D399)
val StatusSuccessBgDark = Color(0xFF062C22)
val StatusSuccessStrokeDark = Color(0xFF0F5E48)

// Semantic Status — Warning (Vibrant Orange)
val StatusWarningLight = AlkamelColors.BrandOrange
val StatusWarningBgLight = AlkamelColors.BrandOrangeSoft
val StatusWarningStrokeLight = Color(0xFFFDBA74)
val StatusWarningDark = AlkamelColors.BrandOrangeBright
val StatusWarningBgDark = Color(0xFF381E0B)
val StatusWarningStrokeDark = Color(0xFF7C2D12)

// Semantic Status — Danger (Crimson Red)
val StatusDangerLight = AlkamelColors.BrandRed
val StatusDangerBgLight = AlkamelColors.BrandRedSoft
val StatusDangerStrokeLight = Color(0xFFFDA4AF)
val StatusDangerDark = Color(0xFFFB7185)
val StatusDangerBgDark = Color(0xFF3B0D1B)
val StatusDangerStrokeDark = AlkamelColors.BrandRedDark

// Semantic Status — Info (Royal Blue)
val StatusInfoLight = AlkamelColors.BrandBlue
val StatusInfoBgLight = AlkamelColors.BrandBlueSoft
val StatusInfoStrokeLight = Color(0xFF93C5FD)
val StatusInfoDark = Color(0xFF60A5FA)
val StatusInfoBgDark = Color(0xFF122347)
val StatusInfoStrokeDark = AlkamelColors.BrandBlue

// Dual-SIM Semantic Accents (Royal Blue vs Vibrant Orange)
val Sim1AccentLight = AlkamelColors.BrandBlue
val Sim1BgLight = AlkamelColors.BrandBlueSoft
val Sim1AccentDark = AlkamelColors.BrandBlueBright
val Sim1BgDark = Color(0xFF13254D)

val Sim2AccentLight = AlkamelColors.BrandOrange
val Sim2BgLight = AlkamelColors.BrandOrangeSoft
val Sim2AccentDark = AlkamelColors.BrandOrangeBright
val Sim2BgDark = Color(0xFF3A1E0C)

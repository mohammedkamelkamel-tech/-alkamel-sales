package ye.alkamel.cardsender.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ============================================================================
// «الكامل-مبيعات» — Unified Tri-Color (Red / Blue / Orange) + Bento Design Tokens
// Dark Default (#090D16 / #111827 / #1E293B / #283548) + Full Light Mode (#F4F6FA / #FFFFFF)
// ============================================================================

/**
 * Primary Tri-Color Identity & Gradient Registry matching the approved reference spec.
 */
object AlkamelColors {
    // Crimson Red — Critical Alerts, Delete/Confirm Borders & OneCash (ون كاش)
    val BrandRed = Color(0xFFE11D48)
    val BrandRedDark = Color(0xFF9F1239)
    val BrandRedSoft = Color(0xFFFFE4E6)

    // Royal Blue — Primary Identity, Executive Cards, Reports & PayU (بيي يو)
    val BrandBlue = Color(0xFF1D4ED8)
    val BrandBlueBright = Color(0xFF2563EB)
    val BrandBlueSoft = Color(0xFFDBEAFE)

    // Vibrant Orange — Quick Actions, Loans (السلف), Active Pill & Jawali (جوالي)
    val BrandOrange = Color(0xFFEA580C)
    val BrandOrangeBright = Color(0xFFF97316)
    val BrandOrangeSoft = Color(0xFFFFEDD5)

    // Dark Mode Neutrals (Default)
    val DarkBackground = Color(0xFF090D16)
    val DarkSurface = Color(0xFF111827)
    val DarkSurfaceElevated = Color(0xFF1E293B)
    val DarkBorder = Color(0xFF283548)
    val DarkTextPrimary = Color(0xFFF8FAFC)
    val DarkTextSecondary = Color(0xFF94A3B8)

    // Light Mode Neutrals
    val LightBackground = Color(0xFFF4F6FA)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceElevated = Color(0xFFF8FAFC)
    val LightBorder = Color(0xFFE2E8F0)
    val LightTextPrimary = Color(0xFF0F172A)
    val LightTextSecondary = Color(0xFF475569)

    // Signature Tri-Color & Wallet Gradients
    val TriColorGradient = Brush.horizontalGradient(
        colors = listOf(BrandRed, BrandOrange, BrandBlue)
    )
    val ExecutiveHeroGradient = Brush.linearGradient(
        colors = listOf(BrandRed, BrandOrange, BrandBlue)
    )
    val BlueHeroGradient = Brush.linearGradient(
        colors = listOf(Color(0xFF172554), BrandBlue, Color(0xFF1E40AF))
    )
    val RedWalletGradient = Brush.linearGradient(
        colors = listOf(BrandRedDark, BrandRed)
    )
    val OrangeWalletGradient = Brush.linearGradient(
        colors = listOf(BrandOrange, BrandOrangeBright)
    )
    val BlueWalletGradient = Brush.linearGradient(
        colors = listOf(BrandBlue, BrandBlueBright)
    )

    /**
     * Maps known Yemeni wallet names consistently to the tri-color identity:
     * - ون كاش (OneCash) -> Crimson Red
     * - جوالي (Jawali) -> Vibrant Orange
     * - بيي يو (PayU/YOU) -> Royal Blue
     * - Other wallets -> Deterministic rotation across Blue / Orange / Red
     */
    fun walletAccent(name: String, fallbackIndex: Int = 0): Color {
        val n = name.lowercase()
        return when {
            n.contains("ون كاش") || n.contains("ونكاش") || n.contains("one") -> BrandRed
            n.contains("جوال") || n.contains("jawali") -> BrandOrangeBright
            n.contains("بيي") || n.contains("بيو") || n.contains("pay") || n.contains("you") -> BrandBlueBright
            else -> when (fallbackIndex % 3) {
                0 -> BrandBlueBright
                1 -> BrandOrangeBright
                else -> BrandRed
            }
        }
    }

    fun walletGradient(name: String, fallbackIndex: Int = 0): Brush {
        val n = name.lowercase()
        return when {
            n.contains("ون كاش") || n.contains("ونكاش") || n.contains("one") -> RedWalletGradient
            n.contains("جوال") || n.contains("jawali") -> OrangeWalletGradient
            n.contains("بيي") || n.contains("بيو") || n.contains("pay") || n.contains("you") -> BlueWalletGradient
            else -> when (fallbackIndex % 3) {
                0 -> BlueWalletGradient
                1 -> OrangeWalletGradient
                else -> RedWalletGradient
            }
        }
    }
}

// ============================================================================
// Legacy-Compatible Semantic Aliases mapped directly to the new Tri-Color System
// ============================================================================

// Canvas & Navy Base
val MidnightCanvasTop = AlkamelColors.DarkBackground
val MidnightCanvasMid = Color(0xFF0C1220)
val MidnightCanvasBottom = Color(0xFF0F172A)

val BrandNavy = AlkamelColors.BrandBlue
val BrandNavyDeep = Color(0xFF172554)
val BrandNavyMid = Color(0xFF1E3A8A)
val BrandNavyLight = AlkamelColors.BrandBlueBright
val BrandNavyContainer = Color(0xFF1E293B)

// Vibrant Orange Accent (CTAs, Active Pill, Chart Line)
val AmberGoldStart = AlkamelColors.BrandOrangeBright
val AmberGoldMid = AlkamelColors.BrandOrange
val AmberGoldEnd = Color(0xFFC2410C)
val AmberGoldGlow = Color(0xFFFB923C)
val AmberGoldContainerDark = Color(0xFF3A1F0D)

// Royal Blue / Sky Accent
val BrandCyan = AlkamelColors.BrandBlue
val BrandCyanBright = AlkamelColors.BrandBlueBright
val BrandCyanContainer = AlkamelColors.BrandBlueSoft

// Warm Orange-Gold Accent
val BrandGold = AlkamelColors.BrandOrange
val BrandGoldBright = AlkamelColors.BrandOrangeBright
val BrandGoldContainer = AlkamelColors.BrandOrangeSoft
val BrandGoldContainerDark = Color(0xFF3A1F0D)

// Dark Surfaces & Neutrals
val DarkBackground = AlkamelColors.DarkBackground
val DarkSurface = AlkamelColors.DarkSurface
val DarkSurfaceSubtle = Color(0xFF162033)
val DarkSurfaceVariant = AlkamelColors.DarkSurfaceElevated
val DarkDockSurface = Color(0xFF111827)
val DarkOutline = AlkamelColors.DarkBorder
val DarkOutlineStrong = Color(0xFF334155)
val DarkOnSurface = AlkamelColors.DarkTextPrimary
val DarkOnSurfaceSecondary = AlkamelColors.DarkTextSecondary
val DarkOnSurfaceMuted = Color(0xFF64748B)

// Light Surfaces & Neutrals
val LightBackground = AlkamelColors.LightBackground
val LightSurface = AlkamelColors.LightSurface
val LightSurfaceSubtle = AlkamelColors.LightSurfaceElevated
val LightSurfaceVariant = Color(0xFFEEF2F7)
val LightOutline = AlkamelColors.LightBorder
val LightOutlineStrong = Color(0xFFCBD5E1)
val LightOnSurface = AlkamelColors.LightTextPrimary
val LightOnSurfaceSecondary = AlkamelColors.LightTextSecondary
val LightOnSurfaceMuted = Color(0xFF64748B)

// Harmonized Tri-Color KPI Card Gradients (Blue / Orange / Red family — zero clashing colors)
val KpiEmeraldStart = Color(0xFF047857)
val KpiEmeraldEnd = Color(0xFF064E3B)
val KpiEmeraldAccent = Color(0xFF34D399)

val KpiVioletStart = Color(0xFF1E40AF)
val KpiVioletEnd = Color(0xFF172554)
val KpiVioletAccent = Color(0xFF60A5FA)

val KpiSapphireStart = AlkamelColors.BrandBlueBright
val KpiSapphireEnd = Color(0xFF1E3A8A)
val KpiSapphireAccent = Color(0xFF93C5FD)

val KpiAmberStart = AlkamelColors.BrandOrangeBright
val KpiAmberEnd = Color(0xFF9A3412)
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

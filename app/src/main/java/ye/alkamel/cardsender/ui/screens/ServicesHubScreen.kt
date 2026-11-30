package ye.alkamel.cardsender.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ye.alkamel.cardsender.AutoWalletDb
import ye.alkamel.cardsender.BackgroundHelper
import ye.alkamel.cardsender.BuildConfig
import ye.alkamel.cardsender.ContactMap
import ye.alkamel.cardsender.LicenseManager
import ye.alkamel.cardsender.LoanManager
import ye.alkamel.cardsender.R
import ye.alkamel.cardsender.RewardManager
import ye.alkamel.cardsender.SmsArchiveActivity
import ye.alkamel.cardsender.StorageConstants
import ye.alkamel.cardsender.UnavailableCardManager
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import ye.alkamel.cardsender.ui.components.AlKamelBadge
import ye.alkamel.cardsender.ui.components.AlKamelHeroCard
import ye.alkamel.cardsender.ui.components.BadgeTone
import ye.alkamel.cardsender.ui.components.FeatureActionCard
import ye.alkamel.cardsender.ui.components.SectionHeader
import ye.alkamel.cardsender.ui.navigation.AppRoute
import ye.alkamel.cardsender.ui.theme.AlKamelIcons
import ye.alkamel.cardsender.ui.theme.AlKamelSpacing
import ye.alkamel.cardsender.ui.theme.AlKamelTheme
import ye.alkamel.cardsender.ui.theme.ArabicTextFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServicesHubScreen(
    onOpenDrawer: () -> Unit,
    onNavigateSubRoute: (AppRoute) -> Unit,
    dataVersion: Int = 0
) {
    val context = LocalContext.current
    val ext = AlKamelTheme.colors
    var refreshKey by remember { mutableIntStateOf(0) }
    val reloadToken = refreshKey + dataVersion

    val walletStats = remember(reloadToken) {
        runCatching {
            AutoWalletDb(context).use { db ->
                val list = db.getAllWallets()
                Triple(list.size, list.count { it.enabled }, db.getTotalSubscribersCount())
            }
        }.getOrDefault(Triple(0, 0, 0))
    }
    val activeLoans = remember(reloadToken) { LoanManager.activeLoans(context).size }
    val loanEnabled = remember(reloadToken) { LoanManager.isServiceEnabled(context) }
    val rewardEnabled = remember(reloadToken) { RewardManager.isEnabled(context) }
    val rewardRules = remember(reloadToken) { RewardManager.rules(context).size }
    val unavailableEnabled = remember(reloadToken) { UnavailableCardManager.isEnabled(context) }
    val mappedCount = remember(reloadToken) { ContactMap.all(context, 1).size + ContactMap.all(context, 2).size }
    val bgEnabled = remember(reloadToken) { BackgroundHelper.isIgnoringBatteryOptimizations(context) }
    val lastBackup = remember(reloadToken) {
        context.getSharedPreferences(StorageConstants.PREF_SETTINGS, Context.MODE_PRIVATE)
            .getString("last_backup", null)
    }
    val licenseText = remember(reloadToken) { LicenseManager.remainingText(context) }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CenterAlignedTopAppBar(
            navigationIcon = {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier.testTag("services_drawer_button")
                ) {
                    Icon(AlKamelIcons.Menu, contentDescription = "القائمة الجانبية")
                }
            },
            title = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.nav_services), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        text = "v${BuildConfig.VERSION_NAME} • $licenseText",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.amberGlow
                    )
                }
            },
            actions = {
                IconButton(
                    onClick = { refreshKey++ },
                    modifier = Modifier.testTag("services_refresh_button")
                ) {
                    Icon(AlKamelIcons.Refresh, contentDescription = stringResource(R.string.action_refresh))
                }
            },
            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                containerColor = Color.Transparent,
                titleContentColor = MaterialTheme.colorScheme.onBackground,
                navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                actionIconContentColor = MaterialTheme.colorScheme.onBackground
            )
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(
                horizontal = ye.alkamel.cardsender.ui.theme.AlkamelDimens.ScreenPadding,
                vertical = AlKamelSpacing.xs
            ),
            verticalArrangement = Arrangement.spacedBy(AlKamelSpacing.itemGap)
        ) {
            // Compact Dark / Light Mode Segmented Toggle (keeps key service cards cleanly above the fold)
            item {
                ye.alkamel.cardsender.ui.components.ThemeModeSegmentedToggle(
                    modifier = Modifier.fillMaxWidth(),
                    tag = "services_theme_mode_toggle"
                )
            }

            item { SectionHeader(title = "خدمات العملاء التلقائية") }

            item {
                val (totalWallets, activeWallets, totalSubs) = walletStats
                FeatureActionCard(
                    title = "إدارة المحافظ والتحويلات التلقائية",
                    subtitle = if (totalWallets > 0) {
                        "${ArabicTextFormat.number(activeWallets)} محفظة نشطة • ${ArabicTextFormat.number(totalSubs)} مشترك • مرتبطة بالمخزون"
                    } else {
                        "إضافة محافظ بتبويبات مستقلة واستخراج المشتركين وإرسال الكروت تلقائياً"
                    },
                    icon = AlKamelIcons.Loans,
                    badgeText = if (totalWallets > 0) "${ArabicTextFormat.number(totalWallets)} محفظة" else "جديد",
                    accentColor = ye.alkamel.cardsender.ui.theme.AlkamelColors.BrandOrangeBright,
                    onClick = { onNavigateSubRoute(AppRoute.AutoWallets) },
                    tag = "services_auto_wallets_card"
                )
            }

            item {
                FeatureActionCard(
                    title = "سلفني والمتسلفون",
                    subtitle = if (loanEnabled) "صرف السلف مفعّل • التحصيل التلقائي نشط"
                    else "صرف السلف الجديدة متوقف • التحصيل مستمر",
                    icon = AlKamelIcons.Loans,
                    badgeText = "${ArabicTextFormat.number(activeLoans)} نشطة",
                    accentColor = ye.alkamel.cardsender.ui.theme.AlkamelColors.BrandBlueBright,
                    onClick = { onNavigateSubRoute(AppRoute.Loans) },
                    tag = "services_loans_card"
                )
            }
            item {
                FeatureActionCard(
                    title = "برنامج اجمع واربح",
                    subtitle = if (rewardEnabled) "مفعّل • ${ArabicTextFormat.number(rewardRules)} قاعدة مكافآت"
                    else "متوقف حالياً • ${ArabicTextFormat.number(rewardRules)} قاعدة محفوظة",
                    icon = AlKamelIcons.Rewards,
                    badgeText = if (rewardEnabled) "مفعّل" else "متوقف",
                    accentColor = ye.alkamel.cardsender.ui.theme.AlkamelColors.BrandOrange,
                    onClick = { onNavigateSubRoute(AppRoute.CollectAndWin) },
                    tag = "services_rewards_card"
                )
            }
            item {
                FeatureActionCard(
                    title = "الكروت غير المتوفرة",
                    subtitle = if (unavailableEnabled) "إشعار الاعتذار التلقائي (< 500 ريال) مفعّل"
                    else "إشعار عدم التوفر متوقف حالياً",
                    icon = AlKamelIcons.Unavailable,
                    badgeText = if (unavailableEnabled) "مفعّل" else "متوقف",
                    accentColor = ye.alkamel.cardsender.ui.theme.AlkamelColors.BrandRed,
                    onClick = { onNavigateSubRoute(AppRoute.UnavailableCards) },
                    tag = "services_unavailable_card"
                )
            }
            item {
                FeatureActionCard(
                    title = "ربط الأرقام البديلة (Jaib)",
                    subtitle = "تحويل أرقام المحفظة تلقائياً لأرقام العملاء مع الملاحظات ونسخ الروابط",
                    icon = AlKamelIcons.AlternateNumbers,
                    badgeText = ArabicTextFormat.number(mappedCount),
                    accentColor = ye.alkamel.cardsender.ui.theme.AlkamelColors.BrandBlueBright,
                    onClick = { onNavigateSubRoute(AppRoute.AlternateNumbers) },
                    tag = "services_contacts_card"
                )
            }

            item { SectionHeader(title = "إعدادات الرسائل والمخزون") }

            item {
                FeatureActionCard(
                    title = "إعدادات نصوص رسائل الكروت",
                    subtitle = "تخصيص قالب رسالة SIM 1 و SIM 2 بحد أقصى 44 حرفاً",
                    icon = AlKamelIcons.SmsTemplate,
                    onClick = { onNavigateSubRoute(AppRoute.MessageSettings) },
                    tag = "services_messages_card"
                )
            }
            item {
                FeatureActionCard(
                    title = "صيغ رسائل المحافظ المخصصة",
                    subtitle = "إدارة وحفظ صيغ المحافظ المخصصة على الجهاز",
                    icon = AlKamelIcons.CustomFormats,
                    accentColor = ext.info,
                    onClick = { onNavigateSubRoute(AppRoute.CustomWalletFormats) },
                    tag = "services_formats_card"
                )
            }
            item {
                FeatureActionCard(
                    title = "تنبيهات انخفاض المخزون",
                    subtitle = "تحديد الحد الأدنى للتنبيه لكل فئة ولكل شريحة",
                    icon = AlKamelIcons.StockAlert,
                    accentColor = ext.warning,
                    onClick = { onNavigateSubRoute(AppRoute.StockAlerts) },
                    tag = "services_alerts_card"
                )
            }
            item {
                FeatureActionCard(
                    title = "بادئات فئات الكروت",
                    subtitle = "حماية إضافة الكروت وفق بادئة كل فئة على SIM 1 و SIM 2",
                    icon = AlKamelIcons.Prefixes,
                    onClick = { onNavigateSubRoute(AppRoute.CategoryPrefixes) },
                    tag = "services_prefixes_card"
                )
            }

            item { SectionHeader(title = "النسخ الاحتياطي والنظام") }

            item {
                FeatureActionCard(
                    title = "النسخ الاحتياطي والاستعادة المستقلة",
                    subtitle = if (!lastBackup.isNullOrBlank()) "آخر نسخة: ${ArabicTextFormat.ltr(lastBackup)}"
                    else "مسار مستقل + نسخ كل 12 ساعة + نسخ ربط الأرقام",
                    icon = AlKamelIcons.Backup,
                    accentColor = ext.success,
                    onClick = { onNavigateSubRoute(AppRoute.Backup) },
                    tag = "services_backup_card"
                )
            }
            item {
                FeatureActionCard(
                    title = stringResource(R.string.action_open_sms_archive),
                    subtitle = "قاعدة بيانات مستقلة للقراءة والبحث والنسخ الاحتياطي",
                    icon = AlKamelIcons.SmsArchive,
                    accentColor = ext.info,
                    onClick = { context.startActivity(Intent(context, SmsArchiveActivity::class.java)) },
                    tag = "services_sms_archive_card"
                )
            }
            item {
                FeatureActionCard(
                    title = "تحسين العمل في الخلفية",
                    subtitle = if (bgEnabled) "التطبيق مستثنى من قيود البطارية بنجاح"
                    else "اضغط للاستثناء وضمان عمل الاستقبال الخلفي",
                    icon = AlKamelIcons.Battery,
                    badgeText = if (bgEnabled) "مفعّل" else "مطلوب",
                    accentColor = if (bgEnabled) ext.success else ext.warning,
                    onClick = { BackgroundHelper.openBatteryOptimizationSettings(context) },
                    tag = "services_battery_card"
                )
            }
            item {
                FeatureActionCard(
                    title = "معاينة نظام التصميم والهوية البصرية",
                    subtitle = "الألوان والخطوط والمكونات والوضع الداكن والفاتح",
                    icon = AlKamelIcons.DesignSystem,
                    accentColor = ext.gold,
                    onClick = { onNavigateSubRoute(AppRoute.DesignSystemPreview) },
                    tag = "services_design_system_card"
                )
            }

            item { Spacer(modifier = Modifier.height(AlKamelSpacing.lg)) }
        }
    }
}

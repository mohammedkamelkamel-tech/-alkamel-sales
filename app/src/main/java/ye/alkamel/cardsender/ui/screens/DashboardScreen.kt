package ye.alkamel.cardsender.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ye.alkamel.cardsender.Operation
import ye.alkamel.cardsender.R
import ye.alkamel.cardsender.ui.components.AlKamelBadge
import ye.alkamel.cardsender.ui.components.AlKamelCard
import ye.alkamel.cardsender.ui.components.AlKamelConfirmDialog
import ye.alkamel.cardsender.ui.components.AlKamelEmptyState
import ye.alkamel.cardsender.ui.components.AlKamelHeroCard
import ye.alkamel.cardsender.ui.components.AlKamelListItem
import ye.alkamel.cardsender.ui.components.AlKamelLoadingIndicator
import ye.alkamel.cardsender.ui.components.BadgeTone
import ye.alkamel.cardsender.ui.components.BentoQuickShortcutTile
import ye.alkamel.cardsender.ui.components.BentoWalletCard
import ye.alkamel.cardsender.ui.components.FeatureActionCard
import ye.alkamel.cardsender.ui.components.PremiumSalesLineChart
import ye.alkamel.cardsender.ui.components.SectionHeader
import ye.alkamel.cardsender.ui.components.SimSelectorBar
import ye.alkamel.cardsender.ui.navigation.AppRoute
import ye.alkamel.cardsender.ui.theme.AlKamelAnimatedReveal
import ye.alkamel.cardsender.ui.theme.AlKamelIcons
import ye.alkamel.cardsender.ui.theme.AlKamelSpacing
import ye.alkamel.cardsender.ui.theme.AlKamelTheme
import ye.alkamel.cardsender.ui.theme.AlkamelColors
import ye.alkamel.cardsender.ui.theme.AlkamelDimens
import ye.alkamel.cardsender.ui.theme.ArabicTextFormat
import ye.alkamel.cardsender.ui.theme.LocalThemeModeController
import ye.alkamel.cardsender.ui.viewmodel.DashboardUiState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    state: DashboardUiState,
    listState: LazyListState,
    onOpenDrawer: () -> Unit,
    onRefresh: () -> Unit,
    onSelectSim: (Int) -> Unit,
    onToggleServices: (Boolean) -> Unit,
    onOpenTab: (AppRoute) -> Unit,
    onNavigateSubRoute: (AppRoute) -> Unit,
    onOpenSmsArchive: () -> Unit,
    onOpenBatterySettings: () -> Unit
) {
    val ext = AlKamelTheme.colors
    val themeController = LocalThemeModeController.current
    var pendingServiceToggle by remember { mutableStateOf<Boolean?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Branded Tri-Color Top App Bar with direct Dark/Light Toggle
        CenterAlignedTopAppBar(
            navigationIcon = {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier.testTag("dashboard_drawer_button")
                ) {
                    Icon(
                        imageVector = AlKamelIcons.Menu,
                        contentDescription = "القائمة الجانبية"
                    )
                }
            },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(2.dp, AlkamelColors.TriColorGradient),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = AlKamelIcons.Sales,
                                contentDescription = null,
                                tint = AlkamelColors.BrandOrangeBright,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = state.todayDateArabic.ifBlank { "AlKamel Sales" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            actions = {
                IconButton(
                    onClick = { themeController.onToggle(!themeController.isDark) },
                    modifier = Modifier.testTag("dashboard_theme_toggle_button")
                ) {
                    Icon(
                        imageVector = if (themeController.isDark) AlKamelIcons.LightMode else AlKamelIcons.DarkMode,
                        contentDescription = if (themeController.isDark) "الوضع النهاري" else "الوضع الداكن",
                        tint = if (themeController.isDark) AlkamelColors.BrandOrangeBright else AlkamelColors.BrandBlue
                    )
                }
                IconButton(
                    onClick = {
                        if (state.lowStockAlerts.isNotEmpty()) {
                            onNavigateSubRoute(AppRoute.StockAlerts)
                        } else {
                            onOpenTab(AppRoute.Operations)
                        }
                    },
                    modifier = Modifier.testTag("dashboard_notifications_button")
                ) {
                    if (state.totalAlertBadgeCount > 0) {
                        BadgedBox(
                            badge = {
                                Badge(
                                    containerColor = AlkamelColors.BrandRed,
                                    contentColor = Color.White
                                ) {
                                    Text(
                                        text = if (state.totalAlertBadgeCount > 99) "99+" else state.totalAlertBadgeCount.toString()
                                    )
                                }
                            }
                        ) {
                            Icon(
                                imageVector = AlKamelIcons.Notifications,
                                contentDescription = "التنبيهات"
                            )
                        }
                    } else {
                        Icon(
                            imageVector = AlKamelIcons.Notifications,
                            contentDescription = "التنبيهات"
                        )
                    }
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("dashboard_refresh_button")
                ) {
                    Icon(
                        imageVector = AlKamelIcons.Refresh,
                        contentDescription = stringResource(R.string.action_refresh)
                    )
                }
            },
            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                containerColor = Color.Transparent,
                titleContentColor = MaterialTheme.colorScheme.onBackground,
                navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                actionIconContentColor = MaterialTheme.colorScheme.onBackground
            )
        )

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
                    .testTag("dashboard_lazy_column"),
                contentPadding = PaddingValues(
                    horizontal = AlkamelDimens.ScreenPadding,
                    vertical = AlKamelSpacing.xs
                ),
                verticalArrangement = Arrangement.spacedBy(AlkamelDimens.GridSpacing)
            ) {
                if (state.isLoading) {
                    item {
                        AlKamelLoadingIndicator(message = "جارٍ قراءة بيانات المخزون والمبيعات…")
                    }
                }

                // 1. Tri-Color Executive Summary Hero Bento Card (Today's Sales + Wallet Balance + Quick CTAs)
                item {
                    ExecutiveBentoHeroCard(
                        state = state,
                        onOpenSales = { onOpenTab(AppRoute.Sales) },
                        onOpenAddCards = { onNavigateSubRoute(AppRoute.AddCards) },
                        onOpenLoans = { onNavigateSubRoute(AppRoute.Loans) },
                        onRequestToggleServices = { target -> pendingServiceToggle = target }
                    )
                }

                // 2. Persistent SIM Scope Selector (All / SIM 1 / SIM 2)
                item {
                    SimSelectorBar(
                        selectedSim = state.selectedSim,
                        onSelect = onSelectSim,
                        includeAll = true
                    )
                }

                // 3. 4-Tile Bento Quick Access Grid (Inventory / Wallets / Loans / Reports)
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AlkamelDimens.GridSpacing)
                    ) {
                        BentoQuickShortcutTile(
                            title = "مخزون الكروت",
                            value = "${ArabicTextFormat.number(state.visibleStock)} كرت",
                            subtitle = "${ArabicTextFormat.number(state.visibleCategoriesCount)} فئة مهيأة",
                            icon = AlKamelIcons.NavInventoryActive,
                            accentColor = AlkamelColors.BrandRed,
                            modifier = Modifier.weight(1f),
                            tag = "kpi_inventory_card",
                            onClick = { onOpenTab(AppRoute.Inventory) }
                        )
                        BentoQuickShortcutTile(
                            title = "المحافظ",
                            value = "${ArabicTextFormat.number(state.activeWalletsCount)} نشطة",
                            subtitle = "${ArabicTextFormat.number(state.totalSubscribersCount)} مشترك مسجل",
                            icon = AlKamelIcons.Loans,
                            accentColor = AlkamelColors.BrandOrangeBright,
                            modifier = Modifier.weight(1f),
                            tag = "kpi_wallets_card",
                            onClick = { onNavigateSubRoute(AppRoute.AutoWallets) }
                        )
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AlkamelDimens.GridSpacing)
                    ) {
                        BentoQuickShortcutTile(
                            title = "السلف النشطة",
                            value = ArabicTextFormat.number(state.activeLoansCount),
                            subtitle = if (state.activeLoansValue > 0) {
                                ArabicTextFormat.riyal(state.activeLoansValue)
                            } else {
                                "لا توجد سلف معلّقة"
                            },
                            icon = AlKamelIcons.Collection,
                            accentColor = AlkamelColors.BrandBlueBright,
                            modifier = Modifier.weight(1f),
                            tag = "kpi_loans_card",
                            onClick = { onNavigateSubRoute(AppRoute.Loans) }
                        )
                        BentoQuickShortcutTile(
                            title = "التقارير والمبيعات",
                            value = ArabicTextFormat.riyal(state.visibleTotalSalesValue),
                            subtitle = "${ArabicTextFormat.number(state.totalSalesCountAll)} عملية مؤكدة",
                            icon = AlKamelIcons.SalesReport,
                            accentColor = AlkamelColors.BrandOrange,
                            modifier = Modifier.weight(1f),
                            tag = "kpi_collection_card",
                            onClick = { onNavigateSubRoute(AppRoute.SalesReport) }
                        )
                    }
                }

                // 4. Connected Wallets Bento Row (Real AutoWalletDb Wallets — Red/Orange/Blue Coded)
                item {
                    SectionHeader(
                        title = "المحافظ المتصلة",
                        actionLabel = "إدارة المحافظ",
                        onAction = { onNavigateSubRoute(AppRoute.AutoWallets) }
                    )
                }

                if (state.wallets.isNotEmpty()) {
                    item {
                        LazyRow(
                            modifier = Modifier.testTag("dashboard_wallets_row"),
                            horizontalArrangement = Arrangement.spacedBy(AlkamelDimens.GridSpacing)
                        ) {
                            itemsIndexed(state.wallets, key = { _, w -> w.id }) { idx, wallet ->
                                val balanceStr = wallet.balance?.let {
                                    String.format(Locale.US, "%,.0f ر.ي", it)
                                } ?: "${ArabicTextFormat.number(wallet.subscribersCount)} مشترك"
                                BentoWalletCard(
                                    name = wallet.name,
                                    senderAddress = wallet.senderAddress,
                                    balanceText = balanceStr,
                                    enabled = wallet.enabled,
                                    subscribersCount = wallet.subscribersCount,
                                    fallbackIndex = idx,
                                    tag = "dashboard_wallet_card_${wallet.id}",
                                    onClick = { onNavigateSubRoute(AppRoute.AutoWallets) }
                                )
                            }
                        }
                    }
                } else {
                    item {
                        AlKamelCard(
                            onClick = { onNavigateSubRoute(AppRoute.AutoWallets) },
                            tag = "dashboard_wallets_empty_prompt"
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "أضف محافظك للتحويل التلقائي",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        WalletIdentityChip("ون كاش", AlkamelColors.BrandRed)
                                        WalletIdentityChip("جوالي", AlkamelColors.BrandOrangeBright)
                                        WalletIdentityChip("بيي يو", AlkamelColors.BrandBlueBright)
                                    }
                                }
                                Icon(
                                    imageVector = AlKamelIcons.Chevron,
                                    contentDescription = null,
                                    tint = ext.textMuted
                                )
                            }
                        }
                    }
                }

                // Queue & SMS Archive Compact Bento Strip (preserves kpi_queue_card tag)
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AlkamelDimens.GridSpacing)
                    ) {
                        BentoQuickShortcutTile(
                            title = "طابور الإرسال",
                            value = if (state.pendingQueueCount > 0) {
                                "${ArabicTextFormat.number(state.pendingQueueCount)} معلّقة"
                            } else {
                                "آمن ومستقر"
                            },
                            subtitle = if (state.reviewQueueCount > 0) {
                                "${ArabicTextFormat.number(state.reviewQueueCount)} للمراجعة"
                            } else {
                                "لا توجد عمليات معلقة"
                            },
                            icon = AlKamelIcons.Queue,
                            accentColor = if (state.reviewQueueCount > 0) AlkamelColors.BrandRed else AlkamelColors.BrandBlueBright,
                            modifier = Modifier.weight(1f),
                            tag = "kpi_queue_card",
                            onClick = { onOpenTab(AppRoute.Operations) }
                        )
                        BentoQuickShortcutTile(
                            title = "أرشيف SMS",
                            value = "أحدث 5 رسائل",
                            subtitle = "رسائل الكروت الصادرة",
                            icon = AlKamelIcons.SmsArchive,
                            accentColor = AlkamelColors.BrandOrangeBright,
                            modifier = Modifier.weight(1f),
                            tag = "quick_sms_archive",
                            onClick = onOpenSmsArchive
                        )
                    }
                }

                // 5. 7-Day Sales Movement Chart (24.dp Bento Card, 100% Real Data)
                item {
                    val last7Total = state.visibleLast7DaysSales.sumOf { it.totalValue }
                    val last7Count = state.visibleLast7DaysSales.sumOf { it.salesCount }
                    AlKamelCard(
                        cornerRadius = AlkamelDimens.CardCornerLarge,
                        tag = "dashboard_sales_chart",
                        onClick = { onNavigateSubRoute(AppRoute.SalesReport) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "حركة المبيعات (آخر 7 أيام)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${ArabicTextFormat.number(last7Count)} عملية • ${ArabicTextFormat.riyal(last7Total)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.brandOrange
                                )
                            }
                            AlKamelBadge(
                                label = "التقرير",
                                tone = BadgeTone.INFO,
                                showDot = false
                            )
                        }
                        Spacer(modifier = Modifier.height(AlKamelSpacing.xs))
                        PremiumSalesLineChart(
                            points = state.visibleLast7DaysSales,
                            heightDp = 136
                        )
                    }
                }

                // 6. Contextual Smart Attention Strip (only shown when real alerts exist)
                val needsAttention = !state.batteryOptimizedIgnored ||
                    state.visibleLowStockAlerts.isNotEmpty() ||
                    state.reviewQueueCount > 0

                if (needsAttention) {
                    item {
                        AlKamelAnimatedReveal(visible = true) {
                            Column(verticalArrangement = Arrangement.spacedBy(AlKamelSpacing.xs)) {
                                SectionHeader(title = "تنبيهات تستدعي الانتباه")
                                if (!state.batteryOptimizedIgnored) {
                                    FeatureActionCard(
                                        title = "تفعيل العمل في الخلفية مطلوب",
                                        subtitle = "استثنِ التطبيق من قيود البطارية لضمان استقبال رسائل المحافظ دون تأخير",
                                        icon = AlKamelIcons.Battery,
                                        badgeText = "إعداد",
                                        accentColor = AlkamelColors.BrandOrangeBright,
                                        onClick = onOpenBatterySettings,
                                        tag = "dash_attention_battery"
                                    )
                                }
                                if (state.reviewQueueCount > 0) {
                                    FeatureActionCard(
                                        title = "عمليات بحاجة لمراجعة يدوية",
                                        subtitle = "يوجد ${ArabicTextFormat.number(state.reviewQueueCount)} عملية في الطابور متوقفة للحماية",
                                        icon = AlKamelIcons.Warning,
                                        badgeText = ArabicTextFormat.number(state.reviewQueueCount),
                                        accentColor = AlkamelColors.BrandRed,
                                        onClick = { onOpenTab(AppRoute.Operations) },
                                        tag = "dash_attention_review"
                                    )
                                }
                                if (state.visibleLowStockAlerts.isNotEmpty()) {
                                    val first = state.visibleLowStockAlerts.first()
                                    FeatureActionCard(
                                        title = "تنبيه انخفاض المخزون (${ArabicTextFormat.number(state.visibleLowStockAlerts.size)} فئة)",
                                        subtitle = "أول فئة منخفضة: ${ArabicTextFormat.riyal(first.amount)} (${ArabicTextFormat.simLabel(first.sim)}) المتبقي ${ArabicTextFormat.number(first.remaining)}",
                                        icon = AlKamelIcons.StockAlert,
                                        badgeText = "مراجعة",
                                        accentColor = AlkamelColors.BrandRed,
                                        onClick = { onNavigateSubRoute(AppRoute.StockAlerts) },
                                        tag = "dash_attention_low_stock"
                                    )
                                }
                            }
                        }
                    }
                }

                // 7. Recent Live Operations (Max 3 real records)
                item {
                    SectionHeader(
                        title = "آخر العمليات المسجلة",
                        actionLabel = "السجل الكامل",
                        onAction = { onOpenTab(AppRoute.Operations) }
                    )
                }

                if (state.recentOperations.isEmpty()) {
                    item {
                        AlKamelEmptyState(
                            icon = AlKamelIcons.Queue,
                            title = "لا توجد عمليات مسجلة بعد",
                            description = "ستظهر هنا أحدث 3 عمليات إرسال أو مراجعة تلقائياً فور وصول الحوالات."
                        )
                    }
                } else {
                    items(state.recentOperations, key = { it.id }) { op ->
                        RecentOperationRow(
                            op = op,
                            onClick = { onOpenTab(AppRoute.Operations) }
                        )
                    }
                }

                // 8. Visual Identity Preview Shortcut
                item {
                    FeatureActionCard(
                        title = "معاينة نظام التصميم والهوية البصرية",
                        subtitle = "استعراض الألوان الثلاثية (الأحمر والأزرق والبرتقالي) والوضع الداكن والنهاري",
                        icon = AlKamelIcons.DesignSystem,
                        badgeText = "الهوية",
                        accentColor = AlkamelColors.BrandBlueBright,
                        onClick = { onNavigateSubRoute(AppRoute.DesignSystemPreview) },
                        tag = "dash_open_design_system"
                    )
                }

                item { Spacer(modifier = Modifier.height(AlKamelSpacing.md)) }
            }
        }
    }

    pendingServiceToggle?.let { targetEnabled ->
        AlKamelConfirmDialog(
            title = if (targetEnabled) "تشغيل الإرسال التلقائي" else "تفعيل وضع الصيانة",
            message = if (targetEnabled) {
                "سيتم استئناف الإرسال التلقائي ومعالجة أي حوالات جاهزة في الطابور فورًا."
            } else {
                "سيتم إيقاف الإرسال التلقائي مؤقتًا، وستبقى الحوالات الجديدة محفوظة في الطابور بأمان حتى إعادة التشغيل."
            },
            confirmLabel = if (targetEnabled) "تشغيل الآن" else "إيقاف مؤقت",
            isDestructive = !targetEnabled,
            onConfirm = {
                pendingServiceToggle = null
                onToggleServices(targetEnabled)
            },
            onDismiss = { pendingServiceToggle = null }
        )
    }
}

@Composable
private fun ExecutiveBentoHeroCard(
    state: DashboardUiState,
    onOpenSales: () -> Unit,
    onOpenAddCards: () -> Unit,
    onOpenLoans: () -> Unit,
    onRequestToggleServices: (Boolean) -> Unit
) {
    val ext = AlKamelTheme.colors
    val formattedWalletBalance = String.format(Locale.US, "%,.0f ر.ي", state.totalWalletBalance)

    AlKamelHeroCard(brush = AlkamelColors.ExecutiveHeroGradient) {
        // Header Row: Today's Sales Total + Live Status
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(AlkamelDimens.CardCornerSmall))
                .clickable(onClick = onOpenSales)
                .testTag("kpi_sales_card"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "إجمالي مبيعات اليوم",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.88f)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = ArabicTextFormat.riyal(state.visibleTodaySalesValue),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${ArabicTextFormat.number(state.visibleTodaySalesCount)} عملية اليوم • ${
                        if (state.servicesEnabled) "الإرسال التلقائي نشط" else "النظام في وضع الصيانة"
                    }",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            AlKamelBadge(
                label = if (state.servicesEnabled) "نشط" else "صيانة",
                tone = if (state.servicesEnabled) BadgeTone.SUCCESS else BadgeTone.DANGER
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Frosted Inner Wallet Balance & SIM Stock Summary Panel
        Surface(
            shape = RoundedCornerShape(AlkamelDimens.CardCornerMedium),
            color = Color.Black.copy(alpha = 0.24f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "إجمالي الرصيد بالمحافظ",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                    Text(
                        text = formattedWalletBalance,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "SIM 1: ${ArabicTextFormat.number(state.stockSim1)} • SIM 2: ${ArabicTextFormat.number(state.stockSim2)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
                Button(
                    onClick = { onRequestToggleServices(!state.servicesEnabled) },
                    shape = RoundedCornerShape(AlkamelDimens.PillCorner),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.servicesEnabled) Color.White.copy(alpha = 0.18f) else ext.success,
                        contentColor = Color.White
                    ),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("dashboard_toggle_services_button")
                ) {
                    Icon(
                        imageVector = AlKamelIcons.Maintenance,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (state.servicesEnabled) "صيانة" else "تشغيل",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Side-by-Side Quick Action Buttons (Orange & Royal Blue)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onOpenAddCards,
                shape = RoundedCornerShape(AlkamelDimens.CardCornerSmall),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = AlkamelColors.BrandOrange
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("quick_add_cards")
            ) {
                Icon(
                    imageVector = AlKamelIcons.Bolt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "إضافة كروت",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = onOpenLoans,
                shape = RoundedCornerShape(AlkamelDimens.CardCornerSmall),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AlkamelColors.DarkBackground.copy(alpha = 0.55f),
                    contentColor = Color.White
                ),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("quick_loans")
            ) {
                Icon(
                    imageVector = AlKamelIcons.Collection,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "السلف والتحصيل",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun WalletIdentityChip(name: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(AlkamelDimens.PillCorner),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun RecentOperationRow(op: Operation, onClick: () -> Unit) {
    val ext = AlKamelTheme.colors
    val (statusLabel, tone, accent) = when (op.status.uppercase()) {
        "SENT", "SUCCESS" -> Triple("تم الإرسال", BadgeTone.SUCCESS, ext.success)
        "REVIEW" -> Triple("مراجعة", BadgeTone.DANGER, AlkamelColors.BrandRed)
        "FAILED" -> Triple("فشل", BadgeTone.DANGER, AlkamelColors.BrandRed)
        else -> Triple("قيد التنفيذ", BadgeTone.WARNING, AlkamelColors.BrandOrangeBright)
    }

    AlKamelListItem(
        title = "${ArabicTextFormat.riyal(op.amount)} • ${ArabicTextFormat.ltr(op.phone)}",
        subtitle = if (op.card.isNotBlank()) {
            "كرت: ${ArabicTextFormat.ltr(op.card)}"
        } else {
            op.error.ifBlank { "عملية نظام مسجلة" }
        },
        meta = "${ArabicTextFormat.ltr(op.time)} • ${ArabicTextFormat.simLabel(op.sim)}",
        leadingIcon = AlKamelIcons.Sales,
        accentColor = accent,
        trailingBadgeLabel = statusLabel,
        trailingBadgeTone = tone,
        showChevron = true,
        onClick = onClick
    )
}

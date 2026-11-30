package ye.alkamel.cardsender.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import ye.alkamel.cardsender.ui.components.FeatureActionCard
import ye.alkamel.cardsender.ui.components.JewelledKpiCard
import ye.alkamel.cardsender.ui.components.PremiumQuickTile
import ye.alkamel.cardsender.ui.components.PremiumSalesLineChart
import ye.alkamel.cardsender.ui.components.SectionHeader
import ye.alkamel.cardsender.ui.components.SimSelectorBar
import ye.alkamel.cardsender.ui.navigation.AppRoute
import ye.alkamel.cardsender.ui.theme.AlKamelAnimatedReveal
import ye.alkamel.cardsender.ui.theme.AlKamelIcons
import ye.alkamel.cardsender.ui.theme.AlKamelRadius
import ye.alkamel.cardsender.ui.theme.AlKamelSpacing
import ye.alkamel.cardsender.ui.theme.AlKamelTheme
import ye.alkamel.cardsender.ui.theme.ArabicTextFormat
import ye.alkamel.cardsender.ui.theme.KpiAmberAccent
import ye.alkamel.cardsender.ui.theme.KpiAmberEnd
import ye.alkamel.cardsender.ui.theme.KpiAmberStart
import ye.alkamel.cardsender.ui.theme.KpiEmeraldAccent
import ye.alkamel.cardsender.ui.theme.KpiEmeraldEnd
import ye.alkamel.cardsender.ui.theme.KpiEmeraldStart
import ye.alkamel.cardsender.ui.theme.KpiIndigoAccent
import ye.alkamel.cardsender.ui.theme.KpiIndigoEnd
import ye.alkamel.cardsender.ui.theme.KpiIndigoStart
import ye.alkamel.cardsender.ui.theme.KpiRoseAccent
import ye.alkamel.cardsender.ui.theme.KpiRoseEnd
import ye.alkamel.cardsender.ui.theme.KpiRoseStart
import ye.alkamel.cardsender.ui.theme.KpiSapphireAccent
import ye.alkamel.cardsender.ui.theme.KpiSapphireEnd
import ye.alkamel.cardsender.ui.theme.KpiSapphireStart
import ye.alkamel.cardsender.ui.theme.KpiVioletAccent
import ye.alkamel.cardsender.ui.theme.KpiVioletEnd
import ye.alkamel.cardsender.ui.theme.KpiVioletStart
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
    var pendingServiceToggle by remember { mutableStateOf<Boolean?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Luxury Branded Top App Bar matching the Professional Edition reference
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
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(ext.amberStart, ext.amberEnd))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AlKamelIcons.Sales,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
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
                            text = "AlKamel Sales",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.amberGlow,
                            maxLines = 1
                        )
                    }
                }
            },
            actions = {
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
                                    containerColor = Color(0xFFEF4444),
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
                    .widthIn(max = 760.dp),
                contentPadding = PaddingValues(
                    horizontal = AlKamelSpacing.screenHorizontal,
                    vertical = AlKamelSpacing.xs
                ),
                verticalArrangement = Arrangement.spacedBy(AlKamelSpacing.sm)
            ) {
                if (state.isLoading) {
                    item {
                        AlKamelLoadingIndicator(message = "جارٍ قراءة بيانات المخزون والمبيعات…")
                    }
                }

                // 1. Luxury Executive Hero Banner with Golden Silk Wave & Live Date
                item {
                    DashboardHeroSection(
                        state = state,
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

                // 3. Signature 2x3 Jewelled Gradient KPI Grid (100% Real Data)
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.sm)
                    ) {
                        // Row 1 Right (RTL Start): عمليات اليوم (Emerald)
                        JewelledKpiCard(
                            title = "عمليات اليوم",
                            value = ArabicTextFormat.number(state.visibleTodaySalesCount),
                            subtitle = ArabicTextFormat.riyal(state.visibleTodaySalesValue),
                            icon = AlKamelIcons.Sales,
                            startColor = KpiEmeraldStart,
                            endColor = KpiEmeraldEnd,
                            accentGlow = KpiEmeraldAccent,
                            modifier = Modifier.weight(1f),
                            tag = "kpi_sales_card",
                            onClick = { onOpenTab(AppRoute.Sales) }
                        )
                        // Row 1 Left (RTL End): إجمالي المبيعات (Royal Violet)
                        JewelledKpiCard(
                            title = "إجمالي المبيعات",
                            value = ArabicTextFormat.riyal(state.visibleTotalSalesValue),
                            subtitle = "${ArabicTextFormat.number(state.totalSalesCountAll)} عملية مؤكدة",
                            icon = AlKamelIcons.SalesReport,
                            startColor = KpiVioletStart,
                            endColor = KpiVioletEnd,
                            accentGlow = KpiVioletAccent,
                            modifier = Modifier.weight(1f),
                            tag = "kpi_collection_card",
                            onClick = { onNavigateSubRoute(AppRoute.SalesReport) }
                        )
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.sm)
                    ) {
                        // Row 2 Right: المشتركين (Sapphire)
                        JewelledKpiCard(
                            title = "المشتركين",
                            value = ArabicTextFormat.number(state.totalSubscribersCount),
                            subtitle = "${ArabicTextFormat.number(state.activeWalletsCount)} محفظة نشطة",
                            icon = AlKamelIcons.Subscribers,
                            startColor = KpiSapphireStart,
                            endColor = KpiSapphireEnd,
                            accentGlow = KpiSapphireAccent,
                            modifier = Modifier.weight(1f),
                            tag = "kpi_wallets_card",
                            onClick = { onNavigateSubRoute(AppRoute.AutoWallets) }
                        )
                        // Row 2 Left: السلف النشطة (Burnished Amber)
                        JewelledKpiCard(
                            title = "السلف النشطة",
                            value = ArabicTextFormat.number(state.activeLoansCount),
                            subtitle = if (state.activeLoansValue > 0) {
                                ArabicTextFormat.riyal(state.activeLoansValue)
                            } else {
                                "لا توجد سلف معلّقة"
                            },
                            icon = AlKamelIcons.Collection,
                            startColor = KpiAmberStart,
                            endColor = KpiAmberEnd,
                            accentGlow = KpiAmberAccent,
                            modifier = Modifier.weight(1f),
                            tag = "kpi_loans_card",
                            onClick = { onNavigateSubRoute(AppRoute.Loans) }
                        )
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.sm)
                    ) {
                        // Row 3 Right: الكروت المتاحة (Burgundy Rose)
                        JewelledKpiCard(
                            title = "الكروت المتاحة",
                            value = ArabicTextFormat.number(state.visibleStock),
                            subtitle = "${ArabicTextFormat.number(state.visibleCategoriesCount)} فئة مهيأة",
                            icon = AlKamelIcons.NavInventoryActive,
                            startColor = KpiRoseStart,
                            endColor = KpiRoseEnd,
                            accentGlow = KpiRoseAccent,
                            modifier = Modifier.weight(1f),
                            tag = "kpi_inventory_card",
                            onClick = { onOpenTab(AppRoute.Inventory) }
                        )
                        // Row 3 Left: الرصيد بالمحافظ / طابور الإرسال (Deep Indigo)
                        val formattedWalletBalance = String.format(Locale.US, "%,.0f ر.ي", state.totalWalletBalance)
                        JewelledKpiCard(
                            title = if (state.pendingQueueCount > 0) "طابور الإرسال" else "الرصيد بالمحافظ",
                            value = if (state.pendingQueueCount > 0) {
                                ArabicTextFormat.number(state.pendingQueueCount)
                            } else {
                                formattedWalletBalance
                            },
                            subtitle = if (state.reviewQueueCount > 0) {
                                "${ArabicTextFormat.number(state.reviewQueueCount)} بانتظار المراجعة"
                            } else if (state.totalWalletsCount > 0) {
                                "${ArabicTextFormat.number(state.totalWalletsCount)} محفظة مسجّلة"
                            } else {
                                "الطابور فارغ وآمن"
                            },
                            icon = if (state.pendingQueueCount > 0) AlKamelIcons.Queue else AlKamelIcons.Loans,
                            startColor = KpiIndigoStart,
                            endColor = KpiIndigoEnd,
                            accentGlow = KpiIndigoAccent,
                            modifier = Modifier.weight(1f),
                            tag = "kpi_queue_card",
                            onClick = {
                                if (state.pendingQueueCount > 0) {
                                    onOpenTab(AppRoute.Operations)
                                } else {
                                    onNavigateSubRoute(AppRoute.AutoWallets)
                                }
                            }
                        )
                    }
                }

                // 4. Premium 7-Day Sales Trend Line Chart Card (100% Real Data)
                item {
                    val last7Total = state.visibleLast7DaysSales.sumOf { it.totalValue }
                    val last7Count = state.visibleLast7DaysSales.sumOf { it.salesCount }
                    AlKamelCard(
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
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${ArabicTextFormat.number(last7Count)} عملية • ${ArabicTextFormat.riyal(last7Total)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.amberGlow
                                )
                            }
                            AlKamelBadge(
                                label = "التقرير",
                                tone = BadgeTone.GOLD,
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

                // 5. Contextual Smart Attention Strip (only shown when real attention is needed)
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
                                        accentColor = ext.warning,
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
                                        accentColor = ext.danger,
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
                                        accentColor = ext.warning,
                                        onClick = { onNavigateSubRoute(AppRoute.StockAlerts) },
                                        tag = "dash_attention_low_stock"
                                    )
                                }
                            }
                        }
                    }
                }

                // 6. Clean 1-Tap Quick Actions Row
                item {
                    SectionHeader(
                        title = "وصول سريع",
                        actionLabel = "كل الخدمات",
                        onAction = { onOpenTab(AppRoute.Services) }
                    )
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.xs)
                    ) {
                        PremiumQuickTile(
                            title = "إضافة كروت",
                            icon = AlKamelIcons.AddCard,
                            accentColor = ext.amberStart,
                            modifier = Modifier.weight(1f),
                            tag = "quick_add_cards",
                            onClick = { onNavigateSubRoute(AppRoute.AddCards) }
                        )
                        PremiumQuickTile(
                            title = "المحافظ",
                            icon = AlKamelIcons.Loans,
                            accentColor = KpiVioletAccent,
                            modifier = Modifier.weight(1f),
                            tag = "quick_auto_wallets",
                            onClick = { onNavigateSubRoute(AppRoute.AutoWallets) }
                        )
                        PremiumQuickTile(
                            title = "التقارير",
                            icon = AlKamelIcons.SalesReport,
                            accentColor = ext.success,
                            modifier = Modifier.weight(1f),
                            tag = "quick_sales_report",
                            onClick = { onNavigateSubRoute(AppRoute.SalesReport) }
                        )
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.xs)
                    ) {
                        PremiumQuickTile(
                            title = "أرشيف SMS",
                            icon = AlKamelIcons.SmsArchive,
                            accentColor = ext.info,
                            modifier = Modifier.weight(1f),
                            tag = "quick_sms_archive",
                            onClick = onOpenSmsArchive
                        )
                        PremiumQuickTile(
                            title = "السلف",
                            icon = AlKamelIcons.Collection,
                            accentColor = KpiAmberAccent,
                            modifier = Modifier.weight(1f),
                            tag = "quick_loans",
                            onClick = { onNavigateSubRoute(AppRoute.Loans) }
                        )
                        PremiumQuickTile(
                            title = "النسخ الاحتياطي",
                            icon = AlKamelIcons.Backup,
                            accentColor = KpiRoseAccent,
                            modifier = Modifier.weight(1f),
                            tag = "quick_backup",
                            onClick = { onNavigateSubRoute(AppRoute.Backup) }
                        )
                    }
                }

                // 7. Recent Live Operations (Max 3 items — zero clutter)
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
                    Spacer(modifier = Modifier.height(AlKamelSpacing.xxs))
                    FeatureActionCard(
                        title = "معاينة نظام التصميم والهوية البصرية",
                        subtitle = "استعراض الألوان الفاخرة، الخطوط العربية، والمكونات الاحترافية",
                        icon = AlKamelIcons.DesignSystem,
                        badgeText = "الهوية",
                        accentColor = ext.gold,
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
private fun DashboardHeroSection(
    state: DashboardUiState,
    onRequestToggleServices: (Boolean) -> Unit
) {
    val ext = AlKamelTheme.colors
    AlKamelHeroCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = AlKamelIcons.Premium,
                        contentDescription = null,
                        tint = ext.amberGlow,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "الإصدار الاحترافي • لوحة التحكم",
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.amberGlow
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (state.servicesEnabled) "النظام نشط وجاهز للإرسال" else "النظام في وضع الصيانة",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(AlKamelSpacing.xs))
            AlKamelBadge(
                label = if (state.servicesEnabled) "نشط" else "متوقف",
                tone = if (state.servicesEnabled) BadgeTone.SUCCESS else BadgeTone.DANGER
            )
        }

        Spacer(modifier = Modifier.height(AlKamelSpacing.sm))

        // Date & License Bar (matching the date pill in the reference image)
        Surface(
            shape = RoundedCornerShape(AlKamelRadius.md),
            color = Color.White.copy(alpha = 0.08f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = AlKamelIcons.Calendar,
                        contentDescription = null,
                        tint = ext.amberGlow,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = state.todayDateArabic.ifBlank {
                            state.licenseText.ifBlank { "الكامل-مبيعات" }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (state.lastUpdatedLabel.isNotBlank()) {
                    Text(
                        text = ArabicTextFormat.ltr(state.lastUpdatedLabel),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(AlKamelSpacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.xs)) {
                HeroMiniStat(
                    label = ArabicTextFormat.simLabel(1),
                    value = "${ArabicTextFormat.number(state.stockSim1)} كرت"
                )
                HeroMiniStat(
                    label = ArabicTextFormat.simLabel(2),
                    value = "${ArabicTextFormat.number(state.stockSim2)} كرت"
                )
            }

            Button(
                onClick = { onRequestToggleServices(!state.servicesEnabled) },
                shape = RoundedCornerShape(AlKamelRadius.pill),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.servicesEnabled) Color.White.copy(alpha = 0.16f) else ext.success,
                    contentColor = Color.White
                ),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("dashboard_toggle_services_button")
            ) {
                Icon(
                    imageVector = AlKamelIcons.Maintenance,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (state.servicesEnabled) "صيانة" else "تشغيل",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun HeroMiniStat(label: String, value: String) {
    Surface(
        shape = RoundedCornerShape(AlKamelRadius.sm),
        color = Color.White.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White
            )
        }
    }
}

@Composable
private fun RecentOperationRow(op: Operation, onClick: () -> Unit) {
    val ext = AlKamelTheme.colors
    val (statusLabel, tone, accent) = when (op.status.uppercase()) {
        "SENT", "SUCCESS" -> Triple("تم الإرسال", BadgeTone.SUCCESS, ext.success)
        "REVIEW" -> Triple("مراجعة", BadgeTone.DANGER, ext.danger)
        "FAILED" -> Triple("فشل", BadgeTone.DANGER, ext.danger)
        else -> Triple("قيد التنفيذ", BadgeTone.WARNING, ext.warning)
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

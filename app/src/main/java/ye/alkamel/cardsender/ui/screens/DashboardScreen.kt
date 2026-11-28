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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ye.alkamel.cardsender.Operation
import ye.alkamel.cardsender.R
import ye.alkamel.cardsender.ui.components.AlKamelBadge
import ye.alkamel.cardsender.ui.components.AlKamelConfirmDialog
import ye.alkamel.cardsender.ui.components.AlKamelEmptyState
import ye.alkamel.cardsender.ui.components.AlKamelHeroCard
import ye.alkamel.cardsender.ui.components.AlKamelListItem
import ye.alkamel.cardsender.ui.components.AlKamelLoadingIndicator
import ye.alkamel.cardsender.ui.components.BadgeTone
import ye.alkamel.cardsender.ui.components.FeatureActionCard
import ye.alkamel.cardsender.ui.components.KpiStatCard
import ye.alkamel.cardsender.ui.components.SectionHeader
import ye.alkamel.cardsender.ui.components.SimSelectorBar
import ye.alkamel.cardsender.ui.navigation.AppRoute
import ye.alkamel.cardsender.ui.theme.AlKamelAnimatedReveal
import ye.alkamel.cardsender.ui.theme.AlKamelIcons
import ye.alkamel.cardsender.ui.theme.AlKamelRadius
import ye.alkamel.cardsender.ui.theme.AlKamelSizes
import ye.alkamel.cardsender.ui.theme.AlKamelSpacing
import ye.alkamel.cardsender.ui.theme.AlKamelTheme
import ye.alkamel.cardsender.ui.theme.ArabicTextFormat
import ye.alkamel.cardsender.ui.theme.pressScale
import ye.alkamel.cardsender.ui.viewmodel.DashboardUiState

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
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitleText = buildString {
                        append(if (state.servicesEnabled) "الإرسال التلقائي نشط" else "وضع الصيانة مفعّل")
                        if (state.lastUpdatedLabel.isNotBlank()) {
                            append(" • ")
                            append(ArabicTextFormat.ltr(state.lastUpdatedLabel))
                        }
                    }
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.servicesEnabled) ext.success else ext.danger,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            actions = {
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
                containerColor = MaterialTheme.colorScheme.background,
                titleContentColor = MaterialTheme.colorScheme.onBackground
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
                    vertical = AlKamelSpacing.sm
                ),
                verticalArrangement = Arrangement.spacedBy(AlKamelSpacing.sm)
            ) {
                if (state.isLoading) {
                    item {
                        AlKamelLoadingIndicator(message = "جارٍ قراءة بيانات المخزون والمبيعات…")
                    }
                }

                // 1. Executive Hero Status & Control Card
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

                // 3. 2x2 Real-Data KPI Grid
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.sm)
                    ) {
                        KpiStatCard(
                            title = "المخزون المتاح",
                            value = ArabicTextFormat.number(state.visibleStock),
                            subtitle = "${ArabicTextFormat.number(state.visibleCategoriesCount)} فئة مهيأة",
                            icon = AlKamelIcons.NavInventoryActive,
                            accentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("kpi_inventory_card"),
                            onClick = { onOpenTab(AppRoute.Inventory) }
                        )
                        KpiStatCard(
                            title = "مبيعات اليوم",
                            value = ArabicTextFormat.number(state.visibleTodaySalesCount),
                            subtitle = ArabicTextFormat.riyal(state.visibleTodaySalesValue),
                            icon = AlKamelIcons.Sales,
                            accentColor = ext.success,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("kpi_sales_card"),
                            onClick = { onOpenTab(AppRoute.Sales) }
                        )
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.sm)
                    ) {
                        KpiStatCard(
                            title = "طابور الإرسال",
                            value = ArabicTextFormat.number(state.pendingQueueCount),
                            subtitle = if (state.reviewQueueCount > 0) {
                                "${ArabicTextFormat.number(state.reviewQueueCount)} بانتظار المراجعة"
                            } else {
                                "لا توجد عمليات معلقة"
                            },
                            icon = AlKamelIcons.Queue,
                            accentColor = if (state.reviewQueueCount > 0) ext.danger else ext.warning,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("kpi_queue_card"),
                            onClick = { onOpenTab(AppRoute.Operations) }
                        )
                        KpiStatCard(
                            title = "السلف النشطة",
                            value = ArabicTextFormat.number(state.activeLoansCount),
                            subtitle = "الأرقام المربوطة: ${ArabicTextFormat.number(state.mappedContactsCount)}",
                            icon = AlKamelIcons.Loans,
                            accentColor = ext.info,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("kpi_loans_card"),
                            onClick = { onNavigateSubRoute(AppRoute.Loans) }
                        )
                    }
                }

                // 4. Contextual Smart Attention Strip (only shown when real attention is needed)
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

                // 5. Quick Actions Grid (Fast 1-Tap Access)
                item {
                    SectionHeader(
                        title = "إجراءات سريعة",
                        actionLabel = "كل الخدمات",
                        onAction = { onOpenTab(AppRoute.Services) }
                    )
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(AlKamelSpacing.xs)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.xs)
                        ) {
                            QuickActionTile(
                                title = "إضافة كروت",
                                subtitle = "PDF أو نص أو يدوي",
                                icon = AlKamelIcons.AddCard,
                                accentColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                                tag = "quick_add_cards",
                                onClick = { onNavigateSubRoute(AppRoute.AddCards) }
                            )
                            QuickActionTile(
                                title = "تقرير المبيعات",
                                subtitle = "ملخص الفترة والبحث",
                                icon = AlKamelIcons.SalesReport,
                                accentColor = ext.success,
                                modifier = Modifier.weight(1f),
                                tag = "quick_sales_report",
                                onClick = { onNavigateSubRoute(AppRoute.SalesReport) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.xs)
                        ) {
                            QuickActionTile(
                                title = "أرشيف SMS",
                                subtitle = "سجل الرسائل المستقل",
                                icon = AlKamelIcons.SmsArchive,
                                accentColor = ext.info,
                                modifier = Modifier.weight(1f),
                                tag = "quick_sms_archive",
                                onClick = onOpenSmsArchive
                            )
                            QuickActionTile(
                                title = "النسخ الاحتياطي",
                                subtitle = "حفظ واستعادة آمنة",
                                icon = AlKamelIcons.Backup,
                                accentColor = ext.gold,
                                modifier = Modifier.weight(1f),
                                tag = "quick_backup",
                                onClick = { onNavigateSubRoute(AppRoute.Backup) }
                            )
                        }
                    }
                }

                // 6. Recent Live Operations (Max 3 items — zero clutter)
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

                // 7. Visual Identity Preview Shortcut
                item {
                    Spacer(modifier = Modifier.height(AlKamelSpacing.xxs))
                    FeatureActionCard(
                        title = "معاينة نظام التصميم والهوية البصرية",
                        subtitle = "استعراض الألوان، الخطوط، المكونات الموحدة، وتبديل الوضع الفاتح والداكن",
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
                Text(
                    text = "لوحة التحكم التنفيذية",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.78f)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (state.servicesEnabled) "النظام جاهز ويعمل بسلاسة" else "النظام في وضع الصيانة",
                    style = MaterialTheme.typography.headlineSmall,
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

        Text(
            text = state.licenseText.ifBlank { "النسخة المستقلة • ${ArabicTextFormat.simLabel(1)} / ${ArabicTextFormat.simLabel(2)}" },
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.86f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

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
        color = Color.White.copy(alpha = 0.12f)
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
private fun QuickActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(AlKamelRadius.md))
            .pressScale(interactionSource)
            .testTag(tag)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            ),
        shape = RoundedCornerShape(AlKamelRadius.md),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(AlKamelSizes.cardStroke, AlKamelTheme.colors.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(horizontal = AlKamelSpacing.sm, vertical = AlKamelSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(AlKamelRadius.sm))
                    .background(accentColor.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(AlKamelSizes.iconMedium)
                )
            }
            Spacer(modifier = Modifier.width(AlKamelSpacing.xs))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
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

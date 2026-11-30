package ye.alkamel.cardsender.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ye.alkamel.cardsender.AutoWalletDb
import ye.alkamel.cardsender.CardQueueProcessor
import ye.alkamel.cardsender.LoanManager
import ye.alkamel.cardsender.LoanRecord
import ye.alkamel.cardsender.OperationLog
import ye.alkamel.cardsender.PendingQueue
import ye.alkamel.cardsender.PendingSale
import ye.alkamel.cardsender.ServiceControl
import ye.alkamel.cardsender.SmsArchiveActivity
import ye.alkamel.cardsender.WalletOperationStatus
import ye.alkamel.cardsender.ui.components.AlKamelBadge
import ye.alkamel.cardsender.ui.components.AlKamelBrandedHeader
import ye.alkamel.cardsender.ui.components.AlKamelCard
import ye.alkamel.cardsender.ui.components.AlKamelConfirmDialog
import ye.alkamel.cardsender.ui.components.AlKamelDangerButton
import ye.alkamel.cardsender.ui.components.AlKamelEmptyState
import ye.alkamel.cardsender.ui.components.AlKamelListItem
import ye.alkamel.cardsender.ui.components.AlKamelOutlinedButton
import ye.alkamel.cardsender.ui.components.AlKamelPrimaryButton
import ye.alkamel.cardsender.ui.components.AlKamelSearchBar
import ye.alkamel.cardsender.ui.components.AlKamelSecondaryButton
import ye.alkamel.cardsender.ui.components.BadgeTone
import ye.alkamel.cardsender.ui.components.BentoQuickShortcutTile
import ye.alkamel.cardsender.ui.components.Button3DVariant
import ye.alkamel.cardsender.ui.components.FeatureActionCard
import ye.alkamel.cardsender.ui.components.GradientButton3D
import ye.alkamel.cardsender.ui.components.SectionHeader
import ye.alkamel.cardsender.ui.components.Surface3D
import ye.alkamel.cardsender.ui.navigation.AppRoute
import ye.alkamel.cardsender.ui.theme.AlKamelIcons
import ye.alkamel.cardsender.ui.theme.AlKamelSpacing
import ye.alkamel.cardsender.ui.theme.AlKamelTheme
import ye.alkamel.cardsender.ui.theme.AlkamelColors
import ye.alkamel.cardsender.ui.theme.AlkamelDimens
import ye.alkamel.cardsender.ui.theme.ArabicTextFormat

@Composable
fun OperationsScreen(
    onOpenDrawer: () -> Unit,
    onNavigateSubRoute: (AppRoute) -> Unit,
    onDataChanged: () -> Unit = {},
    dataVersion: Int = 0,
    alertBadgeCount: Int = 0,
    onOpenQuickSend: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val ext = AlKamelTheme.colors
    var refreshKey by remember { mutableIntStateOf(0) }
    val reloadToken = refreshKey + dataVersion
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var ledgerFilter by rememberSaveable { mutableStateOf("ALL") } // ALL | SALES | TRANSFERS | LOANS

    var pendingToggleServices by remember { mutableStateOf<Boolean?>(null) }
    var pendingDeleteQueueItem by remember { mutableStateOf<PendingSale?>(null) }
    var pendingRetryQueueItem by remember { mutableStateOf<PendingSale?>(null) }
    var pendingPayLoan by remember { mutableStateOf<LoanRecord?>(null) }

    val servicesEnabled = remember(reloadToken) { ServiceControl.isEnabled(context) }
    val queue = remember(reloadToken) { PendingQueue.pending(context) }
    val allOps = remember(reloadToken) { OperationLog.recent(context, 120) }
    val activeLoans = remember(reloadToken) { LoanManager.activeLoans(context) }
    val walletOps = remember(reloadToken) {
        runCatching { AutoWalletDb(context).use { it.getOperations(limit = 60) } }.getOrDefault(emptyList())
    }

    val q = searchQuery.trim()
    val filteredLoans = remember(activeLoans, q) {
        if (q.isEmpty()) activeLoans else activeLoans.filter {
            it.phone.contains(q, true) || it.card.contains(q, true)
        }
    }
    val filteredWalletOps = remember(walletOps, q) {
        if (q.isEmpty()) walletOps else walletOps.filter {
            it.subscriberPhone.contains(q, true) ||
                it.subscriberName.contains(q, true) ||
                it.walletName.contains(q, true) ||
                it.cardNumber.contains(q, true)
        }
    }
    val filteredOps = remember(allOps, q) {
        if (q.isEmpty()) allOps else allOps.filter { op ->
            op.phone.contains(q, true) ||
                op.card.contains(q, true) ||
                op.amount.toString().contains(q) ||
                op.error.contains(q, true)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AlKamelBrandedHeader(
            title = "سجل العمليات",
            subtitle = if (servicesEnabled) "الإرسال التلقائي نشط" else "وضع الصيانة مفعّل",
            badgeCount = alertBadgeCount,
            drawerTag = "operations_drawer_button",
            themeToggleTag = "operations_theme_toggle_button",
            notificationsTag = "operations_notifications_button",
            quickSendTag = "operations_quick_send_button",
            onOpenDrawer = onOpenDrawer,
            onQuickSend = { onOpenQuickSend(false) },
            onOpenNotifications = { onNavigateSubRoute(AppRoute.Notifications) }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(
                horizontal = AlkamelDimens.ScreenPadding,
                vertical = AlKamelSpacing.sm
            ),
            verticalArrangement = Arrangement.spacedBy(AlkamelDimens.GridSpacing)
        ) {
            // HTML Screen 4 Header Row: Title + «+ سلفة جديدة» 3D Orange-Red CTA
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "سجل العمليات والسلف",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    GradientButton3D(
                        text = "+ سلفة جديدة",
                        variant = Button3DVariant.ORANGE_RED,
                        cornerRadius = 14.dp,
                        minHeight = 40.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        tag = "ops_new_loan_btn",
                        onClick = { onOpenQuickSend(true) }
                    )
                }
            }

            // HTML Screen 4 Horizontal 3D Filter Pills (الكل | مبيعات | تحويلات | سلف)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val filters = listOf(
                        Triple("ALL", "الكل", Button3DVariant.ROYAL_BLUE),
                        Triple("SALES", "مبيعات", Button3DVariant.ROYAL_BLUE),
                        Triple("TRANSFERS", "تحويلات", Button3DVariant.ROYAL_BLUE),
                        Triple("LOANS", "سلف (${ArabicTextFormat.number(activeLoans.size)})", Button3DVariant.ORANGE_RED)
                    )
                    filters.forEach { (key, label, activeVariant) ->
                        val selected = ledgerFilter == key
                        if (selected) {
                            GradientButton3D(
                                text = label,
                                variant = activeVariant,
                                cornerRadius = 14.dp,
                                minHeight = 40.dp,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                tag = "ops_filter_$key",
                                onClick = { ledgerFilter = key }
                            )
                        } else {
                            Surface3D(
                                cornerRadius = 14.dp,
                                elevation = 4.dp,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                onClick = { ledgerFilter = key },
                                tag = "ops_filter_$key"
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = ext.textMuted
                                )
                            }
                        }
                    }
                }
            }

            // Search Bar
            item {
                AlKamelSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "ابحث برقم الهاتف أو الكرت أو اسم المشترك…",
                    tag = "ops_search_bar"
                )
            }

            // Active Loans Section (shown in ALL & LOANS — matches HTML Crimson Right-Accent Loan Cards with inline Settle button)
            if ((ledgerFilter == "ALL" || ledgerFilter == "LOANS") && filteredLoans.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "السلف النشطة (${ArabicTextFormat.number(filteredLoans.size)})",
                        actionLabel = "إدارة سلفني",
                        onAction = { onNavigateSubRoute(AppRoute.Loans) }
                    )
                }
                items(filteredLoans, key = { "loan_${it.id}" }) { loan ->
                    Surface3D(
                        cornerRadius = 18.dp,
                        accentRightBarColor = AlkamelColors.BrandRed,
                        enableTilt = true,
                        maxTiltAngle = 8f,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(AlkamelColors.BrandRed.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = AlKamelIcons.Collection,
                                        contentDescription = null,
                                        tint = AlkamelColors.BrandRed,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "سلفة • ${ArabicTextFormat.ltr(loan.phone)}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Black,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${ArabicTextFormat.riyal(LoanManager.LOAN_AMOUNT)} • ${ArabicTextFormat.simLabel(loan.sim)} • ${ArabicTextFormat.ltr(loan.time)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            GradientButton3D(
                                text = "تسديد السلفة",
                                variant = Button3DVariant.ORANGE_RED,
                                cornerRadius = 12.dp,
                                minHeight = 38.dp,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                tag = "ops_settle_loan_${loan.id}",
                                onClick = { pendingPayLoan = loan }
                            )
                        }
                    }
                }
            } else if (ledgerFilter == "LOANS" && filteredLoans.isEmpty()) {
                item {
                    AlKamelEmptyState(
                        icon = AlKamelIcons.Collection,
                        title = "لا توجد سلف نشطة حالياً",
                        description = "يمكنك متابعة سجل السلف والمؤهلين من شاشة سلفني أو صرف سلفة جديدة.",
                        actionLabel = "إدارة سلفني",
                        onAction = { onNavigateSubRoute(AppRoute.Loans) }
                    )
                }
            }

            // Maintenance / Auto-Dispatch Engine Banner & Queue KPIs (in ALL / SALES)
            if (ledgerFilter == "ALL" || ledgerFilter == "SALES") {
                item {
                    Surface3D(
                        cornerRadius = 20.dp,
                        accentRightBarColor = if (servicesEnabled) ext.success else AlkamelColors.BrandRed,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "محرك الإرسال التلقائي",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black
                                )
                                Text(
                                    text = if (servicesEnabled) "يعالج الحوالات الواردة بالتسلسل فور وصولها."
                                    else "موقوف للصيانة — الحوالات الجديدة تُحفظ في الطابور بأمان.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.textMuted
                                )
                            }
                            AlKamelBadge(
                                label = if (servicesEnabled) "نشط" else "صيانة",
                                tone = if (servicesEnabled) BadgeTone.SUCCESS else BadgeTone.DANGER
                            )
                        }
                        Spacer(modifier = Modifier.height(AlKamelSpacing.sm))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.xs)
                        ) {
                            if (servicesEnabled) {
                                AlKamelDangerButton(
                                    text = "إيقاف مؤقت (صيانة)",
                                    icon = AlKamelIcons.Maintenance,
                                    modifier = Modifier.weight(1f),
                                    tag = "ops_pause_services_btn",
                                    onClick = { pendingToggleServices = false }
                                )
                            } else {
                                AlKamelPrimaryButton(
                                    text = "تشغيل الإرسال الآن",
                                    icon = AlKamelIcons.Maintenance,
                                    modifier = Modifier.weight(1f),
                                    tag = "ops_resume_services_btn",
                                    onClick = { pendingToggleServices = true }
                                )
                            }
                            AlKamelOutlinedButton(
                                text = "تشغيل الطابور",
                                icon = AlKamelIcons.Refresh,
                                tag = "ops_run_queue_btn",
                                onClick = {
                                    CardQueueProcessor.process(context)
                                    Toast.makeText(context, "تم تشغيل معالج الطابور", Toast.LENGTH_SHORT).show()
                                    refreshKey++
                                }
                            )
                        }
                    }
                }

                item {
                    val hasReview = queue.any { it.state == "REVIEW" }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AlkamelDimens.GridSpacing)
                    ) {
                        BentoQuickShortcutTile(
                            title = "حوالات الطابور",
                            value = ArabicTextFormat.number(queue.size),
                            subtitle = "مراجعة: ${ArabicTextFormat.number(queue.count { it.state == "REVIEW" })}",
                            icon = AlKamelIcons.Queue,
                            accentColor = if (hasReview) AlkamelColors.BrandRed else AlkamelColors.BrandOrangeBright,
                            modifier = Modifier.weight(1f)
                        )
                        BentoQuickShortcutTile(
                            title = "سجل 48 ساعة",
                            value = ArabicTextFormat.number(allOps.size),
                            subtitle = "عملية مسجلة",
                            icon = AlKamelIcons.Trend,
                            accentColor = AlkamelColors.BrandBlueBright,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.xs)
                    ) {
                        FeatureActionCard(
                            title = "مراجعة الرسائل",
                            subtitle = "الحالات الموقوفة",
                            icon = AlKamelIcons.Warning,
                            accentColor = AlkamelColors.BrandOrangeBright,
                            onClick = { onNavigateSubRoute(AppRoute.SmsReview) },
                            modifier = Modifier.weight(1f),
                            tag = "ops_open_review_btn"
                        )
                        FeatureActionCard(
                            title = "أرشيف SMS",
                            subtitle = "سجل القراءة",
                            icon = AlKamelIcons.SmsArchive,
                            accentColor = AlkamelColors.BrandBlueBright,
                            onClick = { context.startActivity(Intent(context, SmsArchiveActivity::class.java)) },
                            modifier = Modifier.weight(1f),
                            tag = "ops_open_archive_btn"
                        )
                    }
                }
            }

            // Pending Queue Items (if any)
            if (queue.isNotEmpty() && ledgerFilter != "LOANS") {
                item {
                    SectionHeader(title = "طابور الحوالات النشط (${ArabicTextFormat.number(queue.size)})")
                }
                items(queue, key = { it.id }) { item ->
                    val tone = when (item.state) {
                        "REVIEW" -> BadgeTone.DANGER
                        "PROCESSING" -> BadgeTone.INFO
                        else -> BadgeTone.WARNING
                    }
                    val stateAr = when (item.state) {
                        "REVIEW" -> "بحاجة لمراجعة"
                        "PROCESSING" -> "قيد الإرسال"
                        "RETRYABLE" -> "جاهز للإعادة"
                        else -> "في الانتظار"
                    }
                    AlKamelCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${ArabicTextFormat.riyal(item.amount)} • ${ArabicTextFormat.ltr(item.phone)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${ArabicTextFormat.ltr(item.time)} • ${ArabicTextFormat.simLabel(item.sim)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.textMuted
                                )
                            }
                            AlKamelBadge(label = stateAr, tone = tone)
                        }
                        if (item.error.isNotBlank()) {
                            Spacer(modifier = Modifier.height(AlKamelSpacing.xs))
                            Text(
                                text = item.error,
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.danger
                            )
                        }
                        Spacer(modifier = Modifier.height(AlKamelSpacing.sm))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.xs)
                        ) {
                            if (item.state == "REVIEW" || item.state == "PROCESSING") {
                                AlKamelSecondaryButton(
                                    text = "إعادة المحاولة",
                                    icon = AlKamelIcons.Refresh,
                                    modifier = Modifier.weight(1f),
                                    onClick = { pendingRetryQueueItem = item }
                                )
                            } else if (!servicesEnabled && !item.allowed) {
                                AlKamelPrimaryButton(
                                    text = "السماح بالإرسال",
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        PendingQueue.allow(context, item.id)
                                        CardQueueProcessor.process(context)
                                        refreshKey++
                                        onDataChanged()
                                        Toast.makeText(context, "تم السماح بإرسال الحوالة", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                            AlKamelOutlinedButton(
                                text = "إزالة",
                                icon = AlKamelIcons.Delete,
                                onClick = { pendingDeleteQueueItem = item }
                            )
                        }
                    }
                }
            }

            // Wallet Transfers Section (shown in TRANSFERS & ALL)
            if (ledgerFilter == "TRANSFERS" || (ledgerFilter == "ALL" && filteredWalletOps.isNotEmpty())) {
                item {
                    SectionHeader(
                        title = "عمليات المحافظ التلقائية (${ArabicTextFormat.number(filteredWalletOps.size)})",
                        actionLabel = "كل المحافظ",
                        onAction = { onNavigateSubRoute(AppRoute.AutoWallets) }
                    )
                }
                if (filteredWalletOps.isEmpty()) {
                    item {
                        AlKamelEmptyState(
                            icon = AlKamelIcons.Loans,
                            title = "لا توجد تحويلات محافظ مطابقة",
                            description = "ستظهر هنا حوالات المحافظ المضافة تلقائياً فور استقبالها."
                        )
                    }
                } else {
                    items(filteredWalletOps.take(30), key = { "wop_${it.operationUid}" }) { wop ->
                        val walletAccent = AlkamelColors.walletAccent(wop.walletName, wop.walletId.toInt())
                        val tone = when (wop.status) {
                            WalletOperationStatus.SUCCESS -> BadgeTone.SUCCESS
                            WalletOperationStatus.PENDING -> BadgeTone.WARNING
                            else -> BadgeTone.DANGER
                        }
                        AlKamelListItem(
                            title = "${wop.walletName} • ${ArabicTextFormat.riyal(wop.cardCategory)}",
                            subtitle = buildString {
                                append(wop.subscriberName.ifBlank { ArabicTextFormat.ltr(wop.subscriberPhone) })
                                if (wop.cardNumber.isNotBlank()) append(" • كرت ${ArabicTextFormat.ltr(wop.cardNumber)}")
                            },
                            meta = "${ArabicTextFormat.ltr(wop.formattedTime())} • ${ArabicTextFormat.simLabel(wop.sim)}",
                            leadingIcon = AlKamelIcons.Loans,
                            accentColor = walletAccent,
                            trailingBadgeLabel = wop.status.labelAr,
                            trailingBadgeTone = tone
                        )
                    }
                }
            }

            // 48-Hour Sales & System Operations Log (shown in ALL & SALES)
            if (ledgerFilter == "ALL" || ledgerFilter == "SALES") {
                item {
                    SectionHeader(title = "سجل العمليات (آخر 48 ساعة)")
                }

                if (filteredOps.isEmpty()) {
                    item {
                        AlKamelEmptyState(
                            icon = AlKamelIcons.SmsTemplate,
                            title = "لا توجد عمليات مطابقة",
                            description = "كل الحوالات الواردة وعمليات الإرسال السريع تُسجّل هنا تلقائياً مع حالة الإرسال."
                        )
                    }
                } else {
                    items(filteredOps, key = { it.id }) { op ->
                        val (label, tone, accent) = when (op.status.uppercase()) {
                            "SENT", "SUCCESS" -> Triple("تم الإرسال", BadgeTone.SUCCESS, ext.success)
                            "REVIEW" -> Triple("مراجعة", BadgeTone.DANGER, AlkamelColors.BrandRed)
                            "FAILED" -> Triple("فشل", BadgeTone.DANGER, AlkamelColors.BrandRed)
                            else -> Triple("قيد الإرسال", BadgeTone.WARNING, AlkamelColors.BrandOrangeBright)
                        }
                        AlKamelListItem(
                            title = "${ArabicTextFormat.riyal(op.amount)} • ${ArabicTextFormat.ltr(op.phone)}",
                            subtitle = buildString {
                                if (op.card.isNotBlank()) append("كرت: ${ArabicTextFormat.ltr(op.card)}")
                                if (op.error.isNotBlank()) {
                                    if (isNotEmpty()) append(" • ")
                                    append(op.error)
                                }
                                if (isEmpty()) append("عملية مسجلة")
                            },
                            meta = "${ArabicTextFormat.ltr(op.time)} • ${ArabicTextFormat.simLabel(op.sim)}",
                            leadingIcon = AlKamelIcons.Queue,
                            accentColor = accent,
                            trailingBadgeLabel = label,
                            trailingBadgeTone = tone
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(AlKamelSpacing.lg)) }
        }
    }

    pendingPayLoan?.let { loan ->
        AlKamelConfirmDialog(
            title = "تأكيد تسديد السلفة",
            message = "هل تم استلام مبلغ السلفة (${ArabicTextFormat.riyal(LoanManager.LOAN_AMOUNT)}) من العميل ${ArabicTextFormat.ltr(loan.phone)}؟",
            confirmLabel = "تسديد الآن",
            onConfirm = {
                val paid = LoanManager.markPaid(context, loan.phone)
                pendingPayLoan = null
                refreshKey++
                onDataChanged()
                Toast.makeText(
                    context,
                    if (paid) "تم تسديد السلفة بنجاح" else "تعذر تحديث حالة السلفة",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDismiss = { pendingPayLoan = null }
        )
    }

    pendingToggleServices?.let { enable ->
        AlKamelConfirmDialog(
            title = if (enable) "تشغيل الإرسال التلقائي" else "تفعيل وضع الصيانة",
            message = if (enable) "سيتم استئناف الإرسال التلقائي ومعالجة الحوالات الجاهزة في الطابور."
            else "سيتم إيقاف الإرسال التلقائي مؤقتاً مع حفظ الحوالات الجديدة في الطابور.",
            confirmLabel = if (enable) "تشغيل الآن" else "إيقاف مؤقت",
            isDestructive = !enable,
            onConfirm = {
                ServiceControl.setEnabled(context, enable)
                if (enable) CardQueueProcessor.process(context)
                pendingToggleServices = null
                refreshKey++
                onDataChanged()
            },
            onDismiss = { pendingToggleServices = null }
        )
    }

    pendingRetryQueueItem?.let { item ->
        AlKamelConfirmDialog(
            title = "إعادة محاولة بعد المراجعة",
            message = "تأكد أولاً من أرشيف SMS أن العميل ${ArabicTextFormat.ltr(item.phone)} لم يستلم الكرت سابقاً لتفادي إرسال كرتين.",
            confirmLabel = "تأكيد إعادة الإرسال",
            onConfirm = {
                val ok = PendingQueue.retryAfterReview(context, item.id)
                if (ok) CardQueueProcessor.process(context)
                pendingRetryQueueItem = null
                refreshKey++
                onDataChanged()
                Toast.makeText(context, if (ok) "أُعيدت الحوالة للطابور بنجاح" else "تعذر إعادة المحاولة", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { pendingRetryQueueItem = null }
        )
    }

    pendingDeleteQueueItem?.let { item ->
        AlKamelConfirmDialog(
            title = "إزالة حوالة من الطابور",
            message = "هل تريد حذف حوالة ${ArabicTextFormat.riyal(item.amount)} للرقم ${ArabicTextFormat.ltr(item.phone)} من الطابور نهائياً؟",
            confirmLabel = "إزالة",
            isDestructive = true,
            onConfirm = {
                PendingQueue.remove(context, item.id)
                pendingDeleteQueueItem = null
                refreshKey++
                onDataChanged()
                Toast.makeText(context, "تمت إزالة الحوالة من الطابور", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { pendingDeleteQueueItem = null }
        )
    }
}

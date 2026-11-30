package ye.alkamel.cardsender.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ye.alkamel.cardsender.CardQueueProcessor
import ye.alkamel.cardsender.OperationLog
import ye.alkamel.cardsender.PendingQueue
import ye.alkamel.cardsender.PendingSale
import ye.alkamel.cardsender.R
import ye.alkamel.cardsender.ServiceControl
import ye.alkamel.cardsender.SmsArchiveActivity
import ye.alkamel.cardsender.ui.components.AlKamelBadge
import ye.alkamel.cardsender.ui.components.AlKamelCard
import ye.alkamel.cardsender.ui.components.AlKamelChoiceChipsRow
import ye.alkamel.cardsender.ui.components.AlKamelConfirmDialog
import ye.alkamel.cardsender.ui.components.AlKamelDangerButton
import ye.alkamel.cardsender.ui.components.AlKamelEmptyState
import ye.alkamel.cardsender.ui.components.AlKamelListItem
import ye.alkamel.cardsender.ui.components.AlKamelOutlinedButton
import ye.alkamel.cardsender.ui.components.AlKamelPrimaryButton
import ye.alkamel.cardsender.ui.components.AlKamelSearchBar
import ye.alkamel.cardsender.ui.components.AlKamelSecondaryButton
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import ye.alkamel.cardsender.ui.components.BadgeTone
import ye.alkamel.cardsender.ui.components.FeatureActionCard
import ye.alkamel.cardsender.ui.components.JewelledKpiCard
import ye.alkamel.cardsender.ui.components.SectionHeader
import ye.alkamel.cardsender.ui.navigation.AppRoute
import ye.alkamel.cardsender.ui.theme.AlKamelIcons
import ye.alkamel.cardsender.ui.theme.AlKamelSpacing
import ye.alkamel.cardsender.ui.theme.AlKamelTheme
import ye.alkamel.cardsender.ui.theme.ArabicTextFormat
import ye.alkamel.cardsender.ui.theme.KpiAmberAccent
import ye.alkamel.cardsender.ui.theme.KpiAmberEnd
import ye.alkamel.cardsender.ui.theme.KpiAmberStart
import ye.alkamel.cardsender.ui.theme.KpiIndigoAccent
import ye.alkamel.cardsender.ui.theme.KpiIndigoEnd
import ye.alkamel.cardsender.ui.theme.KpiIndigoStart
import ye.alkamel.cardsender.ui.theme.KpiRoseAccent
import ye.alkamel.cardsender.ui.theme.KpiRoseEnd
import ye.alkamel.cardsender.ui.theme.KpiRoseStart

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OperationsScreen(
    onOpenDrawer: () -> Unit,
    onNavigateSubRoute: (AppRoute) -> Unit,
    onDataChanged: () -> Unit = {},
    dataVersion: Int = 0
) {
    val context = LocalContext.current
    val ext = AlKamelTheme.colors
    var refreshKey by remember { mutableIntStateOf(0) }
    val reloadToken = refreshKey + dataVersion
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var statusFilter by rememberSaveable { mutableStateOf("ALL") }

    var pendingToggleServices by remember { mutableStateOf<Boolean?>(null) }
    var pendingDeleteQueueItem by remember { mutableStateOf<PendingSale?>(null) }
    var pendingRetryQueueItem by remember { mutableStateOf<PendingSale?>(null) }

    val servicesEnabled = remember(reloadToken) { ServiceControl.isEnabled(context) }
    val queue = remember(reloadToken) { PendingQueue.pending(context) }
    val allOps = remember(reloadToken) { OperationLog.recent(context, 120) }

    val filteredOps = remember(allOps, statusFilter, searchQuery) {
        val q = searchQuery.trim()
        allOps.filter { op ->
            val matchStatus = when (statusFilter) {
                "SENT" -> op.status.equals("SENT", true) || op.status.equals("SUCCESS", true)
                "REVIEW" -> op.status.equals("REVIEW", true) || op.status.equals("FAILED", true)
                "PENDING" -> op.status.equals("PROCESSING", true) || op.status.equals("PENDING", true)
                else -> true
            }
            val matchQuery = q.isEmpty() ||
                op.phone.contains(q, true) ||
                op.card.contains(q, true) ||
                op.amount.toString().contains(q) ||
                op.error.contains(q, true)
            matchStatus && matchQuery
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CenterAlignedTopAppBar(
            navigationIcon = {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier.testTag("operations_drawer_button")
                ) {
                    Icon(AlKamelIcons.Menu, contentDescription = "القائمة الجانبية")
                }
            },
            title = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.nav_operations), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (servicesEnabled) "الإرسال التلقائي نشط" else "وضع الصيانة مفعّل",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (servicesEnabled) ext.success else ext.danger
                    )
                }
            },
            actions = {
                IconButton(
                    onClick = { refreshKey++ },
                    modifier = Modifier.testTag("operations_refresh_button")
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
                horizontal = AlKamelSpacing.screenHorizontal,
                vertical = AlKamelSpacing.sm
            ),
            verticalArrangement = Arrangement.spacedBy(AlKamelSpacing.sm)
        ) {
            // Maintenance / Service Control Banner
            item {
                AlKamelCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "محرك الإرسال التلقائي",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (servicesEnabled) "يعالج الحوالات الواردة بالتسلسل فور وصولها."
                                else "موقوف للصيانة — الحوالات الجديدة تُحفظ في الطابور بأمان.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                    horizontalArrangement = Arrangement.spacedBy(ye.alkamel.cardsender.ui.theme.AlkamelDimens.GridSpacing)
                ) {
                    ye.alkamel.cardsender.ui.components.BentoQuickShortcutTile(
                        title = "حوالات الطابور",
                        value = ArabicTextFormat.number(queue.size),
                        subtitle = "مراجعة: ${ArabicTextFormat.number(queue.count { it.state == "REVIEW" })}",
                        icon = AlKamelIcons.Queue,
                        accentColor = if (hasReview) ye.alkamel.cardsender.ui.theme.AlkamelColors.BrandRed else ye.alkamel.cardsender.ui.theme.AlkamelColors.BrandOrangeBright,
                        modifier = Modifier.weight(1f)
                    )
                    ye.alkamel.cardsender.ui.components.BentoQuickShortcutTile(
                        title = "سجل 48 ساعة",
                        value = ArabicTextFormat.number(allOps.size),
                        subtitle = "عملية مسجلة",
                        icon = AlKamelIcons.Trend,
                        accentColor = ye.alkamel.cardsender.ui.theme.AlkamelColors.BrandBlueBright,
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
                        accentColor = ye.alkamel.cardsender.ui.theme.AlkamelColors.BrandOrangeBright,
                        onClick = { onNavigateSubRoute(AppRoute.SmsReview) },
                        modifier = Modifier.weight(1f),
                        tag = "ops_open_review_btn"
                    )
                    FeatureActionCard(
                        title = "أرشيف SMS",
                        subtitle = "سجل القراءة",
                        icon = AlKamelIcons.SmsArchive,
                        accentColor = ye.alkamel.cardsender.ui.theme.AlkamelColors.BrandBlueBright,
                        onClick = { context.startActivity(Intent(context, SmsArchiveActivity::class.java)) },
                        modifier = Modifier.weight(1f),
                        tag = "ops_open_archive_btn"
                    )
                }
            }

            // Pending Queue Items (if any)
            if (queue.isNotEmpty()) {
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
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${ArabicTextFormat.ltr(item.time)} • ${ArabicTextFormat.simLabel(item.sim)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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

            // 48-Hour Operations Log
            item {
                SectionHeader(title = "سجل العمليات (آخر 48 ساعة)")
                AlKamelSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "ابحث برقم الهاتف أو الكرت أو سبب الخطأ…",
                    tag = "ops_search_bar"
                )
            }

            item {
                AlKamelChoiceChipsRow(
                    items = listOf(
                        "ALL" to "الكل",
                        "SENT" to "مُرسلة",
                        "REVIEW" to "مراجعة/فشل",
                        "PENDING" to "قيد التنفيذ"
                    ),
                    selected = statusFilter,
                    onSelect = { statusFilter = it }
                )
            }

            if (filteredOps.isEmpty()) {
                item {
                    AlKamelEmptyState(
                        icon = AlKamelIcons.SmsTemplate,
                        title = "لا توجد عمليات مطابقة",
                        description = "كل الحوالات الواردة من Jawali و Jaib تُسجّل هنا تلقائياً مع حالة الإرسال."
                    )
                }
            } else {
                items(filteredOps, key = { it.id }) { op ->
                    val (label, tone, accent) = when (op.status.uppercase()) {
                        "SENT", "SUCCESS" -> Triple("تم الإرسال", BadgeTone.SUCCESS, ext.success)
                        "REVIEW" -> Triple("مراجعة", BadgeTone.DANGER, ext.danger)
                        "FAILED" -> Triple("فشل", BadgeTone.DANGER, ext.danger)
                        else -> Triple("قيد الإرسال", BadgeTone.WARNING, ext.warning)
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

            item { Spacer(modifier = Modifier.height(AlKamelSpacing.lg)) }
        }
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

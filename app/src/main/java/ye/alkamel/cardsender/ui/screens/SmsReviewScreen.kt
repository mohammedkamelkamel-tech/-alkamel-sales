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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ye.alkamel.cardsender.CardQueueProcessor
import ye.alkamel.cardsender.OperationLog
import ye.alkamel.cardsender.PendingQueue
import ye.alkamel.cardsender.PendingSale
import ye.alkamel.cardsender.SmsArchiveActivity
import ye.alkamel.cardsender.ui.components.AlKamelBadge
import ye.alkamel.cardsender.ui.components.AlKamelCard
import ye.alkamel.cardsender.ui.components.AlKamelConfirmDialog
import ye.alkamel.cardsender.ui.components.AlKamelEmptyState
import ye.alkamel.cardsender.ui.components.AlKamelListItem
import ye.alkamel.cardsender.ui.components.AlKamelOutlinedButton
import ye.alkamel.cardsender.ui.components.AlKamelSearchBar
import ye.alkamel.cardsender.ui.components.AlKamelSecondaryButton
import ye.alkamel.cardsender.ui.components.AlKamelTopBar
import ye.alkamel.cardsender.ui.components.BadgeTone
import ye.alkamel.cardsender.ui.components.FeatureActionCard
import ye.alkamel.cardsender.ui.components.SectionHeader
import ye.alkamel.cardsender.ui.theme.AlKamelIcons
import ye.alkamel.cardsender.ui.theme.AlKamelSpacing
import ye.alkamel.cardsender.ui.theme.AlKamelTheme
import ye.alkamel.cardsender.ui.theme.ArabicTextFormat

@Composable
fun SmsReviewScreen(
    onBack: () -> Unit,
    onDataChanged: () -> Unit = {}
) {
    val context = LocalContext.current
    val ext = AlKamelTheme.colors
    var refreshKey by remember { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var pendingRetry by remember { mutableStateOf<PendingSale?>(null) }
    var pendingRemove by remember { mutableStateOf<PendingSale?>(null) }

    val q = query.trim()
    val reviewQueue = remember(refreshKey, q) {
        PendingQueue.pending(context)
            .filter { it.state == "REVIEW" || it.state == "PROCESSING" }
            .filter {
                q.isEmpty() || it.phone.contains(q) || it.error.contains(q, true) || it.amount.toString().contains(q)
            }
    }
    val reviewLogs = remember(refreshKey, q) {
        OperationLog.recent(context, 150)
            .filter { it.status.equals("REVIEW", true) || it.status.equals("FAILED", true) }
            .filter {
                q.isEmpty() || it.phone.contains(q) || it.error.contains(q, true) || it.amount.toString().contains(q)
            }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AlKamelTopBar(
            title = "مراجعة الحوالات والرسائل",
            subtitle = "فحص الحالات الموقوفة للحماية قبل إعادة الإرسال",
            onBack = onBack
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
            item {
                FeatureActionCard(
                    title = "فتح أرشيف SMS للتحقق قبل إعادة الإرسال",
                    subtitle = "تحقق من عدم وصول الكرت للعميل سابقاً قبل إعادة المحاولة",
                    icon = AlKamelIcons.SmsArchive,
                    accentColor = ext.info,
                    onClick = { context.startActivity(Intent(context, SmsArchiveActivity::class.java)) },
                    tag = "review_open_archive"
                )
            }

            item {
                AlKamelSearchBar(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = "ابحث بالرقم أو المبلغ أو نص السبب…",
                    tag = "review_search_bar"
                )
            }

            if (reviewQueue.isNotEmpty()) {
                item { SectionHeader(title = "حوالات موقوفة في الطابور (${ArabicTextFormat.number(reviewQueue.size)})") }
                items(reviewQueue, key = { it.id }) { item ->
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
                            AlKamelBadge(
                                label = if (item.state == "REVIEW") "مراجعة" else "قيد التنفيذ",
                                tone = if (item.state == "REVIEW") BadgeTone.DANGER else BadgeTone.INFO
                            )
                        }
                        if (item.error.isNotBlank()) {
                            Spacer(modifier = Modifier.height(AlKamelSpacing.xs))
                            Text(item.error, style = MaterialTheme.typography.bodySmall, color = ext.danger)
                        }
                        Spacer(modifier = Modifier.height(AlKamelSpacing.sm))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.xs)
                        ) {
                            AlKamelSecondaryButton(
                                text = "إعادة المحاولة",
                                icon = AlKamelIcons.Refresh,
                                modifier = Modifier.weight(1f),
                                onClick = { pendingRetry = item }
                            )
                            AlKamelOutlinedButton(
                                text = "إزالة",
                                icon = AlKamelIcons.Delete,
                                onClick = { pendingRemove = item }
                            )
                        }
                    }
                }
            }

            item { SectionHeader(title = "سجل رسائل المراجعة والأخطاء (${ArabicTextFormat.number(reviewLogs.size)})") }

            if (reviewLogs.isEmpty() && reviewQueue.isEmpty()) {
                item {
                    AlKamelEmptyState(
                        icon = AlKamelIcons.Success,
                        title = "لا توجد رسائل تحتاج مراجعة",
                        description = "تظهر هنا أي رسالة محفظة غير واضحة أو عملية متوقفة للحماية."
                    )
                }
            } else {
                items(reviewLogs, key = { it.id }) { op ->
                    AlKamelListItem(
                        title = "${if (op.amount > 0) ArabicTextFormat.riyal(op.amount) else "مبلغ غير محدد"} • ${ArabicTextFormat.ltr(op.phone)}",
                        subtitle = op.error.ifBlank { "عملية محالة للمراجعة" },
                        meta = "${ArabicTextFormat.ltr(op.time)} • ${ArabicTextFormat.simLabel(op.sim)}",
                        leadingIcon = AlKamelIcons.Warning,
                        accentColor = ext.danger,
                        trailingBadgeLabel = op.status,
                        trailingBadgeTone = BadgeTone.DANGER
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(AlKamelSpacing.lg)) }
        }
    }

    pendingRetry?.let { item ->
        AlKamelConfirmDialog(
            title = "تأكيد إعادة المحاولة",
            message = "هل تحققت من أرشيف SMS أن العميل ${ArabicTextFormat.ltr(item.phone)} لم يستلم الكرت سابقاً؟",
            confirmLabel = "إعادة الإرسال",
            onConfirm = {
                val ok = PendingQueue.retryAfterReview(context, item.id)
                if (ok) CardQueueProcessor.process(context)
                pendingRetry = null
                refreshKey++
                onDataChanged()
                Toast.makeText(context, if (ok) "أُعيدت الحوالة للمعالجة" else "تعذر إعادة المحاولة", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { pendingRetry = null }
        )
    }

    pendingRemove?.let { item ->
        AlKamelConfirmDialog(
            title = "إزالة الحوالة الموقوفة",
            message = "هل تريد حذف هذه الحوالة نهائياً من طابور المراجعة؟",
            confirmLabel = "إزالة",
            isDestructive = true,
            onConfirm = {
                PendingQueue.remove(context, item.id)
                pendingRemove = null
                refreshKey++
                onDataChanged()
                Toast.makeText(context, "تمت إزالة الحوالة", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { pendingRemove = null }
        )
    }
}

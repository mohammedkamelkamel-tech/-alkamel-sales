package ye.alkamel.cardsender.ui.screens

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ye.alkamel.cardsender.CardStore
import ye.alkamel.cardsender.RewardGiftSender
import ye.alkamel.cardsender.RewardManager
import ye.alkamel.cardsender.ui.components.AlKamelBottomSheet
import ye.alkamel.cardsender.ui.components.AlKamelCard
import ye.alkamel.cardsender.ui.components.AlKamelConfirmDialog
import ye.alkamel.cardsender.ui.components.AlKamelEmptyState
import ye.alkamel.cardsender.ui.components.AlKamelIconActionButton
import ye.alkamel.cardsender.ui.components.AlKamelListItem
import ye.alkamel.cardsender.ui.components.AlKamelPrimaryButton
import ye.alkamel.cardsender.ui.components.AlKamelSecondaryButton
import ye.alkamel.cardsender.ui.components.AlKamelTextField
import ye.alkamel.cardsender.ui.components.AlKamelTopBar
import ye.alkamel.cardsender.ui.components.BadgeTone
import ye.alkamel.cardsender.ui.components.KpiStatCard
import ye.alkamel.cardsender.ui.components.SectionHeader
import ye.alkamel.cardsender.ui.theme.AlKamelIcons
import ye.alkamel.cardsender.ui.theme.AlKamelSpacing
import ye.alkamel.cardsender.ui.theme.AlKamelTheme
import ye.alkamel.cardsender.ui.theme.ArabicTextFormat

@Composable
fun CollectAndWinScreen(
    onBack: () -> Unit,
    onDataChanged: () -> Unit = {}
) {
    val context = LocalContext.current
    val ext = AlKamelTheme.colors
    var refreshKey by remember { mutableIntStateOf(0) }
    var showAddRuleSheet by remember { mutableStateOf(false) }
    var pendingDeleteRule by remember { mutableStateOf<RewardManager.Rule?>(null) }
    var showClearHistoryConfirm by remember { mutableStateOf(false) }

    var purchaseAmountText by remember { mutableStateOf("") }
    var requiredCountText by remember { mutableStateOf("") }
    var giftAmountText by remember { mutableStateOf("") }

    val enabled = remember(refreshKey) { RewardManager.isEnabled(context) }
    val rules = remember(refreshKey) { RewardManager.rules(context) }
    val history = remember(refreshKey) { RewardManager.history(context) }
    val pendingGifts = remember(refreshKey) { RewardManager.pending(context) }
    val categoriesHint = remember {
        CardStore.categories(context, 1).joinToString("، ") { "$it" }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AlKamelTopBar(
            title = "برنامج اجمع واربح",
            subtitle = "مكافآت تلقائية للعملاء المتكررين",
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
                AlKamelCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("تفعيل برنامج المكافآت", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (enabled) "يتم إرسال كرت الهدية تلقائياً عند بلوغ عدد المشتريات المطلوب."
                                else "البرنامج متوقف حالياً ولن تُرسل هدايا تلقائية.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = { checked ->
                                RewardManager.setEnabled(context, checked)
                                refreshKey++
                                onDataChanged()
                            },
                            modifier = Modifier.testTag("rewards_toggle_switch")
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.sm)
                ) {
                    KpiStatCard(
                        title = "القواعد النشطة",
                        value = ArabicTextFormat.number(rules.size),
                        subtitle = "قيد الإرسال: ${ArabicTextFormat.number(pendingGifts.size)}",
                        icon = AlKamelIcons.Rewards,
                        accentColor = ext.gold,
                        modifier = Modifier.weight(1f)
                    )
                    KpiStatCard(
                        title = "الهدايا المرسلة",
                        value = ArabicTextFormat.number(history.size),
                        subtitle = "مكافآت مكتملة",
                        icon = AlKamelIcons.Success,
                        accentColor = ext.success,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(AlKamelSpacing.xs)) {
                    AlKamelPrimaryButton(
                        text = "إضافة قاعدة مكافأة جديدة",
                        icon = AlKamelIcons.AddCard,
                        modifier = Modifier.fillMaxWidth(),
                        tag = "rewards_add_rule_btn",
                        onClick = { showAddRuleSheet = true }
                    )
                    AlKamelSecondaryButton(
                        text = "فحص وإرسال الهدايا المستحقة الآن",
                        icon = AlKamelIcons.Refresh,
                        enabled = enabled && rules.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth(),
                        tag = "rewards_process_eligible_btn",
                        onClick = {
                            val gifts = RewardManager.processEligible(context)
                            var sent = 0
                            gifts.forEach { gift ->
                                if (RewardGiftSender.send(context, gift)) sent++
                            }
                            refreshKey++
                            onDataChanged()
                            val msg = if (gifts.isEmpty()) {
                                "لا توجد هدايا مستحقة جاهزة للإرسال حالياً"
                            } else {
                                "تم إرسال $sent من أصل ${gifts.size} هدية مستحقة"
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    )
                }
            }

            item { SectionHeader(title = "قواعد المكافآت (${ArabicTextFormat.number(rules.size)})") }

            if (rules.isEmpty()) {
                item {
                    AlKamelEmptyState(
                        icon = AlKamelIcons.Rewards,
                        title = "لا توجد قواعد مكافآت بعد",
                        description = "مثال: عند شراء 10 كروت من فئة 250 ريال يحصل العميل على كرت مجاني بقيمة 100 ريال."
                    )
                }
            } else {
                items(rules, key = { it.id }) { rule ->
                    AlKamelCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "شراء ${ArabicTextFormat.number(rule.requiredCount)}× فئة ${ArabicTextFormat.riyal(rule.purchaseAmount)}",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "المكافأة: كرت هدية بقيمة ${ArabicTextFormat.riyal(rule.giftAmount)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.gold
                                )
                            }
                            AlKamelIconActionButton(
                                icon = AlKamelIcons.Delete,
                                contentDescription = "حذف القاعدة",
                                tint = ext.danger,
                                containerColor = ext.dangerContainer,
                                onClick = { pendingDeleteRule = rule }
                            )
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = "سجل الهدايا المرسلة (${ArabicTextFormat.number(history.size)})",
                    actionLabel = if (history.isNotEmpty()) "مسح السجل" else null,
                    onAction = { showClearHistoryConfirm = true }
                )
            }

            if (history.isEmpty()) {
                item {
                    AlKamelEmptyState(
                        icon = AlKamelIcons.Card,
                        title = "لا توجد هدايا مرسلة بعد",
                        description = "سيظهر هنا كل كرت مكافأة يتم تسليمه للعملاء مع الوقت ورقم الكرت."
                    )
                }
            } else {
                items(history.take(80)) { item ->
                    AlKamelListItem(
                        title = "${ArabicTextFormat.riyal(item.giftAmount)} • ${ArabicTextFormat.ltr(item.phone)}",
                        subtitle = "كرت الهدية: ${ArabicTextFormat.ltr(item.card)} (مقابل فئة ${ArabicTextFormat.riyal(item.purchaseAmount)})",
                        meta = "${ArabicTextFormat.ltr(item.time)} • ${ArabicTextFormat.simLabel(item.sim)}",
                        leadingIcon = AlKamelIcons.Rewards,
                        accentColor = ext.gold,
                        trailingBadgeLabel = "مُرسلة",
                        trailingBadgeTone = BadgeTone.GOLD
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(AlKamelSpacing.lg)) }
        }
    }

    if (showAddRuleSheet) {
        AlKamelBottomSheet(
            title = "إضافة قاعدة مكافأة",
            subtitle = "الفئات المتاحة حالياً: $categoriesHint",
            onDismiss = { showAddRuleSheet = false }
        ) {
            AlKamelTextField(
                value = purchaseAmountText,
                onValueChange = { purchaseAmountText = it.filter(Char::isDigit) },
                label = "فئة الشراء (بالريال)",
                placeholder = "مثال: 250",
                forceLtrContent = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                tag = "reward_purchase_amount"
            )
            AlKamelTextField(
                value = requiredCountText,
                onValueChange = { requiredCountText = it.filter(Char::isDigit) },
                label = "عدد الكروت المطلوب شراؤها",
                placeholder = "مثال: 10",
                forceLtrContent = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                tag = "reward_required_count"
            )
            AlKamelTextField(
                value = giftAmountText,
                onValueChange = { giftAmountText = it.filter(Char::isDigit) },
                label = "فئة كرت الهدية (بالريال)",
                placeholder = "مثال: 100",
                forceLtrContent = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                tag = "reward_gift_amount"
            )
            AlKamelPrimaryButton(
                text = "حفظ القاعدة",
                icon = AlKamelIcons.Success,
                modifier = Modifier.fillMaxWidth(),
                tag = "reward_save_rule_btn",
                onClick = {
                    val p = purchaseAmountText.toIntOrNull() ?: 0
                    val c = requiredCountText.toIntOrNull() ?: 0
                    val g = giftAmountText.toIntOrNull() ?: 0
                    if (p <= 0 || c <= 0 || g <= 0) {
                        Toast.makeText(context, "أدخل قيماً صحيحة أكبر من صفر", Toast.LENGTH_SHORT).show()
                    } else {
                        val saved = RewardManager.saveRule(context, p, c, g)
                        if (saved) {
                            purchaseAmountText = ""
                            requiredCountText = ""
                            giftAmountText = ""
                            showAddRuleSheet = false
                            refreshKey++
                            onDataChanged()
                            Toast.makeText(context, "تم حفظ قاعدة المكافأة بنجاح", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "تعذر حفظ القاعدة", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            )
        }
    }

    pendingDeleteRule?.let { rule ->
        AlKamelConfirmDialog(
            title = "حذف قاعدة المكافأة",
            message = "هل تريد حذف قاعدة فئة ${ArabicTextFormat.riyal(rule.purchaseAmount)} (${rule.requiredCount} كروت ← هدية ${ArabicTextFormat.riyal(rule.giftAmount)})؟",
            confirmLabel = "حذف القاعدة",
            isDestructive = true,
            onConfirm = {
                RewardManager.deleteRule(context, rule.id)
                pendingDeleteRule = null
                refreshKey++
                onDataChanged()
                Toast.makeText(context, "تم حذف القاعدة", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { pendingDeleteRule = null }
        )
    }

    if (showClearHistoryConfirm) {
        AlKamelConfirmDialog(
            title = "مسح سجل الهدايا",
            message = "سيتم حذف جميع سجلات الهدايا المرسلة السابقة مع الإبقاء على قواعد البرنامج.",
            confirmLabel = "مسح السجل",
            isDestructive = true,
            onConfirm = {
                val phones = history.map { it.phone }.toSet()
                val removed = RewardManager.deleteHistoryPhones(context, phones)
                showClearHistoryConfirm = false
                refreshKey++
                Toast.makeText(context, "تم مسح $removed سجل", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showClearHistoryConfirm = false }
        )
    }
}

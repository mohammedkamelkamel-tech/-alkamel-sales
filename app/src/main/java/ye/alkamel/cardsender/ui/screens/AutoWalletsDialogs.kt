package ye.alkamel.cardsender.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ye.alkamel.cardsender.AutoWallet
import ye.alkamel.cardsender.WalletMessageParser
import ye.alkamel.cardsender.WalletSubscriber
import ye.alkamel.cardsender.ui.components.AlKamelBadge
import ye.alkamel.cardsender.ui.components.AlKamelBottomSheet
import ye.alkamel.cardsender.ui.components.AlKamelPrimaryButton
import ye.alkamel.cardsender.ui.components.AlKamelTextField
import ye.alkamel.cardsender.ui.components.BadgeTone
import ye.alkamel.cardsender.ui.theme.AlKamelIcons
import ye.alkamel.cardsender.ui.theme.AlKamelRadius
import ye.alkamel.cardsender.ui.theme.AlKamelSizes
import ye.alkamel.cardsender.ui.theme.AlKamelSpacing
import ye.alkamel.cardsender.ui.theme.AlKamelTheme
import ye.alkamel.cardsender.ui.theme.ArabicTextFormat

@Composable
fun WalletEditorSheet(
    editingWallet: AutoWallet?,
    onDismiss: () -> Unit,
    onSave: (name: String, sender: String, sampleMessage: String, enabled: Boolean) -> Unit
) {
    val ext = AlKamelTheme.colors
    var name by remember(editingWallet) { mutableStateOf(editingWallet?.name.orEmpty()) }
    var sender by remember(editingWallet) { mutableStateOf(editingWallet?.senderAddress.orEmpty()) }
    var sampleMessage by remember(editingWallet) { mutableStateOf(editingWallet?.sampleMessage.orEmpty()) }
    var enabled by remember(editingWallet) { mutableStateOf(editingWallet?.enabled ?: true) }

    val analysis = remember(sampleMessage) {
        if (sampleMessage.isBlank()) null else WalletMessageParser.analyzeTemplate(sampleMessage)
    }

    AlKamelBottomSheet(
        title = if (editingWallet == null) "إضافة محفظة جديدة" else "تعديل المحفظة",
        subtitle = "أدخل بيانات المحفظة وألصق نموذج رسالة الحوالة الواردة للتعرف التلقائي على المبلغ والاسم والرصيد.",
        onDismiss = onDismiss
    ) {
        AlKamelTextField(
            value = name,
            onValueChange = { name = it },
            label = "اسم المحفظة",
            placeholder = "مثال: محفظة الكريمي أو فلوسك",
            leadingIcon = AlKamelIcons.Loans,
            tag = "auto_wallet_name_input"
        )

        AlKamelTextField(
            value = sender,
            onValueChange = { sender = it },
            label = "رقم أو معرّف المرسل (Sender)",
            placeholder = "مثال: Kuraimi أو 1212 أو 770000000",
            leadingIcon = AlKamelIcons.SmsTemplate,
            forceLtrContent = true,
            tag = "auto_wallet_sender_input"
        )

        AlKamelTextField(
            value = sampleMessage,
            onValueChange = { sampleMessage = it },
            label = "صيغة رسالة الحوالة الواردة",
            placeholder = "استلمت 100.00\nمن محمد كامل\nرصيدك1,191.64 ر.ي",
            supportingText = "ألصق رسالة حوالة حقيقية كما تصل من المحفظة؛ سيتعرّف التطبيق تلقائياً على بنية الرسالة.",
            singleLine = false,
            minLines = 4,
            maxLines = 8,
            tag = "auto_wallet_sample_input"
        )

        // Live structural detection preview
        if (analysis != null) {
            val isOk = analysis.isValid
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AlKamelRadius.md),
                color = if (isOk) ext.successContainer else ext.dangerContainer,
                border = BorderStroke(1.dp, if (isOk) ext.successStroke else ext.dangerStroke)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AlKamelSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isOk) AlKamelIcons.Success else AlKamelIcons.Error,
                            contentDescription = null,
                            tint = if (isOk) ext.success else ext.danger,
                            modifier = Modifier.size(AlKamelSizes.iconSmall)
                        )
                        Text(
                            text = if (isOk) "تم تحليل صيغة المحفظة بنجاح" else "تعذر تحليل الصيغة",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isOk) ext.success else ext.danger
                        )
                    }
                    if (isOk) {
                        val cat = analysis.sampleAmount?.let { WalletMessageParser.toExactCardCategory(it) }
                        Text(
                            text = "• مبلغ الحوالة: ${ArabicTextFormat.ltr(analysis.sampleAmountText)}" +
                                (if (cat != null) " (فئة $cat ريال)" else ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "• اسم المحوّل: ${analysis.sampleSenderName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!analysis.sampleRemainingBalance.isNullOrBlank()) {
                            Text(
                                text = "• الرصيد المتبقي: ${ArabicTextFormat.ltr(analysis.sampleRemainingBalance)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    } else {
                        Text(
                            text = analysis.errorReason,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        if (editingWallet != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("تفعيل التحويل التلقائي للمحفظة", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = if (enabled) "المحفظة تستقبل الرسائل وترسل الكروت تلقائياً"
                        else "المحفظة معطّلة مؤقتاً ولن تعالج أي رسائل",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }
        }

        Spacer(modifier = Modifier.height(AlKamelSpacing.xxs))

        AlKamelPrimaryButton(
            text = if (editingWallet == null) "حفظ المحفظة وإنشاء التبويب" else "حفظ التعديلات",
            icon = AlKamelIcons.Success,
            enabled = name.isNotBlank() && sender.isNotBlank() && (analysis?.isValid == true),
            modifier = Modifier.fillMaxWidth(),
            tag = "auto_wallet_save_btn",
            onClick = { onSave(name, sender, sampleMessage, enabled) }
        )
    }
}

@Composable
fun SubscriberEditorSheet(
    wallet: AutoWallet,
    editingSubscriber: WalletSubscriber?,
    onDismiss: () -> Unit,
    onSave: (pastedMessage: String, phone: String) -> Unit
) {
    val ext = AlKamelTheme.colors
    var pastedMessage by remember(editingSubscriber) {
        mutableStateOf(editingSubscriber?.sourceMessage.orEmpty())
    }
    var phone by remember(editingSubscriber) {
        mutableStateOf(editingSubscriber?.phone.orEmpty())
    }

    val extracted = remember(pastedMessage, wallet.sampleMessage) {
        if (pastedMessage.isBlank()) null
        else WalletMessageParser.extractSubscriberFromMessage(wallet.sampleMessage, pastedMessage)
    }

    AlKamelBottomSheet(
        title = if (editingSubscriber == null) "إضافة مشترك جديد" else "تعديل بيانات المشترك",
        subtitle = "محفظة: ${wallet.name} • ألصق رسالة الحوالة كاملة ليتم استخراج اسم المشترك تلقائياً دون كتابة يدوية.",
        onDismiss = onDismiss
    ) {
        AlKamelTextField(
            value = pastedMessage,
            onValueChange = { pastedMessage = it },
            label = "صيغة رسالة المشترك (ألصق الرسالة كاملة)",
            placeholder = wallet.sampleMessage.ifBlank { "استلمت 100.00\nمن محمد كامل\nرصيدك1,191.64 ر.ي" },
            singleLine = false,
            minLines = 4,
            maxLines = 8,
            tag = "subscriber_message_input"
        )

        // Read-only automatic name extraction preview (no manual name entry!)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(AlKamelRadius.md),
            color = when {
                pastedMessage.isBlank() -> MaterialTheme.colorScheme.surfaceVariant
                extracted != null -> ext.successContainer
                else -> ext.dangerContainer
            },
            border = BorderStroke(
                1.dp,
                when {
                    pastedMessage.isBlank() -> ext.cardBorder
                    extracted != null -> ext.successStroke
                    else -> ext.dangerStroke
                }
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AlKamelSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "اسم المشترك المستخرج تلقائياً",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (extracted != null) {
                        AlKamelBadge(label = "تم الاستخراج", tone = BadgeTone.SUCCESS, showDot = false)
                    }
                }
                when {
                    pastedMessage.isBlank() -> {
                        Text(
                            text = "بانتظار لصق رسالة الحوالة لاستخراج الاسم تلقائياً…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    extracted != null -> {
                        Text(
                            text = extracted.senderName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = ext.success
                        )
                    }
                    else -> {
                        Text(
                            text = "تعذر استخراج اسم المشترك من هذا النص. تأكد من لصق رسالة حوالة مطابقة لصيغة المحفظة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.danger
                        )
                    }
                }
            }
        }

        AlKamelTextField(
            value = phone,
            onValueChange = { phone = it },
            label = "رقم جوال المشترك (لإرسال رقم الكرت)",
            placeholder = "مثال: 771234567",
            leadingIcon = AlKamelIcons.SmsTemplate,
            forceLtrContent = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            tag = "subscriber_phone_input"
        )

        Spacer(modifier = Modifier.height(AlKamelSpacing.xxs))

        AlKamelPrimaryButton(
            text = "حفظ المشترك",
            icon = AlKamelIcons.Success,
            enabled = extracted != null && WalletMessageParser.normalizePhone(phone).length >= 7,
            modifier = Modifier.fillMaxWidth(),
            tag = "subscriber_save_btn",
            onClick = { onSave(pastedMessage, phone) }
        )
    }
}

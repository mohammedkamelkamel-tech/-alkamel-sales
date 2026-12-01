package ye.alkamel.cardsender

import android.content.Context
import ye.alkamel.cardsender.ui.theme.ArabicTextFormat

enum class NotificationCategory(val labelAr: String) {
    SEND_ERRORS("أخطاء الإرسال"),
    UNRECOGNIZED_TRANSFERS("حوالات غير مفهومة"),
    LOANS("السلف"),
    REWARDS("المكافآت"),
    LOW_STOCK("المخزون")
}

enum class NotificationTarget {
    LOANS,
    REWARDS,
    SMS_REVIEW,
    AUTO_WALLETS,
    STOCK_ALERTS,
    OPERATIONS
}

data class AppNotificationItem(
    val id: String,
    val category: NotificationCategory,
    val title: String,
    val body: String,
    val time: String,
    val isRead: Boolean,
    val isUrgent: Boolean,
    val target: NotificationTarget,
    val badgeLabel: String
)

/**
 * Unified real-data notification aggregator for «الكامل مبيعات».
 * Collects live alerts & events across Loans, Rewards, Unrecognized Transfers,
 * Unsent/Failed Cards, Auto-Wallet errors, and Low Stock thresholds, with
 * persistent read/unread tracking so the header bell badge stays accurate.
 */
object AppNotificationCenter {
    private const val PREFS_NAME = "alkamel_notifications_center"
    private const val KEY_READ_IDS = "read_notification_ids"
    private const val MAX_STORED_READ_IDS = 500

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun readIds(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_READ_IDS, emptySet())?.toSet() ?: emptySet()

    fun markRead(context: Context, id: String) {
        if (id.isBlank()) return
        val current = readIds(context).toMutableSet()
        if (current.add(id)) {
            saveReadIds(context, current)
        }
    }

    fun markAllRead(context: Context, ids: Collection<String>) {
        if (ids.isEmpty()) return
        val current = readIds(context).toMutableSet()
        current.addAll(ids.filter { it.isNotBlank() })
        saveReadIds(context, current)
    }

    fun clearReadState(context: Context) {
        prefs(context).edit().remove(KEY_READ_IDS).commit()
    }

    private fun saveReadIds(context: Context, ids: Set<String>) {
        val trimmed = if (ids.size > MAX_STORED_READ_IDS) {
            ids.toList().takeLast(MAX_STORED_READ_IDS).toSet()
        } else {
            ids
        }
        prefs(context).edit().putStringSet(KEY_READ_IDS, trimmed).commit()
    }

    fun unreadCount(context: Context): Int = loadAll(context).count { !it.isRead }

    fun loadAll(context: Context): List<AppNotificationItem> {
        val readSet = readIds(context)
        val items = mutableListOf<AppNotificationItem>()

        // 1) Unsent / Failed Cards from PendingQueue
        runCatching {
            PendingQueue.pending(context).forEach { sale ->
                val needsAttention = sale.state == "REVIEW" ||
                    sale.state == "RETRYABLE" ||
                    sale.error.isNotBlank()
                if (needsAttention) {
                    val id = "pq_${sale.id}_${sale.state}"
                    val badge = when (sale.state) {
                        "REVIEW" -> "لم يُرسل"
                        "RETRYABLE" -> "إعادة محاولة"
                        else -> "قيد الانتظار"
                    }
                    val reason = sale.error.ifBlank { "يتطلب مراجعة قبل إعادة الإرسال" }
                    items.add(
                        AppNotificationItem(
                            id = id,
                            category = NotificationCategory.SEND_ERRORS,
                            title = "كرت لم يُرسل • ${ArabicTextFormat.riyal(sale.amount)}",
                            body = "${ArabicTextFormat.ltr(sale.phone)} • ${ArabicTextFormat.simLabel(sale.sim)} • $reason",
                            time = sale.time,
                            isRead = id in readSet,
                            isUrgent = true,
                            target = NotificationTarget.SMS_REVIEW,
                            badgeLabel = badge
                        )
                    )
                }
            }
        }

        // 2) OperationLog: FAILED sends + REVIEW (unrecognized transfers/messages)
        runCatching {
            OperationLog.recent(context, limit = 100).forEach { op ->
                when {
                    op.status.equals("FAILED", ignoreCase = true) -> {
                        val id = "op_${op.id}_FAILED"
                        val reason = op.error.ifBlank { "فشل إرسال الرسالة أو الكرت" }
                        items.add(
                            AppNotificationItem(
                                id = id,
                                category = NotificationCategory.SEND_ERRORS,
                                title = "فشل إرسال كرت ${ArabicTextFormat.riyal(op.amount)}",
                                body = "${ArabicTextFormat.ltr(op.phone)} • ${ArabicTextFormat.simLabel(op.sim)} • $reason",
                                time = op.time,
                                isRead = id in readSet,
                                isUrgent = true,
                                target = NotificationTarget.SMS_REVIEW,
                                badgeLabel = "خطأ إرسال"
                            )
                        )
                    }
                    op.status.equals("REVIEW", ignoreCase = true) -> {
                        val id = "op_${op.id}_REVIEW"
                        val title = if (op.amount > 0) {
                            "حوالة/رسالة للمراجعة • ${ArabicTextFormat.riyal(op.amount)}"
                        } else {
                            "رسالة أو حوالة غير مفهومة"
                        }
                        val phonePart = if (op.phone.isNotBlank()) "${ArabicTextFormat.ltr(op.phone)} • " else ""
                        val detail = op.error.ifBlank { "تعذر مطابقة الرسالة تلقائياً" }
                        items.add(
                            AppNotificationItem(
                                id = id,
                                category = NotificationCategory.UNRECOGNIZED_TRANSFERS,
                                title = title,
                                body = "$phonePart${ArabicTextFormat.simLabel(op.sim)} • $detail",
                                time = op.time,
                                isRead = id in readSet,
                                isUrgent = true,
                                target = NotificationTarget.SMS_REVIEW,
                                badgeLabel = "غير مفهومة"
                            )
                        )
                    }
                }
            }
        }

        // 3) Auto-Wallet operations: FAILED / UNCONFIRMED / NO_CARD_FOUND
        runCatching {
            AutoWalletDb(context).use { db ->
                db.getOperations(limit = 100).forEach { wop ->
                    when (wop.status) {
                        WalletOperationStatus.FAILED -> {
                            val id = "wop_${wop.operationUid}_FAILED"
                            val reason = wop.failureReason.ifBlank { "تعذر تنفيذ إرسال الكرت تلقائياً" }
                            val who = wop.subscriberName.ifBlank { ArabicTextFormat.ltr(wop.subscriberPhone) }
                            items.add(
                                AppNotificationItem(
                                    id = id,
                                    category = NotificationCategory.SEND_ERRORS,
                                    title = "خطأ إرسال محفظة ${wop.walletName}",
                                    body = "$who • $reason",
                                    time = wop.formattedTime(),
                                    isRead = id in readSet,
                                    isUrgent = true,
                                    target = NotificationTarget.AUTO_WALLETS,
                                    badgeLabel = "فشل إرسال"
                                )
                            )
                        }
                        WalletOperationStatus.UNCONFIRMED,
                        WalletOperationStatus.NO_CARD_FOUND -> {
                            val id = "wop_${wop.operationUid}_${wop.status.name}"
                            val isNoCard = wop.status == WalletOperationStatus.NO_CARD_FOUND
                            val title = if (isNoCard) {
                                "حوالة بدون كرت مطابق (${wop.walletName})"
                            } else {
                                "حوالة محفظة غير مؤكدة (${wop.walletName})"
                            }
                            val who = wop.subscriberName.ifBlank { ArabicTextFormat.ltr(wop.subscriberPhone) }
                            val reason = wop.failureReason.ifBlank { wop.status.labelAr }
                            items.add(
                                AppNotificationItem(
                                    id = id,
                                    category = NotificationCategory.UNRECOGNIZED_TRANSFERS,
                                    title = title,
                                    body = "$who • $reason",
                                    time = wop.formattedTime(),
                                    isRead = id in readSet,
                                    isUrgent = true,
                                    target = NotificationTarget.AUTO_WALLETS,
                                    badgeLabel = if (isNoCard) "بدون كرت" else "غير مؤكدة"
                                )
                            )
                        }
                        else -> Unit
                    }
                }
            }
        }

        // 4) Loans (Active, Settling, Failed, and recent Paid)
        runCatching {
            val allLoans = LoanManager.records(context)
            var paidShown = 0
            allLoans.take(40).forEach { loan ->
                val loanKind = if (loan.isManual) "سلفة يدوية" else "سلفة تلقائية"
                when (loan.status) {
                    "ACTIVE", "SETTLING" -> {
                        val isSettling = loan.status == "SETTLING"
                        val hasPartial = loan.hasPartialPayments
                        val id = if (hasPartial) {
                            "loan_${loan.id}_${loan.status}_rem${loan.effectiveRemaining}"
                        } else {
                            "loan_${loan.id}_${loan.status}"
                        }
                        val title = when {
                            hasPartial -> "خصم من $loanKind • المتبقي ${ArabicTextFormat.riyal(loan.effectiveRemaining)}"
                            isSettling -> "$loanKind قيد التحصيل • ${ArabicTextFormat.riyal(loan.effectiveRemaining)}"
                            else -> "$loanKind نشطة • ${ArabicTextFormat.riyal(loan.effectiveRemaining)}"
                        }
                        val body = if (hasPartial) {
                            "العميل ${ArabicTextFormat.ltr(loan.phone)} • تم خصم ${ArabicTextFormat.riyal(loan.paidAmount)} من أصل ${ArabicTextFormat.riyal(loan.amount)} • ${ArabicTextFormat.simLabel(loan.sim)}"
                        } else {
                            "العميل ${ArabicTextFormat.ltr(loan.phone)} • ${ArabicTextFormat.simLabel(loan.sim)} • بانتظار السداد"
                        }
                        val badge = when {
                            hasPartial -> "متبقي ${ArabicTextFormat.number(loan.effectiveRemaining)}"
                            isSettling -> "قيد التحصيل"
                            else -> loanKind
                        }
                        items.add(
                            AppNotificationItem(
                                id = id,
                                category = NotificationCategory.LOANS,
                                title = title,
                                body = body,
                                time = loan.time,
                                isRead = id in readSet,
                                isUrgent = true,
                                target = NotificationTarget.LOANS,
                                badgeLabel = badge
                            )
                        )
                    }
                    "FAILED" -> {
                        val id = "loan_${loan.id}_FAILED"
                        items.add(
                            AppNotificationItem(
                                id = id,
                                category = NotificationCategory.LOANS,
                                title = "فشل إرسال $loanKind • ${ArabicTextFormat.riyal(loan.amount)}",
                                body = "العميل ${ArabicTextFormat.ltr(loan.phone)} • ${ArabicTextFormat.simLabel(loan.sim)} • أُعيد الكرت للمخزون",
                                time = loan.time,
                                isRead = id in readSet,
                                isUrgent = true,
                                target = NotificationTarget.LOANS,
                                badgeLabel = "فشلت"
                            )
                        )
                    }
                    "PAID" -> {
                        if (paidShown < 10) {
                            paidShown++
                            val id = "loan_${loan.id}_PAID"
                            val detailSuffix = if (loan.lastPaymentNote.isNotBlank()) " • ${loan.lastPaymentNote}" else ""
                            items.add(
                                AppNotificationItem(
                                    id = id,
                                    category = NotificationCategory.LOANS,
                                    title = "تم سداد $loanKind • ${ArabicTextFormat.riyal(loan.amount)}",
                                    body = "العميل ${ArabicTextFormat.ltr(loan.phone)} • ${ArabicTextFormat.simLabel(loan.sim)}$detailSuffix",
                                    time = loan.time,
                                    isRead = id in readSet,
                                    isUrgent = false,
                                    target = NotificationTarget.LOANS,
                                    badgeLabel = "مسددة"
                                )
                            )
                        }
                    }
                }
            }
        }

        // 4.5) Saved Subscriber Credit Balances (post-loan surplus & accumulated balances)
        runCatching {
            SubscriberCreditManager.allPositive(context).take(30).forEach { credit ->
                val id = "credit_${credit.phone}_bal${credit.balance}"
                val note = credit.lastNote.ifBlank { "يُجمّع تلقائياً مع التحويل القادم لصرف الكرت" }
                items.add(
                    AppNotificationItem(
                        id = id,
                        category = NotificationCategory.LOANS,
                        title = "رصيد دائن محفوظ • ${ArabicTextFormat.riyal(credit.balance)}",
                        body = "العميل ${ArabicTextFormat.ltr(credit.phone)} • ${ArabicTextFormat.simLabel(credit.sim)} • $note",
                        time = credit.updatedTime,
                        isRead = id in readSet,
                        isUrgent = false,
                        target = NotificationTarget.LOANS,
                        badgeLabel = "فائض ${ArabicTextFormat.number(credit.balance)}"
                    )
                )
            }
            OperationLog.recent(context, limit = 60)
                .filter { op ->
                    op.status.equals("SUCCESS", ignoreCase = true) &&
                        op.card.isNotBlank() &&
                        op.error.contains("تجميع رصيد دائن")
                }
                .take(10)
                .forEach { op ->
                    val id = "credit_op_${op.id}"
                    items.add(
                        AppNotificationItem(
                            id = id,
                            category = NotificationCategory.LOANS,
                            title = "صرف كرت من الرصيد الدائن • ${ArabicTextFormat.riyal(op.amount)}",
                            body = "العميل ${ArabicTextFormat.ltr(op.phone)} • ${ArabicTextFormat.simLabel(op.sim)} • ${op.error}",
                            time = op.time,
                            isRead = id in readSet,
                            isUrgent = false,
                            target = NotificationTarget.OPERATIONS,
                            badgeLabel = "اكتمال الرصيد"
                        )
                    )
                }
        }

        // 5) Rewards (Pending gifts & recent Reward History)
        runCatching {
            RewardManager.pending(context).forEach { gift ->
                val id = "rw_pending_${gift.id}"
                items.add(
                    AppNotificationItem(
                        id = id,
                        category = NotificationCategory.REWARDS,
                        title = "مكافأة معلّقة • ${ArabicTextFormat.riyal(gift.giftAmount)}",
                        body = "العميل ${ArabicTextFormat.ltr(gift.phone)} • ${ArabicTextFormat.simLabel(gift.sim)} • بانتظار تأكيد الإرسال",
                        time = "",
                        isRead = id in readSet,
                        isUrgent = true,
                        target = NotificationTarget.REWARDS,
                        badgeLabel = "معلّقة"
                    )
                )
            }
            RewardManager.history(context).take(12).forEach { hist ->
                val id = "rw_hist_${hist.phone}_${hist.card}_${hist.time}"
                items.add(
                    AppNotificationItem(
                        id = id,
                        category = NotificationCategory.REWARDS,
                        title = "تم صرف مكافأة ${ArabicTextFormat.riyal(hist.giftAmount)}",
                        body = "العميل ${ArabicTextFormat.ltr(hist.phone)} • كرت ${ArabicTextFormat.ltr(hist.card)} • ${ArabicTextFormat.simLabel(hist.sim)}",
                        time = hist.time,
                        isRead = id in readSet,
                        isUrgent = false,
                        target = NotificationTarget.REWARDS,
                        badgeLabel = "مكافأة"
                    )
                )
            }
        }

        // 6) Low Stock Alerts (SIM 1 & SIM 2)
        runCatching {
            listOf(1, 2).forEach { sim ->
                CardStore.categories(context, sim).forEach { amount ->
                    val count = CardStore.count(context, amount, sim)
                    val threshold = StockNotification.getThreshold(context, amount, sim)
                    if (threshold > 0 && count <= threshold) {
                        val stateKey = if (count == 0) "empty" else "low"
                        val id = "stock_sim${sim}_${amount}_$stateKey"
                        items.add(
                            AppNotificationItem(
                                id = id,
                                category = NotificationCategory.LOW_STOCK,
                                title = if (count == 0) {
                                    "نفاد مخزون فئة ${ArabicTextFormat.riyal(amount)}"
                                } else {
                                    "نقص مخزون فئة ${ArabicTextFormat.riyal(amount)}"
                                },
                                body = "${ArabicTextFormat.simLabel(sim)} • المتبقي ${ArabicTextFormat.number(count)} كرت (حد التنبيه ${ArabicTextFormat.number(threshold)})",
                                time = "",
                                isRead = id in readSet,
                                isUrgent = true,
                                target = NotificationTarget.STOCK_ALERTS,
                                badgeLabel = if (count == 0) "نفد" else "منخفض"
                            )
                        )
                    }
                }
            }
        }

        return items.sortedWith(
            compareBy<AppNotificationItem> { it.isRead }
                .thenByDescending { it.isUrgent }
                .thenByDescending { it.time }
                .thenBy { it.category.ordinal }
        )
    }
}

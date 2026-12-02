package ye.alkamel.cardsender

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.SmsManager
import android.util.Log

import java.util.concurrent.Executors

/** Completes a queued sale after Android reports the SMS send status. */
class SmsSentReceiver : BroadcastReceiver() {
    companion object {
        const val EXTRA_QUEUE_ID = "queue_id"
        const val EXTRA_PART_INDEX = "part_index"
        const val EXTRA_PART_COUNT = "part_count"
        private val executor = Executors.newSingleThreadExecutor()
    }

    override fun onReceive(context: Context, intent: Intent) {
        val queueId = intent.getStringExtra(EXTRA_QUEUE_ID) ?: return
        val partIndex = intent.getIntExtra(EXTRA_PART_INDEX, 0)
        val partCount = intent.getIntExtra(EXTRA_PART_COUNT, 1)
        val sendResultCode = resultCode
        val app = context.applicationContext
        val pendingResult = goAsync()
        if (pendingResult == null) {
            CardStore.initializeFiles(app)
            handleSentCallback(app, queueId, partIndex, partCount, sendResultCode, drainSynchronously = true)
            return
        }
        executor.execute {
            val wakeLock = BackgroundWakeLock.acquire(app, "alkamel:sms_sent", 15_000L)
            try {
                CardStore.initializeFiles(app)
                handleSentCallback(app, queueId, partIndex, partCount, sendResultCode, drainSynchronously = true)
            } catch (e: Exception) {
                Log.e("AlKamelCardSender", "SmsSentReceiver callback error", e)
            } finally {
                BackgroundWakeLock.release(wakeLock)
                pendingResult.finish()
            }
        }
    }

    internal fun handleSentCallback(
        context: Context,
        queueId: String,
        partIndex: Int,
        partCount: Int,
        sendResultCode: Int,
        drainSynchronously: Boolean = false
    ) {
        val app = context.applicationContext
        val tracker = app.getSharedPreferences(StorageConstants.PREF_SMS_SENT_PARTS, Context.MODE_PRIVATE)
        val key = "parts_$queueId"
        if (partCount < 1 || partIndex !in 0 until partCount) {
            tracker.edit().remove(key).commit()
            val reason = "تعذر التحقق من أجزاء رسالة SMS؛ تحقق من الرسائل قبل إعادة المحاولة"
            PendingQueue.markForReview(app, queueId, reason)
            OperationLog.markQueueReview(app, queueId, reason)
            drainNextQueued(app, drainSynchronously)
            return
        }
        if (sendResultCode != android.app.Activity.RESULT_OK) {
            tracker.edit().remove(key).commit()
            val reason = when (sendResultCode) {
                SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "فشل إرسال SMS (خطأ عام)"
                SmsManager.RESULT_ERROR_NO_SERVICE -> "فشل إرسال SMS: لا توجد خدمة شبكة"
                SmsManager.RESULT_ERROR_NULL_PDU -> "فشل إرسال SMS: بيانات الرسالة غير صالحة"
                SmsManager.RESULT_ERROR_RADIO_OFF -> "فشل إرسال SMS: الراديو/الشبكة متوقف"
                else -> "لم يؤكد Android إرسال الرسالة (الرمز $sendResultCode)"
            }
            // Ambiguous failures stay in PROCESSING for manual review; never auto-send a
            // second card where the carrier may already have accepted the first one.
            PendingQueue.markForReview(app, queueId, reason)
            OperationLog.markQueueReview(app, queueId, reason)
            Log.e("AlKamelCardSender", "SMS callback failed for $queueId: $reason")
            // REVIEW rows are never replayed automatically; allow later independent rows to proceed.
            drainNextQueued(app, drainSynchronously)
            return
        }

        if (PendingQueue.pending(app).none { it.id == queueId && it.state == "PROCESSING" }) return
        // Multipart SMS can produce one successful callback per part. Complete only
        // after every part has succeeded; never label a successfully sent multipart
        // message as failed merely because it contains multiple parts.
        val received = tracker.getStringSet(key, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (!received.add(partIndex.toString())) return // duplicate callback: idempotent
        if (received.size < partCount) {
            tracker.edit().putStringSet(key, received).commit()
            return
        }
        tracker.edit().remove(key).commit()
        val pending = PendingQueue.pending(app).firstOrNull { it.id == queueId && it.state == "PROCESSING" } ?: return
        val operation = OperationLog.pendingForQueue(app, queueId)
        try {
            if (operation != null && pending.amount > 0 && operation.card.isNotBlank()) {
                CardStore.recordSale(app, pending.amount, pending.phone, operation.card, pending.sim)
                SaleCounter.recordConfirmed(app, pending.phone)
                val gifts = RewardManager.recordPurchaseAll(app, pending.phone, pending.amount, pending.sim, pending.subscriptionId)
                gifts.forEach { gift ->
                    if (!RewardGiftSender.send(app, gift)) {
                        Log.e("AlKamelCardSender", "Reward gift SMS submission failed for rule ${gift.ruleId}; purchase counter remains eligible")
                    }
                }
            }
            // Repayment is committed when the incoming transfer is allocated, not
            // when the remaining-card SMS callback arrives. Do not clear a newer loan here.
            SmsDedup.markProcessed(app, pending.fingerprint)
            if (operation != null) {
                val completionNote = when {
                    pending.creditSettled -> buildString {
                        if (pending.loanSettled) {
                            val deducted = (pending.originalAmount + pending.creditUsed - pending.amount - pending.creditSavedAfter).coerceAtLeast(0)
                            if (deducted > 0) append("سداد السلفة ($deducted ريال) • ")
                        }
                        when {
                            pending.originalAmount == 0 && pending.creditUsed > 0 -> {
                                append("صرف كرت ${pending.amount} ريال من الرصيد الدائن (${pending.creditUsed} ريال)")
                            }
                            pending.creditUsed > 0 -> {
                                append("تجميع رصيد دائن (${pending.creditUsed} ريال) + تحويل (${pending.originalAmount} ريال) -> صرف كرت ${pending.amount} ريال")
                            }
                            else -> {
                                append("صرف كرت ${pending.amount} ريال")
                            }
                        }
                        if (pending.creditSavedAfter > 0) {
                            append(" • الرصيد الدائن المتبقي: ${pending.creditSavedAfter} ريال")
                        } else if (pending.creditUsed > 0) {
                            append(" • الرصيد الدائن: 0 ريال")
                        }
                    }
                    pending.loanSettled -> {
                        val deducted = (pending.originalAmount - pending.amount).coerceAtLeast(0)
                        when {
                            pending.amount == 0 && pending.loanRemainingAfter > 0 ->
                                "خصم $deducted ريال من السلفة • المتبقي: ${pending.loanRemainingAfter} ريال"
                            pending.amount == 0 ->
                                "سداد كامل السلفة (خصم $deducted ريال)"
                            deducted > 0 ->
                                "خصم $deducted ريال وسداد كامل السلفة + إرسال كرت الفائض"
                            else -> ""
                        }
                    }
                    else -> ""
                }
                OperationLog.finish(app, operation.id, true, completionNote)
            }
            PendingQueue.remove(app, queueId)
            if (pending.amount > 0) {
                StockNotification.notifyIfLow(app, pending.amount, CardStore.count(app, pending.amount, pending.sim), pending.sim)
            }
            Log.i("AlKamelCardSender", "SMS send confirmed; queue removed: $queueId")
        } catch (e: Exception) {
            // SMS has already been accepted by Android. Never leave it eligible for replay.
            SmsDedup.markProcessed(app, pending.fingerprint)
            if (operation != null) OperationLog.finish(app, operation.id, true, "تم تأكيد إرسال الرسالة، لكن تعذر إكمال التسجيل: ${e.message ?: "خطأ غير معروف"}")
            PendingQueue.remove(app, queueId)
            Log.e("AlKamelCardSender", "Post-send bookkeeping failed; queue safely removed", e)
        }
        drainNextQueued(app, drainSynchronously)
    }

    private fun drainNextQueued(app: Context, drainSynchronously: Boolean) {
        if (drainSynchronously) {
            CardQueueProcessor.processBlocking(app)
            if (ServiceControl.isEnabled(app) &&
                PendingQueue.pending(app).any { it.state == "QUEUED" || it.state == "RETRYABLE" }
            ) {
                CardQueueFlushWorker.schedule(app)
            }
        } else {
            CardQueueProcessor.process(app)
        }
    }
}

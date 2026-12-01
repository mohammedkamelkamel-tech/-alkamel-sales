package ye.alkamel.cardsender

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

object CardQueueProcessor {
    private val executor = Executors.newSingleThreadExecutor()

    fun process(context: Context) {
        val appContext = context.applicationContext
        executor.execute { processNow(appContext) }
    }

    /** Synchronous entry point for deterministic Robolectric testing and internal worker execution. */
    internal fun processNow(context: Context) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) return
        while (true) {
            val servicesEnabled = ServiceControl.isEnabled(context)
            val pending = PendingQueue.nextForProcessing(context, servicesEnabled) ?: return
            if (SmsDedup.wasProcessed(context, pending.fingerprint)) {
                PendingQueue.remove(context, pending.id)
                continue
            }
            // Persist the in-flight state before touching inventory or sending SMS.
            // If Android kills the process, this transaction will require manual review
            // instead of silently consuming a second card on the next launch.
            if (!PendingQueue.markProcessing(context, pending.id)) return

            var deliveryAmount = pending.amount
            var card: String? = null
            var suffix = ""
            var repaymentApplied = pending.loanSettled
            var deductedLoanAmount = (pending.originalAmount - pending.amount).takeIf { it > 0 } ?: 0
            var remainingLoanAfter = pending.loanRemainingAfter.coerceAtLeast(0)

            if (pending.loanSettled) {
                val effectiveDeducted = deductedLoanAmount.takeIf { it > 0 } ?: LoanManager.LOAN_AMOUNT
                deductedLoanAmount = effectiveDeducted
                // A previous attempt already computed and persisted the deduction. Reconcile the ledger
                // idempotently before retrying SMS delivery; never deduct a second time.
                val reconciled = LoanManager.applyDeductionForReference(
                    context = context,
                    phone = pending.phone,
                    refId = pending.id,
                    purchaseAmount = effectiveDeducted
                )
                if (!reconciled.applied) {
                    val reason = "تم تسجيل خصم السلفة في الحوالة لكن تعذر تحديث سجل السداد؛ تمت إحالة العملية للمراجعة"
                    PendingQueue.markForReview(context, pending.id, reason)
                    OperationLog.markQueueReview(context, pending.id, reason)
                    continue
                }
                remainingLoanAfter = if (reconciled.alreadyApplied) remainingLoanAfter else reconciled.remainingAmount
                if (deliveryAmount > 0) {
                    suffix = LoanManager.buildRepaymentCardSuffix(deductedLoanAmount)
                }
            } else {
                val activeLoan = LoanManager.active(context, pending.phone)
                if (activeLoan != null) {
                    val remainingBefore = activeLoan.effectiveRemaining.takeIf { it > 0 } ?: activeLoan.amount
                    if (activeLoan.status == "SETTLING") {
                        // Migrate a settlement started by a previous version: it had
                        // already reduced the queue amount before reserving the loan.
                        if (activeLoan.card == "SETTLE:${pending.id}" &&
                            PendingQueue.markLegacyLoanSettlementApplied(context, pending.id) &&
                            LoanManager.markPaidForQueue(context, pending.phone, pending.id)
                        ) {
                            repaymentApplied = true
                            deductedLoanAmount = remainingBefore
                            remainingLoanAfter = 0
                            deliveryAmount = pending.amount
                            suffix = LoanManager.buildRepaymentCardSuffix(deductedLoanAmount)
                        } else {
                            val reason = "توجد عملية سداد سلفة قديمة لا تطابق هذه الحوالة؛ تمت إحالة العملية للمراجعة لمنع الخصم المكرر"
                            PendingQueue.markForReview(context, pending.id, reason)
                            OperationLog.markQueueReview(context, pending.id, reason)
                            continue
                        }
                    } else {
                        // Automatic partial OR full deduction:
                        // - If purchase < remaining: deduct purchaseAmount, keep loan ACTIVE with new remaining balance, deliveryAmount = 0.
                        // - If purchase == remaining: deduct full remaining, mark loan PAID, deliveryAmount = 0.
                        // - If purchase > remaining: deduct full remaining, mark loan PAID, deliver surplus card = purchase - remaining.
                        val deducted = minOf(pending.amount, remainingBefore)
                        val newRemaining = (remainingBefore - deducted).coerceAtLeast(0)
                        deliveryAmount = (pending.amount - deducted).coerceAtLeast(0)

                        // Save net delivery amount + remaining balance + settled marker atomically in the queue first.
                        // Any retry will resume safely and can never deduct twice.
                        if (!PendingQueue.applyLoanSettlement(context, pending.id, deliveryAmount, newRemaining)) {
                            val reason = "تعذر حفظ خصم السلفة بشكل آمن؛ تمت إحالة الحوالة للمراجعة"
                            PendingQueue.markForReview(context, pending.id, reason)
                            OperationLog.markQueueReview(context, pending.id, reason)
                            continue
                        }
                        val outcome = LoanManager.applyDeductionForReference(
                            context = context,
                            phone = pending.phone,
                            refId = pending.id,
                            purchaseAmount = deducted
                        )
                        if (!outcome.applied) {
                            val reason = "تم حفظ خصم السلفة لكن تعذر تثبيت التحديث في سجل السلف؛ تمت إحالة العملية للمراجعة"
                            PendingQueue.markForReview(context, pending.id, reason)
                            OperationLog.markQueueReview(context, pending.id, reason)
                            continue
                        }
                        repaymentApplied = true
                        deductedLoanAmount = outcome.deductedAmount
                        remainingLoanAfter = outcome.remainingAmount
                        if (deliveryAmount > 0) {
                            suffix = LoanManager.buildRepaymentCardSuffix(deductedLoanAmount)
                        }
                    }
                }
            }

            val simRoute = SimRouting.resolveForSending(context, pending.sim, pending.subscriptionId)
            if (!simRoute.isValid) {
                val reason = simRoute.errorMessage ?: "تعذر تحديد ${SimRouting.label(pending.sim)} بدقة؛ لم يتم الإرسال"
                PendingQueue.markForReview(context, pending.id, reason)
                OperationLog.markQueueReview(context, pending.id, reason)
                continue
            }
            val effectiveSim = simRoute.sim
            val effectiveSubId = simRoute.subscriptionId

            if (deliveryAmount > 0) {
                card = CardStore.takeFirstCard(context, deliveryAmount, effectiveSim)
                if (card == null) {
                    if (pending.originalAmount < 500 && UnavailableCardManager.isEnabled(context)) {
                        UnavailableCardManager.sendOnce(
                            context,
                            pending.phone,
                            deliveryAmount,
                            effectiveSim,
                            effectiveSubId,
                            pending.originalAmount
                        )
                    }
                    val reason = if (repaymentApplied) {
                        "تم خصم السلفة $deductedLoanAmount ريال وتسجيل سدادها، لكن لا يوجد كرت متوفر لفئة $deliveryAmount ريال في مخزون الشريحة $effectiveSim"
                    } else {
                        "لا يوجد كرت متوفر في مخزون فئة $deliveryAmount ريال"
                    }
                    PendingQueue.markForReview(context, pending.id, reason)
                    OperationLog.markQueueReview(context, pending.id, reason)
                    continue
                }
            }

            val loggedAmount = if (deliveryAmount == 0 && repaymentApplied) deductedLoanAmount else deliveryAmount
            OperationLog.start(context, loggedAmount, pending.phone, card.orEmpty(), pending.id, effectiveSim)
            val result = if (deliveryAmount == 0 && repaymentApplied) {
                val noticeText = LoanManager.buildDeductionNoticeSms(deductedLoanAmount, remainingLoanAfter)
                CardSmsSender.sendNotice(context, pending.phone, noticeText, effectiveSubId, pending.id, effectiveSim)
            } else {
                CardSmsSender.send(context, pending.phone, card.orEmpty(), deliveryAmount, effectiveSubId, pending.id, suffix, effectiveSim)
            }
            if (result.success) {
                // SmsManager returning normally only means the request was accepted.
                // Keep the transaction PROCESSING until Android's sent callback arrives.
                // If callback/process state is lost, this row blocks automatic replay.
                android.util.Log.i("AlKamelCardSender", "SMS submitted; awaiting send callback for queue ${pending.id}; continuing with next queue item")
                continue
            } else {
                // Treat submission exceptions as ambiguous: do not return/reissue a card
                // automatically because Android/telephony may have accepted the request.
                val reason = "تعذر حسم نتيجة طلب SMS: ${result.error}"
                PendingQueue.markForReview(context, pending.id, reason)
                OperationLog.markQueueReview(context, pending.id, reason)
                continue
            }
        }
    }
}

package ye.alkamel.cardsender

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

object CardQueueProcessor {
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "alkamel-card-queue").apply { isDaemon = true }
    }

    fun process(context: Context) {
        val appContext = context.applicationContext
        executor.execute { processNow(appContext) }
    }

    /**
     * Runs the queue processor on the serialized queue executor and blocks the calling
     * background thread (e.g., BroadcastReceiver.goAsync() or WorkManager Worker) until
     * all eligible queued operations have been processed and submitted to Telephony.
     */
    fun processBlocking(context: Context) {
        val appContext = context.applicationContext
        val future = executor.submit { processNow(appContext) }
        try {
            future.get()
        } catch (e: Exception) {
            android.util.Log.e("AlKamelCardSender", "Blocking queue processing interrupted", e)
        }
    }

    /** Synchronous entry point for deterministic Robolectric testing and internal worker execution. */
    internal fun processNow(context: Context) {
        CardStore.initializeFiles(context)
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
            var creditSettledAlready = pending.creditSettled
            var remainingCreditAfter = pending.creditSavedAfter.coerceAtLeast(0)

            if (pending.loanSettled) {
                val effectiveDeducted = if (pending.creditSettled) {
                    (pending.originalAmount + pending.creditUsed - pending.amount - pending.creditSavedAfter).coerceAtLeast(0)
                } else {
                    deductedLoanAmount.takeIf { it > 0 } ?: LoanManager.LOAN_AMOUNT
                }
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
                if (deliveryAmount > 0 && deductedLoanAmount > 0) {
                    suffix = LoanManager.buildRepaymentCardSuffix(deductedLoanAmount, pending.creditSavedAfter)
                }
            } else if (creditSettledAlready && pending.creditSavedAfter > 0 && deliveryAmount > 0) {
                suffix = SubscriberCreditManager.buildCreditCardSuffix(
                    context = context,
                    remainingCredit = pending.creditSavedAfter,
                    phone = pending.phone,
                    cardAmount = deliveryAmount
                )
            } else if (!creditSettledAlready) {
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
                        // - If purchase > remaining: deduct full remaining, mark loan PAID, surplus = purchase - remaining.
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

            // Surplus Credit Balance Accumulation & Card Completion:
            // Triggered whenever a transfer either repaid a loan with remaining surplus OR
            // the subscriber already holds a saved credit balance from a prior transfer.
            val normalizedSim = SimRouting.normalizeSim(pending.sim)
            if (!creditSettledAlready) {
                val priorCredit = SubscriberCreditManager.balance(context, pending.phone)
                val transferAfterLoan = deliveryAmount.coerceAtLeast(0)
                val availablePool = priorCredit + transferAfterLoan
                val inCreditFlow = remainingLoanAfter == 0 &&
                    transferAfterLoan > 0 &&
                    (repaymentApplied || priorCredit > 0)

                if (inCreditFlow && availablePool > 0) {
                    val bestCardAmount = SubscriberCreditManager.findBestDeliverableCategory(
                        context = context,
                        availableAmount = availablePool,
                        sim = normalizedSim
                    )
                    if (bestCardAmount == null) {
                        // Surplus does not yet complete any available card denomination:
                        // save as subscriber credit balance immediately, do NOT keep pending in queue,
                        // and do NOT send any SMS.
                        val creditNote = if (repaymentApplied) {
                            "سداد السلفة ($deductedLoanAmount ريال) وحفظ فائض $transferAfterLoan ريال كرصيد دائن (الإجمالي: $availablePool ريال)"
                        } else {
                            "تجميع رصيد دائن: إضافة $transferAfterLoan ريال إلى الرصيد السابق ($priorCredit ريال) • الإجمالي: $availablePool ريال"
                        }
                        val creditOutcome = SubscriberCreditManager.addCreditForReference(
                            context = context,
                            phone = pending.phone,
                            refId = pending.id,
                            surplusAmount = transferAfterLoan,
                            sim = normalizedSim,
                            note = creditNote
                        )
                        if (!creditOutcome.applied) {
                            val reason = "تعذر حفظ الرصيد الدائن للمشترك؛ تمت إحالة العملية للمراجعة"
                            PendingQueue.markForReview(context, pending.id, reason)
                            OperationLog.markQueueReview(context, pending.id, reason)
                            continue
                        }
                        val opLogNote = if (repaymentApplied) {
                            "سداد السلفة ($deductedLoanAmount ريال) وحفظ فائض $transferAfterLoan ريال كرصيد دائن (الرصيد الدائن: ${creditOutcome.newBalance} ريال) • بدون إرسال SMS"
                        } else {
                            "تجميع رصيد دائن: إضافة $transferAfterLoan ريال (الرصيد الدائن: ${creditOutcome.newBalance} ريال) • بانتظار اكتمال فئة كرت"
                        }
                        val opId = OperationLog.start(context, pending.originalAmount, pending.phone, "", pending.id, normalizedSim)
                        OperationLog.finish(context, opId, true, opLogNote)
                        SmsDedup.markProcessed(context, pending.fingerprint)
                        PendingQueue.remove(context, pending.id)
                        android.util.Log.i(
                            "AlKamelCardSender",
                            "Surplus saved as subscriber credit (no pending, no SMS): phone=${pending.phone} added=$transferAfterLoan newBalance=${creditOutcome.newBalance}"
                        )
                        continue
                    } else {
                        // Combined pool completes an available card denomination (e.g. 50 saved + 50 new = 100 card).
                        // Verify SIM route before consuming credit balance or inventory.
                        val preRoute = SimRouting.resolveForSending(context, pending.sim, pending.subscriptionId)
                        if (!preRoute.isValid) {
                            val reason = preRoute.errorMessage ?: "تعذر تحديد ${SimRouting.label(pending.sim)} بدقة؛ لم يتم الإرسال"
                            PendingQueue.markForReview(context, pending.id, reason)
                            OperationLog.markQueueReview(context, pending.id, reason)
                            continue
                        }
                        val leftoverCredit = (availablePool - bestCardAmount).coerceAtLeast(0)
                        val settleNote = buildString {
                            if (repaymentApplied) {
                                append("سداد السلفة ($deductedLoanAmount ريال) + ")
                            }
                            if (priorCredit > 0) {
                                append("تجميع رصيد دائن ($priorCredit ريال) + تحويل ($transferAfterLoan ريال) -> صرف كرت $bestCardAmount ريال")
                            } else {
                                append("صرف كرت $bestCardAmount ريال")
                            }
                            if (leftoverCredit > 0) {
                                append(" • فائض محفوظ: $leftoverCredit ريال")
                            }
                        }
                        if (!PendingQueue.applyCreditSettlement(context, pending.id, bestCardAmount, priorCredit, leftoverCredit)) {
                            val reason = "تعذر حفظ تسوية الرصيد الدائن في الطابور؛ تمت إحالة العملية للمراجعة"
                            PendingQueue.markForReview(context, pending.id, reason)
                            OperationLog.markQueueReview(context, pending.id, reason)
                            continue
                        }
                        if (priorCredit > 0 || leftoverCredit > 0) {
                            val settled = SubscriberCreditManager.settleCombinedForReference(
                                context = context,
                                phone = pending.phone,
                                refId = pending.id,
                                transferAfterLoan = transferAfterLoan,
                                deliveredCardAmount = bestCardAmount,
                                sim = preRoute.sim,
                                note = settleNote
                            )
                            if (!settled.applied) {
                                val reason = "تعذر تحديث رصيد المشترك الدائن؛ تمت إحالة العملية للمراجعة"
                                PendingQueue.markForReview(context, pending.id, reason)
                                OperationLog.markQueueReview(context, pending.id, reason)
                                continue
                            }
                        }
                        deliveryAmount = bestCardAmount
                        creditSettledAlready = true
                        remainingCreditAfter = leftoverCredit
                        suffix = if (repaymentApplied) {
                            LoanManager.buildRepaymentCardSuffix(deductedLoanAmount, leftoverCredit)
                        } else {
                            SubscriberCreditManager.buildCreditCardSuffix(
                                context = context,
                                remainingCredit = leftoverCredit,
                                phone = pending.phone,
                                cardAmount = bestCardAmount
                            )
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

            if (deliveryAmount == 0 && repaymentApplied &&
                !SalafniMessageTemplates.isLoanDeductionNoticeEnabled(context, remainingLoanAfter)
            ) {
                val quietNote = if (remainingLoanAfter > 0) {
                    "تم خصم $deductedLoanAmount ريال من السلفة (المتبقي: $remainingLoanAfter ريال) • بدون إرسال SMS (الصيغة معطّلة)"
                } else {
                    "تم سداد كامل السلفة ($deductedLoanAmount ريال) • بدون إرسال SMS (الصيغة معطّلة)"
                }
                val opId = OperationLog.start(context, deductedLoanAmount, pending.phone, "", pending.id, effectiveSim)
                OperationLog.finish(context, opId, true, quietNote)
                SmsDedup.markProcessed(context, pending.fingerprint)
                PendingQueue.remove(context, pending.id)
                android.util.Log.i("AlKamelCardSender", "Skipped disabled Salafni deduction notice SMS for queue ${pending.id}")
                continue
            }

            if (deliveryAmount > 0 && repaymentApplied && deductedLoanAmount > 0 &&
                !SalafniMessageTemplates.isEnabled(context, SalafniMessageTemplateKey.CARD_WITH_LOAN_DEDUCTION)
            ) {
                val reason = "تم خصم السلفة $deductedLoanAmount ريال، لكن صيغة «إرسال الكرت وخصم السلفة بنفس الوقت» معطّلة — لم تُرسل رسالة الكرت ($deliveryAmount ريال) تلقائياً"
                PendingQueue.markForReview(context, pending.id, reason)
                OperationLog.markQueueReview(context, pending.id, reason)
                android.util.Log.i("AlKamelCardSender", "Skipped disabled CARD_WITH_LOAN_DEDUCTION SMS for queue ${pending.id}")
                continue
            }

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
            val result = when {
                deliveryAmount == 0 && repaymentApplied -> {
                    val noticeText = LoanManager.buildDeductionNoticeSms(
                        context = context,
                        deductedAmount = deductedLoanAmount,
                        remainingAmount = remainingLoanAfter,
                        phone = pending.phone
                    )
                    CardSmsSender.sendNotice(context, pending.phone, noticeText, effectiveSubId, pending.id, effectiveSim)
                }
                deliveryAmount > 0 && repaymentApplied && deductedLoanAmount > 0 -> {
                    val combinedText = LoanManager.buildCardWithLoanDeductionSms(
                        context = context,
                        cardAmount = deliveryAmount,
                        cardNumber = card.orEmpty(),
                        deductedLoanAmount = deductedLoanAmount,
                        phone = pending.phone,
                        remainingCredit = remainingCreditAfter
                    )
                    CardSmsSender.sendNotice(context, pending.phone, combinedText, effectiveSubId, pending.id, effectiveSim)
                }
                else -> {
                    CardSmsSender.send(context, pending.phone, card.orEmpty(), deliveryAmount, effectiveSubId, pending.id, suffix, effectiveSim)
                }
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

package ye.alkamel.cardsender

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SubscriptionManager
import android.util.Log
import androidx.core.content.ContextCompat
import java.util.Locale
import java.util.UUID

/**
 * Automatic transfer engine for «إدارة المحافظ والتحويلات التلقائية».
 *
 * Strictly enforces all financial safety & concurrency guarantees:
 * 1. Ignores SMS from unregistered senders.
 * 2. Respects each wallet's independent enabled/disabled state.
 * 3. Validates incoming SMS strictly against the wallet's saved message template.
 * 4. Atomically deduplicates every transfer inside SQLite before any SMS dispatch.
 * 5. Never sends a card if subscriber name is not registered in the same wallet.
 * 6. Uses the app's existing CardStore inventory with exact denomination matching only.
 * 7. Reserves a card atomically in-flight (visible to both AutoWallet and legacy CardStore flows)
 *    and NEVER deletes it from CardStore until WalletSmsSentReceiver confirms Activity.RESULT_OK.
 * 8. Releases AutoWalletGate.lock before SmsManager IPC to avoid blocking concurrent threads.
 * 9. Reconciles interrupted/crashed PENDING sends into UNCONFIRMED without deleting the card
 *    and without ever re-sending the transfer or reusing an ambiguous card.
 */
object WalletTransferEngine {

    private const val TAG = "AlKamelAutoWallet"
    private const val STALE_PENDING_TIMEOUT_MS = 2 * 60_000L

    private data class PendingDispatch(
        val walletName: String,
        val subscriberName: String,
        val subscriberPhone: String,
        val cardCategory: Int,
        val cardNumber: String,
        val cardSim: Int,
        val resolvedSubscriptionId: Int,
        val operationUid: String,
        val noticeMessage: String? = null,
        val messageSuffix: String = ""
    )

    /**
     * Evaluates an incoming SMS against registered Auto Wallets.
     *
     * @return true if the sender belongs to a registered Auto Wallet (handled/consumed);
     *         false if no Auto Wallet is registered for this sender (caller may continue other flows).
     */
    fun handleIncomingSms(
        context: Context,
        originating: String,
        displayOriginating: String,
        rawBody: String,
        smsTimestamp: Long,
        sim: Int,
        subscriptionId: Int
    ): Boolean {
        val app = context.applicationContext
        if (rawBody.isBlank()) return false

        // Phase 1: Validate, atomically claim transfer UID, reserve exact card IN_FLIGHT,
        // and persist PENDING operation — then release lock BEFORE SmsManager IPC.
        val dispatch: PendingDispatch = synchronized(AutoWalletGate.lock) {
            AutoWalletDb(app).use { db ->
                // 1. Identify wallet strictly by registered sender address.
                val wallet = db.findWalletBySender(originating, displayOriginating)
                    ?: return false

                // 2. Respect wallet's independent enable/disable toggle.
                if (!wallet.enabled) {
                    Log.i(TAG, "Wallet '${wallet.name}' is disabled; ignoring SMS from $originating")
                    return true
                }

                // 3. Strictly verify incoming message matches this wallet's transfer template.
                val parsed = WalletMessageParser.parseIncoming(wallet.sampleMessage, rawBody)
                if (parsed == null) {
                    Log.d(TAG, "SMS from '${wallet.senderAddress}' did not match wallet transfer format; ignored")
                    return true
                }

                // 4. Create deterministic transfer UID & fast-reject duplicates before any work.
                val effectiveTimestamp = if (smsTimestamp > 0L) smsTimestamp else System.currentTimeMillis()
                val transferUid = WalletMessageParser.computeTransferUid(
                    walletId = wallet.id,
                    normalizedSender = wallet.normalizedSender,
                    parsed = parsed,
                    rawBody = rawBody,
                    smsTimestamp = smsTimestamp
                )
                if (db.isTransferProcessed(transferUid)) {
                    Log.w(TAG, "Duplicate wallet transfer ignored (uid=$transferUid, wallet=${wallet.name})")
                    return true
                }

                val operationUid = UUID.randomUUID().toString()
                val cardCategory = parsed.cardCategory ?: 0
                val senderDisplay = originating.ifBlank { displayOriginating }

                // 5. Match extracted payer name against subscribers registered INSIDE THIS SAME WALLET.
                val subscriber = db.findSubscriberByName(wallet.id, parsed.normalizedName)
                if (subscriber == null) {
                    db.claimAndRecordNonSendingOperation(
                        walletId = wallet.id,
                        transferUid = transferUid,
                        op = WalletOperation(
                            id = 0L,
                            operationUid = operationUid,
                            transferUid = transferUid,
                            walletId = wallet.id,
                            walletName = wallet.name,
                            subscriberName = parsed.senderName,
                            subscriberPhone = "",
                            transferAmount = parsed.amount,
                            cardCategory = cardCategory,
                            cardNumber = "",
                            remainingBalance = parsed.remainingBalance.orEmpty(),
                            senderAddress = senderDisplay,
                            rawMessage = rawBody,
                            sim = sim,
                            status = WalletOperationStatus.FAILED,
                            failureReason = "اسم المحوّل «${parsed.senderName}» غير مسجل في مشتركي محفظة «${wallet.name}»",
                            timestamp = effectiveTimestamp
                        )
                    )
                    Log.w(TAG, "Unregistered subscriber '${parsed.senderName}' in wallet '${wallet.name}'; no card sent")
                    return true
                }

                // 6. Validate exact integer card denomination (never send a different denomination).
                if (cardCategory <= 0) {
                    val amountFormatted = String.format(Locale.US, "%.2f", parsed.amount)
                    db.claimAndRecordNonSendingOperation(
                        walletId = wallet.id,
                        transferUid = transferUid,
                        op = WalletOperation(
                            id = 0L,
                            operationUid = operationUid,
                            transferUid = transferUid,
                            walletId = wallet.id,
                            walletName = wallet.name,
                            subscriberName = subscriber.extractedName,
                            subscriberPhone = subscriber.phone,
                            transferAmount = parsed.amount,
                            cardCategory = 0,
                            cardNumber = "",
                            remainingBalance = parsed.remainingBalance.orEmpty(),
                            senderAddress = senderDisplay,
                            rawMessage = rawBody,
                            sim = sim,
                            status = WalletOperationStatus.NO_CARD_FOUND,
                            failureReason = "مبلغ الحوالة ($amountFormatted ريال) لا يطابق فئة كرت صحيحة",
                            timestamp = effectiveTimestamp
                        )
                    )
                    return true
                }

                // 6.2 Isolated Delayed-Transfers guard («الحوالات المتأخرة»):
                // Only intercepts if the operator ALREADY sent a manual card for this subscriber
                // via «الحوالات المتأخرة». Returns false immediately with zero side effects otherwise.
                if (DelayedTransferManager.interceptIfGuarded(
                        context = app,
                        phone = subscriber.phone,
                        amount = cardCategory,
                        sim = sim,
                        subscriptionId = subscriptionId,
                        senderLabel = wallet.name,
                        rawBody = rawBody,
                        fingerprint = "wallet:$transferUid",
                        receivedAtMillis = effectiveTimestamp
                    )
                ) {
                    return true
                }

                // 6.5 Check if this subscriber has an active loan (manual or auto) or saved credit balance.
                val activeLoan = LoanManager.active(app, subscriber.phone)
                val priorCredit = SubscriberCreditManager.balance(app, subscriber.phone)
                val loanRemainingBefore = activeLoan?.effectiveRemaining?.takeIf { it > 0 } ?: 0
                val loanDeductedPlanned = if (activeLoan != null) minOf(cardCategory, loanRemainingBefore) else 0
                val loanRemainingAfterPlanned = (loanRemainingBefore - loanDeductedPlanned).coerceAtLeast(0)
                val transferAfterLoan = (cardCategory - loanDeductedPlanned).coerceAtLeast(0)
                val availablePool = priorCredit + transferAfterLoan
                val inCreditFlow = loanRemainingAfterPlanned == 0 &&
                    transferAfterLoan > 0 &&
                    (activeLoan != null || priorCredit > 0)

                // Branch A: Entire transfer goes toward partial or exact full loan repayment (zero surplus):
                if (activeLoan != null && transferAfterLoan == 0) {
                    if (ContextCompat.checkSelfPermission(app, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
                        db.claimAndRecordNonSendingOperation(
                            walletId = wallet.id,
                            transferUid = transferUid,
                            op = WalletOperation(
                                id = 0L,
                                operationUid = operationUid,
                                transferUid = transferUid,
                                walletId = wallet.id,
                                walletName = wallet.name,
                                subscriberName = subscriber.extractedName,
                                subscriberPhone = subscriber.phone,
                                transferAmount = parsed.amount,
                                cardCategory = 0,
                                cardNumber = "",
                                remainingBalance = parsed.remainingBalance.orEmpty(),
                                senderAddress = senderDisplay,
                                rawMessage = rawBody,
                                sim = sim,
                                status = WalletOperationStatus.FAILED,
                                failureReason = "صلاحية إرسال الرسائل SMS غير ممنوحة؛ لم يتم خصم السلفة أو إرسال الإشعار",
                                timestamp = effectiveTimestamp
                            )
                        )
                        return true
                    }
                    val noticeRoute = SimRouting.resolveForSending(app, sim, subscriptionId)
                    if (!noticeRoute.isValid) {
                        db.claimAndRecordNonSendingOperation(
                            walletId = wallet.id,
                            transferUid = transferUid,
                            op = WalletOperation(
                                id = 0L,
                                operationUid = operationUid,
                                transferUid = transferUid,
                                walletId = wallet.id,
                                walletName = wallet.name,
                                subscriberName = subscriber.extractedName,
                                subscriberPhone = subscriber.phone,
                                transferAmount = parsed.amount,
                                cardCategory = 0,
                                cardNumber = "",
                                remainingBalance = parsed.remainingBalance.orEmpty(),
                                senderAddress = senderDisplay,
                                rawMessage = rawBody,
                                sim = sim,
                                status = WalletOperationStatus.FAILED,
                                failureReason = noticeRoute.errorMessage
                                    ?: "تعذر تحديد الشريحة الصحيحة للإرسال؛ لم يتم خصم السلفة",
                                timestamp = effectiveTimestamp
                            )
                        )
                        return true
                    }
                    val noteSummary = if (loanRemainingAfterPlanned > 0) {
                        "خصم $loanDeductedPlanned ريال من السلفة • المتبقي: $loanRemainingAfterPlanned ريال"
                    } else {
                        "سداد كامل السلفة (خصم $loanDeductedPlanned ريال)"
                    }
                    val deductionNoticeEnabled = SalafniMessageTemplates.isLoanDeductionNoticeEnabled(
                        app,
                        loanRemainingAfterPlanned
                    )
                    val opNote = if (deductionNoticeEnabled) noteSummary else "$noteSummary • بدون إرسال SMS (الصيغة معطّلة)"
                    val claimed = db.claimAndRecordNonSendingOperation(
                        walletId = wallet.id,
                        transferUid = transferUid,
                        op = WalletOperation(
                            id = 0L,
                            operationUid = operationUid,
                            transferUid = transferUid,
                            walletId = wallet.id,
                            walletName = wallet.name,
                            subscriberName = subscriber.extractedName,
                            subscriberPhone = subscriber.phone,
                            transferAmount = parsed.amount,
                            cardCategory = 0,
                            cardNumber = "",
                            remainingBalance = parsed.remainingBalance.orEmpty(),
                            senderAddress = senderDisplay,
                            rawMessage = rawBody,
                            sim = noticeRoute.sim,
                            status = if (deductionNoticeEnabled) WalletOperationStatus.PENDING else WalletOperationStatus.SUCCESS,
                            failureReason = opNote,
                            timestamp = effectiveTimestamp
                        )
                    )
                    if (!claimed) {
                        Log.w(TAG, "Duplicate wallet loan deduction blocked atomically (uid=$transferUid)")
                        return true
                    }
                    val outcome = LoanManager.applyDeductionForReference(
                        context = app,
                        phone = subscriber.phone,
                        refId = "wallet:$transferUid",
                        purchaseAmount = loanDeductedPlanned
                    )
                    val opLogId = OperationLog.start(app, outcome.deductedAmount, subscriber.phone, "", "wallet:$operationUid", noticeRoute.sim)
                    OperationLog.finish(app, opLogId, true, opNote)
                    if (!deductionNoticeEnabled) {
                        Log.i(TAG, "Skipped disabled Salafni deduction notice SMS for wallet transfer uid=$transferUid")
                        null
                    } else {
                        PendingDispatch(
                            walletName = wallet.name,
                            subscriberName = subscriber.extractedName,
                            subscriberPhone = subscriber.phone,
                            cardCategory = 0,
                            cardNumber = "",
                            cardSim = noticeRoute.sim,
                            resolvedSubscriptionId = noticeRoute.subscriptionId,
                            operationUid = operationUid,
                            noticeMessage = LoanManager.buildDeductionNoticeSms(
                                context = app,
                                deductedAmount = outcome.deductedAmount,
                                remainingAmount = outcome.remainingAmount,
                                phone = subscriber.phone
                            )
                        )
                    }
                } else {
                    // Resolve target delivery category & candidate cards:
                    // In credit/surplus flow, find exact match or largest deliverable category <= availablePool.
                    val resolvedSelection = if (inCreditFlow) {
                        findBestWalletCandidatesForPool(app, db, availablePool, sim)
                    } else {
                        val direct = listAvailableCandidateCards(app, db, transferAfterLoan, sim)
                        if (direct.isNotEmpty()) transferAfterLoan to direct else null
                    }

                    // Branch B: Credit/surplus flow where availablePool does NOT yet complete any in-stock card:
                    // settle any active loan, save surplus as subscriber credit balance, do NOT pend and do NOT send SMS.
                    if (inCreditFlow && resolvedSelection == null) {
                        val noteSummary = if (activeLoan != null && loanDeductedPlanned > 0) {
                            "سداد السلفة ($loanDeductedPlanned ريال) وحفظ فائض $transferAfterLoan ريال كرصيد دائن (الرصيد الدائن: $availablePool ريال) • بدون إرسال SMS"
                        } else {
                            "تجميع رصيد دائن: إضافة $transferAfterLoan ريال (الرصيد الدائن: $availablePool ريال) • بانتظار اكتمال فئة كرت"
                        }
                        val claimed = db.claimAndRecordNonSendingOperation(
                            walletId = wallet.id,
                            transferUid = transferUid,
                            op = WalletOperation(
                                id = 0L,
                                operationUid = operationUid,
                                transferUid = transferUid,
                                walletId = wallet.id,
                                walletName = wallet.name,
                                subscriberName = subscriber.extractedName,
                                subscriberPhone = subscriber.phone,
                                transferAmount = parsed.amount,
                                cardCategory = 0,
                                cardNumber = "",
                                remainingBalance = parsed.remainingBalance.orEmpty(),
                                senderAddress = senderDisplay,
                                rawMessage = rawBody,
                                sim = sim,
                                status = WalletOperationStatus.SUCCESS,
                                failureReason = noteSummary,
                                timestamp = effectiveTimestamp
                            )
                        )
                        if (!claimed) {
                            Log.w(TAG, "Duplicate wallet credit surplus blocked atomically (uid=$transferUid)")
                            return true
                        }
                        if (activeLoan != null && loanDeductedPlanned > 0) {
                            LoanManager.applyDeductionForReference(
                                context = app,
                                phone = subscriber.phone,
                                refId = "wallet:$transferUid",
                                purchaseAmount = loanDeductedPlanned
                            )
                        }
                        val creditOutcome = SubscriberCreditManager.addCreditForReference(
                            context = app,
                            phone = subscriber.phone,
                            refId = "wallet:$transferUid",
                            surplusAmount = transferAfterLoan,
                            sim = sim,
                            note = noteSummary
                        )
                        val opLogId = OperationLog.start(app, cardCategory, subscriber.phone, "", "wallet:$operationUid", sim)
                        OperationLog.finish(app, opLogId, true, noteSummary)
                        Log.i(
                            TAG,
                            "Wallet surplus saved as credit (no pending, no SMS): phone=${subscriber.phone} added=$transferAfterLoan newBalance=${creditOutcome.newBalance}"
                        )
                        return true
                    }

                    val deliveryCategory = resolvedSelection?.first ?: transferAfterLoan
                    val candidates = resolvedSelection?.second.orEmpty()
                    if (candidates.isEmpty()) {
                        db.claimAndRecordNonSendingOperation(
                            walletId = wallet.id,
                            transferUid = transferUid,
                            op = WalletOperation(
                                id = 0L,
                                operationUid = operationUid,
                                transferUid = transferUid,
                                walletId = wallet.id,
                                walletName = wallet.name,
                                subscriberName = subscriber.extractedName,
                                subscriberPhone = subscriber.phone,
                                transferAmount = parsed.amount,
                                cardCategory = deliveryCategory,
                                cardNumber = "",
                                remainingBalance = parsed.remainingBalance.orEmpty(),
                                senderAddress = senderDisplay,
                                rawMessage = rawBody,
                                sim = sim,
                                status = WalletOperationStatus.NO_CARD_FOUND,
                                failureReason = "لا يوجد كرت متوفر في المخزون لفئة $deliveryCategory ريال",
                                timestamp = effectiveTimestamp
                            )
                        )
                        Log.w(TAG, "No stock for category $deliveryCategory in CardStore for '${subscriber.extractedName}'")
                        return true
                    }

                    // 8. Verify SEND_SMS permission before reserving any card.
                    if (ContextCompat.checkSelfPermission(app, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
                        db.claimAndRecordNonSendingOperation(
                            walletId = wallet.id,
                            transferUid = transferUid,
                            op = WalletOperation(
                                id = 0L,
                                operationUid = operationUid,
                                transferUid = transferUid,
                                walletId = wallet.id,
                                walletName = wallet.name,
                                subscriberName = subscriber.extractedName,
                                subscriberPhone = subscriber.phone,
                                transferAmount = parsed.amount,
                                cardCategory = deliveryCategory,
                                cardNumber = "",
                                remainingBalance = parsed.remainingBalance.orEmpty(),
                                senderAddress = senderDisplay,
                                rawMessage = rawBody,
                                sim = candidates.first().second,
                                status = WalletOperationStatus.FAILED,
                                failureReason = "صلاحية إرسال الرسائل SMS غير ممنوحة؛ بقي الكرت في المخزون",
                                timestamp = effectiveTimestamp
                            )
                        )
                        return true
                    }

                    // 9. Validate SIM route BEFORE reserving any card or mutating loan/credit balances,
                    //    then atomically claim transfer UID + reserve card IN_FLIGHT + insert PENDING operation.
                    val routeCache = mutableMapOf<Int, SimResolutionResult>()
                    val routableCandidates = candidates.mapNotNull { (cardNumber, cardSim) ->
                        val resolved = routeCache.getOrPut(cardSim) {
                            SimRouting.resolveForSending(app, cardSim, subscriptionId)
                        }
                        if (resolved.isValid) Triple(cardNumber, resolved.sim, resolved.subscriptionId) else null
                    }
                    if (routableCandidates.isEmpty()) {
                        val routeError = routeCache.values.firstOrNull { !it.errorMessage.isNullOrBlank() }?.errorMessage
                            ?: "تعذر تحديد الشريحة الصحيحة للإرسال؛ بقي الكرت في المخزون ولم يتم تعديل الرصيد"
                        db.claimAndRecordNonSendingOperation(
                            walletId = wallet.id,
                            transferUid = transferUid,
                            op = WalletOperation(
                                id = 0L,
                                operationUid = operationUid,
                                transferUid = transferUid,
                                walletId = wallet.id,
                                walletName = wallet.name,
                                subscriberName = subscriber.extractedName,
                                subscriberPhone = subscriber.phone,
                                transferAmount = parsed.amount,
                                cardCategory = deliveryCategory,
                                cardNumber = "",
                                remainingBalance = parsed.remainingBalance.orEmpty(),
                                senderAddress = senderDisplay,
                                rawMessage = rawBody,
                                sim = candidates.first().second,
                                status = WalletOperationStatus.FAILED,
                                failureReason = routeError,
                                timestamp = effectiveTimestamp
                            )
                        )
                        return true
                    }

                    if (activeLoan != null && loanDeductedPlanned > 0 &&
                        !SalafniMessageTemplates.isEnabled(app, SalafniMessageTemplateKey.CARD_WITH_LOAN_DEDUCTION)
                    ) {
                        val disabledReason = "تم خصم السلفة $loanDeductedPlanned ريال، لكن صيغة «إرسال الكرت وخصم السلفة بنفس الوقت» معطّلة — لم تُرسل رسالة الكرت ($deliveryCategory ريال) تلقائياً"
                        val claimed = db.claimAndRecordNonSendingOperation(
                            walletId = wallet.id,
                            transferUid = transferUid,
                            op = WalletOperation(
                                id = 0L,
                                operationUid = operationUid,
                                transferUid = transferUid,
                                walletId = wallet.id,
                                walletName = wallet.name,
                                subscriberName = subscriber.extractedName,
                                subscriberPhone = subscriber.phone,
                                transferAmount = parsed.amount,
                                cardCategory = deliveryCategory,
                                cardNumber = "",
                                remainingBalance = parsed.remainingBalance.orEmpty(),
                                senderAddress = senderDisplay,
                                rawMessage = rawBody,
                                sim = routableCandidates.first().second,
                                status = WalletOperationStatus.FAILED,
                                failureReason = disabledReason,
                                timestamp = effectiveTimestamp
                            )
                        )
                        if (claimed) {
                            val outcome = LoanManager.applyDeductionForReference(
                                context = app,
                                phone = subscriber.phone,
                                refId = "wallet:$transferUid",
                                purchaseAmount = loanDeductedPlanned
                            )
                            val opLogId = OperationLog.start(app, outcome.deductedAmount, subscriber.phone, "", "wallet:$operationUid", routableCandidates.first().second)
                            OperationLog.finish(app, opLogId, true, disabledReason)
                        }
                        return true
                    }

                    val leftoverCredit = if (inCreditFlow) (availablePool - deliveryCategory).coerceAtLeast(0) else 0
                    var claimedDispatch: PendingDispatch? = null
                    for ((cardNumber, cardSim, resolvedSubId) in routableCandidates) {
                        val claim = db.claimAndPreparePendingOperation(
                            walletId = wallet.id,
                            transferUid = transferUid,
                            op = WalletOperation(
                                id = 0L,
                                operationUid = operationUid,
                                transferUid = transferUid,
                                walletId = wallet.id,
                                walletName = wallet.name,
                                subscriberName = subscriber.extractedName,
                                subscriberPhone = subscriber.phone,
                                transferAmount = parsed.amount,
                                cardCategory = deliveryCategory,
                                cardNumber = cardNumber,
                                remainingBalance = parsed.remainingBalance.orEmpty(),
                                senderAddress = senderDisplay,
                                rawMessage = rawBody,
                                sim = cardSim,
                                status = WalletOperationStatus.PENDING,
                                failureReason = "",
                                timestamp = effectiveTimestamp
                            )
                        )
                        when (claim) {
                            WalletClaimResult.Claimed -> {
                                var combinedLoanCardMsg: String? = null
                                val suffix = if (activeLoan != null && loanDeductedPlanned > 0) {
                                    val outcome = LoanManager.applyDeductionForReference(
                                        context = app,
                                        phone = subscriber.phone,
                                        refId = "wallet:$transferUid",
                                        purchaseAmount = loanDeductedPlanned
                                    )
                                    val logNote = buildString {
                                        append("خصم ${outcome.deductedAmount} ريال وسداد كامل السلفة + إرسال كرت $deliveryCategory ريال")
                                        if (leftoverCredit > 0) append(" • فائض محفوظ: $leftoverCredit ريال")
                                    }
                                    val opLogId = OperationLog.start(app, outcome.deductedAmount, subscriber.phone, cardNumber, "wallet:$operationUid", cardSim)
                                    OperationLog.finish(app, opLogId, true, logNote)
                                    combinedLoanCardMsg = LoanManager.buildCardWithLoanDeductionSms(
                                        context = app,
                                        cardAmount = deliveryCategory,
                                        cardNumber = cardNumber,
                                        deductedLoanAmount = outcome.deductedAmount,
                                        phone = subscriber.phone,
                                        remainingCredit = leftoverCredit
                                    )
                                    ""
                                } else {
                                    SubscriberCreditManager.buildCreditCardSuffix(
                                        context = app,
                                        remainingCredit = leftoverCredit,
                                        phone = subscriber.phone,
                                        cardAmount = deliveryCategory
                                    )
                                }

                                if (inCreditFlow && (priorCredit > 0 || leftoverCredit > 0)) {
                                    val creditNote = buildString {
                                        if (priorCredit > 0) {
                                            append("تجميع رصيد دائن ($priorCredit ريال) + تحويل ($transferAfterLoan ريال) -> صرف كرت $deliveryCategory ريال")
                                        } else {
                                            append("صرف كرت $deliveryCategory ريال")
                                        }
                                        if (leftoverCredit > 0) {
                                            append(" • فائض محفوظ: $leftoverCredit ريال")
                                        } else if (priorCredit > 0) {
                                            append(" • الرصيد الدائن: 0 ريال")
                                        }
                                    }
                                    SubscriberCreditManager.settleCombinedForReference(
                                        context = app,
                                        phone = subscriber.phone,
                                        refId = "wallet:$transferUid",
                                        transferAfterLoan = transferAfterLoan,
                                        deliveredCardAmount = deliveryCategory,
                                        sim = cardSim,
                                        note = creditNote
                                    )
                                    if (activeLoan == null) {
                                        val opLogId = OperationLog.start(app, deliveryCategory, subscriber.phone, cardNumber, "wallet:$operationUid", cardSim)
                                        OperationLog.finish(app, opLogId, true, creditNote)
                                    }
                                }

                                claimedDispatch = PendingDispatch(
                                    walletName = wallet.name,
                                    subscriberName = subscriber.extractedName,
                                    subscriberPhone = subscriber.phone,
                                    cardCategory = deliveryCategory,
                                    cardNumber = cardNumber,
                                    cardSim = cardSim,
                                    resolvedSubscriptionId = resolvedSubId,
                                    operationUid = operationUid,
                                    noticeMessage = combinedLoanCardMsg,
                                    messageSuffix = suffix
                                )
                                break
                            }
                            WalletClaimResult.DuplicateTransfer -> {
                                Log.w(TAG, "Duplicate wallet transfer blocked atomically (uid=$transferUid)")
                                return true
                            }
                            WalletClaimResult.CardAlreadyReserved -> {
                                continue
                            }
                        }
                    }

                    if (claimedDispatch == null) {
                        db.claimAndRecordNonSendingOperation(
                            walletId = wallet.id,
                            transferUid = transferUid,
                            op = WalletOperation(
                                id = 0L,
                                operationUid = operationUid,
                                transferUid = transferUid,
                                walletId = wallet.id,
                                walletName = wallet.name,
                                subscriberName = subscriber.extractedName,
                                subscriberPhone = subscriber.phone,
                                transferAmount = parsed.amount,
                                cardCategory = deliveryCategory,
                                cardNumber = "",
                                remainingBalance = parsed.remainingBalance.orEmpty(),
                                senderAddress = senderDisplay,
                                rawMessage = rawBody,
                                sim = sim,
                                status = WalletOperationStatus.NO_CARD_FOUND,
                                failureReason = "جميع كروت فئة $deliveryCategory ريال محجوزة حالياً لعمليات أخرى قيد الإرسال",
                                timestamp = effectiveTimestamp
                            )
                        )
                        return true
                    }

                    claimedDispatch
                }
            }
        } ?: return true

        // Phase 2: Dispatch card SMS OUTSIDE AutoWalletGate.lock so SmsManager IPC never blocks other receivers.
        val sendResult = try {
            if (!dispatch.noticeMessage.isNullOrBlank()) {
                WalletSmsSender.sendNotice(
                    context = app,
                    phone = dispatch.subscriberPhone,
                    message = dispatch.noticeMessage,
                    subscriptionId = dispatch.resolvedSubscriptionId,
                    operationUid = dispatch.operationUid
                )
            } else {
                WalletSmsSender.sendCard(
                    context = app,
                    phone = dispatch.subscriberPhone,
                    card = dispatch.cardNumber,
                    amount = dispatch.cardCategory,
                    sim = dispatch.cardSim,
                    subscriptionId = dispatch.resolvedSubscriptionId,
                    operationUid = dispatch.operationUid,
                    messageSuffix = dispatch.messageSuffix
                )
            }
        } catch (e: Exception) {
            CardSendResult(false, e.localizedMessage ?: "تعذر إرسال رسالة الكرت؛ بقي الكرت في المخزون")
        }

        // Phase 3: If SmsManager submission itself threw immediately (no SMS queued),
        // mark FAILED and release the IN_FLIGHT card lock so the untouched card in CardStore stays available.
        if (!sendResult.success) {
            synchronized(AutoWalletGate.lock) {
                AutoWalletDb(app).use { db ->
                    db.finalizeOperationFailure(
                        operationUid = dispatch.operationUid,
                        failureReason = sendResult.error.ifBlank { "تعذر إرسال رسالة الكرت؛ بقي الكرت في المخزون" },
                        releaseCardLock = true
                    )
                }
            }
            Log.e(TAG, "Immediate SMS submit failure for ${dispatch.operationUid}: ${sendResult.error}")
        } else {
            Log.i(
                TAG,
                "Wallet card SMS submitted (awaiting send confirmation): wallet=${dispatch.walletName} sub=${dispatch.subscriberName} phone=${dispatch.subscriberPhone} cat=${dispatch.cardCategory}"
            )
        }

        return true
    }

    /**
     * Reconciles any PENDING wallet operations whose SMS sent confirmation never arrived
     * (e.g., process killed or device rebooted mid-send).
     *
     * @param forceAll true on device boot (all prior PENDING broadcasts are permanently lost);
     *                 false on normal app startup/resume (only marks sends older than 2 minutes).
     */
    fun reconcileInterruptedOperations(context: Context, forceAll: Boolean = false): Int {
        val app = context.applicationContext
        val staleBefore = if (forceAll) Long.MAX_VALUE else System.currentTimeMillis() - STALE_PENDING_TIMEOUT_MS
        return AutoWalletDb(app).use { db ->
            db.reconcileInterruptedOperations(staleBefore)
        }
    }

    /**
     * Resolves an EXACT in-stock card category and candidate cards matching [availableAmount].
     * Never auto-dispenses a smaller denomination when no exact category matches [availableAmount]
     * (e.g., 230 riyal after settling a 100-riyal loan from a 330-riyal transfer stays saved as
     * 230-riyal subscriber credit rather than auto-sending a 200-riyal card).
     */
    private fun findBestWalletCandidatesForPool(
        context: Context,
        db: AutoWalletDb,
        availableAmount: Int,
        preferredSim: Int
    ): Pair<Int, List<Pair<String, Int>>>? {
        if (availableAmount <= 0) return null
        val exact = listAvailableCandidateCards(context, db, availableAmount, preferredSim)
        return if (exact.isNotEmpty()) availableAmount to exact else null
    }

    /**
     * Returns all candidate available cards of the EXACT requested category from CardStore
     * without removing any card from disk. Excludes sold cards, globally allocated cards,
     * and all reserved/consumed/ambiguous cards in AutoWallet.
     */
    private fun listAvailableCandidateCards(
        context: Context,
        db: AutoWalletDb,
        category: Int,
        preferredSim: Int
    ): List<Pair<String, Int>> {
        val lockedInDb = db.getAllLockedCardNumbers()
        val lockedMirror = AutoWalletCardLock.allLockedCards(context)
        val simOrder = if (preferredSim == SimRouting.SIM2) listOf(SimRouting.SIM2, SimRouting.SIM1)
        else listOf(SimRouting.SIM1, SimRouting.SIM2)

        val candidates = mutableListOf<Pair<String, Int>>()
        val seen = mutableSetOf<String>()
        for (candidateSim in simOrder) {
            if (!CardStore.categories(context, candidateSim).contains(category)) continue
            CardStore.cards(context, category, candidateSim).forEach { rawCard ->
                val card = rawCard.trim()
                if (card.isNotEmpty() &&
                    card !in seen &&
                    card !in lockedInDb &&
                    card !in lockedMirror &&
                    !CardStore.isCardAllocatedOrSold(context, card)
                ) {
                    seen.add(card)
                    candidates.add(card to candidateSim)
                }
            }
        }
        return candidates
    }

    fun resolveDefaultSubscriptionId(intentSubscriptionId: Int?): Int {
        return intentSubscriptionId ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
    }
}

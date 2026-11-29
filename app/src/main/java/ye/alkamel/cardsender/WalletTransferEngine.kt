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
 * Strictly enforces all protection rules:
 * 1. Ignores SMS from unregistered senders.
 * 2. Respects each wallet's independent enabled/disabled state.
 * 3. Validates incoming SMS strictly against the wallet's saved message template.
 * 4. Deduplicates every transfer using a persistent SHA-256 transfer UID.
 * 5. Never sends a card if subscriber name is not registered in the same wallet.
 * 6. Uses the app's existing CardStore inventory with exact denomination matching only.
 * 7. Never deletes a card from CardStore until WalletSmsSentReceiver confirms RESULT_OK.
 * 8. Logs every successful, failed, and out-of-stock transfer attempt.
 */
object WalletTransferEngine {

    private const val TAG = "AlKamelAutoWallet"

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

        return synchronized(AutoWalletGate.lock) {
            val db = AutoWalletDb(app)
            try {
                // 1. Identify wallet strictly by registered sender address.
                val wallet = db.findWalletBySender(originating, displayOriginating)
                    ?: return@synchronized false

                // 2. Respect wallet's independent enable/disable toggle.
                if (!wallet.enabled) {
                    Log.i(TAG, "Wallet '${wallet.name}' is disabled; ignoring SMS from $originating")
                    return@synchronized true
                }

                // 3. Strictly verify incoming message matches this wallet's transfer template.
                val parsed = WalletMessageParser.parseIncoming(wallet.sampleMessage, rawBody)
                if (parsed == null) {
                    Log.d(TAG, "SMS from '${wallet.senderAddress}' did not match wallet transfer format; ignored")
                    return@synchronized true
                }

                // 4. Create unique transfer UID & atomically prevent duplicate processing (even after restarts).
                val effectiveTimestamp = if (smsTimestamp > 0L) smsTimestamp else System.currentTimeMillis()
                val transferUid = WalletMessageParser.computeTransferUid(
                    walletId = wallet.id,
                    normalizedSender = wallet.normalizedSender,
                    parsed = parsed,
                    rawBody = rawBody,
                    smsTimestamp = smsTimestamp
                )
                if (!db.tryClaimTransferUid(transferUid, wallet.id)) {
                    Log.w(TAG, "Duplicate wallet transfer ignored (uid=$transferUid, wallet=${wallet.name})")
                    return@synchronized true
                }

                val operationUid = UUID.randomUUID().toString()
                val cardCategory = parsed.cardCategory ?: 0

                // 5. Match extracted payer name against subscribers registered INSIDE THIS SAME WALLET.
                val subscriber = db.findSubscriberByName(wallet.id, parsed.normalizedName)
                if (subscriber == null) {
                    db.insertOperation(
                        WalletOperation(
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
                            senderAddress = originating.ifBlank { displayOriginating },
                            rawMessage = rawBody,
                            sim = sim,
                            status = WalletOperationStatus.FAILED,
                            failureReason = "اسم المحوّل «${parsed.senderName}» غير مسجل في مشتركي محفظة «${wallet.name}»",
                            timestamp = effectiveTimestamp
                        )
                    )
                    Log.w(TAG, "Unregistered subscriber '${parsed.senderName}' in wallet '${wallet.name}'; no card sent")
                    return@synchronized true
                }

                // 6. Validate exact integer card denomination (never send a different denomination).
                if (cardCategory <= 0) {
                    val amountFormatted = String.format(Locale.US, "%.2f", parsed.amount)
                    db.insertOperation(
                        WalletOperation(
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
                            senderAddress = originating.ifBlank { displayOriginating },
                            rawMessage = rawBody,
                            sim = sim,
                            status = WalletOperationStatus.NO_CARD_FOUND,
                            failureReason = "مبلغ الحوالة ($amountFormatted ريال) لا يطابق فئة كرت صحيحة",
                            timestamp = effectiveTimestamp
                        )
                    )
                    return@synchronized true
                }

                // 7. Find an available exact-category card directly from the app's existing CardStore
                //    WITHOUT deleting it yet! Prefer incoming SIM, fallback to other SIM only for the
                //    exact same category if incoming SIM has no stock.
                val picked = pickAvailableCardWithoutDeleting(app, db, cardCategory, sim)
                if (picked == null) {
                    db.insertOperation(
                        WalletOperation(
                            id = 0L,
                            operationUid = operationUid,
                            transferUid = transferUid,
                            walletId = wallet.id,
                            walletName = wallet.name,
                            subscriberName = subscriber.extractedName,
                            subscriberPhone = subscriber.phone,
                            transferAmount = parsed.amount,
                            cardCategory = cardCategory,
                            cardNumber = "",
                            remainingBalance = parsed.remainingBalance.orEmpty(),
                            senderAddress = originating.ifBlank { displayOriginating },
                            rawMessage = rawBody,
                            sim = sim,
                            status = WalletOperationStatus.NO_CARD_FOUND,
                            failureReason = "لا يوجد كرت متوفر في المخزون لفئة $cardCategory ريال",
                            timestamp = effectiveTimestamp
                        )
                    )
                    Log.w(TAG, "No stock for category $cardCategory in CardStore for '${subscriber.extractedName}'")
                    return@synchronized true
                }

                val (cardNumber, cardSim) = picked

                // Verify SEND_SMS permission before dispatching
                if (ContextCompat.checkSelfPermission(app, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
                    db.insertOperation(
                        WalletOperation(
                            id = 0L,
                            operationUid = operationUid,
                            transferUid = transferUid,
                            walletId = wallet.id,
                            walletName = wallet.name,
                            subscriberName = subscriber.extractedName,
                            subscriberPhone = subscriber.phone,
                            transferAmount = parsed.amount,
                            cardCategory = cardCategory,
                            cardNumber = cardNumber,
                            remainingBalance = parsed.remainingBalance.orEmpty(),
                            senderAddress = originating.ifBlank { displayOriginating },
                            rawMessage = rawBody,
                            sim = cardSim,
                            status = WalletOperationStatus.FAILED,
                            failureReason = "صلاحية إرسال الرسائل SMS غير ممنوحة؛ بقي الكرت في المخزون",
                            timestamp = effectiveTimestamp
                        )
                    )
                    return@synchronized true
                }

                // 8. Record PENDING operation (reserves this card in-flight so concurrent transfers
                //    cannot pick it, while keeping it physically inside CardStore until send confirmation).
                db.insertOperation(
                    WalletOperation(
                        id = 0L,
                        operationUid = operationUid,
                        transferUid = transferUid,
                        walletId = wallet.id,
                        walletName = wallet.name,
                        subscriberName = subscriber.extractedName,
                        subscriberPhone = subscriber.phone,
                        transferAmount = parsed.amount,
                        cardCategory = cardCategory,
                        cardNumber = cardNumber,
                        remainingBalance = parsed.remainingBalance.orEmpty(),
                        senderAddress = originating.ifBlank { displayOriginating },
                        rawMessage = rawBody,
                        sim = cardSim,
                        status = WalletOperationStatus.PENDING,
                        failureReason = "",
                        timestamp = effectiveTimestamp
                    )
                )

                // 9. Dispatch card SMS to subscriber's saved mobile number.
                val sendResult = WalletSmsSender.sendCard(
                    context = app,
                    phone = subscriber.phone,
                    card = cardNumber,
                    amount = cardCategory,
                    sim = cardSim,
                    subscriptionId = subscriptionId,
                    operationUid = operationUid
                )

                if (!sendResult.success) {
                    // Submission threw an immediate error -> card stays untouched in CardStore!
                    db.updateOperationResult(
                        operationUid = operationUid,
                        status = WalletOperationStatus.FAILED,
                        failureReason = sendResult.error.ifBlank { "تعذر إرسال رسالة الكرت؛ بقي الكرت في المخزون" }
                    )
                    Log.e(TAG, "Immediate SMS submit failure for $operationUid: ${sendResult.error}")
                } else {
                    Log.i(
                        TAG,
                        "Wallet card SMS submitted (awaiting send confirmation): wallet=${wallet.name} sub=${subscriber.extractedName} phone=${subscriber.phone} cat=$cardCategory"
                    )
                }

                true
            } finally {
                db.close()
            }
        }
    }

    /**
     * Looks up the first available card of the EXACT requested category from CardStore
     * without removing it from disk. Excludes already-sold cards and in-flight PENDING cards.
     */
    private fun pickAvailableCardWithoutDeleting(
        context: Context,
        db: AutoWalletDb,
        category: Int,
        preferredSim: Int
    ): Pair<String, Int>? {
        val soldCards = CardStore.sales(context).map { it.card }.toSet()
        val simOrder = if (preferredSim == SimRouting.SIM2) listOf(SimRouting.SIM2, SimRouting.SIM1)
        else listOf(SimRouting.SIM1, SimRouting.SIM2)

        for (candidateSim in simOrder) {
            if (!CardStore.categories(context, candidateSim).contains(category)) continue
            val inFlight = db.getInFlightReservedCards(candidateSim, category)
            val available = CardStore.cards(context, category, candidateSim)
                .firstOrNull { card -> card.isNotBlank() && card !in soldCards && card !in inFlight }
            if (available != null) {
                return available to candidateSim
            }
        }
        return null
    }

    fun resolveDefaultSubscriptionId(intentSubscriptionId: Int?): Int {
        return intentSubscriptionId ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
    }
}

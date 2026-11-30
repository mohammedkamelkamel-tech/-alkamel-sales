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
        val operationUid: String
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

                // 7. Find candidate exact-category cards from CardStore WITHOUT deleting them.
                //    Excludes sold cards, globally allocated cards, and all reserved/consumed wallet cards.
                val candidates = listAvailableCandidateCards(app, db, cardCategory, sim)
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
                            cardCategory = cardCategory,
                            cardNumber = "",
                            remainingBalance = parsed.remainingBalance.orEmpty(),
                            senderAddress = senderDisplay,
                            rawMessage = rawBody,
                            sim = sim,
                            status = WalletOperationStatus.NO_CARD_FOUND,
                            failureReason = "لا يوجد كرت متوفر في المخزون لفئة $cardCategory ريال",
                            timestamp = effectiveTimestamp
                        )
                    )
                    Log.w(TAG, "No stock for category $cardCategory in CardStore for '${subscriber.extractedName}'")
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
                            cardCategory = cardCategory,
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

                // 9. Atomically claim transfer UID + reserve card IN_FLIGHT + insert PENDING operation
                //    in a single SQLite transaction. If a candidate is already reserved, roll back and try next.
                var claimedDispatch: PendingDispatch? = null
                for ((cardNumber, cardSim) in candidates) {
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
                            cardCategory = cardCategory,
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
                            claimedDispatch = PendingDispatch(
                                walletName = wallet.name,
                                subscriberName = subscriber.extractedName,
                                subscriberPhone = subscriber.phone,
                                cardCategory = cardCategory,
                                cardNumber = cardNumber,
                                cardSim = cardSim,
                                operationUid = operationUid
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
                            cardCategory = cardCategory,
                            cardNumber = "",
                            remainingBalance = parsed.remainingBalance.orEmpty(),
                            senderAddress = senderDisplay,
                            rawMessage = rawBody,
                            sim = sim,
                            status = WalletOperationStatus.NO_CARD_FOUND,
                            failureReason = "جميع كروت فئة $cardCategory ريال محجوزة حالياً لعمليات أخرى قيد الإرسال",
                            timestamp = effectiveTimestamp
                        )
                    )
                    return true
                }

                claimedDispatch
            }
        } ?: return true

        // Phase 2: Dispatch card SMS OUTSIDE AutoWalletGate.lock so SmsManager IPC never blocks other receivers.
        val sendResult = try {
            val sendRoute = SimRouting.resolveForSending(app, dispatch.cardSim, subscriptionId)
            if (!sendRoute.isValid) {
                CardSendResult(false, sendRoute.errorMessage ?: "تعذر تحديد الشريحة الصحيحة للإرسال؛ بقي الكرت في المخزون")
            } else {
                WalletSmsSender.sendCard(
                    context = app,
                    phone = dispatch.subscriberPhone,
                    card = dispatch.cardNumber,
                    amount = dispatch.cardCategory,
                    sim = dispatch.cardSim,
                    subscriptionId = sendRoute.subscriptionId,
                    operationUid = dispatch.operationUid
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

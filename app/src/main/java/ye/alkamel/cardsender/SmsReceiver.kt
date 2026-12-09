package ye.alkamel.cardsender

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.telephony.SmsManager
import android.telephony.SmsMessage
import android.util.Log
import androidx.core.content.ContextCompat
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.regex.Pattern

class SmsReceiver : BroadcastReceiver() {
    companion object {
        private const val TAG = "AlKamelCardSender"
        private val executor = Executors.newSingleThreadExecutor()
        private val phonePattern = Pattern.compile("""(?<!\d)(7\d{8})(?!\d)""")
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "android.provider.Telephony.SMS_RECEIVED") return
        val app = context.applicationContext
        val pendingResult = goAsync()
        if (pendingResult == null) {
            // Direct invocation (e.g. unit tests)
            try {
                CardStore.initializeFiles(app)
                process(app, intent)
            } catch (e: Exception) {
                Log.e(TAG, "SMS processing error", e)
            }
            return
        }
        executor.execute {
            val wakeLock = BackgroundWakeLock.acquire(app, "alkamel:sms_receiver", 30_000L)
            try {
                CardStore.initializeFiles(app)
                process(app, intent)
            } catch (e: Exception) {
                Log.e(TAG, "SMS processing error", e)
            } finally {
                BackgroundWakeLock.release(wakeLock)
                pendingResult.finish()
            }
        }
    }

    private fun process(context: Context, intent: Intent) {
        val bundle: Bundle = intent.extras ?: return
        val pdus = bundle.get("pdus") as? Array<*> ?: return
        val format = bundle.getString("format")
        val messages = pdus.mapNotNull {
            try { SmsMessage.createFromPdu(it as ByteArray, format) } catch (_: Exception) { null }
        }
        if (messages.isEmpty()) return

        val originating = messages.firstOrNull()?.originatingAddress?.trim().orEmpty()
        val displayOriginating = messages.firstOrNull()?.displayOriginatingAddress?.trim().orEmpty()
        val rawBody = messages.joinToString("") { it.messageBody ?: "" }.trim()
        if (rawBody.isBlank()) return
        val smsTimestamp = messages.firstOrNull()?.timestampMillis ?: 0L
        // Normalize Arabic-Indic and Eastern Arabic-Indic numerals before parsing.
        val body = normalizeSmsText(normalizeDigits(rawBody))

        val rawSubId = SimRouting.subscriptionIdFromIntent(intent)
        val explicitSlotSim = SimRouting.explicitSlotSimFromIntent(intent)
        if (rawSubId != null && explicitSlotSim != null) {
            SimRouting.rememberIncomingIntentBinding(context, explicitSlotSim, rawSubId)
        }
        // Keep the foreground service alive when woken by an incoming SMS while UI is closed.
        if (AlKamelBackgroundService.shouldRun(context)) {
            AlKamelBackgroundService.startIfEnabled(context)
        }
        val resolvedSim = SimRouting.simFromIntent(context, intent)
            ?: rawSubId?.let { SimRouting.simFromSubscriptionId(context, it) }
        val resolvedSubId = rawSubId ?: resolvedSim?.let { sim ->
            SimRouting.resolveSubscriptionForSim(context, sim)
                .takeIf { it.isValid && it.subscriptionId != android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID }
                ?.subscriptionId
        }

        // Customer-initiated loan request. This branch is deliberately handled before
        // wallet sender validation because the SMS originates from the subscriber.
        if (body.equals("سلفني", ignoreCase = true) || body.equals("سلفني ", ignoreCase = true)) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) return
            val sim = resolvedSim ?: return
            val subscriptionId = resolvedSubId ?: return
            handleLoanRequest(context, originating, subscriptionId, sim)
            return
        }

        // Quiz & Prizes («المسابقة والجوائز»): strictly intercepts subscriber SMS starting
        // with «ج» + digits while an active question is open; ignores all other messages.
        val contestResult = ContestManager.handleIncomingSms(
            context = context,
            senderRaw = originating,
            rawBody = rawBody,
            sim = resolvedSim ?: SimRouting.SIM1,
            subscriptionId = resolvedSubId ?: android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID
        )
        if (contestResult.handled) {
            return
        }

        // Independent Auto Wallets & Automatic Transfers module.
        // Only intercepts SMS whose sender is explicitly registered in AutoWalletDb;
        // returns false for all other senders so existing Jaib/Jawali flow remains untouched.
        if (WalletTransferEngine.handleIncomingSms(
                context = context,
                originating = originating,
                displayOriginating = displayOriginating,
                rawBody = rawBody,
                smsTimestamp = smsTimestamp,
                sim = resolvedSim ?: SimRouting.SIM1,
                subscriptionId = WalletTransferEngine.resolveDefaultSubscriptionId(resolvedSubId)
            )
        ) {
            return
        }

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) return

        val sim = resolvedSim ?: run {
            Log.w(TAG, "Incoming SMS SIM could not be determined; ignored")
            return
        }
        val subscriptionId = resolvedSubId ?: run {
            Log.w(TAG, "Incoming SMS subscriptionId could not be determined; ignored")
            return
        }

        val senderHint = when {
            isTrustedSender(originating) -> normalizeSender(originating)
            isTrustedSender(displayOriginating) -> normalizeSender(displayOriginating)
            else -> return
        }

        // منع معالجة نفس رسالة SMS مرتين، وهو أهم إجراء لمنع إرسال كرتين بسبب
        // تكرار بث الرسالة من النظام أو إعادة تسليم الـ Intent.
        val fingerprint = fingerprint(originating, displayOriginating, smsTimestamp, body, sim)

        val lower = body.lowercase()
        val isJawali = senderHint == "jawali"
        val isJaib = senderHint == "jaib"
        // Automatic dispatch is limited to Jaib and Jawali. Custom sender/format settings
        // remain available in the UI but cannot authorize automatic card delivery.
        if (!isJawali && !isJaib) {
            Log.d(TAG, "Ignoring non-Jaib/Jawali sender: $senderHint")
            return
        }
        val transactionLike = lower.contains("تحويل") || lower.contains("استلمت") ||
            lower.contains("اضيف") || lower.contains("أضيف") || lower.contains("yer") ||
            lower.contains("ريال") || lower.contains("مبلغ") || lower.contains("وصل")
        if (!transactionLike) return

        // Categories are SIM-specific. A denomination configured on SIM2 must not
        // be inferred from SIM1 (or vice versa).
        val categories = CardStore.categories(context, sim)
        val configuredAmounts = categories.sortedDescending().joinToString("|") { Pattern.quote(it.toString()) }
        val amountMatch = if (configuredAmounts.isNotBlank())
            Pattern.compile("""(?<!\d)($configuredAmounts)(?!\d)""").matcher(body)
        else null
        val configuredAmount = amountMatch?.let { if (it.find()) it.group(1)?.toIntOrNull() else null }
        val amount = extractTransferAmount(body) ?: configuredAmount
        if (amount == null || amount <= 0) {
            OperationLog.review(context, 0, "غير محدد", "لم يتضح مبلغ التحويل من الرسالة", body, sim)
            Log.w(TAG, "SMS saved for manual review: amount unclear")
            return
        }

        val phoneMatches = phonePattern.matcher(body)
        val phones = mutableListOf<String>()
        while (phoneMatches.find()) {
            phoneMatches.group(1)?.let { phones.add(it) }
        }

        // Jaib can send a short alternate ID instead of a full phone number; resolve it through the app's mapping.
        val alternate = if (isJaib) findAlternateDestination(context, body, sim) else null
        val destination = if (isJaib) {
            val fullNumber = phones.lastOrNull { it.length >= 9 }
            fullNumber ?: alternate
        } else {
            phones.firstOrNull { it.length >= 9 }
        }

        if (destination.isNullOrBlank()) {
            val reason = if (isJaib) "رقم المستفيد مفقود أو الرقم البديل غير مسجل" else "رقم المستفيد غير واضح"
            OperationLog.review(context, amount, "غير محدد", reason, body, sim)
            Log.w(TAG, "SMS saved for manual review: destination unclear")
            return
        }

        // فحص التكرار أولاً بعد التطبيع وتحديد الشريحة والمستفيد حتى لا يُعاد
        // معالجة أو تنبيه رسالة مكررة من الشبكة.
        if (wasAlreadyProcessed(context, fingerprint)) {
            Log.w(TAG, "Duplicate SMS ignored: $fingerprint")
            return
        }

        // Isolated Delayed-Transfers guard («الحوالات المتأخرة»):
        // Only intercepts when this subscriber already has an active manual card dispatch
        // recorded in «الحوالات المتأخرة». Does nothing at all for all other subscribers.
        if (DelayedTransferManager.interceptIfGuarded(
                context = context,
                phone = destination,
                amount = amount,
                sim = sim,
                subscriptionId = subscriptionId,
                senderLabel = if (isJaib) "محفظة جيب (Jaib)" else "محفظة جوالي (Jawali)",
                rawBody = rawBody,
                fingerprint = "sms:$fingerprint",
                receivedAtMillis = if (smsTimestamp > 0L) smsTimestamp else System.currentTimeMillis()
            )
        ) {
            SmsDedup.markProcessed(context, fingerprint)
            return
        }

        // A low-value transfer for which this SIM has no matching denomination
        // or no card in stock receives one configurable notice per resolved mobile,
        // EXCEPT when the subscriber has an active loan or a saved credit balance
        // (both must be routed to CardQueueProcessor to settle/accumulate cleanly).
        val activeLoan = LoanManager.active(context, destination)
        val savedCredit = SubscriberCreditManager.balance(context, destination)
        val activeLoanAmount = activeLoan?.effectiveRemaining?.takeIf { it > 0 } ?: LoanManager.LOAN_AMOUNT
        val expectedDeliveryAmount = if (activeLoan != null) {
            (amount - activeLoanAmount).coerceAtLeast(0)
        } else {
            amount
        }
        val stockAvailable = expectedDeliveryAmount == 0 ||
            (categories.contains(expectedDeliveryAmount) && CardStore.count(context, expectedDeliveryAmount, sim) > 0)
        // With an outstanding loan or saved credit balance, always queue the transaction:
        // the queue processor settles debt, saves any surplus as credit without pending/SMS,
        // or combines saved credit + transfer to deliver the completed card automatically.
        if (!stockAvailable && activeLoan == null && savedCredit <= 0) {
            if (amount < 500 && UnavailableCardManager.isEnabled(context)) {
                UnavailableCardManager.sendOnce(context, destination, amount, sim, subscriptionId, amount)
            } else {
                val reason = if (amount >= 500) "لا توجد فئة/كرت مطابق؛ لم يُرسل إشعار لأن المبلغ 500 ريال أو أكثر"
                    else "لا توجد فئة/كرت مطابق، وخدمة إشعار الكروت غير المتوفرة متوقفة"
                OperationLog.review(context, amount, destination, reason, body, sim)
            }
            SmsDedup.markProcessed(context, fingerprint)
            return
        }

        // لا نرسل مباشرة من مستقبل الرسائل.
        // نضع عملية البيع في طابور دائم أولاً، ثم يتولى المعالج إرسالها بالتسلسل.
        // هذا يمنع فقدان الحوالة أثناء وضع الصيانة ويمنع تداخل عمليتي إرسال.
        val queued = PendingQueue.enqueue(
            context,
            fingerprint,
            amount,
            destination,
            sim,
            subscriptionId
        )
        if (!queued) {
            Log.w(TAG, "Duplicate/pending SMS ignored: $fingerprint")
            return
        }

        Log.i(
            TAG,
            "Sale queued: sim=${SimRouting.label(sim)} amount=$amount phone=$destination"
        )
        // Drain the queue synchronously BEFORE goAsync().finish() returns so Android/MIUI
        // cannot freeze or kill the process while the UI is closed.
        CardQueueProcessor.processBlocking(context)
        if (ServiceControl.isEnabled(context) &&
            PendingQueue.pending(context).any { it.state == "QUEUED" || it.state == "RETRYABLE" }
        ) {
            CardQueueFlushWorker.schedule(context)
        }
    }

    private fun handleLoanRequest(context: Context, sender: String, subscriptionId: Int, sim: Int) {
        val phone = LoanManager.normalizePhone(sender)
        // Disabling the service blocks only NEW loan issuance. Existing loans are
        // still collected by CardQueueProcessor during normal purchases.
        if (!LoanManager.isServiceEnabled(context)) {
            if (SalafniMessageTemplates.isEnabled(context, SalafniMessageTemplateKey.SERVICE_DISABLED)) {
                sendPlainReply(
                    context,
                    sender,
                    sim,
                    subscriptionId,
                    SalafniMessageTemplates.formatServiceDisabled(context, phone)
                )
            }
            return
        }
        val eligibility = LoanManager.eligibility(context, phone)
        if (!eligibility.eligible) {
            val isAlreadyHasLoan = eligibility.reason.contains("سلفة")
            val templateKey = if (isAlreadyHasLoan) {
                SalafniMessageTemplateKey.ALREADY_HAS_LOAN
            } else {
                SalafniMessageTemplateKey.NOT_ELIGIBLE_PURCHASES
            }
            if (SalafniMessageTemplates.isEnabled(context, templateKey)) {
                val message = if (isAlreadyHasLoan) {
                    SalafniMessageTemplates.formatAlreadyHasLoan(
                        context = context,
                        phone = phone,
                        activeLoan = LoanManager.active(context, phone)
                    )
                } else {
                    SalafniMessageTemplates.formatNotEligiblePurchases(
                        context = context,
                        phone = phone,
                        currentPurchases = eligibility.count
                    )
                }
                sendPlainReply(context, sender, sim, subscriptionId, message)
            }
            return
        }
        if (!SalafniMessageTemplates.isEnabled(context, SalafniMessageTemplateKey.CARD_DISPATCH)) {
            Log.i(TAG, "Skipped automatic Salafni card dispatch: CARD_DISPATCH template is disabled")
            return
        }
        val sendRoute = SimRouting.resolveForSending(context, sim, subscriptionId)
        if (!sendRoute.isValid) {
            Log.w(TAG, "Loan request skipped before card draw: ${sendRoute.errorMessage}")
            return
        }
        val effectiveSim = sendRoute.sim
        val effectiveSubId = sendRoute.subscriptionId
        val loanId = LoanManager.createPending(context, phone, effectiveSim)
        if (loanId == null) {
            if (SalafniMessageTemplates.isEnabled(context, SalafniMessageTemplateKey.REQUEST_IN_PROGRESS)) {
                sendPlainReply(
                    context,
                    sender,
                    effectiveSim,
                    effectiveSubId,
                    SalafniMessageTemplates.formatRequestInProgress(context, phone)
                )
            }
            return
        }
        val card = CardStore.takeFirstCard(context, LoanManager.LOAN_AMOUNT, effectiveSim)
        if (card.isNullOrBlank()) {
            LoanManager.finishRequest(context, loanId, false)
            if (SalafniMessageTemplates.isEnabled(context, SalafniMessageTemplateKey.OUT_OF_STOCK)) {
                sendPlainReply(
                    context,
                    sender,
                    effectiveSim,
                    effectiveSubId,
                    SalafniMessageTemplates.formatOutOfStock(context, phone, LoanManager.LOAN_AMOUNT)
                )
            }
            return
        }
        LoanManager.attachCard(context, loanId, card)
        try {
            val message = SalafniMessageTemplates.formatLoanCardDispatch(
                context = context,
                phone = phone,
                amount = LoanManager.LOAN_AMOUNT,
                cardNumber = card
            )
            val manager = SimRouting.smsManagerForSubscription(context, effectiveSubId)
            val parts = manager.divideMessage(message)
            val sentIntents = ArrayList<android.app.PendingIntent>(parts.size)
            parts.indices.forEach { partIndex ->
                val callback = Intent(context, LoanSmsSentReceiver::class.java).apply {
                    action = "${StorageConstants.ACTION_PREFIX}.LOAN_SENT.$loanId.$partIndex"
                    putExtra("loan_id", loanId)
                    putExtra("loan_phone", phone)
                    putExtra("loan_card", card)
                    putExtra("loan_sim", effectiveSim)
                    putExtra("loan_amount", LoanManager.LOAN_AMOUNT)
                    putExtra(LoanSmsSentReceiver.EXTRA_PART_INDEX, partIndex)
                    putExtra(LoanSmsSentReceiver.EXTRA_PART_COUNT, parts.size)
                }
                sentIntents.add(
                    android.app.PendingIntent.getBroadcast(
                        context,
                        ("$loanId:$partIndex").hashCode(),
                        callback,
                        android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                    )
                )
            }
            if (parts.size == 1) {
                manager.sendTextMessage(sender, null, message, sentIntents[0], null)
            } else {
                manager.sendMultipartTextMessage(sender, null, ArrayList(parts), sentIntents, null)
            }
        } catch (e: Exception) {
            LoanManager.finishRequest(context, loanId, false)
            if (SalafniMessageTemplates.isEnabled(context, SalafniMessageTemplateKey.SEND_FAILED)) {
                sendPlainReply(
                    context,
                    sender,
                    effectiveSim,
                    effectiveSubId,
                    SalafniMessageTemplates.formatSendFailed(context, phone, LoanManager.LOAN_AMOUNT)
                )
            }
            Log.e(TAG, "Loan send submission failed", e)
        }
    }

    private fun sendPlainReply(context: Context, phone: String, sim: Int, subscriptionId: Int, message: String) {
        if (message.isBlank()) return
        try {
            val route = SimRouting.resolveForSending(context, sim, subscriptionId)
            if (!route.isValid) {
                Log.w(TAG, "Skipped plain reply due to unresolved SIM route: ${route.errorMessage}")
                return
            }
            val smsManager = SimRouting.smsManagerForSubscription(context, route.subscriptionId)
            val parts = smsManager.divideMessage(message)
            if (parts.size <= 1) {
                smsManager.sendTextMessage(phone, null, message, null, null)
            } else {
                smsManager.sendMultipartTextMessage(phone, null, ArrayList(parts), null, null)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unable to send loan reply", e)
        }
    }

    internal fun extractTransferAmount(body: String): Int? {
        val afterKeyword = Pattern.compile(
            """(?:مبلغ|قيمة|تحويل|حول(?:ت)?|استلمت|وصل(?:ني|ك)?|اضيف|ايداع)\s*(?:هو|قد|بمبلغ|لحسابك)?\s*[:：-]?\s*(\d{1,3}(?:,\d{3})+|\d{1,7})(?:\.(\d{1,2}))?(?![\d.])""",
            Pattern.CASE_INSENSITIVE
        )
        afterKeyword.matcher(body).let { matcher ->
            while (matcher.find()) {
                val parsed = parseWholeTransferAmount(matcher.group(1), matcher.group(2))
                if (parsed != null && parsed > 0) return parsed
            }
        }
        val suffix = Pattern.compile(
            """(?<![\d.,])(\d{1,3}(?:,\d{3})+|\d{1,7})(?:\.(\d{1,2}))?\s*(?:ريال\s*يمني|ريال|ريالات|ر\.?\s*ي\.?|yer)(?![a-zA-Z])""",
            Pattern.CASE_INSENSITIVE
        )
        suffix.matcher(body).let { matcher ->
            while (matcher.find()) {
                val parsed = parseWholeTransferAmount(matcher.group(1), matcher.group(2))
                if (parsed != null && parsed > 0) return parsed
            }
        }
        return null
    }

    private fun parseWholeTransferAmount(wholePart: String?, fractionPart: String?): Int? {
        if (wholePart.isNullOrBlank()) return null
        if (!fractionPart.isNullOrBlank() && fractionPart.any { it != '0' }) return null
        return wholePart.replace(",", "").toIntOrNull()?.takeIf { it > 0 }
    }

    private fun normalizeSmsText(value: String): String {
        return value
            // Arabic hamza/alif variants should not change keyword matching.
            .replace(Regex("[أإآٱ]"), "ا")
            // Providers sometimes insert a hyphen before the beneficiary number.
            .replace(Regex("[-‐‑‒–—−]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun normalizeDigits(value: String): String = buildString(value.length) {
        value.forEach { ch ->
            append(when (ch) {
                in '\u0660'..'\u0669' -> ('0'.code + (ch.code - '\u0660'.code)).toChar()
                in '\u06F0'..'\u06F9' -> ('0'.code + (ch.code - '\u06F0'.code)).toChar()
                else -> ch
            })
        }
    }

    private fun fingerprint(originating: String, displayOriginating: String, timestamp: Long, body: String, sim: Int): String {
        val raw = "$originating|$displayOriginating|$timestamp|$body|sim=$sim"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun wasAlreadyProcessed(context: Context, fingerprint: String): Boolean {
        val prefs = context.getSharedPreferences(StorageConstants.PREF_PROCESSED_SMS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val window = 7L * 24L * 60L * 60L * 1000L
        val all = prefs.all
        val editor = prefs.edit()
        all.forEach { (key, value) ->
            val time = value as? Long
            if (time == null || now - time > window) editor.remove(key)
        }
        val previous = prefs.getLong(fingerprint, 0L)
        editor.apply()
        return previous > 0L && now - previous <= window
    }

    private fun markProcessed(context: Context, fingerprint: String) {
        context.getSharedPreferences(StorageConstants.PREF_PROCESSED_SMS, Context.MODE_PRIVATE)
            .edit()
            .putLong(fingerprint, System.currentTimeMillis())
            .apply()
    }

    private fun normalizeSender(sender: String): String {
        return sender.trim().lowercase().replace(" ", "").replace("-", "")
    }

    private fun isTrustedSender(sender: String): Boolean {
        return normalizeSender(sender) == "jaib" || normalizeSender(sender) == "jawali"
    }

    private fun findAlternateDestination(context: Context, body: String, sim: Int): String? {
        val fromIndex = body.lastIndexOf("من")
        if (fromIndex < 0) return null

        val tail = body.substring(fromIndex + 2)
        val numberPattern = Pattern.compile("""(?<!\d)(\d{4,12})(?!\d)""")
        val matcher = numberPattern.matcher(tail)
        var alternate: String? = null
        while (matcher.find()) alternate = matcher.group(1)

        if (alternate.isNullOrBlank()) return null
        val phone = ContactMap.getPhone(context, alternate, sim)
        Log.d(TAG, "Jaib alternate destination: " + alternate + " -> " + (phone ?: "NOT_MAPPED"))
        return phone
    }

    private data class SendResult(val success: Boolean, val error: String = "")

    private fun sendSms(context: Context, phone: String, card: String, amount: Int, subscriptionId: Int): SendResult {
        return try {
            val resolvedSim = SimRouting.simFromSubscriptionId(context, subscriptionId) ?: SimRouting.SIM1
            val savedTemplate = CardMessageTemplates.loadForSim(context, resolvedSim)
            val message = CardMessageTemplates.formatCardSms(savedTemplate, amount, card)

            val smsManager = SimRouting.smsManagerForSubscription(context, subscriptionId)
            val parts = smsManager.divideMessage(message)
            if (parts.size == 1) smsManager.sendTextMessage(phone, null, message, null, null)
            else smsManager.sendMultipartTextMessage(phone, null, ArrayList(parts), null, null)
            SendResult(true)
        } catch (e: Exception) {
            Log.e(TAG, "SMS send failed", e)
            SendResult(false, e.message ?: "تعذر إرسال الرسالة")
        }
    }
}

// ALKAMEL_SMS_REVIEW_V1

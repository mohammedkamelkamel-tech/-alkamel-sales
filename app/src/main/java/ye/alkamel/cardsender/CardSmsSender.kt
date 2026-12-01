package ye.alkamel.cardsender

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log

/** Submits a card SMS and reports the device/network send result asynchronously. */
data class CardSendResult(val success: Boolean, val error: String = "")

/**
 * Single source of truth for loading and formatting SIM 1 / SIM 2 card SMS templates.
 * Preserves any non-blank user-saved custom template while gracefully falling back to
 * [StorageConstants.DEFAULT_CARD_SMS_TEMPLATE] when unset or blank.
 */
object CardMessageTemplates {
    const val DEFAULT_TEMPLATE: String = StorageConstants.DEFAULT_CARD_SMS_TEMPLATE
    const val MAX_LENGTH: Int = StorageConstants.MAX_CARD_SMS_TEMPLATE_LENGTH

    fun loadForSim(context: Context, sim: Int): String {
        val prefs = context.getSharedPreferences(StorageConstants.PREF_MESSAGE_SETTINGS, Context.MODE_PRIVATE)
        val simKey = if (SimRouting.normalizeSim(sim) == SimRouting.SIM2) "template_sim2" else "template_sim1"
        return prefs.getString(simKey, null)?.takeIf { it.isNotBlank() }
            ?: prefs.getString("template", null)?.takeIf { it.isNotBlank() }
            ?: DEFAULT_TEMPLATE
    }

    fun formatCardSms(
        rawTemplate: String,
        amount: Int,
        card: String,
        messageSuffix: String = ""
    ): String {
        val rendered = rawTemplate
            .replace("\\r\\n", "\n")
            .replace("\\n", "\n")
            .replace("{السعر}", amount.toString())
        val maxPrefix = (54 - card.length).coerceAtLeast(0)
        val safePrefix = safeTruncateUtf16(rendered, maxPrefix)
        return safePrefix + card + messageSuffix
    }

    private fun safeTruncateUtf16(value: String, maxChars: Int): String {
        if (maxChars <= 0) return ""
        if (value.length <= maxChars) return value
        // Avoid splitting a UTF-16 surrogate pair (such as the 👈 emoji) at the boundary.
        val end = if (Character.isHighSurrogate(value[maxChars - 1])) maxChars - 1 else maxChars
        return value.substring(0, end.coerceAtLeast(0))
    }
}

object CardSmsSender {
    fun send(
        context: Context,
        phone: String,
        card: String,
        amount: Int,
        subscriptionId: Int,
        queueId: String,
        messageSuffix: String = "",
        sim: Int? = null
    ): CardSendResult = try {
        val effectiveSim = sim?.let { SimRouting.normalizeSim(it) }
            ?: SimRouting.simFromSubscriptionId(context, subscriptionId)
            ?: SimRouting.SIM1
        val resolvedRoute = SimRouting.resolveForSending(context, effectiveSim, subscriptionId)
        if (!resolvedRoute.isValid) {
            CardSendResult(false, resolvedRoute.errorMessage ?: "تعذر تحديد الشريحة الصحيحة للإرسال")
        } else {
            val savedTemplate = CardMessageTemplates.loadForSim(context, resolvedRoute.sim)
            val message = CardMessageTemplates.formatCardSms(savedTemplate, amount, card, messageSuffix)
            sendTracked(context, phone, message, resolvedRoute.subscriptionId, queueId)
        }
    } catch (e: Exception) {
        Log.e("AlKamelCardSender", "SMS submission failed", e)
        CardSendResult(false, e.message ?: "تعذر إرسال الرسالة")
    }

    fun sendNotice(
        context: Context,
        phone: String,
        message: String,
        subscriptionId: Int,
        queueId: String,
        sim: Int? = null
    ): CardSendResult {
        val effectiveSim = sim?.let { SimRouting.normalizeSim(it) }
            ?: SimRouting.simFromSubscriptionId(context, subscriptionId)
            ?: SimRouting.SIM1
        val resolvedRoute = SimRouting.resolveForSending(context, effectiveSim, subscriptionId)
        if (!resolvedRoute.isValid) {
            return CardSendResult(false, resolvedRoute.errorMessage ?: "تعذر تحديد الشريحة الصحيحة للإرسال")
        }
        return sendTracked(context, phone, message, resolvedRoute.subscriptionId, queueId)
    }

    private fun sendTracked(
        context: Context,
        phone: String,
        message: String,
        subscriptionId: Int,
        queueId: String
    ): CardSendResult = try {
        val smsManager = SimRouting.smsManagerForSubscription(context, subscriptionId)
        val parts = smsManager.divideMessage(message)
        val sentIntents = ArrayList<PendingIntent>(parts.size)
        parts.indices.forEach { partIndex ->
            val callback = Intent(context, SmsSentReceiver::class.java).apply {
                action = "${StorageConstants.ACTION_PREFIX}.SMS_SENT.$queueId.$partIndex"
                putExtra(SmsSentReceiver.EXTRA_QUEUE_ID, queueId)
                putExtra(SmsSentReceiver.EXTRA_PART_INDEX, partIndex)
                putExtra(SmsSentReceiver.EXTRA_PART_COUNT, parts.size)
            }
            sentIntents.add(PendingIntent.getBroadcast(
                context,
                (queueId + ":" + partIndex).hashCode(),
                callback,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            ))
        }
        if (parts.size == 1) smsManager.sendTextMessage(phone, null, message, sentIntents[0], null)
        else smsManager.sendMultipartTextMessage(phone, null, ArrayList(parts), sentIntents, null)
        // This is submission only; queue completion waits for SmsSentReceiver.
        CardSendResult(true)
    } catch (e: Exception) {
        Log.e("AlKamelCardSender", "SMS submission failed", e)
        CardSendResult(false, e.message ?: "تعذر إرسال الرسالة")
    }
}

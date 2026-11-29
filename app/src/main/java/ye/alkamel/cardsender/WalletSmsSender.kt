package ye.alkamel.cardsender

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.util.Log

/** Transport abstraction for submitting wallet auto-transfer SMS (allows deterministic testing). */
internal interface WalletSmsTransport {
    fun send(
        context: Context,
        phone: String,
        message: String,
        subscriptionId: Int,
        operationUid: String
    ): CardSendResult
}

internal object DefaultWalletSmsTransport : WalletSmsTransport {
    override fun send(
        context: Context,
        phone: String,
        message: String,
        subscriptionId: Int,
        operationUid: String
    ): CardSendResult = try {
        val smsManager = resolveSmsManager(context, subscriptionId)
        val parts = smsManager.divideMessage(message)
        val sentIntents = ArrayList<PendingIntent>(parts.size)
        parts.indices.forEach { partIndex ->
            val callback = Intent(context, WalletSmsSentReceiver::class.java).apply {
                action = "${StorageConstants.ACTION_PREFIX}.WALLET_SMS_SENT.$operationUid.$partIndex"
                putExtra(WalletSmsSentReceiver.EXTRA_OPERATION_UID, operationUid)
                putExtra(WalletSmsSentReceiver.EXTRA_PART_INDEX, partIndex)
                putExtra(WalletSmsSentReceiver.EXTRA_PART_COUNT, parts.size)
            }
            sentIntents.add(
                PendingIntent.getBroadcast(
                    context,
                    ("wallet:$operationUid:$partIndex").hashCode(),
                    callback,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
        }
        if (parts.size == 1) {
            smsManager.sendTextMessage(phone, null, message, sentIntents[0], null)
        } else {
            smsManager.sendMultipartTextMessage(phone, null, ArrayList(parts), sentIntents, null)
        }
        CardSendResult(true)
    } catch (e: Exception) {
        Log.e("AlKamelAutoWallet", "Wallet SMS submission failed", e)
        CardSendResult(false, e.message ?: "تعذر إرسال رسالة الكرت")
    }

    @Suppress("DEPRECATION")
    private fun resolveSmsManager(context: Context, subscriptionId: Int): SmsManager {
        if (subscriptionId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            return SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java) ?: SmsManager.getDefault()
        } else {
            SmsManager.getDefault()
        }
    }
}

/**
 * Formats and dispatches card SMS for Auto Wallet transfers using the app's existing
 * card message template settings without altering existing sending paths.
 */
object WalletSmsSender {
    @Volatile
    internal var transport: WalletSmsTransport = DefaultWalletSmsTransport

    fun buildCardMessage(context: Context, card: String, amount: Int, sim: Int): String {
        val prefs = context.getSharedPreferences(StorageConstants.PREF_MESSAGE_SETTINGS, Context.MODE_PRIVATE)
        val defaultTemplate = "شبكة الكامل - كرت {السعر} ريال - رقم الكرت👇\n"
        val simKey = if (sim == SimRouting.SIM2) "template_sim2" else "template_sim1"
        val savedTemplate = prefs.getString(simKey, null) ?: prefs.getString("template", defaultTemplate).orEmpty()
        val template = savedTemplate
            .replace("\\r\\n", "\n")
            .replace("\\n", "\n")
            .replace("{السعر}", amount.toString())
        return template.take((54 - card.length).coerceAtLeast(0)) + card
    }

    fun sendCard(
        context: Context,
        phone: String,
        card: String,
        amount: Int,
        sim: Int,
        subscriptionId: Int,
        operationUid: String
    ): CardSendResult {
        val message = buildCardMessage(context, card, amount, sim)
        return transport.send(context, phone, message, subscriptionId, operationUid)
    }
}

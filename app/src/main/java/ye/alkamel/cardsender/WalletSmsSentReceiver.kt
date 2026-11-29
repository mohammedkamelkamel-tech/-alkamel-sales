package ye.alkamel.cardsender

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.SmsManager
import android.util.Log

/**
 * Confirms SMS delivery for Auto Wallet transfers.
 *
 * CRITICAL PROTECTION GUARANTEE:
 * - The card is NEVER deleted from CardStore inventory until Android confirms
 *   Activity.RESULT_OK for all parts of the SMS.
 * - If SMS sending fails for any reason, the card stays untouched in CardStore
 *   inventory and the operation is logged as FAILED with the exact failure reason.
 */
class WalletSmsSentReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "AlKamelAutoWallet"
        const val EXTRA_OPERATION_UID = "wallet_operation_uid"
        const val EXTRA_PART_INDEX = "wallet_part_index"
        const val EXTRA_PART_COUNT = "wallet_part_count"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val operationUid = intent.getStringExtra(EXTRA_OPERATION_UID)?.trim().orEmpty()
        if (operationUid.isBlank()) return
        val partIndex = intent.getIntExtra(EXTRA_PART_INDEX, 0)
        val partCount = intent.getIntExtra(EXTRA_PART_COUNT, 1)

        handleSentCallback(app, operationUid, partIndex, partCount, resultCode)
    }

    internal fun handleSentCallback(
        app: Context,
        operationUid: String,
        partIndex: Int,
        partCount: Int,
        sendResultCode: Int
    ) {
        synchronized(AutoWalletGate.lock) {
            val db = AutoWalletDb(app)
            try {
                val operation = db.getOperationByUid(operationUid) ?: return
                // Idempotent: ignore late/duplicate callbacks once operation is already finalized.
                if (operation.status != WalletOperationStatus.PENDING) return

                val tracker = app.getSharedPreferences(StorageConstants.PREF_WALLET_SMS_PARTS, Context.MODE_PRIVATE)
                val partsKey = "parts_$operationUid"

                if (partCount < 1 || partIndex !in 0 until partCount) {
                    tracker.edit().remove(partsKey).commit()
                    db.updateOperationResult(
                        operationUid = operationUid,
                        status = WalletOperationStatus.FAILED,
                        failureReason = "فشل التحقق من أجزاء رسالة SMS؛ بقي الكرت في المخزون"
                    )
                    return
                }

                if (sendResultCode != Activity.RESULT_OK) {
                    tracker.edit().remove(partsKey).commit()
                    val reason = when (sendResultCode) {
                        SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "فشل إرسال SMS (خطأ عام في الشبكة)"
                        SmsManager.RESULT_ERROR_NO_SERVICE -> "فشل إرسال SMS: لا توجد خدمة شبكة"
                        SmsManager.RESULT_ERROR_NULL_PDU -> "فشل إرسال SMS: بيانات الرسالة غير صالحة"
                        SmsManager.RESULT_ERROR_RADIO_OFF -> "فشل إرسال SMS: الشبكة/وضع الطيران متوقف"
                        else -> "فشل إرسال SMS (رمز الخطأ $sendResultCode)"
                    }
                    // Card is NOT deleted from CardStore; it stays available in inventory.
                    db.updateOperationResult(
                        operationUid = operationUid,
                        status = WalletOperationStatus.FAILED,
                        failureReason = reason
                    )
                    Log.w(TAG, "Wallet SMS send failed for $operationUid: $reason (card preserved in stock)")
                    return
                }

                // Wait for all multipart parts before finalizing and removing card from stock.
                val received = tracker.getStringSet(partsKey, emptySet())?.toMutableSet() ?: mutableSetOf()
                if (!received.add(partIndex.toString())) return
                if (received.size < partCount) {
                    tracker.edit().putStringSet(partsKey, received).commit()
                    return
                }
                tracker.edit().remove(partsKey).commit()

                // SMS confirmed sent! NOW remove the exact card from the existing CardStore inventory
                // and record the confirmed sale in the app's unified sales ledger.
                if (operation.cardCategory > 0 && operation.cardNumber.isNotBlank()) {
                    CardStore.deleteCard(app, operation.cardCategory, operation.cardNumber, operation.sim)
                    CardStore.recordSale(
                        app,
                        operation.cardCategory,
                        operation.subscriberPhone,
                        operation.cardNumber,
                        operation.sim
                    )
                    val remaining = CardStore.count(app, operation.cardCategory, operation.sim)
                    StockNotification.notifyIfLow(app, operation.cardCategory, remaining, operation.sim)
                }

                db.updateOperationResult(
                    operationUid = operationUid,
                    status = WalletOperationStatus.SUCCESS,
                    failureReason = ""
                )
                Log.i(
                    TAG,
                    "Wallet SMS confirmed for ${operation.walletName}: ${operation.subscriberName} -> ${operation.cardCategory} (${operation.cardNumber})"
                )
            } finally {
                db.close()
            }
        }
    }
}

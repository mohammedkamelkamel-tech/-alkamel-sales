package ye.alkamel.cardsender

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.SmsManager
import android.util.Log

import java.util.concurrent.Executors

class LoanSmsSentReceiver : BroadcastReceiver() {
    companion object {
        private val executor = Executors.newSingleThreadExecutor()
    }

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("loan_id") ?: return
        val phone = intent.getStringExtra("loan_phone").orEmpty()
        val card = intent.getStringExtra("loan_card").orEmpty()
        val sim = intent.getIntExtra("loan_sim", 1)
        val amount = intent.getIntExtra("loan_amount", LoanManager.LOAN_AMOUNT).takeIf { it > 0 } ?: LoanManager.LOAN_AMOUNT
        val sendResultCode = resultCode
        val app = context.applicationContext
        val pendingResult = goAsync()
        if (pendingResult == null) {
            CardStore.initializeFiles(app)
            handleSentCallback(app, id, phone, card, sim, amount, sendResultCode)
            return
        }
        executor.execute {
            val wakeLock = BackgroundWakeLock.acquire(app, "alkamel:loan_sms_sent", 15_000L)
            try {
                CardStore.initializeFiles(app)
                handleSentCallback(app, id, phone, card, sim, amount, sendResultCode)
            } catch (e: Exception) {
                Log.e("AlKamelLoan", "LoanSmsSentReceiver callback error", e)
            } finally {
                BackgroundWakeLock.release(wakeLock)
                pendingResult.finish()
            }
        }
    }

    internal fun handleSentCallback(
        context: Context,
        id: String,
        phone: String,
        card: String,
        sim: Int,
        amount: Int,
        sendResultCode: Int
    ) {
        if (!LoanManager.isPendingRequest(context, id)) return
        if (sendResultCode == Activity.RESULT_OK) {
            LoanManager.finishRequest(context, id, true)
            Log.i("AlKamelLoan", "Loan SMS confirmed for $phone (amount=$amount)")
        } else {
            if (card.isNotBlank()) CardStore.returnCard(context, amount, card, sim)
            LoanManager.finishRequest(context, id, false)
            Log.w("AlKamelLoan", "Loan SMS failed for $phone; card returned to stock (amount=$amount, result=$sendResultCode)")
        }
    }
}

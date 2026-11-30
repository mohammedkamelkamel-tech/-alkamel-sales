package ye.alkamel.cardsender

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.SmsManager
import android.util.Log

class LoanSmsSentReceiver : BroadcastReceiver() {
    override fun onReceive(context:Context,intent:Intent) {
        val id=intent.getStringExtra("loan_id") ?: return
        val phone=intent.getStringExtra("loan_phone").orEmpty()
        val card=intent.getStringExtra("loan_card").orEmpty()
        val sim=intent.getIntExtra("loan_sim",1)
        val amount=intent.getIntExtra("loan_amount", LoanManager.LOAN_AMOUNT).takeIf { it > 0 } ?: LoanManager.LOAN_AMOUNT
        if (!LoanManager.isPendingRequest(context,id)) return
        if(resultCode==Activity.RESULT_OK) {
            LoanManager.finishRequest(context,id,true)
            Log.i("AlKamelLoan","Loan SMS confirmed for $phone (amount=$amount)")
        } else {
            if(card.isNotBlank()) CardStore.returnCard(context,amount,card,sim)
            LoanManager.finishRequest(context,id,false)
            Log.w("AlKamelLoan","Loan SMS failed for $phone; card returned to stock (amount=$amount, result=$resultCode)")
        }
    }
}

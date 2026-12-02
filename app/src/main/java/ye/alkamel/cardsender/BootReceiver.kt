package ye.alkamel.cardsender

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED) {
            val app = context.applicationContext
            runCatching {
                CardStore.initializeFiles(app)
                WalletTransferEngine.reconcileInterruptedOperations(app, forceAll = true)
                AlKamelBackgroundService.syncWithServiceControl(app)
                if (ServiceControl.isEnabled(app)) {
                    CardQueueFlushWorker.schedule(app)
                }
                ContestManager.evaluateAndSettleExpired(app)
                ContestManager.scheduleBackgroundSettlement(app)
            }
            Log.i("AlKamelCardSender", "Device rebooted; background service and SMS receiver are ready.")
        }
    }
}
package ye.alkamel.cardsender

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSubscriptionManager
import ye.alkamel.cardsender.ui.components.QuickCardDispatcher
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SimRoutingDualSimRobolectricTest {

    private lateinit var app: Application
    private lateinit var context: Context
    private lateinit var subMgr: SubscriptionManager

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        context = app
        subMgr = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager
        CardStore.initializeFiles(context)
        File(context.filesDir, StorageConstants.PENDING_QUEUE_FILE).delete()
        File(context.filesDir, StorageConstants.OPERATIONS_LOG_FILE).delete()
        context.getSharedPreferences(StorageConstants.PREF_PROCESSED_SMS, Context.MODE_PRIVATE)
            .edit().clear().commit()
        ShadowSubscriptionManager.setDefaultSmsSubscriptionId(SubscriptionManager.INVALID_SUBSCRIPTION_ID)
    }

    private fun buildSubInfo(subId: Int, slotIndex: Int, displayName: String): SubscriptionInfo {
        return ShadowSubscriptionManager.SubscriptionInfoBuilder.newBuilder()
            .setId(subId)
            .setSimSlotIndex(slotIndex)
            .setDisplayName(displayName)
            .setCarrierName(displayName)
            .buildSubscriptionInfo()
    }

    private fun setupDualSimWithDefaultSim2() {
        val sim1Info = buildSubInfo(subId = 11, slotIndex = 0, displayName = "YemenMobile SIM1")
        val sim2Info = buildSubInfo(subId = 22, slotIndex = 1, displayName = "YOU SIM2")
        shadowOf(subMgr).setActiveSubscriptionInfos(sim1Info, sim2Info)
        // Simulate real dual-SIM phone where Android's default SMS SIM is SIM 2 (subId = 22)
        ShadowSubscriptionManager.setDefaultSmsSubscriptionId(22)
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        shadowOf(tm).setPhoneCount(2)
        shadowOf(tm).setActiveModemCount(2)
    }

    @Test
    fun `choosing SIM 1 resolves slot 0 subscriptionId even when system default SMS SIM is SIM 2`() {
        setupDualSimWithDefaultSim2()
        shadowOf(app).grantPermissions(Manifest.permission.READ_PHONE_STATE, Manifest.permission.SEND_SMS)

        val sim1Route = SimRouting.resolveSubscriptionForSim(context, SimRouting.SIM1)
        assertTrue(sim1Route.isValid)
        assertEquals(SimRouting.SIM1, sim1Route.sim)
        assertEquals(11, sim1Route.subscriptionId)

        val sim2Route = SimRouting.resolveSubscriptionForSim(context, SimRouting.SIM2)
        assertTrue(sim2Route.isValid)
        assertEquals(SimRouting.SIM2, sim2Route.sim)
        assertEquals(22, sim2Route.subscriptionId)

        // Quick Send on SIM 1 must enqueue SIM 1 with subscriptionId = 11 (NOT default SIM 2 = 22)
        CardStore.addCategory(context, 100, SimRouting.SIM1)
        CardStore.addCards(context, 100, "100111222", SimRouting.SIM1)
        val outcome1 = QuickCardDispatcher.enqueueSafeCardSale(
            context = context,
            rawPhone = "772072056",
            amount = 100,
            sim = SimRouting.SIM1,
            nowMillis = 1_760_000_100_000L,
            autoProcess = false
        )
        assertTrue(outcome1.success)
        val queuedSim1 = PendingQueue.pending(context).last()
        assertEquals(SimRouting.SIM1, queuedSim1.sim)
        assertEquals(11, queuedSim1.subscriptionId)

        // Quick Send on SIM 2 must enqueue SIM 2 with subscriptionId = 22
        CardStore.addCategory(context, 100, SimRouting.SIM2)
        CardStore.addCards(context, 100, "100333444", SimRouting.SIM2)
        val outcome2 = QuickCardDispatcher.enqueueSafeCardSale(
            context = context,
            rawPhone = "772072056",
            amount = 100,
            sim = SimRouting.SIM2,
            nowMillis = 1_760_000_200_000L,
            autoProcess = false
        )
        assertTrue(outcome2.success)
        val queuedSim2 = PendingQueue.pending(context).last()
        assertEquals(SimRouting.SIM2, queuedSim2.sim)
        assertEquals(22, queuedSim2.subscriptionId)
    }

    @Test
    fun `resolveForSending corrects a wrong SIM 2 subscriptionId back to SIM 1`() {
        setupDualSimWithDefaultSim2()
        shadowOf(app).grantPermissions(Manifest.permission.READ_PHONE_STATE)

        // Even if a stale queue item had SIM 2's subId (22) attached to a SIM 1 sale,
        // resolveForSending must rebind strictly to SIM 1's real subId (11).
        val corrected = SimRouting.resolveForSending(
            context = context,
            requestedSim = SimRouting.SIM1,
            providedSubscriptionId = 22
        )
        assertTrue(corrected.isValid)
        assertEquals(SimRouting.SIM1, corrected.sim)
        assertEquals(11, corrected.subscriptionId)
    }

    @Test
    fun `dual SIM without READ_PHONE_STATE blocks SIM 1 send instead of silently falling back to SIM 2`() {
        setupDualSimWithDefaultSim2()
        shadowOf(app).denyPermissions(Manifest.permission.READ_PHONE_STATE)
        shadowOf(app).grantPermissions(Manifest.permission.SEND_SMS)

        CardStore.addCategory(context, 100, SimRouting.SIM1)
        CardStore.addCards(context, 100, "100555666", SimRouting.SIM1)

        val sim1Route = SimRouting.resolveSubscriptionForSim(context, SimRouting.SIM1)
        assertFalse(sim1Route.isValid)
        assertNotNull(sim1Route.errorMessage)

        val outcome = QuickCardDispatcher.enqueueSafeCardSale(
            context = context,
            rawPhone = "772072056",
            amount = 100,
            sim = SimRouting.SIM1,
            nowMillis = 1_760_000_300_000L,
            autoProcess = false
        )
        assertFalse(outcome.success)
        assertTrue(PendingQueue.pending(context).isEmpty())
    }

    @Test
    fun `inactive SIM 1 never silently falls back to active SIM 2`() {
        val sim2Only = buildSubInfo(subId = 22, slotIndex = 1, displayName = "YOU SIM2")
        shadowOf(subMgr).setActiveSubscriptionInfos(sim2Only)
        ShadowSubscriptionManager.setDefaultSmsSubscriptionId(22)
        shadowOf(app).grantPermissions(Manifest.permission.READ_PHONE_STATE)

        val sim1Route = SimRouting.resolveSubscriptionForSim(context, SimRouting.SIM1)
        assertFalse(sim1Route.isValid)
        assertNotNull(sim1Route.errorMessage)

        val sim2Route = SimRouting.resolveSubscriptionForSim(context, SimRouting.SIM2)
        assertTrue(sim2Route.isValid)
        assertEquals(22, sim2Route.subscriptionId)
    }

    @Test
    fun `incoming SMS intent with OEM subscription extra and sim_id 1 resolves accurately to SIM 1`() {
        setupDualSimWithDefaultSim2()
        shadowOf(app).grantPermissions(Manifest.permission.READ_PHONE_STATE)

        // Many OEMs send "subscription" instead of EXTRA_SUBSCRIPTION_INDEX, plus a 1-based "sim_id" = 1
        val oemSim1Intent = Intent("android.provider.Telephony.SMS_RECEIVED").apply {
            putExtra("subscription", 11)
            putExtra("sim_id", 1)
        }
        assertEquals(11, SimRouting.subscriptionIdFromIntent(oemSim1Intent))
        assertEquals(SimRouting.SIM1, SimRouting.simFromIntent(context, oemSim1Intent))

        val sim2Intent = Intent("android.provider.Telephony.SMS_RECEIVED").apply {
            putExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, 22)
        }
        assertEquals(22, SimRouting.subscriptionIdFromIntent(sim2Intent))
        assertEquals(SimRouting.SIM2, SimRouting.simFromIntent(context, sim2Intent))
    }
}

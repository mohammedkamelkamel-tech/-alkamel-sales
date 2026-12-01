package ye.alkamel.cardsender

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSmsManager
import org.robolectric.shadows.ShadowSubscriptionManager
import ye.alkamel.cardsender.ui.screens.LoansScreen
import ye.alkamel.cardsender.ui.theme.AlKamelSalesTheme
import ye.alkamel.cardsender.ui.theme.ArabicTextFormat
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h915dp-xxhdpi")
class SubscriberCreditSurplusRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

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
        File(context.filesDir, StorageConstants.LOANS_LEDGER_FILE).delete()
        File(context.filesDir, StorageConstants.CREDITS_LEDGER_FILE).delete()
        context.getSharedPreferences(StorageConstants.PREF_PROCESSED_SMS, Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.getSharedPreferences(StorageConstants.PREF_SMS_SENT_PARTS, Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.deleteDatabase(StorageConstants.AUTO_WALLET_DB_NAME)
        AppNotificationCenter.clearReadState(context)
        ServiceControl.setEnabled(context, true)

        val sim1Info: SubscriptionInfo = ShadowSubscriptionManager.SubscriptionInfoBuilder.newBuilder()
            .setId(11)
            .setSimSlotIndex(0)
            .setDisplayName("SIM1")
            .setCarrierName("SIM1")
            .buildSubscriptionInfo()
        val sim2Info: SubscriptionInfo = ShadowSubscriptionManager.SubscriptionInfoBuilder.newBuilder()
            .setId(22)
            .setSimSlotIndex(1)
            .setDisplayName("SIM2")
            .setCarrierName("SIM2")
            .buildSubscriptionInfo()
        shadowOf(subMgr).setActiveSubscriptionInfos(sim1Info, sim2Info)
        ShadowSubscriptionManager.setDefaultSmsSubscriptionId(22)
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        shadowOf(tm).setPhoneCount(2)
        shadowOf(tm).setActiveModemCount(2)
        shadowOf(app).grantPermissions(Manifest.permission.SEND_SMS, Manifest.permission.READ_PHONE_STATE)
    }

    @After
    fun tearDown() {
        WalletSmsSender.transport = DefaultWalletSmsTransport
    }

    private fun lastSentSmsTextForSub(subId: Int): String? {
        val smsManager = SimRouting.smsManagerForSubscription(context, subId)
        val shadow: ShadowSmsManager = shadowOf(smsManager)
        val lastText = shadow.lastSentTextMessageParams
        if (lastText != null) return lastText.text
        val lastMultipart = shadow.lastSentMultipartTextMessageParams
        return lastMultipart?.parts?.joinToString("")
    }

    private fun clearSentSmsHistory(subId: Int) {
        val smsManager = SimRouting.smsManagerForSubscription(context, subId)
        val shadow: ShadowSmsManager = shadowOf(smsManager)
        shadow.clearLastSentTextMessageParams()
        shadow.clearLastSentMultipartTextMessageParams()
    }

    @Test
    fun `loan 100 plus transfer 150 settles loan saves 50 credit leaves nothing pending and sends zero SMS`() {
        val phone = "772072056"
        val loanId = LoanManager.createManualPending(context, phone, SimRouting.SIM1, 100)!!
        LoanManager.attachCard(context, loanId, "100112233")
        LoanManager.finishRequest(context, loanId, true)

        // Ensure SIM 1 only has 100-riyal cards (no 50-riyal denomination)
        CardStore.addCategory(context, 100, SimRouting.SIM1)
        CardStore.addCards(context, 100, "100990011", SimRouting.SIM1)
        clearSentSmsHistory(11)
        clearSentSmsHistory(22)

        assertTrue(PendingQueue.enqueue(context, "fp_loan100_xfer150", 150, phone, SimRouting.SIM1, 11))
        CardQueueProcessor.processNow(context)

        // 1. Loan is fully settled (PAID)
        assertNull("Loan must be settled after 150 transfer", LoanManager.active(context, phone))
        val loanRow = LoanManager.records(context).first { it.id == loanId }
        assertEquals("PAID", loanRow.status)
        assertEquals(0, loanRow.effectiveRemaining)

        // 2. Surplus 50 riyal saved as subscriber credit balance
        assertEquals(50, SubscriberCreditManager.balance(context, phone))

        // 3. PendingQueue is completely empty (NOT stuck pending or REVIEW)
        assertTrue("PendingQueue must be empty after saving surplus", PendingQueue.pending(context).isEmpty())

        // 4. Zero SMS dispatched on either SIM
        assertNull("Must NOT send SMS on SIM 1 when saving surplus", lastSentSmsTextForSub(11))
        assertNull("Must NOT send SMS on SIM 2 when saving surplus", lastSentSmsTextForSub(22))

        // 5. OperationLog documents loan settlement + 50 saved credit as SUCCESS
        val ops = OperationLog.recent(context)
        assertTrue(
            "Expected SUCCESS operation log for saved credit surplus",
            ops.any { it.phone == phone && it.status == "SUCCESS" && it.error.contains("50") && it.error.contains("رصيد دائن") }
        )

        // 6. AppNotificationCenter surfaces the saved credit balance
        val notifs = AppNotificationCenter.loadAll(context)
        assertTrue(
            "Expected notification for saved 50 credit",
            notifs.any { it.id == "credit_${phone}_bal50" && it.title.contains("50") }
        )
    }

    @Test
    fun `saved 50 credit plus subsequent 50 transfer combines to 100 delivers card cleanly and zeroes credit`() {
        val phone = "772072056"
        SubscriberCreditManager.addCreditForReference(
            context = context,
            phone = phone,
            refId = "seed_surplus_50",
            surplusAmount = 50,
            sim = SimRouting.SIM1,
            note = "فائض بعد سداد السلفة"
        )
        CardStore.addCategory(context, 100, SimRouting.SIM1)
        CardStore.addCards(context, 100, "100554433", SimRouting.SIM1)
        clearSentSmsHistory(11)
        clearSentSmsHistory(22)

        assertTrue(PendingQueue.enqueue(context, "fp_topup_50", 50, phone, SimRouting.SIM1, 11))
        val queueId = PendingQueue.pending(context).single().id

        CardQueueProcessor.processNow(context)

        // 1. Combined 50 + 50 = 100 delivered a clean 100-riyal card SMS on SIM 1 (subId=11)
        val sentText = lastSentSmsTextForSub(11)
        assertNotNull("Expected 100-riyal card SMS on SIM 1", sentText)
        assertTrue("Expected card code in SMS: $sentText", sentText!!.contains("100554433"))
        assertTrue("Expected denomination 100 in SMS: $sentText", sentText.contains("100"))
        assertTrue("Must NOT contain loan deduction notice: $sentText", !sentText.contains("سداد كامل السلفة"))
        assertNull("SIM 2 must remain unused", lastSentSmsTextForSub(22))

        // 2. Credit balance is now 0
        assertEquals(0, SubscriberCreditManager.balance(context, phone))

        // 3. Simulate Android SMS_SENT RESULT_OK callback
        SmsSentReceiver().handleSentCallback(context, queueId, 0, 1, Activity.RESULT_OK)

        // 4. Queue cleared, OperationLog finished with credit-combination note, and card marked sold
        assertTrue(PendingQueue.pending(context).isEmpty())
        val completedOp = OperationLog.recent(context).firstOrNull { it.queueId == queueId }
        assertNotNull(completedOp)
        assertEquals("SUCCESS", completedOp!!.status)
        assertEquals("100554433", completedOp.card)
        assertTrue("Expected credit combination note: ${completedOp.error}", completedOp.error.contains("تجميع رصيد دائن"))
        assertTrue("Expected card marked sold", CardStore.isCardAllocatedOrSold(context, "100554433"))
    }

    @Test
    fun `multi-step credit accumulation saves sub-threshold transfer silently and retains leftover surplus after card delivery`() {
        val phone = "772072056"
        SubscriberCreditManager.addCreditForReference(
            context = context,
            phone = phone,
            refId = "step_0_50",
            surplusAmount = 50,
            sim = SimRouting.SIM1
        )
        CardStore.addCategory(context, 100, SimRouting.SIM1)
        CardStore.addCards(context, 100, "100776655", SimRouting.SIM1)
        clearSentSmsHistory(11)

        // Step A: Transfer 20 -> 50 + 20 = 70 (< 100): stays saved, NO pending, NO SMS
        assertTrue(PendingQueue.enqueue(context, "fp_add_20", 20, phone, SimRouting.SIM1, 11))
        CardQueueProcessor.processNow(context)

        assertEquals(70, SubscriberCreditManager.balance(context, phone))
        assertTrue(PendingQueue.pending(context).isEmpty())
        assertNull(lastSentSmsTextForSub(11))

        // Idempotent replay with same refId must NOT double-add
        val replay = SubscriberCreditManager.addCreditForReference(
            context = context,
            phone = phone,
            refId = "step_0_50",
            surplusAmount = 50,
            sim = SimRouting.SIM1
        )
        assertTrue(replay.alreadyApplied)
        assertEquals(70, SubscriberCreditManager.balance(context, phone))

        // Step B: Transfer 50 -> 70 + 50 = 120 -> delivers 100-riyal card AND saves remaining 20 riyal!
        assertTrue(PendingQueue.enqueue(context, "fp_add_50_to_120", 50, phone, SimRouting.SIM1, 11))
        CardQueueProcessor.processNow(context)

        val sentText = lastSentSmsTextForSub(11)
        assertNotNull("Expected 100-riyal card SMS when pool reached 120", sentText)
        assertTrue(sentText!!.contains("100776655"))
        assertEquals(20, SubscriberCreditManager.balance(context, phone))
    }

    @Test
    fun `WalletTransferEngine settles 100 loan saves 50 credit silently then delivers 100 card on next 50 transfer`() {
        val phone = "772072056"
        val loanId = LoanManager.createManualPending(context, phone, SimRouting.SIM1, 100)!!
        LoanManager.finishRequest(context, loanId, true)

        CardStore.addCategory(context, 100, SimRouting.SIM1)
        CardStore.addCards(context, 100, "100332211", SimRouting.SIM1)

        val sample = "تم استلام حوالة بمبلغ 150 ريال من خالد محمد رصيدك الحالي 5000 ريال"
        val incoming150 = "تم استلام حوالة بمبلغ 150 ريال من خالد محمد رصيدك الحالي 5150 ريال"
        val incoming50 = "تم استلام حوالة بمبلغ 50 ريال من خالد محمد رصيدك الحالي 5200 ريال"

        AutoWalletDb(context).use { db ->
            val walletId = db.insertWallet(
                name = "محفظة الرصيد",
                senderAddress = "KURAIMI",
                sampleMessage = sample,
                enabled = true
            )
            db.insertSubscriber(
                walletId = walletId,
                extractedName = "خالد محمد",
                phone = phone,
                sourceMessage = sample
            )
        }

        val dispatchedMessages = mutableListOf<Triple<String, String, Int>>()
        WalletSmsSender.transport = object : WalletSmsTransport {
            override fun send(
                context: Context,
                phone: String,
                message: String,
                subscriptionId: Int,
                operationUid: String
            ): CardSendResult {
                dispatchedMessages.add(Triple(phone, message, subscriptionId))
                return CardSendResult(true)
            }
        }

        // 1. Incoming 150-riyal wallet transfer -> pays 100 loan, saves 50 credit, sends 0 SMS, records SUCCESS
        val handled1 = WalletTransferEngine.handleIncomingSms(
            context = context,
            originating = "KURAIMI",
            displayOriginating = "KURAIMI",
            rawBody = incoming150,
            smsTimestamp = 1_760_001_000_000L,
            sim = SimRouting.SIM1,
            subscriptionId = 11
        )
        assertTrue(handled1)
        assertNull("Loan must be PAID", LoanManager.active(context, phone))
        assertEquals(50, SubscriberCreditManager.balance(context, phone))
        assertEquals("Must send ZERO SMS when saving post-loan surplus", 0, dispatchedMessages.size)

        AutoWalletDb(context).use { db ->
            val ops = db.getOperations(limit = 10)
            assertEquals(1, ops.size)
            assertEquals(WalletOperationStatus.SUCCESS, ops[0].status)
        }

        // 2. Subsequent incoming 50-riyal wallet transfer -> combines 50 + 50 = 100 -> delivers 100 card!
        val handled2 = WalletTransferEngine.handleIncomingSms(
            context = context,
            originating = "KURAIMI",
            displayOriginating = "KURAIMI",
            rawBody = incoming50,
            smsTimestamp = 1_760_002_000_000L,
            sim = SimRouting.SIM1,
            subscriptionId = 11
        )
        assertTrue(handled2)
        assertEquals("Credit balance must be 0 after delivering combined 100 card", 0, SubscriberCreditManager.balance(context, phone))
        assertEquals("Expected exactly 1 card SMS dispatched on completion", 1, dispatchedMessages.size)
        assertEquals(phone, dispatchedMessages[0].first)
        assertEquals(11, dispatchedMessages[0].third)
        assertTrue("Expected card code in dispatched SMS: ${dispatchedMessages[0].second}", dispatchedMessages[0].second.contains("100332211"))
    }

    @Test
    fun `LoansScreen renders Saved Credits tab with subscriber saved credit balance`() {
        val phone = "772072056"
        SubscriberCreditManager.addCreditForReference(
            context = context,
            phone = phone,
            refId = "ui_credit_50",
            surplusAmount = 50,
            sim = SimRouting.SIM1,
            note = "سداد السلفة وحفظ فائض 50 ريال"
        )

        composeRule.setContent {
            AlKamelSalesTheme(darkTheme = true) {
                LoansScreen(onBack = {})
            }
        }
        composeRule.waitForIdle()

        composeRule.onNode(hasText("الأرصدة الدائنة (${ArabicTextFormat.number(1)})")).performClick()
        composeRule.waitForIdle()

        composeRule.onNode(hasTestTag("credit_balance_item_$phone")).assertExists()
        composeRule.onNode(
            hasTestTag("credit_balance_badge_$phone") and
                hasAnyDescendant(hasText("رصيد دائن ${ArabicTextFormat.riyal(50)}"))
        ).assertExists()
    }
}

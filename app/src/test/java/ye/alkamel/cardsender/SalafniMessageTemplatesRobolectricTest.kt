package ye.alkamel.cardsender

import android.Manifest
import android.app.Application
import android.content.Context
import android.net.Uri
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
import ye.alkamel.cardsender.ui.components.QuickCardDispatcher
import ye.alkamel.cardsender.ui.screens.LoansScreen
import ye.alkamel.cardsender.ui.theme.AlKamelSalesTheme
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h915dp-xxhdpi")
class SalafniMessageTemplatesRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var context: Context

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        context = app
        CardStore.initializeFiles(context)
        File(context.filesDir, StorageConstants.PENDING_QUEUE_FILE).delete()
        File(context.filesDir, StorageConstants.OPERATIONS_LOG_FILE).delete()
        File(context.filesDir, StorageConstants.LOANS_LEDGER_FILE).delete()
        File(context.filesDir, StorageConstants.CREDITS_LEDGER_FILE).delete()
        context.getSharedPreferences(StorageConstants.PREF_SALFNI_SETTINGS, Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.getSharedPreferences(StorageConstants.PREF_PROCESSED_SMS, Context.MODE_PRIVATE)
            .edit().clear().commit()
        ServiceControl.setEnabled(context, true)

        val subMgr = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager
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
        ShadowSubscriptionManager.setDefaultSmsSubscriptionId(11)
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        shadowOf(tm).setPhoneCount(2)
        shadowOf(tm).setActiveModemCount(2)
        shadowOf(app).grantPermissions(Manifest.permission.SEND_SMS, Manifest.permission.READ_PHONE_STATE)
    }

    private fun lastSentSmsForSub(subId: Int): String? {
        val smsMgr = SimRouting.smsManagerForSubscription(context, subId)
        val shadow: ShadowSmsManager = shadowOf(smsMgr)
        val multipart = shadow.lastSentMultipartTextMessageParams
        if (multipart != null) {
            return multipart.parts.joinToString("")
        }
        return shadow.lastSentTextMessageParams?.text
    }

    private fun clearSentSms(subId: Int) {
        val shadow = shadowOf(SimRouting.smsManagerForSubscription(context, subId))
        shadow.clearLastSentTextMessageParams()
        shadow.clearLastSentMultipartTextMessageParams()
    }

    @Test
    fun `default combined card and loan deduction template matches exact requested Arabic wording`() {
        val rendered = SalafniMessageTemplates.formatCardWithLoanDeduction(
            context = context,
            cardAmount = 100,
            cardNumber = "4198937142",
            deductedLoanAmount = 100,
            phone = "772072056",
            remainingCredit = 0
        )

        val expected = """
            شبكة الكامل - كرت 100 ريال
            رقم الكرت👈4198937142
            تم خصم مبلغ السلفة 100 ريال من حوالتك. شكراً لاستخدامك شبكة الكامل.
        """.trimIndent()

        assertEquals(expected, rendered)
    }

    @Test
    fun `saving custom templates persists across backup and restore and resets cleanly`() {
        val customStopped = "عذراً عزيزي {رقم_العميل}، خدمة سلفني متوقفة للصيانة حالياً."
        val customCombined = "كرتك فئة {الفئة} ريال: {رقم_الكرت}\nخُصمت سلفتك {مبلغ_السلفة} ريال بنجاح."

        assertTrue(SalafniMessageTemplates.save(context, SalafniMessageTemplateKey.SERVICE_DISABLED, customStopped))
        assertTrue(SalafniMessageTemplates.save(context, SalafniMessageTemplateKey.CARD_WITH_LOAN_DEDUCTION, customCombined))
        assertTrue(SalafniMessageTemplates.isCustomized(context, SalafniMessageTemplateKey.SERVICE_DISABLED))

        // Backup to ZIP
        val backupFile = File(context.cacheDir, "salafni_templates_backup_test.zip")
        BackupManager.createBackupToFile(context, backupFile)

        // Wipe local templates and verify default returns
        SalafniMessageTemplates.resetAll(context)
        assertFalse(SalafniMessageTemplates.isCustomized(context, SalafniMessageTemplateKey.SERVICE_DISABLED))
        assertEquals(
            SalafniMessageTemplateKey.SERVICE_DISABLED.defaultTemplate,
            SalafniMessageTemplates.load(context, SalafniMessageTemplateKey.SERVICE_DISABLED)
        )

        // Restore backup and verify custom templates are restored verbatim
        val restoreResult = BackupManager.restoreBackup(context, Uri.fromFile(backupFile))
        assertTrue("Restore should succeed: $restoreResult", restoreResult is BackupManager.Result.Success)
        assertEquals(customStopped, SalafniMessageTemplates.load(context, SalafniMessageTemplateKey.SERVICE_DISABLED))
        assertEquals(customCombined, SalafniMessageTemplates.load(context, SalafniMessageTemplateKey.CARD_WITH_LOAN_DEDUCTION))
    }

    @Test
    fun `CardQueueProcessor and QuickCardDispatcher actually send saved Salafni templates over SMS`() {
        val phone = "772072056"
        CardStore.addCategory(context, 100, SimRouting.SIM1)
        CardStore.addCards(context, 100, "4198937142\n5511223344", SimRouting.SIM1)

        // 1. Custom loan card dispatch template via QuickCardDispatcher.dispatchSafeLoan
        SalafniMessageTemplates.save(
            context,
            SalafniMessageTemplateKey.CARD_DISPATCH,
            "تم صرف سلفة {المبلغ} ريال للرقم {رقم_العميل}\nالكرت: {رقم_الكرت}"
        )
        clearSentSms(11)
        val loanOutcome = QuickCardDispatcher.dispatchSafeLoan(context, phone, SimRouting.SIM1, 100)
        assertTrue(loanOutcome.success)
        val loanSms = lastSentSmsForSub(11)
        assertNotNull(loanSms)
        assertTrue(loanSms!!.contains("تم صرف سلفة 100 ريال للرقم $phone"))
        assertTrue(loanSms.contains("4198937142"))

        // Confirm loan becomes ACTIVE
        val pendingLoan = LoanManager.records(context).first()
        LoanManager.finishRequest(context, pendingLoan.id, true)

        // 2. Combined card + loan deduction via CardQueueProcessor using default exact format
        clearSentSms(11)
        assertTrue(PendingQueue.enqueue(context, "fp_200_repay_and_card", 200, phone, SimRouting.SIM1, 11))
        CardQueueProcessor.processNow(context)
        val combinedSms = lastSentSmsForSub(11)
        assertEquals(
            "شبكة الكامل - كرت 100 ريال\nرقم الكرت👈5511223344\nتم خصم مبلغ السلفة 100 ريال من حوالتك. شكراً لاستخدامك شبكة الكامل.",
            combinedSms
        )

        // 3. Partial loan deduction custom template
        val loan200Id = LoanManager.createManualPending(context, phone, SimRouting.SIM1, 200)!!
        LoanManager.finishRequest(context, loan200Id, true)
        SalafniMessageTemplates.save(
            context,
            SalafniMessageTemplateKey.LOAN_DEDUCTION_PARTIAL,
            "خصم جزئي {مبلغ_السلفة} ريال للرقم {رقم_العميل} والمتبقي {المتبقي} ريال."
        )
        clearSentSms(11)
        assertTrue(PendingQueue.enqueue(context, "fp_100_partial", 100, phone, SimRouting.SIM1, 11))
        CardQueueProcessor.processNow(context)
        val partialSms = lastSentSmsForSub(11)
        assertEquals("خصم جزئي 100 ريال للرقم $phone والمتبقي 100 ريال.", partialSms)
    }

    @Test
    fun `LoansScreen scrollable tab bar opens Salafni templates tab and saves edits`() {
        composeRule.setContent {
            AlKamelSalesTheme {
                LoansScreen(onBack = {})
            }
        }

        // Scroll horizontal tab bar to the new Salafni templates tab and click it
        composeRule.onNodeWithTag("loans_tabs_row")
            .performScrollToNode(hasTestTag("loans_tab_TEMPLATES"))
        composeRule.onNodeWithTag("loans_tab_TEMPLATES")
            .assertIsDisplayed()
            .performClick()

        // Verify the templates tab toolbar and scroll to CARD_DISPATCH template card
        composeRule.onNodeWithTag("loans_main_list")
            .performScrollToNode(hasTestTag("salafni_templates_toolbar_card"))
        composeRule.onNodeWithTag("salafni_templates_toolbar_card").assertIsDisplayed()

        composeRule.onNodeWithTag("loans_main_list")
            .performScrollToNode(hasTestTag("salafni_tpl_card_card_dispatch"))
        composeRule.onNodeWithTag("salafni_tpl_card_card_dispatch").assertIsDisplayed()

        // Edit CARD_DISPATCH template and click Save
        val editedText = "سلفة مخصصة {المبلغ} ريال\nرقم الكرت👈{رقم_الكرت}"
        composeRule.onNodeWithTag("salafni_tpl_input_card_dispatch")
            .performScrollTo()
            .performTextReplacement(editedText)
        composeRule.onNodeWithTag("salafni_tpl_save_card_dispatch")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        assertEquals(editedText, SalafniMessageTemplates.load(context, SalafniMessageTemplateKey.CARD_DISPATCH))

        // Reset back to default via UI button
        composeRule.onNodeWithTag("salafni_tpl_reset_card_dispatch")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        assertEquals(
            SalafniMessageTemplateKey.CARD_DISPATCH.defaultTemplate,
            SalafniMessageTemplates.load(context, SalafniMessageTemplateKey.CARD_DISPATCH)
        )
    }
}

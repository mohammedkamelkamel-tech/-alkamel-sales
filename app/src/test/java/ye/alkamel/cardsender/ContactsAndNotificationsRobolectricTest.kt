package ye.alkamel.cardsender

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ye.alkamel.cardsender.ui.components.QuickCardDispatcher
import ye.alkamel.cardsender.ui.components.QuickSendCardBottomSheet
import ye.alkamel.cardsender.ui.navigation.AppRoute
import ye.alkamel.cardsender.ui.screens.NotificationsCenterScreen
import ye.alkamel.cardsender.ui.theme.AlKamelSalesTheme
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h915dp-xxhdpi")
class ContactsAndNotificationsRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        CardStore.initializeFiles(context)
        AppNotificationCenter.clearReadState(context)
        File(context.filesDir, StorageConstants.OPERATIONS_LOG_FILE).delete()
        File(context.filesDir, StorageConstants.PENDING_QUEUE_FILE).delete()
        File(context.filesDir, StorageConstants.LOANS_LEDGER_FILE).delete()
        context.getSharedPreferences(StorageConstants.PREF_COLLECT_WIN, Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.getSharedPreferences(StorageConstants.PREF_STOCK_ALERTS, Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.getSharedPreferences(StorageConstants.PREF_CONFIRMED_SALE_COUNTS, Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.deleteDatabase(StorageConstants.AUTO_WALLET_DB_NAME)
        // Disable default low-stock thresholds for clean deterministic notification counts unless explicitly enabled
        listOf(1, 2).forEach { sim ->
            CardStore.categories(context, sim).forEach { cat ->
                StockNotification.setThreshold(context, cat, 0, sim)
            }
        }
    }

    @Test
    fun `normalizePhone cleans spaces dashes symbols international prefixes and Arabic digits`() {
        assertEquals("772072056", QuickCardDispatcher.normalizePhone("+967 772-072-056"))
        assertEquals("772072056", QuickCardDispatcher.normalizePhone("00967 772 072 056"))
        assertEquals("772072056", QuickCardDispatcher.normalizePhone("967772072056"))
        assertEquals("772072056", QuickCardDispatcher.normalizePhone("0772072056"))
        assertEquals("772072056", QuickCardDispatcher.normalizePhone("(772) 072-056"))
        assertEquals("772072056", QuickCardDispatcher.normalizePhone("٠٧٧٢٠٧٢٠٥٦"))
        assertEquals("772072056", QuickCardDispatcher.normalizePhone("+٩٦٧ ٧٧٢-٠٧٢-٠٥٦"))
    }

    @Test
    fun `QuickSendCardBottomSheet displays 772072056 placeholder and contacts picker button`() {
        composeRule.setContent {
            AlKamelSalesTheme(darkTheme = true) {
                QuickSendCardBottomSheet(
                    initialSim = 1,
                    onDismiss = {},
                    onDispatched = {}
                )
            }
        }

        composeRule.onNodeWithTag("quick_send_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_send_phone_input").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_send_pick_contact_btn").assertIsDisplayed()
        composeRule.onNodeWithText("772072056").assertIsDisplayed()
    }

    @Test
    fun `AppNotificationCenter aggregates all categories and tracks read state accurately`() {
        // 1) Active Loan
        repeat(10) { SaleCounter.recordConfirmed(context, "772072056") }
        val loanId = LoanManager.createPending(context, "772072056", 1)!!
        LoanManager.attachCard(context, loanId, "1009988")
        LoanManager.finishRequest(context, loanId, true)

        // 2) Reward delivered
        CardStore.addCards(context, 100, "1005566", 1)
        RewardManager.setEnabled(context, true)
        RewardManager.saveRule(context, 250, 1, 100, RewardManager.RuleType.CUSTOM_CATEGORY)
        val gift = RewardManager.recordPurchase(context, "772072056", 250, 1, 1)!!
        RewardManager.finishGift(context, gift.id, true)

        // 3) Unrecognized transfer / SMS review
        OperationLog.review(context, 0, "772072056", "صيغة رسالة غير مفهومة", "نص غير معروف", 1)

        // 4) Unsent card in PendingQueue (REVIEW) + Failed send in OperationLog
        assertTrue(PendingQueue.enqueue(context, "fp_err_1", 250, "772072056", 1, 1))
        val pendingRow = PendingQueue.pending(context).first()
        PendingQueue.markForReview(context, pendingRow.id, "فشل الاتصال بالشبكة")

        val opId = OperationLog.start(context, 500, "772072056", "5001122", "", 1)
        OperationLog.finish(context, opId, false, "انقطاع الإرسال")

        // 5) Low stock alert
        StockNotification.setThreshold(context, 250, 5, 1)

        val all = AppNotificationCenter.loadAll(context)
        assertTrue(all.any { it.category == NotificationCategory.LOANS && it.target == NotificationTarget.LOANS })
        assertTrue(all.any { it.category == NotificationCategory.REWARDS && it.target == NotificationTarget.REWARDS })
        assertTrue(all.any { it.category == NotificationCategory.UNRECOGNIZED_TRANSFERS && it.target == NotificationTarget.SMS_REVIEW })
        assertTrue(all.any { it.category == NotificationCategory.SEND_ERRORS && it.target == NotificationTarget.SMS_REVIEW })
        assertTrue(all.any { it.category == NotificationCategory.LOW_STOCK && it.target == NotificationTarget.STOCK_ALERTS })

        val initialUnread = AppNotificationCenter.unreadCount(context)
        assertEquals(all.size, initialUnread)
        assertTrue(initialUnread >= 6)

        // Mark one notification read -> unread count decrements by 1
        val firstId = all.first().id
        AppNotificationCenter.markRead(context, firstId)
        assertEquals(initialUnread - 1, AppNotificationCenter.unreadCount(context))
        assertTrue(AppNotificationCenter.loadAll(context).first { it.id == firstId }.isRead)

        // Mark all read -> unread count becomes 0
        AppNotificationCenter.markAllRead(context, all.map { it.id })
        assertEquals(0, AppNotificationCenter.unreadCount(context))
        assertFalse(AppNotificationCenter.loadAll(context).any { !it.isRead })
    }

    @Test
    fun `NotificationsCenterScreen filters items marks read and navigates to target route`() {
        // Seed a loan notification and an unrecognized transfer notification
        repeat(10) { SaleCounter.recordConfirmed(context, "772072056") }
        val loanId = LoanManager.createPending(context, "772072056", 1)!!
        LoanManager.finishRequest(context, loanId, true)
        OperationLog.review(context, 250, "772072056", "رسالة حوالة غير مفهومة", "نص حوالة", 1)

        val navigatedRoutes = mutableListOf<AppRoute>()
        var dataChangedCalls = 0

        composeRule.setContent {
            AlKamelSalesTheme(darkTheme = true) {
                NotificationsCenterScreen(
                    onBack = {},
                    onNavigateTarget = { navigatedRoutes.add(it) },
                    onDataChanged = { dataChangedCalls++ }
                )
            }
        }

        composeRule.onNodeWithTag("notifications_center_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("notifications_mark_all_read_btn").assertIsDisplayed()

        // Filter to Loans and click the loan item -> opens AppRoute.Loans and marks read
        composeRule.onNodeWithTag("notif_filter_loans").performClick()
        val loanNotifId = "loan_${loanId}_ACTIVE"
        composeRule.onNodeWithTag("notification_item_$loanNotifId").assertIsDisplayed().performClick()

        assertEquals(listOf<AppRoute>(AppRoute.Loans), navigatedRoutes)
        assertEquals(1, dataChangedCalls)
        assertEquals(1, AppNotificationCenter.unreadCount(context))

        // Mark remaining notifications read via header action
        composeRule.onNodeWithTag("notifications_mark_all_read_btn").performClick()
        assertEquals(0, AppNotificationCenter.unreadCount(context))
    }

    @Test
    fun `QuickSendCardBottomSheet allows selecting any denomination when loan toggle is checked`() {
        CardStore.addCards(context, 100, "1001111", 1)
        CardStore.addCards(context, 250, "2502222", 1)

        composeRule.setContent {
            AlKamelSalesTheme(darkTheme = true) {
                QuickSendCardBottomSheet(
                    initialSim = 1,
                    initialCategory = 100,
                    onDismiss = {},
                    onDispatched = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Enable loan toggle, then pick category 250 (non-100 exception from Quick Send ONLY)
        composeRule.onNodeWithTag("quick_send_loan_row")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_send_cat_250")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()

        val confirmNode = composeRule.onNodeWithTag("quick_send_confirm_btn")
        val confirmTexts = confirmNode.fetchSemanticsNode().config.getOrElse(
            androidx.compose.ui.semantics.SemanticsProperties.Text
        ) { emptyList() }.map { it.text }
        val loanTexts = composeRule.onNodeWithTag("quick_send_loan_row").fetchSemanticsNode().config.getOrElse(
            androidx.compose.ui.semantics.SemanticsProperties.Text
        ) { emptyList() }.map { it.text }

        assertEquals(
            "confirmTexts=$confirmTexts loanTexts=$loanTexts",
            listOf("تأكيد صرف سلفة ${ye.alkamel.cardsender.ui.theme.ArabicTextFormat.riyal(250)}"),
            confirmTexts
        )
        assertTrue(
            "loanTexts=$loanTexts",
            loanTexts.any {
                it.contains("استثناء يدوي") &&
                    it.contains(ye.alkamel.cardsender.ui.theme.ArabicTextFormat.riyal(250)) &&
                    it.contains(ye.alkamel.cardsender.ui.theme.ArabicTextFormat.riyal(LoanManager.LOAN_AMOUNT))
            }
        )
    }

    @Test
    fun `manual loan supports custom denominations while subscriber self-request stays strictly 100 riyal`() {
        // Subscriber self-request without 10 purchases must still be rejected
        assertEquals(null, LoanManager.createPending(context, "772072056", 1))

        // Owner manual loan from Quick Send allows 250 riyal without requiring 10 purchases
        val manualLoanId = LoanManager.createManualPending(context, "772072056", 1, 250)
        assertTrue(!manualLoanId.isNullOrBlank())
        // Duplicate active/pending loan for same phone is still blocked
        assertEquals(null, LoanManager.createManualPending(context, "772072056", 1, 500))

        LoanManager.attachCard(context, manualLoanId!!, "2509988")
        LoanManager.finishRequest(context, manualLoanId, true)

        val activeCustom = LoanManager.active(context, "772072056")
        assertTrue(activeCustom != null)
        assertEquals(250, activeCustom!!.amount)
        assertTrue(activeCustom.isManual)

        // Manual 100-riyal loan from Quick Send must STILL be marked manual (distinct from subscriber auto request)
        val manual100Id = LoanManager.createManualPending(context, "773334455", 1, 100)!!
        LoanManager.finishRequest(context, manual100Id, true)
        val manual100 = LoanManager.active(context, "773334455")!!
        assertEquals(100, manual100.amount)
        assertTrue(manual100.isManual)

        // Subscriber with 10 purchases using «سلفني» (createPending) strictly receives 100 riyal & SOURCE_AUTO
        repeat(10) { SaleCounter.recordConfirmed(context, "775551122") }
        val subscriberLoanId = LoanManager.createPending(context, "775551122", 1)
        assertTrue(!subscriberLoanId.isNullOrBlank())
        LoanManager.finishRequest(context, subscriberLoanId!!, true)
        val subscriberLoan = LoanManager.active(context, "775551122")!!
        assertEquals(LoanManager.LOAN_AMOUNT, subscriberLoan.amount)
        assertFalse(subscriberLoan.isManual)

        // Backward compatibility: legacy 7-column CSV defaults to 100 riyal AUTO; 8-column non-100 infers MANUAL
        val ledgerFile = File(context.filesDir, StorageConstants.LOANS_LEDGER_FILE)
        ledgerFile.appendText("LN-LEGACY|771112233|1007777|1|2026-01-01 10:00:00|ACTIVE|\n")
        ledgerFile.appendText("LN-V8-CUSTOM|776667788|3004455|1|2026-01-01 10:05:00|ACTIVE||300\n")
        val legacyAuto = LoanManager.active(context, "771112233")!!
        assertEquals(100, legacyAuto.amount)
        assertFalse(legacyAuto.isManual)
        val legacyManual = LoanManager.active(context, "776667788")!!
        assertEquals(300, legacyManual.amount)
        assertTrue(legacyManual.isManual)
    }

    @Test
    fun `LoansScreen displays actual denomination and distinguishes manual vs automatic loan badges`() {
        // 1) Manual custom-denomination loan (250 riyal)
        val manualId = LoanManager.createManualPending(context, "772072056", 1, 250)!!
        LoanManager.attachCard(context, manualId, "2509911")
        LoanManager.finishRequest(context, manualId, true)

        // 2) Subscriber automatic loan (100 riyal)
        repeat(10) { SaleCounter.recordConfirmed(context, "775551122") }
        val autoId = LoanManager.createPending(context, "775551122", 2)!!
        LoanManager.attachCard(context, autoId, "1008822")
        LoanManager.finishRequest(context, autoId, true)

        composeRule.setContent {
            AlKamelSalesTheme(darkTheme = true) {
                ye.alkamel.cardsender.ui.screens.LoansScreen(onBack = {})
            }
        }
        composeRule.waitForIdle()

        fun assertBadgeText(tag: String, expected: String) {
            composeRule.onNode(
                androidx.compose.ui.test.hasTestTag(tag) and
                    androidx.compose.ui.test.hasAnyDescendant(androidx.compose.ui.test.hasText(expected))
            ).assertExists()
        }

        assertBadgeText("loan_source_badge_$manualId", "سلفة يدوية")
        assertBadgeText("loan_amount_badge_$manualId", "فئة ${ye.alkamel.cardsender.ui.theme.ArabicTextFormat.riyal(250)}")
        assertBadgeText("loan_source_badge_$autoId", "سلفة تلقائية")
        assertBadgeText("loan_amount_badge_$autoId", "فئة ${ye.alkamel.cardsender.ui.theme.ArabicTextFormat.riyal(100)}")
    }

    @Test
    fun `LoanSmsSentReceiver keeps allocated custom denomination card locked out of stock on SMS failure`() {
        CardStore.addCards(context, 250, "250887766", 1)
        val before250 = CardStore.count(context, 250, 1)
        val before100 = CardStore.count(context, 100, 1)

        val loanId = LoanManager.createManualPending(context, "772072056", 1, 250)!!
        val drawnCard = CardStore.takeFirstCard(context, 250, 1)!!
        LoanManager.attachCard(context, loanId, drawnCard)

        // Default BroadcastReceiver resultCode is 0 (RESULT_CANCELED != Activity.RESULT_OK), simulating SMS send failure
        val receiver = LoanSmsSentReceiver()
        val intent = android.content.Intent(context, LoanSmsSentReceiver::class.java).apply {
            putExtra("loan_id", loanId)
            putExtra("loan_phone", "772072056")
            putExtra("loan_card", drawnCard)
            putExtra("loan_sim", 1)
            putExtra("loan_amount", 250)
        }
        receiver.onReceive(context, intent)

        // Strict non-duplication guarantee: once drawn & submitted to Telephony, the card is NEVER returned to stock.
        assertEquals(before250 - 1, CardStore.count(context, 250, 1))
        assertEquals(before100, CardStore.count(context, 100, 1))
        assertEquals(null, LoanManager.active(context, "772072056"))
    }
}

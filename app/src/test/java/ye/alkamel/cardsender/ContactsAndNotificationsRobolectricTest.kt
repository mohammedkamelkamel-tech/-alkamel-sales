package ye.alkamel.cardsender

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
}

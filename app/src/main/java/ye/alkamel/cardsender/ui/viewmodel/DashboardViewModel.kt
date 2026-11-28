package ye.alkamel.cardsender.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ye.alkamel.cardsender.BackgroundHelper
import ye.alkamel.cardsender.CardQueueProcessor
import ye.alkamel.cardsender.CardStore
import ye.alkamel.cardsender.ContactMap
import ye.alkamel.cardsender.LicenseManager
import ye.alkamel.cardsender.LoanManager
import ye.alkamel.cardsender.Operation
import ye.alkamel.cardsender.OperationLog
import ye.alkamel.cardsender.PendingQueue
import ye.alkamel.cardsender.RewardManager
import ye.alkamel.cardsender.ServiceControl
import ye.alkamel.cardsender.StockNotification
import ye.alkamel.cardsender.UnavailableCardManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LowStockAlertItem(
    val sim: Int,
    val amount: Int,
    val remaining: Int,
    val threshold: Int
)

data class DashboardUiState(
    val isLoading: Boolean = true,
    val selectedSim: Int = 0, // 0 = All, 1 = SIM 1, 2 = SIM 2
    val servicesEnabled: Boolean = true,
    val batteryOptimizedIgnored: Boolean = false,
    val licenseText: String = "",
    val stockSim1: Int = 0,
    val stockSim2: Int = 0,
    val categoriesCountSim1: Int = 0,
    val categoriesCountSim2: Int = 0,
    val todaySalesCountSim1: Int = 0,
    val todaySalesCountSim2: Int = 0,
    val todaySalesValueSim1: Int = 0,
    val todaySalesValueSim2: Int = 0,
    val totalSalesCountAll: Int = 0,
    val pendingQueueCount: Int = 0,
    val reviewQueueCount: Int = 0,
    val activeLoansCount: Int = 0,
    val rewardEnabled: Boolean = false,
    val rewardRulesCount: Int = 0,
    val unavailableEnabled: Boolean = false,
    val mappedContactsCount: Int = 0,
    val lowStockAlerts: List<LowStockAlertItem> = emptyList(),
    val recentOperations: List<Operation> = emptyList(),
    val lastUpdatedLabel: String = "",
    val dataVersion: Int = 0
) {
    val visibleStock: Int
        get() = when (selectedSim) {
            1 -> stockSim1
            2 -> stockSim2
            else -> stockSim1 + stockSim2
        }

    val visibleCategoriesCount: Int
        get() = when (selectedSim) {
            1 -> categoriesCountSim1
            2 -> categoriesCountSim2
            else -> categoriesCountSim1 + categoriesCountSim2
        }

    val visibleTodaySalesCount: Int
        get() = when (selectedSim) {
            1 -> todaySalesCountSim1
            2 -> todaySalesCountSim2
            else -> todaySalesCountSim1 + todaySalesCountSim2
        }

    val visibleTodaySalesValue: Int
        get() = when (selectedSim) {
            1 -> todaySalesValueSim1
            2 -> todaySalesValueSim2
            else -> todaySalesValueSim1 + todaySalesValueSim2
        }

    val visibleLowStockAlerts: List<LowStockAlertItem>
        get() = if (selectedSim == 0) lowStockAlerts else lowStockAlerts.filter { it.sim == selectedSim }
}

/**
 * Activity/NavHost-scoped DashboardViewModel that loads 100% real data off the main thread
 * and preserves UI state across tab switches and sub-screen returns without unnecessary reloads.
 */
class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    private var hasLoadedOnce = false
    private var lastLoadedAtMs = 0L
    private var refreshJob: kotlinx.coroutines.Job? = null

    init {
        refresh(force = true)
    }

    fun selectSim(sim: Int) {
        if (sim !in 0..2) return
        _uiState.update { it.copy(selectedSim = sim) }
    }

    fun refreshIfNeeded() {
        if (!hasLoadedOnce) {
            refresh(force = true)
        }
    }

    fun refreshOnResume() {
        val now = System.currentTimeMillis()
        if (hasLoadedOnce && (now - lastLoadedAtMs) < 400L) return
        refresh(force = true)
    }

    fun refresh(force: Boolean = true) {
        if (!force && hasLoadedOnce) return
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = !hasLoadedOnce) }
            val snapshot = withContext(Dispatchers.IO) { loadSnapshot() }
            hasLoadedOnce = true
            lastLoadedAtMs = System.currentTimeMillis()
            _uiState.update { current ->
                snapshot.copy(
                    selectedSim = current.selectedSim,
                    isLoading = false,
                    dataVersion = current.dataVersion + 1
                )
            }
        }
    }

    fun setServicesEnabled(enabled: Boolean) {
        val ctx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            ServiceControl.setEnabled(ctx, enabled)
            if (enabled) {
                CardQueueProcessor.process(ctx)
            }
            val updated = loadSnapshot()
            _uiState.update { current ->
                updated.copy(
                    selectedSim = current.selectedSim,
                    isLoading = false,
                    dataVersion = current.dataVersion + 1
                )
            }
        }
    }

    private fun loadSnapshot(): DashboardUiState {
        val ctx = getApplication<Application>()
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val timeLabel = SimpleDateFormat("HH:mm", Locale.US).format(Date())

        val cats1 = CardStore.categories(ctx, 1)
        val cats2 = CardStore.categories(ctx, 2)

        val lowAlerts = mutableListOf<LowStockAlertItem>()
        var stock1 = 0
        cats1.forEach { amount ->
            val count = CardStore.count(ctx, amount, 1)
            stock1 += count
            val threshold = StockNotification.getThreshold(ctx, amount, 1)
            if (threshold > 0 && count <= threshold) {
                lowAlerts.add(LowStockAlertItem(sim = 1, amount = amount, remaining = count, threshold = threshold))
            }
        }

        var stock2 = 0
        cats2.forEach { amount ->
            val count = CardStore.count(ctx, amount, 2)
            stock2 += count
            val threshold = StockNotification.getThreshold(ctx, amount, 2)
            if (threshold > 0 && count <= threshold) {
                lowAlerts.add(LowStockAlertItem(sim = 2, amount = amount, remaining = count, threshold = threshold))
            }
        }

        val allSales = CardStore.sales(ctx)
        val todaySales1 = allSales.filter { it.sim != 2 && it.time.startsWith(todayKey) }
        val todaySales2 = allSales.filter { it.sim == 2 && it.time.startsWith(todayKey) }

        val queue = PendingQueue.pending(ctx)
        val reviewCount = queue.count { it.state == "REVIEW" }
        val recentOps = OperationLog.recent(ctx, limit = 3)

        val activeLoans = LoanManager.activeLoans(ctx).size
        val rewardEnabled = RewardManager.isEnabled(ctx)
        val rewardRules = RewardManager.rules(ctx).size
        val unavailableEnabled = UnavailableCardManager.isEnabled(ctx)
        val mappedCount = ContactMap.all(ctx, 1).size + ContactMap.all(ctx, 2).size

        return DashboardUiState(
            isLoading = false,
            servicesEnabled = ServiceControl.isEnabled(ctx),
            batteryOptimizedIgnored = BackgroundHelper.isIgnoringBatteryOptimizations(ctx),
            licenseText = LicenseManager.remainingText(ctx),
            stockSim1 = stock1,
            stockSim2 = stock2,
            categoriesCountSim1 = cats1.size,
            categoriesCountSim2 = cats2.size,
            todaySalesCountSim1 = todaySales1.size,
            todaySalesCountSim2 = todaySales2.size,
            todaySalesValueSim1 = todaySales1.sumOf { it.amount },
            todaySalesValueSim2 = todaySales2.sumOf { it.amount },
            totalSalesCountAll = allSales.size,
            pendingQueueCount = queue.size,
            reviewQueueCount = reviewCount,
            activeLoansCount = activeLoans,
            rewardEnabled = rewardEnabled,
            rewardRulesCount = rewardRules,
            unavailableEnabled = unavailableEnabled,
            mappedContactsCount = mappedCount,
            lowStockAlerts = lowAlerts,
            recentOperations = recentOps,
            lastUpdatedLabel = timeLabel
        )
    }
}

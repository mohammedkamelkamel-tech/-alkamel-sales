package ye.alkamel.cardsender.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ye.alkamel.cardsender.CardStore
import ye.alkamel.cardsender.R
import ye.alkamel.cardsender.Sale
import ye.alkamel.cardsender.ui.components.AlKamelBottomSheet
import ye.alkamel.cardsender.ui.components.AlKamelChoiceChipsRow
import ye.alkamel.cardsender.ui.components.AlKamelEmptyState
import ye.alkamel.cardsender.ui.components.AlKamelListItem
import ye.alkamel.cardsender.ui.components.AlKamelOutlinedButton
import ye.alkamel.cardsender.ui.components.AlKamelPrimaryButton
import ye.alkamel.cardsender.ui.components.AlKamelSearchBar
import ye.alkamel.cardsender.ui.components.BadgeTone
import ye.alkamel.cardsender.ui.components.FeatureActionCard
import ye.alkamel.cardsender.ui.components.JewelledKpiCard
import ye.alkamel.cardsender.ui.components.SectionHeader
import ye.alkamel.cardsender.ui.components.SimSelectorBar
import ye.alkamel.cardsender.ui.navigation.AppRoute
import ye.alkamel.cardsender.ui.theme.AlKamelIcons
import ye.alkamel.cardsender.ui.theme.AlKamelSpacing
import ye.alkamel.cardsender.ui.theme.AlKamelTheme
import ye.alkamel.cardsender.ui.theme.ArabicTextFormat
import ye.alkamel.cardsender.ui.theme.KpiEmeraldAccent
import ye.alkamel.cardsender.ui.theme.KpiEmeraldEnd
import ye.alkamel.cardsender.ui.theme.KpiEmeraldStart
import ye.alkamel.cardsender.ui.theme.KpiVioletAccent
import ye.alkamel.cardsender.ui.theme.KpiVioletEnd
import ye.alkamel.cardsender.ui.theme.KpiVioletStart
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SalesScreen(
    onOpenDrawer: () -> Unit,
    onNavigateSubRoute: (AppRoute) -> Unit,
    dataVersion: Int = 0
) {
    val context = LocalContext.current
    val ext = AlKamelTheme.colors
    var refreshKey by remember { mutableIntStateOf(0) }
    val reloadToken = refreshKey + dataVersion
    var selectedSim by rememberSaveable { mutableIntStateOf(0) }
    var periodFilter by rememberSaveable { mutableStateOf("today") } // today | all
    var query by rememberSaveable { mutableStateOf("") }
    var selectedSale by remember { mutableStateOf<Sale?>(null) }

    val todayKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val allSimSales = remember(selectedSim, reloadToken) {
        if (selectedSim == 0) CardStore.sales(context) else CardStore.sales(context, selectedSim)
    }
    val todaySales = remember(allSimSales, todayKey) {
        allSimSales.filter { it.time.startsWith(todayKey) }
    }
    val displayedSales = remember(allSimSales, todaySales, periodFilter, query) {
        val base = if (periodFilter == "today") todaySales else allSimSales
        val q = query.trim()
        if (q.isEmpty()) base else base.filter {
            it.card.contains(q, ignoreCase = true) ||
                it.phone.contains(q, ignoreCase = true) ||
                it.amount.toString().contains(q)
        }
    }

    fun copyText(label: String, value: String) {
        val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clip.setPrimaryClip(ClipData.newPlainText(label, value))
        Toast.makeText(context, "تم نسخ $label", Toast.LENGTH_SHORT).show()
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CenterAlignedTopAppBar(
            navigationIcon = {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier.testTag("sales_drawer_button")
                ) {
                    Icon(AlKamelIcons.Menu, contentDescription = "القائمة الجانبية")
                }
            },
            title = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.nav_sales), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        text = "السجل المؤكد • ${ArabicTextFormat.number(allSimSales.size)} كرت",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.amberGlow
                    )
                }
            },
            actions = {
                IconButton(
                    onClick = { refreshKey++ },
                    modifier = Modifier.testTag("sales_refresh_button")
                ) {
                    Icon(AlKamelIcons.Refresh, contentDescription = stringResource(R.string.action_refresh))
                }
            },
            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                containerColor = Color.Transparent,
                titleContentColor = MaterialTheme.colorScheme.onBackground,
                navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                actionIconContentColor = MaterialTheme.colorScheme.onBackground
            )
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(
                horizontal = AlKamelSpacing.screenHorizontal,
                vertical = AlKamelSpacing.xs
            ),
            verticalArrangement = Arrangement.spacedBy(AlKamelSpacing.sm)
        ) {
            item {
                SimSelectorBar(
                    selectedSim = selectedSim,
                    onSelect = { selectedSim = it },
                    includeAll = true
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ye.alkamel.cardsender.ui.theme.AlkamelDimens.GridSpacing)
                ) {
                    ye.alkamel.cardsender.ui.components.BentoQuickShortcutTile(
                        title = "مبيعات اليوم",
                        value = ArabicTextFormat.number(todaySales.size),
                        subtitle = ArabicTextFormat.riyal(todaySales.sumOf { it.amount }),
                        icon = AlKamelIcons.Sales,
                        accentColor = ye.alkamel.cardsender.ui.theme.AlkamelColors.BrandOrangeBright,
                        modifier = Modifier.weight(1f)
                    )
                    ye.alkamel.cardsender.ui.components.BentoQuickShortcutTile(
                        title = "الإجمالي الكلي",
                        value = ArabicTextFormat.riyal(allSimSales.sumOf { it.amount }),
                        subtitle = "${ArabicTextFormat.number(allSimSales.size)} كرت مؤكد",
                        icon = AlKamelIcons.Trend,
                        accentColor = ye.alkamel.cardsender.ui.theme.AlkamelColors.BrandBlueBright,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                FeatureActionCard(
                    title = "التقارير والإحصائيات التفصيلية",
                    subtitle = "الرسوم البيانية، تصفية الفترات، تفصيل الفئات، والنسخ والمشاركة",
                    icon = AlKamelIcons.SalesReport,
                    badgeText = "عرض",
                    accentColor = ye.alkamel.cardsender.ui.theme.AlkamelColors.BrandBlueBright,
                    onClick = { onNavigateSubRoute(AppRoute.SalesReport) },
                    tag = "sales_open_report_btn"
                )
            }

            item {
                AlKamelSearchBar(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = "ابحث برقم الكرت أو رقم العميل أو الفئة…",
                    tag = "sales_search_bar"
                )
            }

            item {
                AlKamelChoiceChipsRow(
                    items = listOf(
                        "today" to "مبيعات اليوم (${ArabicTextFormat.number(todaySales.size)})",
                        "all" to "كل المبيعات (${ArabicTextFormat.number(allSimSales.size)})"
                    ),
                    selected = periodFilter,
                    onSelect = { periodFilter = it }
                )
            }

            item {
                SectionHeader(title = "سجل المبيعات (${ArabicTextFormat.number(displayedSales.size)})")
            }

            if (displayedSales.isEmpty()) {
                item {
                    AlKamelEmptyState(
                        icon = AlKamelIcons.NavSalesActive,
                        title = if (query.isNotBlank()) "لا توجد نتائج مطابقة" else "لا توجد مبيعات في هذا النطاق",
                        description = if (query.isNotBlank()) "تحقق من رقم الكرت أو الهاتف وجرّب التبديل إلى «كل المبيعات»."
                        else "تُسجّل المبيعات تلقائياً فور تأكيد تسليم الكرت عبر SMS."
                    )
                }
            } else {
                itemsIndexed(displayedSales.take(200), key = { idx, s -> "${s.card}_${s.time}_$idx" }) { _, sale ->
                    AlKamelListItem(
                        title = "${ArabicTextFormat.riyal(sale.amount)} • ${ArabicTextFormat.ltr(sale.phone)}",
                        subtitle = "رقم الكرت: ${ArabicTextFormat.ltr(sale.card)}",
                        meta = ArabicTextFormat.ltr(sale.time),
                        leadingIcon = AlKamelIcons.Sales,
                        accentColor = ext.success,
                        trailingBadgeLabel = ArabicTextFormat.simLabel(sale.sim),
                        trailingBadgeTone = if (sale.sim == 2) BadgeTone.SIM2 else BadgeTone.SIM1,
                        showChevron = true,
                        onClick = { selectedSale = sale }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(AlKamelSpacing.lg)) }
        }
    }

    selectedSale?.let { sale ->
        AlKamelBottomSheet(
            title = "تفاصيل عملية البيع",
            subtitle = "${ArabicTextFormat.riyal(sale.amount)} • ${ArabicTextFormat.simLabel(sale.sim)}",
            onDismiss = { selectedSale = null }
        ) {
            AlKamelListItem(
                title = "رقم الكرت",
                subtitle = ArabicTextFormat.ltr(sale.card),
                leadingIcon = AlKamelIcons.Card
            )
            AlKamelListItem(
                title = "رقم المستلم",
                subtitle = ArabicTextFormat.ltr(sale.phone),
                meta = ArabicTextFormat.ltr(sale.time),
                leadingIcon = AlKamelIcons.AlternateNumbers
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.xs)
            ) {
                AlKamelPrimaryButton(
                    text = "نسخ الكرت",
                    icon = AlKamelIcons.Copy,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        copyText("رقم الكرت", sale.card)
                        selectedSale = null
                    }
                )
                AlKamelOutlinedButton(
                    text = "نسخ الرقم",
                    icon = AlKamelIcons.Copy,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        copyText("رقم الهاتف", sale.phone)
                        selectedSale = null
                    }
                )
            }
        }
    }
}

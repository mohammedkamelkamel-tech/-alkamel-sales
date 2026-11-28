package ye.alkamel.cardsender.ui.screens

import android.app.DatePickerDialog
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ye.alkamel.cardsender.CardStore
import ye.alkamel.cardsender.ui.components.AlKamelCard
import ye.alkamel.cardsender.ui.components.AlKamelChoiceChipsRow
import ye.alkamel.cardsender.ui.components.AlKamelEmptyState
import ye.alkamel.cardsender.ui.components.AlKamelListItem
import ye.alkamel.cardsender.ui.components.AlKamelOutlinedButton
import ye.alkamel.cardsender.ui.components.AlKamelPrimaryButton
import ye.alkamel.cardsender.ui.components.AlKamelSearchBar
import ye.alkamel.cardsender.ui.components.AlKamelTopBar
import ye.alkamel.cardsender.ui.components.BadgeTone
import ye.alkamel.cardsender.ui.components.KpiStatCard
import ye.alkamel.cardsender.ui.components.SectionHeader
import ye.alkamel.cardsender.ui.components.SimSelectorBar
import ye.alkamel.cardsender.ui.theme.AlKamelIcons
import ye.alkamel.cardsender.ui.theme.AlKamelSpacing
import ye.alkamel.cardsender.ui.theme.AlKamelTheme
import ye.alkamel.cardsender.ui.theme.ArabicTextFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun SalesReportScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val ext = AlKamelTheme.colors
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val today = remember { dateFormat.format(Date()) }

    var selectedSim by rememberSaveable { mutableIntStateOf(0) }
    var preset by rememberSaveable { mutableStateOf("TODAY") } // TODAY | WEEK | MONTH | ALL | CUSTOM
    var fromDate by rememberSaveable { mutableStateOf(today) }
    var toDate by rememberSaveable { mutableStateOf(today) }
    var query by rememberSaveable { mutableStateOf("") }

    fun applyPreset(key: String) {
        preset = key
        val cal = Calendar.getInstance()
        val end = dateFormat.format(cal.time)
        when (key) {
            "TODAY" -> {
                fromDate = end
                toDate = end
            }
            "WEEK" -> {
                cal.add(Calendar.DAY_OF_YEAR, -6)
                fromDate = dateFormat.format(cal.time)
                toDate = end
            }
            "MONTH" -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                fromDate = dateFormat.format(cal.time)
                toDate = end
            }
            "ALL" -> {
                fromDate = "2000-01-01"
                toDate = "2099-12-31"
            }
        }
    }

    fun pickDate(initial: String, onPicked: (String) -> Unit) {
        val cal = Calendar.getInstance()
        runCatching { dateFormat.parse(initial)?.let { cal.time = it } }
        DatePickerDialog(
            context,
            { _, year, month, day ->
                cal.set(year, month, day)
                preset = "CUSTOM"
                onPicked(dateFormat.format(cal.time))
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    val allSales = remember(selectedSim) {
        if (selectedSim == 0) CardStore.sales(context) else CardStore.sales(context, selectedSim)
    }
    val filteredSales = remember(allSales, fromDate, toDate, preset, query) {
        val q = query.trim()
        allSales.filter { sale ->
            val day = sale.time.take(10)
            val inRange = if (preset == "ALL") true else (day >= fromDate && day <= toDate)
            val matchesQuery = q.isEmpty() || sale.phone.contains(q) || sale.card.contains(q) || sale.amount.toString().contains(q)
            inRange && matchesQuery
        }
    }
    val totalValue = remember(filteredSales) { filteredSales.sumOf { it.amount } }
    val categoryBreakdown = remember(filteredSales) {
        filteredSales
            .groupBy { it.amount }
            .entries
            .sortedBy { it.key }
            .map { (amount, list) -> Triple(amount, list.size, list.sumOf { it.amount }) }
    }
    val dailyBreakdown = remember(filteredSales) {
        filteredSales
            .groupBy { it.time.take(10) }
            .entries
            .sortedByDescending { it.key }
            .map { (day, list) -> Triple(day, list.size, list.sumOf { it.amount }) }
    }

    fun copySummary() {
        val simText = when (selectedSim) {
            1 -> "SIM 1"
            2 -> "SIM 2"
            else -> "جميع الشرائح"
        }
        val periodText = if (preset == "ALL") "كل الفترات" else "$fromDate إلى $toDate"
        val summary = buildString {
            appendLine("تقرير مبيعات الكامل-مبيعات")
            appendLine("الشريحة: $simText")
            appendLine("الفترة: $periodText")
            appendLine("عدد الكروت: ${filteredSales.size}")
            appendLine("الإجمالي: $totalValue ريال")
            if (categoryBreakdown.isNotEmpty()) {
                appendLine("--- تفصيل الفئات ---")
                categoryBreakdown.forEach { (amount, count, sum) ->
                    appendLine("فئة $amount ريال: $count كرت = $sum ريال")
                }
            }
        }
        val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clip.setPrimaryClip(ClipData.newPlainText("sales_report", summary))
        Toast.makeText(context, "تم نسخ ملخص التقرير للحافظة", Toast.LENGTH_SHORT).show()
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AlKamelTopBar(
            title = "تقرير المبيعات التفصيلي",
            subtitle = if (preset == "ALL") "جميع الفترات" else "${ArabicTextFormat.ltr(fromDate)} — ${ArabicTextFormat.ltr(toDate)}",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(
                horizontal = AlKamelSpacing.screenHorizontal,
                vertical = AlKamelSpacing.sm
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
                AlKamelChoiceChipsRow(
                    items = listOf(
                        "TODAY" to "اليوم",
                        "WEEK" to "آخر 7 أيام",
                        "MONTH" to "هذا الشهر",
                        "ALL" to "الكل"
                    ),
                    selected = preset,
                    onSelect = ::applyPreset
                )
            }

            item {
                AlKamelCard {
                    Text("تحديد فترة مخصصة", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(AlKamelSpacing.xs))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.xs)
                    ) {
                        AlKamelOutlinedButton(
                            text = "من: ${if (preset == "ALL") "البداية" else fromDate}",
                            icon = AlKamelIcons.SalesReport,
                            modifier = Modifier.weight(1f),
                            tag = "report_from_date_btn",
                            onClick = { pickDate(if (preset == "ALL") today else fromDate) { fromDate = it } }
                        )
                        AlKamelOutlinedButton(
                            text = "إلى: ${if (preset == "ALL") "اليوم" else toDate}",
                            icon = AlKamelIcons.SalesReport,
                            modifier = Modifier.weight(1f),
                            tag = "report_to_date_btn",
                            onClick = { pickDate(if (preset == "ALL") today else toDate) { toDate = it } }
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.sm)
                ) {
                    KpiStatCard(
                        title = "الكروت المباعة",
                        value = ArabicTextFormat.number(filteredSales.size),
                        subtitle = "ضمن الفترة المحددة",
                        icon = AlKamelIcons.Sales,
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    KpiStatCard(
                        title = "إجمالي المبلغ",
                        value = ArabicTextFormat.riyal(totalValue),
                        subtitle = "${ArabicTextFormat.number(categoryBreakdown.size)} فئة مباعة",
                        icon = AlKamelIcons.Trend,
                        accentColor = ext.success,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                AlKamelPrimaryButton(
                    text = "نسخ ملخص التقرير",
                    icon = AlKamelIcons.Copy,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = filteredSales.isNotEmpty(),
                    tag = "report_copy_summary_btn",
                    onClick = ::copySummary
                )
            }

            if (categoryBreakdown.isNotEmpty()) {
                item { SectionHeader(title = "تفصيل المبيعات حسب الفئة") }
                items(categoryBreakdown, key = { it.first }) { (amount, count, sum) ->
                    AlKamelListItem(
                        title = "فئة ${ArabicTextFormat.riyal(amount)}",
                        subtitle = "الإجمالي: ${ArabicTextFormat.riyal(sum)}",
                        leadingIcon = AlKamelIcons.Card,
                        accentColor = ext.success,
                        trailingBadgeLabel = "${ArabicTextFormat.number(count)} كرت",
                        trailingBadgeTone = BadgeTone.SUCCESS
                    )
                }
            }

            if (dailyBreakdown.isNotEmpty()) {
                item { SectionHeader(title = "التفصيل اليومي (${ArabicTextFormat.number(dailyBreakdown.size)} يوم)") }
                items(dailyBreakdown.take(60), key = { "day_${it.first}" }) { (day, count, sum) ->
                    AlKamelListItem(
                        title = ArabicTextFormat.ltr(day),
                        subtitle = "إجمالي اليوم: ${ArabicTextFormat.riyal(sum)}",
                        leadingIcon = AlKamelIcons.SalesReport,
                        accentColor = MaterialTheme.colorScheme.primary,
                        trailingBadgeLabel = "${ArabicTextFormat.number(count)} كرت",
                        trailingBadgeTone = BadgeTone.INFO
                    )
                }
            }

            item {
                SectionHeader(title = "البحث داخل التقرير")
                AlKamelSearchBar(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = "ابحث برقم الكرت أو رقم العميل…",
                    tag = "report_search_bar"
                )
            }

            if (filteredSales.isEmpty()) {
                item {
                    AlKamelEmptyState(
                        icon = AlKamelIcons.SalesReport,
                        title = "لا توجد مبيعات في هذه الفترة",
                        description = "جرّب توسيع نطاق التاريخ أو التبديل إلى «الكل»."
                    )
                }
            } else {
                itemsIndexed(filteredSales.take(150), key = { idx, s -> "${s.card}_$idx" }) { _, sale ->
                    AlKamelListItem(
                        title = "${ArabicTextFormat.riyal(sale.amount)} • ${ArabicTextFormat.ltr(sale.phone)}",
                        subtitle = "كرت: ${ArabicTextFormat.ltr(sale.card)}",
                        meta = ArabicTextFormat.ltr(sale.time),
                        leadingIcon = AlKamelIcons.Sales,
                        accentColor = ext.success,
                        trailingBadgeLabel = ArabicTextFormat.simLabel(sale.sim),
                        trailingBadgeTone = if (sale.sim == 2) BadgeTone.SIM2 else BadgeTone.SIM1
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(AlKamelSpacing.lg)) }
        }
    }
}

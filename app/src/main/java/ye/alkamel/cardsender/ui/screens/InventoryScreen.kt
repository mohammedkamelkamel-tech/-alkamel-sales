package ye.alkamel.cardsender.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ye.alkamel.cardsender.CardStore
import ye.alkamel.cardsender.R
import ye.alkamel.cardsender.StockNotification
import ye.alkamel.cardsender.ui.components.AlKamelBadge
import ye.alkamel.cardsender.ui.components.AlKamelBottomSheet
import ye.alkamel.cardsender.ui.components.AlKamelChoiceChipsRow
import ye.alkamel.cardsender.ui.components.AlKamelConfirmDialog
import ye.alkamel.cardsender.ui.components.AlKamelDangerButton
import ye.alkamel.cardsender.ui.components.AlKamelEmptyState
import ye.alkamel.cardsender.ui.components.AlKamelIconActionButton
import ye.alkamel.cardsender.ui.components.AlKamelOutlinedButton
import ye.alkamel.cardsender.ui.components.AlKamelPrimaryButton
import ye.alkamel.cardsender.ui.components.AlKamelSearchBar
import ye.alkamel.cardsender.ui.components.AlKamelSecondaryButton
import ye.alkamel.cardsender.ui.components.AlKamelTextField
import ye.alkamel.cardsender.ui.components.BadgeTone
import ye.alkamel.cardsender.ui.components.FeatureActionCard
import ye.alkamel.cardsender.ui.components.KpiStatCard
import ye.alkamel.cardsender.ui.components.SectionHeader
import ye.alkamel.cardsender.ui.components.SimSelectorBar
import ye.alkamel.cardsender.ui.navigation.AppRoute
import ye.alkamel.cardsender.ui.theme.AlKamelIcons
import ye.alkamel.cardsender.ui.theme.AlKamelRadius
import ye.alkamel.cardsender.ui.theme.AlKamelSpacing
import ye.alkamel.cardsender.ui.theme.AlKamelTheme
import ye.alkamel.cardsender.ui.theme.ArabicTextFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventoryScreen(
    onOpenDrawer: () -> Unit,
    onNavigateSubRoute: (AppRoute) -> Unit,
    onDataChanged: () -> Unit = {},
    dataVersion: Int = 0
) {
    val context = LocalContext.current
    val ext = AlKamelTheme.colors
    var refreshKey by remember { mutableIntStateOf(0) }
    val reloadToken = refreshKey + dataVersion
    var selectedSim by rememberSaveable { mutableIntStateOf(1) }
    var selectedCategory by rememberSaveable { mutableIntStateOf(-1) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCards by remember { mutableStateOf(setOf<String>()) }

    var pendingSingleDelete by remember { mutableStateOf<String?>(null) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    var showRemoveFirstSheet by remember { mutableStateOf(false) }
    var removeQuantityText by remember { mutableStateOf("") }

    val categories = remember(selectedSim, reloadToken) { CardStore.categories(context, selectedSim) }
    val activeCategory = remember(categories, selectedCategory) {
        if (selectedCategory in categories) selectedCategory else categories.firstOrNull() ?: -1
    }
    val totalSimStock = remember(categories, selectedSim, reloadToken) {
        categories.sumOf { CardStore.count(context, it, selectedSim) }
    }
    val lowCount = remember(categories, selectedSim, reloadToken) {
        categories.count { amount ->
            val t = StockNotification.getThreshold(context, amount, selectedSim)
            t > 0 && CardStore.count(context, amount, selectedSim) <= t
        }
    }
    val cardsInCategory = remember(activeCategory, selectedSim, reloadToken) {
        if (activeCategory > 0) CardStore.cards(context, activeCategory, selectedSim) else emptyList()
    }
    val filteredCards = remember(cardsInCategory, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) cardsInCategory else cardsInCategory.filter { it.contains(q, ignoreCase = true) }
    }

    fun copyCard(card: String) {
        val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clip.setPrimaryClip(ClipData.newPlainText("card", card))
        Toast.makeText(context, "تم نسخ رقم الكرت", Toast.LENGTH_SHORT).show()
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CenterAlignedTopAppBar(
            navigationIcon = {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier.testTag("inventory_drawer_button")
                ) {
                    Icon(AlKamelIcons.Menu, contentDescription = "القائمة الجانبية")
                }
            },
            title = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.nav_inventory), style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "${ArabicTextFormat.simLabel(selectedSim)} • ${ArabicTextFormat.number(totalSimStock)} كرت متاح",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            actions = {
                IconButton(
                    onClick = { refreshKey++ },
                    modifier = Modifier.testTag("inventory_refresh_button")
                ) {
                    Icon(AlKamelIcons.Refresh, contentDescription = stringResource(R.string.action_refresh))
                }
            },
            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                titleContentColor = MaterialTheme.colorScheme.onBackground
            )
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
                    onSelect = {
                        selectedSim = it
                        selectedCards = emptySet()
                    }
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.sm)
                ) {
                    KpiStatCard(
                        title = "رصيد ${ArabicTextFormat.simLabel(selectedSim)}",
                        value = ArabicTextFormat.number(totalSimStock),
                        subtitle = "${ArabicTextFormat.number(categories.size)} فئة مهيأة",
                        icon = AlKamelIcons.NavInventoryActive,
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    KpiStatCard(
                        title = "تنبيهات النقص",
                        value = ArabicTextFormat.number(lowCount),
                        subtitle = if (lowCount > 0) "فئات تحتاج تعبئة" else "جميع الفئات آمنة",
                        icon = AlKamelIcons.StockAlert,
                        accentColor = if (lowCount > 0) ext.warning else ext.success,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateSubRoute(AppRoute.StockAlerts) }
                    )
                }
            }

            // Primary Inventory Actions
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.xs)
                ) {
                    AlKamelPrimaryButton(
                        text = "إضافة كروت",
                        icon = AlKamelIcons.AddCard,
                        onClick = { onNavigateSubRoute(AppRoute.AddCards) },
                        modifier = Modifier.weight(1f),
                        tag = "inv_add_cards_btn"
                    )
                    AlKamelSecondaryButton(
                        text = "نقل كروت",
                        icon = AlKamelIcons.MoveCards,
                        onClick = { onNavigateSubRoute(AppRoute.MoveCards) },
                        modifier = Modifier.weight(1f),
                        tag = "inv_move_cards_btn"
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.xs)
                ) {
                    FeatureActionCard(
                        title = "الفئات",
                        subtitle = "${ArabicTextFormat.number(categories.size)} فئة",
                        icon = AlKamelIcons.Categories,
                        onClick = { onNavigateSubRoute(AppRoute.Categories) },
                        modifier = Modifier.weight(1f),
                        tag = "inv_categories_btn"
                    )
                    FeatureActionCard(
                        title = "البادئات",
                        subtitle = "توجيه تلقائي",
                        icon = AlKamelIcons.Prefixes,
                        accentColor = ext.info,
                        onClick = { onNavigateSubRoute(AppRoute.CategoryPrefixes) },
                        modifier = Modifier.weight(1f),
                        tag = "inv_prefixes_btn"
                    )
                }
            }

            if (categories.isEmpty()) {
                item {
                    AlKamelEmptyState(
                        icon = AlKamelIcons.Categories,
                        title = "لا توجد فئات في ${ArabicTextFormat.simLabel(selectedSim)}",
                        description = "أنشئ فئة كروت أولاً ثم ابدأ بإضافة أرقام الكروت.",
                        actionLabel = "إدارة الفئات",
                        onAction = { onNavigateSubRoute(AppRoute.Categories) }
                    )
                }
            } else {
                item {
                    SectionHeader(
                        title = "تصفح كروت الفئة",
                        actionLabel = if (cardsInCategory.isNotEmpty()) "سحب كمية" else null,
                        onAction = { showRemoveFirstSheet = true }
                    )
                    AlKamelChoiceChipsRow(
                        items = categories.map { amount ->
                            val c = CardStore.count(context, amount, selectedSim)
                            amount to "${ArabicTextFormat.number(amount)} ر.ي (${ArabicTextFormat.number(c)})"
                        },
                        selected = activeCategory,
                        onSelect = {
                            selectedCategory = it
                            selectedCards = emptySet()
                        }
                    )
                }

                item {
                    AlKamelSearchBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = "ابحث برقم الكرت داخل فئة ${ArabicTextFormat.riyal(activeCategory)}…",
                        tag = "inv_search_cards"
                    )
                }

                if (selectedCards.isNotEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(AlKamelRadius.md),
                            color = ext.dangerContainer,
                            border = BorderStroke(1.dp, ext.dangerStroke),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AlKamelSpacing.md, vertical = AlKamelSpacing.xs),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "تم تحديد ${ArabicTextFormat.number(selectedCards.size)} كرت",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = ext.danger
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.xs)) {
                                    AlKamelOutlinedButton(
                                        text = "إلغاء",
                                        onClick = { selectedCards = emptySet() },
                                        tag = "inv_clear_selection"
                                    )
                                    AlKamelDangerButton(
                                        text = "حذف المحدد",
                                        icon = AlKamelIcons.Delete,
                                        onClick = { showBulkDeleteConfirm = true },
                                        tag = "inv_delete_selected_btn"
                                    )
                                }
                            }
                        }
                    }
                }

                if (filteredCards.isEmpty()) {
                    item {
                        AlKamelEmptyState(
                            icon = AlKamelIcons.Card,
                            title = if (cardsInCategory.isEmpty()) "لا توجد كروت في فئة ${ArabicTextFormat.riyal(activeCategory)}" else "لا توجد كروت مطابقة للبحث",
                            description = if (cardsInCategory.isEmpty()) "اضغط «إضافة كروت» لاستيراد ملف PDF أو نصي أو إدخال الأرقام يدوياً." else "جرّب جزءاً آخر من رقم الكرت.",
                            actionLabel = if (cardsInCategory.isEmpty()) "إضافة كروت الآن" else null,
                            onAction = if (cardsInCategory.isEmpty()) ({ onNavigateSubRoute(AppRoute.AddCards) }) else null
                        )
                    }
                } else {
                    items(filteredCards.take(150), key = { "${selectedSim}_${activeCategory}_$it" }) { card ->
                        val isChecked = card in selectedCards
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedCards = if (isChecked) selectedCards - card else selectedCards + card
                                },
                            shape = RoundedCornerShape(AlKamelRadius.md),
                            color = if (isChecked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (isChecked) MaterialTheme.colorScheme.primary else ext.cardBorder
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AlKamelSpacing.sm, vertical = AlKamelSpacing.xs),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        selectedCards = if (checked) selectedCards + card else selectedCards - card
                                    }
                                )
                                Spacer(modifier = Modifier.width(AlKamelSpacing.xxs))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ArabicTextFormat.ltr(card),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "فئة ${ArabicTextFormat.riyal(activeCategory)} • ${ArabicTextFormat.simLabel(selectedSim)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                AlKamelIconActionButton(
                                    icon = AlKamelIcons.Copy,
                                    contentDescription = "نسخ رقم الكرت",
                                    onClick = { copyCard(card) }
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                AlKamelIconActionButton(
                                    icon = AlKamelIcons.Delete,
                                    contentDescription = "حذف الكرت",
                                    tint = ext.danger,
                                    containerColor = ext.dangerContainer,
                                    onClick = { pendingSingleDelete = card }
                                )
                            }
                        }
                    }
                    if (filteredCards.size > 150) {
                        item {
                            AlKamelBadge(
                                label = "يتم عرض أول 150 كرت من أصل ${ArabicTextFormat.number(filteredCards.size)} — استخدم البحث للوصول السريع",
                                tone = BadgeTone.INFO,
                                showDot = false
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(AlKamelSpacing.lg)) }
        }
    }

    pendingSingleDelete?.let { cardToDelete ->
        AlKamelConfirmDialog(
            title = "حذف كرت من المخزون",
            message = "هل تريد حذف الكرت ${ArabicTextFormat.ltr(cardToDelete)} من فئة ${ArabicTextFormat.riyal(activeCategory)} (${ArabicTextFormat.simLabel(selectedSim)})؟",
            confirmLabel = "حذف الكرت",
            isDestructive = true,
            onConfirm = {
                val ok = CardStore.deleteCard(context, activeCategory, cardToDelete, selectedSim)
                pendingSingleDelete = null
                selectedCards = selectedCards - cardToDelete
                refreshKey++
                onDataChanged()
                Toast.makeText(context, if (ok) "تم حذف الكرت من المخزون" else "تعذر حذف الكرت", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { pendingSingleDelete = null }
        )
    }

    if (showBulkDeleteConfirm) {
        AlKamelConfirmDialog(
            title = "حذف الكروت المحددة",
            message = "سيتم حذف ${ArabicTextFormat.number(selectedCards.size)} كرت من فئة ${ArabicTextFormat.riyal(activeCategory)} نهائياً.",
            confirmLabel = "حذف المحدد",
            isDestructive = true,
            onConfirm = {
                val deleted = CardStore.deleteCards(context, activeCategory, selectedCards, selectedSim)
                showBulkDeleteConfirm = false
                selectedCards = emptySet()
                refreshKey++
                onDataChanged()
                Toast.makeText(context, "تم حذف $deleted كرت بنجاح", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showBulkDeleteConfirm = false }
        )
    }

    if (showRemoveFirstSheet && activeCategory > 0) {
        AlKamelBottomSheet(
            title = "سحب كمية من بداية المخزون",
            subtitle = "فئة ${ArabicTextFormat.riyal(activeCategory)} • المتاح حالياً ${ArabicTextFormat.number(cardsInCategory.size)} كرت",
            onDismiss = { showRemoveFirstSheet = false }
        ) {
            AlKamelTextField(
                value = removeQuantityText,
                onValueChange = { removeQuantityText = it.filter(Char::isDigit) },
                label = "عدد الكروت المراد سحبها",
                placeholder = "مثال: 5",
                forceLtrContent = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                tag = "inv_remove_qty_input"
            )
            AlKamelDangerButton(
                text = "سحب وحذف من المخزون",
                icon = AlKamelIcons.Delete,
                modifier = Modifier.fillMaxWidth(),
                tag = "inv_remove_qty_confirm",
                onClick = {
                    val qty = removeQuantityText.toIntOrNull() ?: 0
                    if (qty <= 0) {
                        Toast.makeText(context, "أدخل عدداً صحيحاً أكبر من صفر", Toast.LENGTH_SHORT).show()
                    } else {
                        val removed = CardStore.removeFirstCards(context, activeCategory, qty, selectedSim)
                        removeQuantityText = ""
                        showRemoveFirstSheet = false
                        refreshKey++
                        onDataChanged()
                        Toast.makeText(context, "تم سحب $removed كرت من بداية المخزون", Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }
    }
}

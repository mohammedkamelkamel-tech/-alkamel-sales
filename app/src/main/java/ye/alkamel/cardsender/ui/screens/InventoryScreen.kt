package ye.alkamel.cardsender.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ye.alkamel.cardsender.CardStore
import ye.alkamel.cardsender.R
import ye.alkamel.cardsender.StockNotification
import ye.alkamel.cardsender.ui.components.AlKamelBadge
import ye.alkamel.cardsender.ui.components.AlKamelBottomSheet
import ye.alkamel.cardsender.ui.components.AlKamelConfirmDialog
import ye.alkamel.cardsender.ui.components.AlKamelDangerButton
import ye.alkamel.cardsender.ui.components.AlKamelEmptyState
import ye.alkamel.cardsender.ui.components.AlKamelHeroCard
import ye.alkamel.cardsender.ui.components.AlKamelIconActionButton
import ye.alkamel.cardsender.ui.components.AlKamelOutlinedButton
import ye.alkamel.cardsender.ui.components.AlKamelPrimaryButton
import ye.alkamel.cardsender.ui.components.AlKamelSearchBar
import ye.alkamel.cardsender.ui.components.AlKamelTextField
import ye.alkamel.cardsender.ui.components.BadgeTone
import ye.alkamel.cardsender.ui.components.FeatureActionCard
import ye.alkamel.cardsender.ui.components.SectionHeader
import ye.alkamel.cardsender.ui.components.SimSelectorBar
import ye.alkamel.cardsender.ui.navigation.AppRoute
import ye.alkamel.cardsender.ui.theme.AlKamelIcons
import ye.alkamel.cardsender.ui.theme.AlKamelSpacing
import ye.alkamel.cardsender.ui.theme.AlKamelTheme
import ye.alkamel.cardsender.ui.theme.AlkamelColors
import ye.alkamel.cardsender.ui.theme.AlkamelDimens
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
    val categoryCounts = remember(categories, selectedSim, reloadToken) {
        categories.associateWith { CardStore.count(context, it, selectedSim) }
    }
    val totalSimStock = remember(categoryCounts) {
        categoryCounts.values.sum()
    }
    val maxCategoryCount = remember(categoryCounts) {
        (categoryCounts.values.maxOrNull() ?: 1).coerceAtLeast(1)
    }
    val lowCount = remember(categories, categoryCounts, selectedSim, reloadToken) {
        categories.count { amount ->
            val t = StockNotification.getThreshold(context, amount, selectedSim)
            t > 0 && (categoryCounts[amount] ?: 0) <= t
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
                    Text("مخزون الكروت", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${ArabicTextFormat.simLabel(selectedSim)} • ${ArabicTextFormat.number(totalSimStock)} كرت متاح",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.brandOrange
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
                horizontal = AlkamelDimens.ScreenPadding,
                vertical = AlKamelSpacing.xs
            ),
            verticalArrangement = Arrangement.spacedBy(AlkamelDimens.GridSpacing)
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

            // Primary Orange Add CTA + Quick Search Row (matching Bento Inventory reference)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AlKamelPrimaryButton(
                        text = "إضافة كروت",
                        icon = AlKamelIcons.AddCard,
                        onClick = { onNavigateSubRoute(AppRoute.AddCards) },
                        modifier = Modifier.weight(0.95f),
                        tag = "inv_add_cards_btn"
                    )
                    AlKamelSearchBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = "ابحث برقم الكرت…",
                        modifier = Modifier.weight(1.05f),
                        tag = "inv_search_cards"
                    )
                }
            }

            // 24.dp Bento Total Inventory Hero Card with Royal Blue Gradient & Move CTA
            item {
                AlKamelHeroCard(brush = AlkamelColors.BlueHeroGradient) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(AlkamelDimens.CardCornerSmall))
                                    .background(Color.White.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = AlKamelIcons.NavInventoryActive,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "إجمالي الكروت المتاحة",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.82f)
                                )
                                Text(
                                    text = "${ArabicTextFormat.number(totalSimStock)} كرت",
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "${ArabicTextFormat.number(categories.size)} فئة • ${
                                        if (lowCount > 0) "${ArabicTextFormat.number(lowCount)} منخفضة" else "المخزون مستقر"
                                    }",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (lowCount > 0) AlkamelColors.BrandOrangeSoft else Color.White.copy(alpha = 0.80f)
                                )
                            }
                        }
                        Button(
                            onClick = { onNavigateSubRoute(AppRoute.MoveCards) },
                            shape = RoundedCornerShape(AlkamelDimens.CardCornerSmall),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White.copy(alpha = 0.16f),
                                contentColor = Color.White
                            ),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("inv_move_cards_btn")
                        ) {
                            Icon(
                                imageVector = AlKamelIcons.MoveCards,
                                contentDescription = null,
                                tint = AlkamelColors.BrandOrangeBright,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "نقل",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AlkamelDimens.GridSpacing)
                ) {
                    FeatureActionCard(
                        title = "الفئات",
                        subtitle = "${ArabicTextFormat.number(categories.size)} فئة",
                        icon = AlKamelIcons.Categories,
                        accentColor = AlkamelColors.BrandOrangeBright,
                        onClick = { onNavigateSubRoute(AppRoute.Categories) },
                        modifier = Modifier.weight(1f),
                        tag = "inv_categories_btn"
                    )
                    FeatureActionCard(
                        title = "البادئات",
                        subtitle = "توجيه تلقائي",
                        icon = AlKamelIcons.Prefixes,
                        accentColor = AlkamelColors.BrandBlueBright,
                        onClick = { onNavigateSubRoute(AppRoute.CategoryPrefixes) },
                        modifier = Modifier.weight(1f),
                        tag = "inv_prefixes_btn"
                    )
                }
            }

            if (lowCount > 0) {
                item {
                    FeatureActionCard(
                        title = "تنبيهات انخفاض المخزون",
                        subtitle = "يوجد ${ArabicTextFormat.number(lowCount)} فئة وصلت للحد الأدنى",
                        icon = AlKamelIcons.StockAlert,
                        badgeText = ArabicTextFormat.number(lowCount),
                        accentColor = AlkamelColors.BrandRed,
                        onClick = { onNavigateSubRoute(AppRoute.StockAlerts) },
                        tag = "inv_stock_alerts_btn"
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
                        title = "فئات الكروت (${ArabicTextFormat.number(categories.size)})",
                        actionLabel = if (cardsInCategory.isNotEmpty()) "سحب كمية" else null,
                        onAction = { showRemoveFirstSheet = true }
                    )
                }

                items(categories, key = { "cat_${selectedSim}_$it" }) { amount ->
                    val count = categoryCounts[amount] ?: 0
                    val isSelected = amount == activeCategory
                    val threshold = StockNotification.getThreshold(context, amount, selectedSim)
                    val isLow = threshold > 0 && count <= threshold
                    val ratio = (count.toFloat() / maxCategoryCount.toFloat()).coerceIn(0.06f, 1f)
                    BentoDenominationCard(
                        amount = amount,
                        count = count,
                        fillRatio = if (count > 0) ratio else 0f,
                        isSelected = isSelected,
                        isLow = isLow,
                        onClick = {
                            selectedCategory = amount
                            selectedCards = emptySet()
                        }
                    )
                }

                item {
                    SectionHeader(title = "كروت فئة ${ArabicTextFormat.riyal(activeCategory)} (${ArabicTextFormat.number(filteredCards.size)})")
                }

                if (selectedCards.isNotEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(AlkamelDimens.CardCornerMedium),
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
                                .clip(RoundedCornerShape(AlkamelDimens.CardCornerMedium))
                                .clickable {
                                    selectedCards = if (isChecked) selectedCards - card else selectedCards + card
                                },
                            shape = RoundedCornerShape(AlkamelDimens.CardCornerMedium),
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
                                    tint = AlkamelColors.BrandRed,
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

/**
 * Bento Denomination Card (18.dp corners, 1.dp border) with Red/Orange/Blue category pill,
 * real stock count, visual stock progress indicator, and Royal Blue selection pill.
 */
@Composable
private fun BentoDenominationCard(
    amount: Int,
    count: Int,
    fillRatio: Float,
    isSelected: Boolean,
    isLow: Boolean,
    onClick: () -> Unit
) {
    val ext = AlKamelTheme.colors
    val badgeAccent = when {
        isLow -> AlkamelColors.BrandRed
        amount <= 100 -> AlkamelColors.BrandRed
        amount <= 200 -> AlkamelColors.BrandOrangeBright
        amount <= 300 -> AlkamelColors.BrandBlueBright
        amount <= 500 -> AlkamelColors.BrandRed
        else -> AlkamelColors.BrandOrange
    }
    val shape = RoundedCornerShape(AlkamelDimens.CardCornerMedium)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick)
            .testTag("inv_category_strip_$amount"),
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isSelected) 1.6.dp else 1.dp,
            color = if (isSelected) AlkamelColors.BrandBlueBright else ext.cardBorder
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    // Color-Coded Denomination Badge
                    Surface(
                        shape = RoundedCornerShape(AlkamelDimens.CardCornerSmall),
                        color = badgeAccent.copy(alpha = if (ext.isDark) 0.18f else 0.12f),
                        border = BorderStroke(1.dp, badgeAccent.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = ArabicTextFormat.number(amount),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = badgeAccent
                            )
                            Text(
                                text = "ريال",
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeAccent
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "${ArabicTextFormat.number(count)} كرت",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = when {
                                isLow -> "مخزون منخفض • يحتاج تعبئة"
                                isSelected -> "الفئة المفتوحة حالياً"
                                else -> "متاح للإرسال التلقائي"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isLow) AlkamelColors.BrandRed else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(AlkamelDimens.CardCornerSmall),
                    color = if (isSelected) AlkamelColors.BrandBlueBright else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isSelected) AlKamelIcons.Success else AlKamelIcons.Send,
                            contentDescription = null,
                            tint = if (isSelected) Color.White else AlkamelColors.BrandBlueBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isSelected) "محددة" else "عرض",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Clean Stock Level Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(AlkamelDimens.PillCorner))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                if (fillRatio > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fillRatio)
                            .height(6.dp)
                            .clip(RoundedCornerShape(AlkamelDimens.PillCorner))
                            .background(badgeAccent)
                    )
                }
            }
        }
    }
}

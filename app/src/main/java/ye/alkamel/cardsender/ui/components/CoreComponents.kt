package ye.alkamel.cardsender.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ye.alkamel.cardsender.ui.theme.AlKamelIcons
import ye.alkamel.cardsender.ui.theme.AlKamelRadius
import ye.alkamel.cardsender.ui.theme.AlKamelSizes
import ye.alkamel.cardsender.ui.theme.AlKamelSpacing
import ye.alkamel.cardsender.ui.theme.AlKamelTheme
import ye.alkamel.cardsender.ui.theme.ArabicTextFormat
import ye.alkamel.cardsender.ui.theme.pressScale

enum class StatusTone { SUCCESS, WARNING, DANGER, NEUTRAL }

private fun StatusTone.toBadgeTone(): BadgeTone = when (this) {
    StatusTone.SUCCESS -> BadgeTone.SUCCESS
    StatusTone.WARNING -> BadgeTone.WARNING
    StatusTone.DANGER -> BadgeTone.DANGER
    StatusTone.NEUTRAL -> BadgeTone.NEUTRAL
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlKamelTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {}
) {
    CenterAlignedTopAppBar(
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("top_bar_back_button")
                ) {
                    Icon(
                        imageVector = AlKamelIcons.Back,
                        contentDescription = "رجوع"
                    )
                }
            }
        },
        actions = { actions() },
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
            containerColor = Color.Transparent,
            titleContentColor = MaterialTheme.colorScheme.onBackground,
            navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
            actionIconContentColor = MaterialTheme.colorScheme.onBackground
        )
    )
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = AlKamelSpacing.xs, bottom = AlKamelSpacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            TextButton(onClick = onAction) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    tone: StatusTone,
    modifier: Modifier = Modifier
) {
    AlKamelBadge(
        label = label,
        tone = tone.toBadgeTone(),
        modifier = modifier,
        showDot = true
    )
}

@Composable
fun KpiStatCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(AlKamelRadius.lg))
            .then(
                if (onClick != null) {
                    Modifier
                        .pressScale(interactionSource)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = ripple(),
                            onClick = onClick
                        )
                } else Modifier
            ),
        shape = RoundedCornerShape(AlKamelRadius.lg),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(AlKamelSizes.cardStroke, AlKamelTheme.colors.cardBorder),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(AlKamelSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(AlKamelSpacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(AlKamelSizes.iconBoxSmall)
                        .clip(RoundedCornerShape(AlKamelRadius.xs))
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(AlKamelSizes.iconSmall)
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SimSelectorBar(
    selectedSim: Int,
    onSelect: (Int) -> Unit,
    includeAll: Boolean = false,
    modifier: Modifier = Modifier
) {
    val ext = AlKamelTheme.colors
    val options = buildList {
        if (includeAll) add(0 to "الكل")
        add(1 to ArabicTextFormat.simLabel(1))
        add(2 to ArabicTextFormat.simLabel(2))
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AlKamelRadius.md),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(AlKamelSizes.cardStroke, ext.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AlKamelSpacing.xxs),
            horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.xxs)
        ) {
            options.forEach { (value, label) ->
                val active = selectedSim == value
                val activeBg = when (value) {
                    1 -> ext.sim1
                    2 -> ext.sim2
                    else -> MaterialTheme.colorScheme.primary
                }
                val interactionSource = remember { MutableInteractionSource() }
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = AlKamelSizes.minTouchTarget)
                        .clip(RoundedCornerShape(AlKamelRadius.sm))
                        .pressScale(interactionSource, pressedScale = 0.96f)
                        .testTag("sim_selector_$value")
                        .clickable(
                            interactionSource = interactionSource,
                            indication = ripple(),
                            onClick = { onSelect(value) }
                        ),
                    shape = RoundedCornerShape(AlKamelRadius.sm),
                    color = if (active) activeBg else Color.Transparent
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FeatureActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    tag: String = ""
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AlKamelRadius.md))
            .pressScale(interactionSource)
            .then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            ),
        shape = RoundedCornerShape(AlKamelRadius.md),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(AlKamelSizes.cardStroke, AlKamelTheme.colors.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .padding(horizontal = AlKamelSpacing.md, vertical = AlKamelSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(AlKamelSizes.iconBoxMedium)
                    .clip(RoundedCornerShape(AlKamelRadius.sm))
                    .background(accentColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(AlKamelSizes.iconMedium)
                )
            }
            Spacer(modifier = Modifier.width(AlKamelSpacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!badgeText.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(AlKamelSpacing.xs))
                Surface(
                    shape = RoundedCornerShape(AlKamelRadius.pill),
                    color = accentColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelMedium,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(AlKamelSpacing.xxs))
            Icon(
                imageVector = AlKamelIcons.Chevron,
                contentDescription = null,
                tint = AlKamelTheme.colors.textMuted,
                modifier = Modifier.size(AlKamelSizes.iconMedium)
            )
        }
    }
}

@Composable
fun EmptyStateBanner(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier
) {
    AlKamelEmptyState(
        icon = icon,
        title = title,
        description = description,
        modifier = modifier
    )
}

@Composable
fun SafetyConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    dismissLabel: String = "إلغاء",
    isDestructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlKamelConfirmDialog(
        title = title,
        message = message,
        confirmLabel = confirmLabel,
        dismissLabel = dismissLabel,
        isDestructive = isDestructive,
        onConfirm = onConfirm,
        onDismiss = onDismiss
    )
}

package ye.alkamel.cardsender.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
import ye.alkamel.cardsender.ui.theme.BrandCyanBright
import ye.alkamel.cardsender.ui.theme.pressScale

@Composable
fun AlKamelCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    tag: String = "",
    content: @Composable ColumnScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .fillMaxWidth()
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
            )
            .then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier),
        shape = RoundedCornerShape(AlKamelRadius.lg),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(AlKamelSizes.cardStroke, AlKamelTheme.colors.cardBorder),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AlKamelSpacing.cardPadding),
            content = content
        )
    }
}

/**
 * Executive Hero Surface with deep royal gradient + subtle decorative geometric arcs.
 */
@Composable
fun AlKamelHeroCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val start = AlKamelTheme.colors.heroStart
    val end = AlKamelTheme.colors.heroEnd
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AlKamelRadius.xl)),
        shape = RoundedCornerShape(AlKamelRadius.xl),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(start, end)))
                .drawBehind {
                    drawCircle(
                        color = BrandCyanBright.copy(alpha = 0.10f),
                        radius = size.minDimension * 0.65f,
                        center = Offset(size.width * 0.08f, size.height * 0.15f)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.06f),
                        radius = size.minDimension * 0.48f,
                        center = Offset(size.width * 0.92f, size.height * 0.95f)
                    )
                }
                .padding(AlKamelSpacing.lg),
            content = content
        )
    }
}

@Composable
fun AlKamelListItem(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    meta: String? = null,
    leadingIcon: ImageVector? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    trailingBadgeLabel: String? = null,
    trailingBadgeTone: BadgeTone = BadgeTone.NEUTRAL,
    showChevron: Boolean = false,
    onClick: (() -> Unit)? = null,
    tag: String = ""
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AlKamelRadius.md))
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
            )
            .then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier),
        shape = RoundedCornerShape(AlKamelRadius.md),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(AlKamelSizes.cardStroke, AlKamelTheme.colors.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 66.dp)
                .padding(horizontal = AlKamelSpacing.md, vertical = AlKamelSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Box(
                    modifier = Modifier
                        .size(AlKamelSizes.iconBoxMedium)
                        .clip(RoundedCornerShape(AlKamelRadius.sm))
                        .background(accentColor.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(AlKamelSizes.iconMedium)
                    )
                }
                Spacer(modifier = Modifier.width(AlKamelSpacing.sm))
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!meta.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = AlKamelTheme.colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!trailingBadgeLabel.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(AlKamelSpacing.xs))
                AlKamelBadge(label = trailingBadgeLabel, tone = trailingBadgeTone, showDot = false)
            }
            if (showChevron) {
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
}

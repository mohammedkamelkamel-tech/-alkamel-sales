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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ye.alkamel.cardsender.ui.theme.AlKamelIcons
import ye.alkamel.cardsender.ui.theme.AlKamelSizes
import ye.alkamel.cardsender.ui.theme.AlKamelSpacing
import ye.alkamel.cardsender.ui.theme.AlKamelTheme
import ye.alkamel.cardsender.ui.theme.AlkamelColors
import ye.alkamel.cardsender.ui.theme.AlkamelDimens
import ye.alkamel.cardsender.ui.theme.pressScale

/**
 * Standard Bento Grid Card (18.dp corners, 1.dp subtle border, Dark/Light adaptive surface).
 */
@Composable
fun AlKamelCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    tag: String = "",
    accentColor: Color? = null,
    cornerRadius: Dp = AlkamelDimens.CardCornerMedium,
    content: @Composable ColumnScope.() -> Unit
) {
    val ext = AlKamelTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(cornerRadius)
    val containerColor = when {
        accentColor != null && ext.isDark -> accentColor.copy(alpha = 0.12f)
        accentColor != null && !ext.isDark -> accentColor.copy(alpha = 0.06f)
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = accentColor?.copy(alpha = if (ext.isDark) 0.42f else 0.28f) ?: ext.cardBorder

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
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
        shape = shape,
        color = containerColor,
        border = BorderStroke(width = 1.dp, color = borderColor),
        tonalElevation = if (ext.isDark) 0.dp else 1.dp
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
 * Large Bento Hero Surface (24.dp corners) supporting Royal Blue or Tri-Color Executive gradients.
 */
@Composable
fun AlKamelHeroCard(
    modifier: Modifier = Modifier,
    brush: Brush = AlkamelColors.BlueHeroGradient,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(AlkamelDimens.CardCornerLarge)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape),
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.28f),
                    Color.White.copy(alpha = 0.08f)
                )
            )
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(brush)
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.12f, size.height * 0.16f),
                            radius = size.maxDimension * 0.55f
                        ),
                        radius = size.maxDimension * 0.55f,
                        center = Offset(size.width * 0.12f, size.height * 0.16f)
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                AlkamelColors.BrandOrangeBright.copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.90f, size.height * 0.88f),
                            radius = size.maxDimension * 0.50f
                        ),
                        radius = size.maxDimension * 0.50f,
                        center = Offset(size.width * 0.90f, size.height * 0.88f)
                    )
                    val wave = Path().apply {
                        moveTo(0f, size.height * 0.86f)
                        cubicTo(
                            size.width * 0.30f, size.height * 0.56f,
                            size.width * 0.68f, size.height * 1.00f,
                            size.width, size.height * 0.64f
                        )
                    }
                    drawPath(
                        path = wave,
                        brush = Brush.horizontalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.24f),
                                Color.White.copy(alpha = 0.08f),
                                Color.Transparent
                            )
                        ),
                        style = Stroke(width = 1.6.dp.toPx())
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
    val ext = AlKamelTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(AlkamelDimens.CardCornerMedium)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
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
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.cardBorder)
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
                        .clip(RoundedCornerShape(AlkamelDimens.CardCornerSmall))
                        .background(accentColor.copy(alpha = if (ext.isDark) 0.18f else 0.12f)),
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
                        color = ext.textMuted,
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
                    tint = ext.textMuted,
                    modifier = Modifier.size(AlKamelSizes.iconMedium)
                )
            }
        }
    }
}

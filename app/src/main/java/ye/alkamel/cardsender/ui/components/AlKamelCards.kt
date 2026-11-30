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
import androidx.compose.ui.unit.dp
import ye.alkamel.cardsender.ui.theme.AlKamelIcons
import ye.alkamel.cardsender.ui.theme.AlKamelRadius
import ye.alkamel.cardsender.ui.theme.AlKamelSizes
import ye.alkamel.cardsender.ui.theme.AlKamelSpacing
import ye.alkamel.cardsender.ui.theme.AlKamelTheme
import ye.alkamel.cardsender.ui.theme.AmberGoldGlow
import ye.alkamel.cardsender.ui.theme.AmberGoldStart
import ye.alkamel.cardsender.ui.theme.BrandCyanBright
import ye.alkamel.cardsender.ui.theme.pressScale

@Composable
fun AlKamelCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    tag: String = "",
    content: @Composable ColumnScope.() -> Unit
) {
    val ext = AlKamelTheme.colors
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
        color = MaterialTheme.colorScheme.surface.copy(alpha = if (ext.isDark) 0.92f else 1f),
        border = BorderStroke(
            width = AlKamelSizes.cardStroke,
            brush = Brush.linearGradient(
                listOf(
                    ext.cardBorderStrong.copy(alpha = 0.85f),
                    ext.cardBorder.copy(alpha = 0.55f)
                )
            )
        ),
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
 * Executive Hero Surface with deep midnight royal gradient + warm amber-gold silk wave curves.
 */
@Composable
fun AlKamelHeroCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val ext = AlKamelTheme.colors
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AlKamelRadius.xl)),
        shape = RoundedCornerShape(AlKamelRadius.xl),
        color = Color.Transparent,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                listOf(
                    AmberGoldStart.copy(alpha = 0.45f),
                    ext.cardBorderStrong.copy(alpha = 0.70f)
                )
            )
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(ext.heroStart, ext.heroEnd)))
                .drawBehind {
                    // Ambient royal & warm golden glows
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                AmberGoldStart.copy(alpha = 0.24f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.14f, size.height * 0.82f),
                            radius = size.maxDimension * 0.65f
                        ),
                        radius = size.maxDimension * 0.65f,
                        center = Offset(size.width * 0.14f, size.height * 0.82f)
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                BrandCyanBright.copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.88f, size.height * 0.12f),
                            radius = size.maxDimension * 0.52f
                        ),
                        radius = size.maxDimension * 0.52f,
                        center = Offset(size.width * 0.88f, size.height * 0.12f)
                    )
                    // Subtle golden silk light-wave curve
                    val wave1 = Path().apply {
                        moveTo(0f, size.height * 0.82f)
                        cubicTo(
                            size.width * 0.28f, size.height * 0.48f,
                            size.width * 0.62f, size.height * 0.96f,
                            size.width, size.height * 0.58f
                        )
                    }
                    drawPath(
                        path = wave1,
                        brush = Brush.horizontalGradient(
                            listOf(
                                AmberGoldStart.copy(alpha = 0.42f),
                                AmberGoldGlow.copy(alpha = 0.20f),
                                Color.Transparent
                            )
                        ),
                        style = Stroke(width = 2.dp.toPx())
                    )
                    val wave2 = Path().apply {
                        moveTo(0f, size.height * 0.92f)
                        cubicTo(
                            size.width * 0.35f, size.height * 0.60f,
                            size.width * 0.72f, size.height * 1.02f,
                            size.width, size.height * 0.72f
                        )
                    }
                    drawPath(
                        path = wave2,
                        color = AmberGoldStart.copy(alpha = 0.18f),
                        style = Stroke(width = 1.2.dp.toPx())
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
        color = MaterialTheme.colorScheme.surface.copy(alpha = if (ext.isDark) 0.90f else 1f),
        border = BorderStroke(AlKamelSizes.cardStroke, ext.cardBorder)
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
                        .background(accentColor.copy(alpha = 0.16f)),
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

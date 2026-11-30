package ye.alkamel.cardsender.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ye.alkamel.cardsender.ui.theme.AlKamelRadius
import ye.alkamel.cardsender.ui.theme.AlKamelSpacing
import ye.alkamel.cardsender.ui.theme.AlKamelTheme
import ye.alkamel.cardsender.ui.theme.AmberGoldEnd
import ye.alkamel.cardsender.ui.theme.AmberGoldGlow
import ye.alkamel.cardsender.ui.theme.AmberGoldStart
import ye.alkamel.cardsender.ui.theme.ArabicTextFormat
import ye.alkamel.cardsender.ui.theme.pressScale

/**
 * Single real calendar-day sales point used in the 7-day trend chart and sales report chart.
 */
data class DailySalesPoint(
    val dateKey: String,
    val dayLabel: String,
    val totalValue: Int,
    val salesCount: Int
)

/**
 * Full-screen Luxury Midnight Royal Navy gradient backdrop with soft ambient royal glow.
 */
@Composable
fun PremiumScreenBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val ext = AlKamelTheme.colors
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(ext.canvasTop, ext.canvasMid, ext.canvasBottom)
                )
            )
            .drawBehind {
                if (ext.isDark) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF1D4ED8).copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.85f, size.height * 0.06f),
                            radius = size.minDimension * 0.85f
                        ),
                        radius = size.minDimension * 0.85f,
                        center = Offset(size.width * 0.85f, size.height * 0.06f)
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                AmberGoldStart.copy(alpha = 0.09f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.12f, size.height * 0.22f),
                            radius = size.minDimension * 0.65f
                        ),
                        radius = size.minDimension * 0.65f,
                        center = Offset(size.width * 0.12f, size.height * 0.22f)
                    )
                }
            },
        content = content
    )
}

/**
 * Signature Jewelled Gradient KPI Card matching the «الكامل مبيعات — Professional Edition»
 * dashboard reference (Emerald, Royal Violet, Sapphire, Burnished Amber, Burgundy Rose, Deep Indigo).
 */
@Composable
fun JewelledKpiCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    startColor: Color,
    endColor: Color,
    accentGlow: Color,
    modifier: Modifier = Modifier,
    tag: String = "",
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
                            indication = ripple(color = Color.White),
                            onClick = onClick
                        )
                } else Modifier
            )
            .then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier),
        shape = RoundedCornerShape(AlKamelRadius.lg),
        color = Color.Transparent,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                listOf(
                    accentGlow.copy(alpha = 0.55f),
                    Color.White.copy(alpha = 0.14f)
                )
            )
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(startColor, endColor)
                    )
                )
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accentGlow.copy(alpha = 0.28f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.15f, size.height * 0.18f),
                            radius = size.maxDimension * 0.7f
                        ),
                        radius = size.maxDimension * 0.7f,
                        center = Offset(size.width * 0.15f, size.height * 0.18f)
                    )
                }
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.90f),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.76f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Luminous Amber-Gold Line & Area Chart built natively in Compose Canvas.
 * Displays 100% real daily sales figures from CardStore with subtle dashed gridlines,
 * golden vertical gradient area fill, glowing amber polyline, and crisp node markers.
 */
@Composable
fun PremiumSalesLineChart(
    points: List<DailySalesPoint>,
    modifier: Modifier = Modifier,
    heightDp: Int = 148
) {
    val safePoints = if (points.isEmpty()) {
        listOf(DailySalesPoint("", "اليوم", 0, 0))
    } else {
        points
    }
    val maxVal = remember(safePoints) {
        (safePoints.maxOfOrNull { it.totalValue } ?: 0).coerceAtLeast(1)
    }
    val hasAnySales = remember(safePoints) {
        safePoints.any { it.totalValue > 0 }
    }
    val gridColor = AlKamelTheme.colors.cardBorder.copy(alpha = 0.55f)
    val labelMuted = AlKamelTheme.colors.textMuted

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AlKamelSpacing.xs)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(heightDp.dp)
        ) {
            val leftPad = 14.dp.toPx()
            val rightPad = 14.dp.toPx()
            val topPad = 16.dp.toPx()
            val bottomPad = 12.dp.toPx()
            val chartWidth = (size.width - leftPad - rightPad).coerceAtLeast(1f)
            val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)

            // Horizontal subtle dashed gridlines
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
            for (i in 0..3) {
                val y = topPad + (chartHeight / 3f) * i
                drawLine(
                    color = gridColor,
                    start = Offset(leftPad, y),
                    end = Offset(size.width - rightPad, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = if (i == 3) null else dashEffect
                )
            }

            // Compute coordinates left-to-right (oldest -> newest)
            val stepX = if (safePoints.size > 1) chartWidth / (safePoints.size - 1) else 0f
            val coords = safePoints.mapIndexed { idx, pt ->
                val x = if (safePoints.size > 1) leftPad + stepX * idx else leftPad + chartWidth / 2f
                val normalized = if (hasAnySales) {
                    (pt.totalValue.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                } else {
                    0.06f
                }
                val y = topPad + chartHeight * (1f - normalized * 0.90f)
                Offset(x, y)
            }

            // Vertical gradient fill beneath the line
            if (coords.size >= 2) {
                val areaPath = Path().apply {
                    moveTo(coords.first().x, topPad + chartHeight)
                    lineTo(coords.first().x, coords.first().y)
                    for (i in 1 until coords.size) {
                        lineTo(coords[i].x, coords[i].y)
                    }
                    lineTo(coords.last().x, topPad + chartHeight)
                    close()
                }
                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            AmberGoldStart.copy(alpha = if (hasAnySales) 0.42f else 0.14f),
                            AmberGoldEnd.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        startY = topPad,
                        endY = topPad + chartHeight
                    )
                )

                val linePath = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    for (i in 1 until coords.size) {
                        lineTo(coords[i].x, coords[i].y)
                    }
                }

                // Soft outer golden glow
                drawPath(
                    path = linePath,
                    color = AmberGoldGlow.copy(alpha = 0.28f),
                    style = Stroke(
                        width = 8.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                // Crisp amber-gold primary polyline
                drawPath(
                    path = linePath,
                    brush = Brush.horizontalGradient(listOf(AmberGoldEnd, AmberGoldStart, AmberGoldGlow)),
                    style = Stroke(
                        width = 2.8.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            // Circular data points
            coords.forEach { pt ->
                drawCircle(
                    color = AmberGoldStart.copy(alpha = 0.30f),
                    radius = 7.dp.toPx(),
                    center = pt
                )
                drawCircle(
                    color = AmberGoldStart,
                    radius = 4.2.dp.toPx(),
                    center = pt
                )
                drawCircle(
                    color = Color.White,
                    radius = 2.dp.toPx(),
                    center = pt
                )
            }
        }

        // Day labels row (aligned oldest -> newest in visual reading order)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            safePoints.forEach { pt ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = pt.dayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = labelMuted,
                        maxLines = 1
                    )
                    if (pt.salesCount > 0) {
                        Text(
                            text = ArabicTextFormat.number(pt.salesCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberGoldStart,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact quick-shortcut glass tile with glowing colored circular icon badge.
 */
@Composable
fun PremiumQuickTile(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    tag: String = ""
) {
    val ext = AlKamelTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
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
        border = BorderStroke(1.dp, ext.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!badgeText.isNullOrBlank()) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

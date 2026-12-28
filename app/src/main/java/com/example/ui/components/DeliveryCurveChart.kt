package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.domain.PricingEngine
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStatusColors

/**
 * Renders the Print Easy exponential-falloff delivery cost curve:
 * fee(q) = max(minCharge, baseRate * distance * exp(-gradient * q / 100))
 * Plotted as cost-per-page (K/page) vs total pages printed.
 */
@Composable
fun DeliveryCurveChart(
    baseRatePerKm: Double,
    distanceKm: Double,
    gradient: Double,
    minCharge: Double,
    modifier: Modifier = Modifier,
) {
    val points = remember(baseRatePerKm, distanceKm, gradient, minCharge) {
        PricingEngine.buildDeliveryPerPageCurve(
            baseRatePerKm = baseRatePerKm,
            distanceKm = distanceKm,
            gradient = gradient,
            minCharge = minCharge,
        )
    }
    val primary = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val maxY = remember(points) { (points.maxOfOrNull { it.second } ?: 1.0).coerceAtLeast(0.5) }
    val firstVal = points.firstOrNull()?.second ?: 0.0
    val lastVal = points.lastOrNull()?.second ?: 0.0

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Delivery / page (${distanceKm} km)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "${PricingEngine.formatKwacha(firstVal)} → ${PricingEngine.formatKwacha(lastVal)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = primary,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(128.dp),
        ) {
            val padX = 12.dp.toPx()
            val padY = 10.dp.toPx()
            val chartW = (size.width - padX * 2).coerceAtLeast(1f)
            val chartH = (size.height - padY * 2).coerceAtLeast(1f)

            // Subtle horizontal grid lines
            for (i in 0..3) {
                val y = padY + chartH * (i / 3f)
                drawLine(
                    color = grid,
                    start = Offset(padX, y),
                    end = Offset(padX + chartW, y),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            if (points.size >= 2) {
                val linePath = Path()
                val fillPath = Path()

                points.forEachIndexed { idx, (_, value) ->
                    val x = padX + chartW * (idx.toFloat() / (points.size - 1))
                    val y = padY + chartH * (1f - (value / maxY).toFloat().coerceIn(0f, 1f))
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, padY + chartH)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo(padX + chartW, padY + chartH)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(primary.copy(alpha = 0.28f), primary.copy(alpha = 0.02f)),
                        startY = padY,
                        endY = padY + chartH,
                    ),
                )
                drawPath(
                    path = linePath,
                    color = primary,
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
                )

                points.forEachIndexed { idx, (_, value) ->
                    val x = padX + chartW * (idx.toFloat() / (points.size - 1))
                    val y = padY + chartH * (1f - (value / maxY).toFloat().coerceIn(0f, 1f))
                    drawCircle(color = primary, radius = 3.2.dp.toPx(), center = Offset(x, y))
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "1 page",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "100 pages",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "200 pages",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Compact bar chart comparing GMV vs Platform Commission Profit per partner shop.
 */
@Composable
fun ShopProfitBarChart(
    items: List<Triple<String, Double, Double>>, // name, gmv, platformProfit
    modifier: Modifier = Modifier,
) {
    val gmvColor = MaterialTheme.colorScheme.primary
    val profitColor = LocalStatusColors.current.online
    val maxVal = remember(items) {
        (items.maxOfOrNull { maxOf(it.second, it.third) } ?: 10.0).coerceAtLeast(10.0)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendDot(color = gmvColor, label = "Shop GMV")
            LegendDot(color = profitColor, label = "Platform Profit")
        }
        Spacer(modifier = Modifier.height(10.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(124.dp),
        ) {
            if (items.isEmpty()) return@Canvas
            val groupW = size.width / items.size
            val barW = (groupW * 0.28f).coerceAtMost(24.dp.toPx())
            val gap = 4.dp.toPx()
            val maxH = size.height - 8.dp.toPx()

            items.forEachIndexed { i, (_, gmv, profit) ->
                val centerX = groupW * i + groupW / 2f
                val gmvH = ((gmv / maxVal) * maxH).toFloat().coerceAtLeast(4.dp.toPx())
                val profH = ((profit / maxVal) * maxH).toFloat().coerceAtLeast(4.dp.toPx())

                drawRoundRect(
                    color = gmvColor.copy(alpha = 0.85f),
                    topLeft = Offset(centerX - barW - gap / 2f, size.height - gmvH),
                    size = Size(barW, gmvH),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )
                drawRoundRect(
                    color = profitColor,
                    topLeft = Offset(centerX + gap / 2f, size.height - profH),
                    size = Size(barW, profH),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            items.forEach { (name, _, _) ->
                Text(
                    text = name.substringBefore(' '),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 2.dp),
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * 7-day Cash Flow bar chart comparing daily Money In (orders + walk-in cash sales)
 * against Money Out (shop expenses).
 */
@Composable
fun CashFlowBarChart(
    days: List<Triple<String, Double, Double>>, // label, moneyIn, moneyOut
    modifier: Modifier = Modifier,
) {
    val incomeColor = LocalStatusColors.current.online
    val expenseColor = MaterialTheme.colorScheme.error
    val maxVal = remember(days) {
        (days.maxOfOrNull { maxOf(it.second, it.third) } ?: 50.0).coerceAtLeast(10.0)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendDot(color = incomeColor, label = "Money In")
            LegendDot(color = expenseColor, label = "Money Out")
        }
        Spacer(modifier = Modifier.height(10.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp),
        ) {
            if (days.isEmpty()) return@Canvas
            val groupW = size.width / days.size
            val barW = (groupW * 0.28f).coerceAtMost(20.dp.toPx())
            val gap = 4.dp.toPx()
            val maxH = size.height - 8.dp.toPx()

            days.forEachIndexed { i, (_, moneyIn, moneyOut) ->
                val centerX = groupW * i + groupW / 2f
                val inH = if (moneyIn <= 0.0) 2.dp.toPx() else ((moneyIn / maxVal) * maxH).toFloat().coerceAtLeast(5.dp.toPx())
                val outH = if (moneyOut <= 0.0) 2.dp.toPx() else ((moneyOut / maxVal) * maxH).toFloat().coerceAtLeast(5.dp.toPx())

                drawRoundRect(
                    color = if (moneyIn <= 0.0) incomeColor.copy(alpha = 0.2f) else incomeColor,
                    topLeft = Offset(centerX - barW - gap / 2f, size.height - inH),
                    size = Size(barW, inH),
                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                )
                drawRoundRect(
                    color = if (moneyOut <= 0.0) expenseColor.copy(alpha = 0.2f) else expenseColor.copy(alpha = 0.85f),
                    topLeft = Offset(centerX + gap / 2f, size.height - outH),
                    size = Size(barW, outH),
                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            days.forEach { (label, _, _) ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

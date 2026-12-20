package org.opensourcepos.android.ui.components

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.opensourcepos.android.data.local.dao.DailySalesTrendRow
import org.opensourcepos.android.data.local.dao.PaymentBreakdownRow
import org.opensourcepos.android.data.local.dao.TopItemRow
import org.opensourcepos.android.domain.calculator.ReceiptFormatter

private val ChartPalette = listOf(
    Color(0xFF1E56A0),
    Color(0xFF2E7D32),
    Color(0xFFE65100),
    Color(0xFF6A1B9A),
    Color(0xFF00838F),
    Color(0xFFC62828)
)

@Composable
fun DailyTrendBarChart(
    data: List<DailySalesTrendRow>,
    currencySymbol: String,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Tren Omzet & Laba Kotor Harian", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (data.isEmpty()) {
                Text("Belum ada data penjualan pada periode ini.", style = MaterialTheme.typography.bodySmall)
                return@Column
            }

            val maxVal = data.maxOf { maxOf(it.revenue, (it.revenue - it.cogs).coerceAtLeast(0.0)) }.coerceAtLeast(1.0)
            val revColor = MaterialTheme.colorScheme.primary
            val profitColor = MaterialTheme.colorScheme.tertiary

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LegendDot(revColor, "Omzet")
                LegendDot(profitColor, "Laba Kotor")
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
            ) {
                val sliceWidth = size.width / data.size.coerceAtLeast(1)
                val barW = (sliceWidth * 0.34f).coerceAtMost(28f)
                val gap = 4f
                data.forEachIndexed { idx, row ->
                    val centerX = sliceWidth * idx + sliceWidth / 2f
                    val revH = ((row.revenue / maxVal).toFloat() * (size.height - 16f)).coerceAtLeast(2f)
                    val profit = (row.revenue - row.cogs).coerceAtLeast(0.0)
                    val profH = ((profit / maxVal).toFloat() * (size.height - 16f)).coerceAtLeast(2f)

                    drawRoundRect(
                        color = revColor,
                        topLeft = Offset(centerX - barW - gap / 2f, size.height - revH),
                        size = Size(barW, revH),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                    drawRoundRect(
                        color = profitColor,
                        topLeft = Offset(centerX + gap / 2f, size.height - profH),
                        size = Size(barW, profH),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(data.first().dayKey.takeLast(5), style = MaterialTheme.typography.labelSmall)
                Text(
                    "Puncak: ${ReceiptFormatter.formatMoney(maxVal, currencySymbol)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(data.last().dayKey.takeLast(5), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
fun PaymentDonutChart(
    data: List<PaymentBreakdownRow>,
    currencySymbol: String,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Proporsi Metode Pembayaran", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            val positive = data.filter { it.totalAmount > 0.0 }
            val total = positive.sumOf { it.totalAmount }
            if (positive.isEmpty() || total <= 0.0) {
                Text("Belum ada data pembayaran.", style = MaterialTheme.typography.bodySmall)
                return@Column
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Canvas(modifier = Modifier.size(120.dp)) {
                    var startAngle = -90f
                    val stroke = Stroke(width = 24f)
                    val pad = 14f
                    val arcSize = Size(size.width - pad * 2, size.height - pad * 2)
                    positive.forEachIndexed { idx, row ->
                        val sweep = ((row.totalAmount / total) * 360.0).toFloat()
                        drawArc(
                            color = ChartPalette[idx % ChartPalette.size],
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = Offset(pad, pad),
                            size = arcSize,
                            style = stroke
                        )
                        startAngle += sweep
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    positive.take(6).forEachIndexed { idx, row ->
                        val pct = ((row.totalAmount / total) * 100.0).toInt()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LegendDot(ChartPalette[idx % ChartPalette.size], "${row.paymentType} ($pct%)")
                            Text(
                                ReceiptFormatter.formatMoney(row.totalAmount, currencySymbol),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TopItemsHorizontalBarChart(
    data: List<TopItemRow>,
    currencySymbol: String,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Top 5 Produk Terlaris", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            val top5 = data.take(5)
            if (top5.isEmpty()) {
                Text("Belum ada produk terjual.", style = MaterialTheme.typography.bodySmall)
                return@Column
            }
            val maxRev = top5.maxOf { it.totalRevenue }.coerceAtLeast(1.0)
            val barColor = MaterialTheme.colorScheme.primary
            val trackColor = MaterialTheme.colorScheme.surfaceVariant

            top5.forEachIndexed { idx, item ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "${idx + 1}. ${item.itemName}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                        Text(
                            "${ReceiptFormatter.formatMoney(item.totalRevenue, currencySymbol)} (${item.totalQuantity.toInt()})",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                    ) {
                        drawRoundRect(
                            color = trackColor,
                            size = size,
                            cornerRadius = CornerRadius(6f, 6f)
                        )
                        val fillW = ((item.totalRevenue / maxRev).toFloat() * size.width).coerceAtLeast(4f)
                        drawRoundRect(
                            color = barColor,
                            size = Size(fillW, size.height),
                            cornerRadius = CornerRadius(6f, 6f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color, CircleShape)
        )
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

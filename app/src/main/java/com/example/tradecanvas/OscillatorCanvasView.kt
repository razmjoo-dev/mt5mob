package com.example.tradecanvas

import android.graphics.Paint
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Candle

/**
 * Collapsible bottom oscillator panel displaying the Hoshdar Smoothed Matrix (up/down lines, +200 OB, -200 OS).
 */
@Composable
fun OscillatorCanvasView(
    candles: List<Candle>,
    upValues: List<Double>,
    downValues: List<Double>,
    chartState: ChartState,
    modifier: Modifier = Modifier,
    obLevel: Double = 200.0,
    osLevel: Double = -200.0,
    onCloseClick: () -> Unit = {}
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF0E121A))
    ) {
        // Oscillator Header Bar with collapse & close controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .background(Color(0xFF161C26))
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "اوسیلاتور ماتریکس هوشدار (Hoshdar Matrix)",
                    color = Color(0xFF90CAF9),
                    fontSize = 11.sp
                )

                val latestUp = upValues.lastOrNull() ?: 0.0
                val latestDown = downValues.lastOrNull() ?: 0.0

                Text(
                    text = "UP: ${"%.1f".format(latestUp)}",
                    color = if (latestUp > obLevel) Color(0xFFFF5252) else Color(0xFF00E676),
                    fontSize = 10.sp
                )
                Text(
                    text = "DN: ${"%.1f".format(latestDown)}",
                    color = if (latestDown < osLevel) Color(0xFF00E676) else Color(0xFFFFAB40),
                    fontSize = 10.sp
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { chartState.isOscillatorCollapsed = !chartState.isOscillatorCollapsed },
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = if (chartState.isOscillatorCollapsed) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = "Collapse Oscillator",
                        tint = Color.LightGray,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(
                    onClick = onCloseClick,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Oscillator",
                        tint = Color.Gray,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        // Animated body
        AnimatedVisibility(
            visible = !chartState.isOscillatorCollapsed,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(95.dp)
                    .background(Color(0xFF0B0E14))
            ) {
                val canvasWidth = size.width
                val canvasHeight = size.height
                val priceAxisWidth = 65.dp.toPx()
                val chartAreaWidth = canvasWidth - priceAxisWidth

                if (candles.isEmpty() || upValues.isEmpty()) return@Canvas

                val totalCandles = candles.size
                val step = chartState.candleWidth + chartState.candleSpacing
                val rightMargin = 20.dp.toPx()

                // Oscillator fixed range [-350, +350]
                val minVal = -350.0
                val maxVal = 350.0
                val range = maxVal - minVal

                fun yForValue(v: Double): Float {
                    val normalized = (v - minVal) / range
                    return (canvasHeight * (1.0 - normalized)).toFloat()
                }

                // Draw OB (+200), OS (-200), and Zero lines
                val yOb = yForValue(obLevel)
                val yOs = yForValue(osLevel)
                val yZero = yForValue(0.0)

                val dashedEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                // Zero line
                drawLine(
                    color = Color(0x44FFFFFF),
                    start = Offset(0f, yZero),
                    end = Offset(chartAreaWidth, yZero),
                    strokeWidth = 1f,
                    pathEffect = dashedEffect
                )

                // OB line (+200)
                drawLine(
                    color = Color(0x66FF5252),
                    start = Offset(0f, yOb),
                    end = Offset(chartAreaWidth, yOb),
                    strokeWidth = 1f,
                    pathEffect = dashedEffect
                )

                // OS line (-200)
                drawLine(
                    color = Color(0x6600E676),
                    start = Offset(0f, yOs),
                    end = Offset(chartAreaWidth, yOs),
                    strokeWidth = 1f,
                    pathEffect = dashedEffect
                )

                // Draw curves for visible candles
                val upPath = Path()
                val downPath = Path()
                var upStarted = false
                var downStarted = false

                for (i in 0 until totalCandles) {
                    val candleIndexFromRight = totalCandles - 1 - i
                    val x = chartAreaWidth - rightMargin - (candleIndexFromRight * step) + chartState.scrollOffsetPx

                    if (x < -step || x > chartAreaWidth + step) continue

                    val u = if (i < upValues.size) upValues[i] else 0.0
                    val d = if (i < downValues.size) downValues[i] else 0.0

                    val yU = yForValue(u)
                    val yD = yForValue(d)

                    if (!upStarted) {
                        upPath.moveTo(x, yU)
                        upStarted = true
                    } else {
                        upPath.lineTo(x, yU)
                    }

                    if (!downStarted) {
                        downPath.moveTo(x, yD)
                        downStarted = true
                    } else {
                        downPath.lineTo(x, yD)
                    }
                }

                if (upStarted) {
                    drawPath(path = upPath, color = Color(0xFF00E5FF), style = Stroke(width = 2f))
                }
                if (downStarted) {
                    drawPath(path = downPath, color = Color(0xFFFFAB00), style = Stroke(width = 2f))
                }

                // Price/Level Axis on the right
                val textPaint = Paint().apply {
                    color = android.graphics.Color.GRAY
                    textSize = 9.sp.toPx()
                    isAntiAlias = true
                }

                drawContext.canvas.nativeCanvas.drawText("+200", chartAreaWidth + 6f, yOb + 4f, textPaint)
                drawContext.canvas.nativeCanvas.drawText("0", chartAreaWidth + 6f, yZero + 4f, textPaint)
                drawContext.canvas.nativeCanvas.drawText("-200", chartAreaWidth + 6f, yOs + 4f, textPaint)
            }
        }
    }
}

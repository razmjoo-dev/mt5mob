package com.example.tradecanvas

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.*
import com.example.util.IranTimeUtils
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * TradeCanvas-inspired financial charting engine.
 * Renders high-speed candles, multi-timeframe Hoshdar boxes, open position tags from right to left,
 * crosshair cursor, and dynamic time/price axes formatted in Iran Standard Time.
 */
@Composable
fun TradeCanvasView(
    candles: List<Candle>,
    symbolInfo: SymbolInfo,
    hoshdarBoxes: List<HoshdarBox>,
    shapeSignals: List<ShapeSignal>,
    openPositions: List<Position>,
    chartState: ChartState,
    brokerUtcOffsetHours: Int,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0B0E14))
    ) {
        // Main Financial Canvas
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(chartState.crosshairEnabled) {
                    if (chartState.crosshairEnabled) {
                        // In crosshair mode, dragging moves the cursor smoothly
                        detectDragGestures(
                            onDragStart = { offset ->
                                chartState.crosshairPosition = offset
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                chartState.crosshairPosition = change.position
                            },
                            onDragEnd = {},
                            onDragCancel = {}
                        )
                    } else {
                        // In standard mode, detect drag to pan history and two-finger pinch to zoom
                        detectTransformGestures { _, pan, zoom, _ ->
                            if (zoom != 1f) {
                                val newWidth = (chartState.candleWidth * zoom).coerceIn(4f, 55f)
                                chartState.candleWidth = newWidth
                                chartState.candleSpacing = (newWidth * 0.28f).coerceAtLeast(1.5f)
                            }
                            // Pan horizontally
                            chartState.scrollOffsetPx = (chartState.scrollOffsetPx + pan.x).coerceAtLeast(0f)
                        }
                    }
                }
        ) {
            val canvasWidth = size.width
            val canvasHeight = size.height

            val priceAxisWidth = 68.dp.toPx()
            val timeAxisHeight = 26.dp.toPx()

            val chartAreaWidth = canvasWidth - priceAxisWidth
            val chartAreaHeight = canvasHeight - timeAxisHeight

            if (candles.isEmpty() || chartAreaWidth <= 0f || chartAreaHeight <= 0f) return@Canvas

            val totalCandles = candles.size
            val step = chartState.candleWidth + chartState.candleSpacing
            val rightMargin = 25.dp.toPx() // padding to the right of latest candle

            // 1. Calculate visible candle range and min/max prices
            var minPrice = Double.MAX_VALUE
            var maxPrice = Double.MIN_VALUE
            val visibleCandleIndices = mutableListOf<Int>()

            for (i in 0 until totalCandles) {
                val candleIndexFromRight = totalCandles - 1 - i
                val x = chartAreaWidth - rightMargin - (candleIndexFromRight * step) + chartState.scrollOffsetPx

                if (x >= -step && x <= chartAreaWidth + step) {
                    visibleCandleIndices.add(i)
                    val c = candles[i]
                    if (c.low < minPrice) minPrice = c.low
                    if (c.high > maxPrice) maxPrice = c.high
                }
            }

            // Fallback price bounds if none visible
            if (minPrice >= maxPrice || minPrice == Double.MAX_VALUE) {
                val lastClose = candles.last().close
                minPrice = lastClose * 0.99
                maxPrice = lastClose * 1.01
            }

            // Include open positions in price bounds if near visible area
            for (pos in openPositions) {
                if (pos.symbol == symbolInfo.symbol) {
                    minPrice = min(minPrice, pos.openPrice)
                    maxPrice = max(maxPrice, pos.openPrice)
                }
            }

            // Add 8% vertical padding so candles don't touch top or bottom
            val priceSpan = maxPrice - minPrice
            val padding = priceSpan * 0.08
            val visibleMinPrice = minPrice - padding
            val visibleMaxPrice = maxPrice + padding
            val adjustedPriceSpan = visibleMaxPrice - visibleMinPrice

            fun yForPrice(price: Double): Float {
                val normalized = (price - visibleMinPrice) / adjustedPriceSpan
                return (chartAreaHeight * (1.0 - normalized)).toFloat()
            }

            fun priceForY(y: Float): Double {
                val normalized = 1.0 - (y / chartAreaHeight)
                return visibleMinPrice + normalized * adjustedPriceSpan
            }

            fun xForCandleIndex(index: Int): Float {
                val candleIndexFromRight = totalCandles - 1 - index
                return chartAreaWidth - rightMargin - (candleIndexFromRight * step) + chartState.scrollOffsetPx
            }

            fun candleIndexForX(x: Float): Int {
                val distFromRight = chartAreaWidth - rightMargin + chartState.scrollOffsetPx - x
                val countFromRight = (distFromRight / step).toInt()
                val index = totalCandles - 1 - countFromRight
                return index.coerceIn(0, totalCandles - 1)
            }

            // 2. Draw Price & Time Grid
            drawChartGrid(
                chartAreaWidth = chartAreaWidth,
                chartAreaHeight = chartAreaHeight,
                visibleMinPrice = visibleMinPrice,
                visibleMaxPrice = visibleMaxPrice,
                digits = symbolInfo.digits
            )

            // 3. Draw Multi-Timeframe Hoshdar Boxes
            if (chartState.showHoshdarBoxes) {
                drawHoshdarBoxes(
                    boxes = hoshdarBoxes,
                    candles = candles,
                    chartAreaWidth = chartAreaWidth,
                    chartAreaHeight = chartAreaHeight,
                    yForPrice = ::yForPrice,
                    xForCandleIndex = ::xForCandleIndex
                )
            }

            // 4. Draw Candlesticks (Bodies and Wicks)
            drawCandlesticks(
                candles = candles,
                visibleIndices = visibleCandleIndices,
                candleWidth = chartState.candleWidth,
                xForCandleIndex = ::xForCandleIndex,
                yForPrice = ::yForPrice
            )

            // 5. Draw Hoshdar Shape Signals (Overbought/Oversold arrows)
            if (chartState.showHoshdarShapes) {
                drawShapeSignals(
                    signals = shapeSignals,
                    candles = candles,
                    visibleIndices = visibleCandleIndices,
                    xForCandleIndex = ::xForCandleIndex,
                    yForPrice = ::yForPrice
                )
            }

            // 6. Draw Current Live Market Price Line
            val currentPrice = symbolInfo.bid
            if (currentPrice > 0.0) {
                drawLivePriceLine(
                    price = currentPrice,
                    digits = symbolInfo.digits,
                    chartAreaWidth = chartAreaWidth,
                    priceAxisWidth = priceAxisWidth,
                    yForPrice = ::yForPrice
                )
            }

            // 7. Draw Open Position Lines with badge coming from right to left!
            drawOpenPositions(
                positions = openPositions,
                symbol = symbolInfo.symbol,
                digits = symbolInfo.digits,
                chartAreaWidth = chartAreaWidth,
                priceAxisWidth = priceAxisWidth,
                yForPrice = ::yForPrice
            )

            // 8. Draw Time Axis along the bottom (Iran Standard Time)
            drawTimeAxis(
                candles = candles,
                visibleIndices = visibleCandleIndices,
                chartAreaWidth = chartAreaWidth,
                chartAreaHeight = chartAreaHeight,
                timeAxisHeight = timeAxisHeight,
                brokerUtcOffsetHours = brokerUtcOffsetHours,
                xForCandleIndex = ::xForCandleIndex
            )

            // 9. Draw Price Axis along the right
            drawPriceAxis(
                chartAreaWidth = chartAreaWidth,
                chartAreaHeight = chartAreaHeight,
                priceAxisWidth = priceAxisWidth,
                visibleMinPrice = visibleMinPrice,
                visibleMaxPrice = visibleMaxPrice,
                digits = symbolInfo.digits
            )

            // 10. Draw Crosshair cursor if enabled
            if (chartState.crosshairEnabled && chartState.crosshairPosition != null) {
                val pos = chartState.crosshairPosition!!
                val crossX = pos.x.coerceIn(0f, chartAreaWidth)
                val crossY = pos.y.coerceIn(0f, chartAreaHeight)
                val hoveredPrice = priceForY(crossY)
                val hoveredCandleIdx = candleIndexForX(crossX)
                val hoveredTimestamp = candles.getOrNull(hoveredCandleIdx)?.timestamp ?: System.currentTimeMillis()

                drawCrosshair(
                    crossX = crossX,
                    crossY = crossY,
                    hoveredPrice = hoveredPrice,
                    hoveredTimestamp = hoveredTimestamp,
                    digits = symbolInfo.digits,
                    chartAreaWidth = chartAreaWidth,
                    chartAreaHeight = chartAreaHeight,
                    priceAxisWidth = priceAxisWidth,
                    timeAxisHeight = timeAxisHeight,
                    brokerUtcOffsetHours = brokerUtcOffsetHours
                )
            }
        }

        // Quick Controls Floating Buttons (Single-hand Zoom & Reset)
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 8.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xCC1A2333),
                shadowElevation = 3.dp
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { chartState.zoomIn() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Zoom In", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = { chartState.zoomOut() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Zoom Out", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = { chartState.resetView() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reset Chart View", tint = Color(0xFF90CAF9), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------
// Chart Rendering Sub-Routines
// ---------------------------------------------------------

private fun DrawScope.drawChartGrid(
    chartAreaWidth: Float,
    chartAreaHeight: Float,
    visibleMinPrice: Double,
    visibleMaxPrice: Double,
    digits: Int
) {
    val gridColor = Color(0x18FFFFFF)
    val dashedEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)

    val gridLevels = 5
    for (i in 1..gridLevels) {
        val y = chartAreaHeight * (i.toFloat() / (gridLevels + 1))
        drawLine(
            color = gridColor,
            start = Offset(0f, y),
            end = Offset(chartAreaWidth, y),
            strokeWidth = 1f,
            pathEffect = dashedEffect
        )
    }

    drawLine(
        color = Color(0x28FFFFFF),
        start = Offset(chartAreaWidth, 0f),
        end = Offset(chartAreaWidth, chartAreaHeight),
        strokeWidth = 1f
    )

    drawLine(
        color = Color(0x28FFFFFF),
        start = Offset(0f, chartAreaHeight),
        end = Offset(chartAreaWidth, chartAreaHeight),
        strokeWidth = 1f
    )
}

private fun DrawScope.drawCandlesticks(
    candles: List<Candle>,
    visibleIndices: List<Int>,
    candleWidth: Float,
    xForCandleIndex: (Int) -> Float,
    yForPrice: (Double) -> Float
) {
    val bullColor = Color(0xFF26A69A)
    val bearColor = Color(0xFFEF5350)

    val halfWidth = candleWidth / 2f
    val wickStrokeWidth = (candleWidth * 0.12f).coerceIn(1f, 2.5f)

    for (i in visibleIndices) {
        val c = candles[i]
        val x = xForCandleIndex(i)
        val color = if (c.isBullish) bullColor else bearColor

        val yOpen = yForPrice(c.open)
        val yClose = yForPrice(c.close)
        val yHigh = yForPrice(c.high)
        val yLow = yForPrice(c.low)

        drawLine(
            color = color,
            start = Offset(x, yHigh),
            end = Offset(x, yLow),
            strokeWidth = wickStrokeWidth
        )

        val top = min(yOpen, yClose)
        val bottom = max(yOpen, yClose)
        val height = max(bottom - top, 1.2f)

        drawRect(
            color = color,
            topLeft = Offset(x - halfWidth, top),
            size = Size(candleWidth, height),
            style = Fill
        )
    }
}

private fun DrawScope.drawHoshdarBoxes(
    boxes: List<HoshdarBox>,
    candles: List<Candle>,
    chartAreaWidth: Float,
    chartAreaHeight: Float,
    yForPrice: (Double) -> Float,
    xForCandleIndex: (Int) -> Float
) {
    if (boxes.isEmpty() || candles.isEmpty()) return

    fun findCandleIndexNearest(timestamp: Long): Int {
        var low = 0
        var high = candles.size - 1
        while (low <= high) {
            val mid = (low + high) ushr 1
            val midVal = candles[mid].timestamp
            if (midVal < timestamp) low = mid + 1
            else if (midVal > timestamp) high = mid - 1
            else return mid
        }
        return low.coerceIn(0, candles.size - 1)
    }

    val dashedMidline = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)

    for (box in boxes) {
        val leftIdx = findCandleIndexNearest(box.leftTime)
        val rightIdx = findCandleIndexNearest(box.rightTime)

        var xLeft = xForCandleIndex(leftIdx)
        var xRight = if (box.live) chartAreaWidth else xForCandleIndex(rightIdx)

        if (xRight < xLeft) {
            val temp = xLeft
            xLeft = xRight
            xRight = temp
        }

        if (xRight < 0f || xLeft > chartAreaWidth) continue

        val yTop = yForPrice(box.top)
        val yBot = yForPrice(box.bot)
        val yMid = yForPrice(box.mid)

        val top = min(yTop, yBot)
        val height = max(abs(yBot - yTop), 2f)
        val width = max(xRight - xLeft, 8f)

        val baseColor = Color(box.colorArgb)
        val fillColor = baseColor.copy(alpha = if (box.live) 0.16f else 0.07f)
        val borderColor = baseColor.copy(alpha = if (box.live) 0.85f else 0.35f)

        drawRect(
            color = fillColor,
            topLeft = Offset(xLeft, top),
            size = Size(width, height),
            style = Fill
        )

        drawRect(
            color = borderColor,
            topLeft = Offset(xLeft, top),
            size = Size(width, height),
            style = Stroke(width = if (box.live) 1.5f else 1f)
        )

        drawLine(
            color = borderColor,
            start = Offset(xLeft, yMid),
            end = Offset(xRight, yMid),
            strokeWidth = 1f,
            pathEffect = dashedMidline
        )

        val paint = Paint().apply {
            color = borderColor.toArgb()
            textSize = 9.sp.toPx()
            isAntiAlias = true
            isFakeBoldText = true
        }
        drawContext.canvas.nativeCanvas.drawText(
            box.timeFrame.tag,
            xLeft + 4f,
            top + 12f,
            paint
        )
    }
}

private fun DrawScope.drawShapeSignals(
    signals: List<ShapeSignal>,
    candles: List<Candle>,
    visibleIndices: List<Int>,
    xForCandleIndex: (Int) -> Float,
    yForPrice: (Double) -> Float
) {
    if (signals.isEmpty()) return

    val visibleTimestamps = visibleIndices.map { candles[it].timestamp }.toSet()
    val signalColor = Color(0xFF00E5FF)

    for (sig in signals) {
        if (!visibleTimestamps.contains(sig.timestamp)) continue

        val idx = candles.indexOfFirst { it.timestamp == sig.timestamp }
        if (idx == -1) continue

        val x = xForCandleIndex(idx)
        val y = yForPrice(sig.price)

        val path = Path()
        if (sig.isUp) {
            val arrowY = y + 8f
            path.moveTo(x, arrowY)
            path.lineTo(x - 4f, arrowY + 8f)
            path.lineTo(x + 4f, arrowY + 8f)
            path.close()
        } else {
            val arrowY = y - 8f
            path.moveTo(x, arrowY)
            path.lineTo(x - 4f, arrowY - 8f)
            path.lineTo(x + 4f, arrowY - 8f)
            path.close()
        }
        drawPath(path = path, color = signalColor, style = Fill)
    }
}

private fun DrawScope.drawLivePriceLine(
    price: Double,
    digits: Int,
    chartAreaWidth: Float,
    priceAxisWidth: Float,
    yForPrice: (Double) -> Float
) {
    val y = yForPrice(price)
    val dashed = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)
    val lineColor = Color(0xFF29B6F6)

    drawLine(
        color = lineColor.copy(alpha = 0.7f),
        start = Offset(0f, y),
        end = Offset(chartAreaWidth, y),
        strokeWidth = 1f,
        pathEffect = dashed
    )

    val badgeHeight = 18.dp.toPx()
    val badgeWidth = priceAxisWidth - 4.dp.toPx()
    val badgeTop = y - (badgeHeight / 2f)

    drawRect(
        color = lineColor,
        topLeft = Offset(chartAreaWidth + 2.dp.toPx(), badgeTop),
        size = Size(badgeWidth, badgeHeight),
        style = Fill
    )

    val paint = Paint().apply {
        color = android.graphics.Color.BLACK
        textSize = 10.sp.toPx()
        isAntiAlias = true
        isFakeBoldText = true
    }

    val priceText = "%.${digits}f".format(price)
    drawContext.canvas.nativeCanvas.drawText(
        priceText,
        chartAreaWidth + 6.dp.toPx(),
        badgeTop + (badgeHeight * 0.7f),
        paint
    )
}

private fun DrawScope.drawOpenPositions(
    positions: List<Position>,
    symbol: String,
    digits: Int,
    chartAreaWidth: Float,
    priceAxisWidth: Float,
    yForPrice: (Double) -> Float
) {
    val dashedLine = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)

    for (pos in positions) {
        if (pos.symbol != symbol) continue

        val y = yForPrice(pos.openPrice)
        val isBuy = pos.type == OrderType.BUY
        val posColor = if (isBuy) Color(0xFF00E676) else Color(0xFFFF5252)

        drawLine(
            color = posColor,
            start = Offset(0f, y),
            end = Offset(chartAreaWidth, y),
            strokeWidth = 1.5f,
            pathEffect = dashedLine
        )

        val profitSign = if (pos.profit >= 0) "+" else ""
        val pipsSign = if (pos.pips >= 0) "+" else ""
        val infoText = "${pos.type.name} ${"%.2f".format(pos.lot)} | $profitSign${"%.2f".format(pos.profit)}$ ($pipsSign${"%.1f".format(pos.pips)}p)"

        val paint = Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = 9.sp.toPx()
            isAntiAlias = true
            isFakeBoldText = true
        }

        val textWidth = paint.measureText(infoText)
        val badgePadding = 6.dp.toPx()
        val badgeW = textWidth + badgePadding * 2f
        val badgeH = 20.dp.toPx()

        val badgeLeft = chartAreaWidth - badgeW - 4.dp.toPx()
        val badgeTop = y - (badgeH / 2f)

        drawRoundRect(
            color = posColor.copy(alpha = 0.95f),
            topLeft = Offset(badgeLeft, badgeTop),
            size = Size(badgeW, badgeH),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            style = Fill
        )

        drawRoundRect(
            color = Color.White.copy(alpha = 0.6f),
            topLeft = Offset(badgeLeft, badgeTop),
            size = Size(badgeW, badgeH),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            style = Stroke(width = 1f)
        )

        drawContext.canvas.nativeCanvas.drawText(
            infoText,
            badgeLeft + badgePadding,
            badgeTop + (badgeH * 0.7f),
            paint
        )
    }
}

private fun DrawScope.drawTimeAxis(
    candles: List<Candle>,
    visibleIndices: List<Int>,
    chartAreaWidth: Float,
    chartAreaHeight: Float,
    timeAxisHeight: Float,
    brokerUtcOffsetHours: Int,
    xForCandleIndex: (Int) -> Float
) {
    if (visibleIndices.isEmpty()) return

    val paint = Paint().apply {
        color = android.graphics.Color.GRAY
        textSize = 9.sp.toPx()
        isAntiAlias = true
    }

    val stepInterval = max(1, visibleIndices.size / 6)
    for (i in visibleIndices.indices step stepInterval) {
        val candleIdx = visibleIndices[i]
        val candle = candles[candleIdx]
        val x = xForCandleIndex(candleIdx)

        if (x < 15f || x > chartAreaWidth - 40f) continue

        val timeStr = IranTimeUtils.formatIranTime(candle.timestamp, brokerUtcOffsetHours)

        drawLine(
            color = Color(0x33FFFFFF),
            start = Offset(x, chartAreaHeight),
            end = Offset(x, chartAreaHeight + 4.dp.toPx()),
            strokeWidth = 1f
        )

        drawContext.canvas.nativeCanvas.drawText(
            timeStr,
            x - 14f,
            chartAreaHeight + 16.dp.toPx(),
            paint
        )
    }

    val irstPaint = Paint().apply {
        color = android.graphics.Color.parseColor("#90CAF9")
        textSize = 8.sp.toPx()
        isAntiAlias = true
    }
    drawContext.canvas.nativeCanvas.drawText(
        "زمان ایران",
        chartAreaWidth - 45.dp.toPx(),
        chartAreaHeight + 16.dp.toPx(),
        irstPaint
    )
}

private fun DrawScope.drawPriceAxis(
    chartAreaWidth: Float,
    chartAreaHeight: Float,
    priceAxisWidth: Float,
    visibleMinPrice: Double,
    visibleMaxPrice: Double,
    digits: Int
) {
    val paint = Paint().apply {
        color = android.graphics.Color.GRAY
        textSize = 9.sp.toPx()
        isAntiAlias = true
    }

    val levels = 6
    val priceDiff = visibleMaxPrice - visibleMinPrice

    for (i in 0..levels) {
        val frac = i.toFloat() / levels
        val y = chartAreaHeight * (1f - frac)
        val price = visibleMinPrice + (priceDiff * frac)

        val priceStr = "%.${digits}f".format(price)
        drawContext.canvas.nativeCanvas.drawText(
            priceStr,
            chartAreaWidth + 5.dp.toPx(),
            y + 4.dp.toPx(),
            paint
        )
    }
}

private fun DrawScope.drawCrosshair(
    crossX: Float,
    crossY: Float,
    hoveredPrice: Double,
    hoveredTimestamp: Long,
    digits: Int,
    chartAreaWidth: Float,
    chartAreaHeight: Float,
    priceAxisWidth: Float,
    timeAxisHeight: Float,
    brokerUtcOffsetHours: Int
) {
    val crosshairColor = Color(0xAAFFFFFF)
    val dashed = PathEffect.dashPathEffect(floatArrayOf(3f, 3f), 0f)

    drawLine(
        color = crosshairColor,
        start = Offset(crossX, 0f),
        end = Offset(crossX, chartAreaHeight),
        strokeWidth = 1f,
        pathEffect = dashed
    )

    drawLine(
        color = crosshairColor,
        start = Offset(0f, crossY),
        end = Offset(chartAreaWidth, crossY),
        strokeWidth = 1f,
        pathEffect = dashed
    )

    val priceBadgeH = 18.dp.toPx()
    val priceBadgeW = priceAxisWidth - 2.dp.toPx()
    val priceBadgeTop = crossY - (priceBadgeH / 2f)

    drawRect(
        color = Color(0xFF2196F3),
        topLeft = Offset(chartAreaWidth, priceBadgeTop),
        size = Size(priceBadgeW, priceBadgeH),
        style = Fill
    )

    val pricePaint = Paint().apply {
        color = android.graphics.Color.WHITE
        textSize = 9.sp.toPx()
        isAntiAlias = true
        isFakeBoldText = true
    }

    val priceText = "%.${digits}f".format(hoveredPrice)
    drawContext.canvas.nativeCanvas.drawText(
        priceText,
        chartAreaWidth + 4.dp.toPx(),
        priceBadgeTop + (priceBadgeH * 0.7f),
        pricePaint
    )

    val timeText = IranTimeUtils.formatIranShortDateTime(hoveredTimestamp, brokerUtcOffsetHours)
    val timePaint = Paint().apply {
        color = android.graphics.Color.WHITE
        textSize = 9.sp.toPx()
        isAntiAlias = true
        isFakeBoldText = true
    }

    val textW = timePaint.measureText(timeText)
    val timeBadgeW = textW + 12.dp.toPx()
    val timeBadgeH = 18.dp.toPx()
    val timeBadgeLeft = (crossX - (timeBadgeW / 2f)).coerceIn(0f, chartAreaWidth - timeBadgeW)

    drawRect(
        color = Color(0xFF2196F3),
        topLeft = Offset(timeBadgeLeft, chartAreaHeight),
        size = Size(timeBadgeW, timeBadgeH),
        style = Fill
    )

    drawContext.canvas.nativeCanvas.drawText(
        timeText,
        timeBadgeLeft + 6.dp.toPx(),
        chartAreaHeight + (timeBadgeH * 0.7f),
        timePaint
    )
}

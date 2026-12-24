package com.example.tradecanvas

import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import com.example.model.TimeFrame

/**
 * State holder for TradeCanvas chart viewport, interaction, and styling.
 */
class ChartState(
    initialTimeFrame: TimeFrame = TimeFrame.M1,
    initialCandleWidth: Float = 14f,
    initialCandleSpacing: Float = 4f
) {
    // Current active timeframe for this chart view
    var timeFrame by mutableStateOf(initialTimeFrame)

    // Horizontal candle width (zoom level in pixels)
    var candleWidth by mutableFloatStateOf(initialCandleWidth)
    var candleSpacing by mutableFloatStateOf(initialCandleSpacing)

    // Scroll offset in pixels from the latest candle (0 = rightmost / newest candle)
    var scrollOffsetPx by mutableFloatStateOf(0f)

    // Crosshair controls
    var crosshairEnabled by mutableStateOf(false)
    var crosshairPosition by mutableStateOf<Offset?>(null)

    // Collapsible panels
    var isTopBarCollapsed by mutableStateOf(false)
    var isOscillatorCollapsed by mutableStateOf(false)
    var isTradingPanelOpen by mutableStateOf(false)

    // Indicator toggles
    var showHoshdarBoxes by mutableStateOf(true)
    var showHoshdarShapes by mutableStateOf(true)
    var showMatrixCandleColors by mutableStateOf(false)

    // Zoom helpers
    fun zoomIn() {
        candleWidth = (candleWidth * 1.25f).coerceAtMost(55f)
        candleSpacing = (candleWidth * 0.28f).coerceAtLeast(2f)
    }

    fun zoomOut() {
        candleWidth = (candleWidth * 0.8f).coerceAtLeast(4f)
        candleSpacing = (candleWidth * 0.28f).coerceAtLeast(1.5f)
    }

    fun resetView() {
        scrollOffsetPx = 0f
        candleWidth = 14f
        candleSpacing = 4f
        crosshairPosition = null
    }
}

@Composable
fun rememberChartState(
    initialTimeFrame: TimeFrame = TimeFrame.M1
): ChartState {
    return remember { ChartState(initialTimeFrame = initialTimeFrame) }
}

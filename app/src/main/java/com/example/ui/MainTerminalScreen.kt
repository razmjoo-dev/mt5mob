package com.example.ui

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.indicator.HoshdarIndicatorEngine
import com.example.model.Position
import com.example.model.SymbolInfo
import com.example.model.TimeFrame
import com.example.service.Mt5BridgeClient
import com.example.tradecanvas.*
import com.example.ui.dialog.Mt5SetupDialog
import com.example.ui.indicator.IndicatorEditorScreen
import com.example.ui.trading.TradingPanel

/**
 * Main trading terminal screen orchestrating:
 * - Top Collapsible Toolbar
 * - Multi-Window Grid (1, 2, or 4 charts simultaneously for M1, M3, M5, M30)
 * - TradeCanvas Engine with Hoshdar Boxes and Positions
 * - Collapsible Bottom Oscillator
 * - Sliding Trading Panel
 * - Indicator Code Editor navigation
 * - MT5 connection dialog
 */
@Composable
fun MainTerminalScreen(
    client: Mt5BridgeClient,
    indicatorEngine: HoshdarIndicatorEngine
) {
    var showCodeEditor by remember { mutableStateOf(false) }
    var showMt5Dialog by remember { mutableStateOf(false) }

    // Multi-Window layout mode: 1 = Single, 2 = Dual Split, 4 = Quad Grid (M1, M3, M5, M30)
    var windowLayoutMode by remember { mutableIntStateOf(1) }
    var activeWindowIndex by remember { mutableIntStateOf(0) }

    val currentSymbol by client.simulator.currentSymbol.collectAsState()
    val symbolQuotes by client.simulator.symbolQuotes.collectAsState()
    val positions by client.simulator.positions.collectAsState()
    val accountInfo by client.simulator.accountInfo.collectAsState()
    val connectionState by client.connectionState.collectAsState()
    val brokerUtcOffset by client.brokerUtcOffset.collectAsState()

    val currentQuote = symbolQuotes[currentSymbol] ?: SymbolInfo(currentSymbol, currentSymbol)

    // Chart states for windows
    val chartState1 = rememberChartState(initialTimeFrame = TimeFrame.M1)
    val chartState2 = rememberChartState(initialTimeFrame = TimeFrame.M5)
    val chartState3 = rememberChartState(initialTimeFrame = TimeFrame.M3)
    val chartState4 = rememberChartState(initialTimeFrame = TimeFrame.M30)

    val activeChartState = when (activeWindowIndex) {
        1 -> chartState2
        2 -> chartState3
        3 -> chartState4
        else -> chartState1
    }

    // Refresh trigger on simulator updates
    var dataRefreshTrigger by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        client.simulator.dataUpdates.collect {
            dataRefreshTrigger = System.currentTimeMillis()
        }
    }

    // Retrieve multi-timeframe candles
    val candlesM1 = remember(currentSymbol, dataRefreshTrigger) { client.simulator.getCandles(currentSymbol, TimeFrame.M1) }
    val candlesM3 = remember(currentSymbol, dataRefreshTrigger) { client.simulator.getCandles(currentSymbol, TimeFrame.M3) }
    val candlesM5 = remember(currentSymbol, dataRefreshTrigger) { client.simulator.getCandles(currentSymbol, TimeFrame.M5) }
    val candlesM30 = remember(currentSymbol, dataRefreshTrigger) { client.simulator.getCandles(currentSymbol, TimeFrame.M30) }

    val candleMap = remember(candlesM1, candlesM3, candlesM5, candlesM30) {
        mapOf(
            TimeFrame.M1 to candlesM1,
            TimeFrame.M3 to candlesM3,
            TimeFrame.M5 to candlesM5,
            TimeFrame.M30 to candlesM30
        )
    }

    // Calculate Hoshdar MTF boxes across all 4 timeframes simultaneously!
    val hoshdarOutputs = remember(candleMap, indicatorEngine.smoother, indicatorEngine.obLevel, indicatorEngine.osLevel, dataRefreshTrigger) {
        indicatorEngine.processMultiTimeframes(candleMap, currentQuote.pipSize)
    }

    // Flatten all active boxes across timeframes for overlay
    val allActiveBoxes = remember(hoshdarOutputs) {
        hoshdarOutputs.values.flatMap { it.boxes }
    }

    // Active timeframe's candles and oscillator data
    val activeCandles = when (activeChartState.timeFrame) {
        TimeFrame.M1 -> candlesM1
        TimeFrame.M3 -> candlesM3
        TimeFrame.M5 -> candlesM5
        TimeFrame.M30 -> candlesM30
    }
    val activeOutput = hoshdarOutputs[activeChartState.timeFrame]

    if (showCodeEditor) {
        IndicatorEditorScreen(
            engine = indicatorEngine,
            onBack = { showCodeEditor = false },
            onApplyChanges = {
                showCodeEditor = false
                dataRefreshTrigger = System.currentTimeMillis()
            }
        )
        return
    }

    Scaffold(
        containerColor = Color(0xFF0B0E14)
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Scrollable Toolbar
                ChartTopToolbar(
                    selectedTimeFrame = activeChartState.timeFrame,
                    onTimeFrameSelected = { tf -> activeChartState.timeFrame = tf },
                    currentSymbol = currentSymbol,
                    symbols = client.simulator.symbols,
                    onSymbolSelected = { sym -> client.simulator.selectSymbol(sym) },
                    chartState = activeChartState,
                    windowLayoutMode = windowLayoutMode,
                    onWindowLayoutChanged = { mode -> windowLayoutMode = mode },
                    onOpenCodeEditor = { showCodeEditor = true },
                    onOpenMt5Dialog = { showMt5Dialog = true },
                    connectionState = connectionState
                )

                // Chart Area (Single, Dual, or Quad Window)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    when (windowLayoutMode) {
                        1 -> {
                            // Single Chart Mode (Full Focus)
                            TradeCanvasView(
                                candles = activeCandles,
                                symbolInfo = currentQuote,
                                hoshdarBoxes = allActiveBoxes,
                                shapeSignals = activeOutput?.shapes ?: emptyList(),
                                openPositions = positions,
                                chartState = activeChartState,
                                brokerUtcOffsetHours = brokerUtcOffset,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        2 -> {
                            // Dual Split Mode (e.g. M1 Top, M5 Bottom)
                            Column(modifier = Modifier.fillMaxSize()) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .border(
                                            width = if (activeWindowIndex == 0) 1.5.dp else 0.5.dp,
                                            color = if (activeWindowIndex == 0) Color(0xFF29B6F6) else Color(0xFF263238)
                                        )
                                        .clickable { activeWindowIndex = 0 }
                                ) {
                                    TradeCanvasView(
                                        candles = candlesM1,
                                        symbolInfo = currentQuote,
                                        hoshdarBoxes = allActiveBoxes,
                                        shapeSignals = hoshdarOutputs[TimeFrame.M1]?.shapes ?: emptyList(),
                                        openPositions = positions,
                                        chartState = chartState1,
                                        brokerUtcOffsetHours = brokerUtcOffset,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .border(
                                            width = if (activeWindowIndex == 1) 1.5.dp else 0.5.dp,
                                            color = if (activeWindowIndex == 1) Color(0xFF29B6F6) else Color(0xFF263238)
                                        )
                                        .clickable { activeWindowIndex = 1 }
                                ) {
                                    TradeCanvasView(
                                        candles = candlesM5,
                                        symbolInfo = currentQuote,
                                        hoshdarBoxes = allActiveBoxes,
                                        shapeSignals = hoshdarOutputs[TimeFrame.M5]?.shapes ?: emptyList(),
                                        openPositions = positions,
                                        chartState = chartState2,
                                        brokerUtcOffsetHours = brokerUtcOffset,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }

                        4 -> {
                            // Quad Grid Mode (M1, M3, M5, M30 all 4 simultaneous!)
                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .border(
                                                width = if (activeWindowIndex == 0) 1.5.dp else 0.5.dp,
                                                color = if (activeWindowIndex == 0) Color(0xFF29B6F6) else Color(0xFF263238)
                                            )
                                            .clickable { activeWindowIndex = 0 }
                                    ) {
                                        TradeCanvasView(
                                            candles = candlesM1,
                                            symbolInfo = currentQuote,
                                            hoshdarBoxes = allActiveBoxes,
                                            shapeSignals = hoshdarOutputs[TimeFrame.M1]?.shapes ?: emptyList(),
                                            openPositions = positions,
                                            chartState = chartState1,
                                            brokerUtcOffsetHours = brokerUtcOffset,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .border(
                                                width = if (activeWindowIndex == 2) 1.5.dp else 0.5.dp,
                                                color = if (activeWindowIndex == 2) Color(0xFF29B6F6) else Color(0xFF263238)
                                            )
                                            .clickable { activeWindowIndex = 2 }
                                    ) {
                                        TradeCanvasView(
                                            candles = candlesM3,
                                            symbolInfo = currentQuote,
                                            hoshdarBoxes = allActiveBoxes,
                                            shapeSignals = hoshdarOutputs[TimeFrame.M3]?.shapes ?: emptyList(),
                                            openPositions = positions,
                                            chartState = chartState3,
                                            brokerUtcOffsetHours = brokerUtcOffset,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }

                                Row(modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .border(
                                                width = if (activeWindowIndex == 1) 1.5.dp else 0.5.dp,
                                                color = if (activeWindowIndex == 1) Color(0xFF29B6F6) else Color(0xFF263238)
                                            )
                                            .clickable { activeWindowIndex = 1 }
                                    ) {
                                        TradeCanvasView(
                                            candles = candlesM5,
                                            symbolInfo = currentQuote,
                                            hoshdarBoxes = allActiveBoxes,
                                            shapeSignals = hoshdarOutputs[TimeFrame.M5]?.shapes ?: emptyList(),
                                            openPositions = positions,
                                            chartState = chartState2,
                                            brokerUtcOffsetHours = brokerUtcOffset,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .border(
                                                width = if (activeWindowIndex == 3) 1.5.dp else 0.5.dp,
                                                color = if (activeWindowIndex == 3) Color(0xFF29B6F6) else Color(0xFF263238)
                                            )
                                            .clickable { activeWindowIndex = 3 }
                                    ) {
                                        TradeCanvasView(
                                            candles = candlesM30,
                                            symbolInfo = currentQuote,
                                            hoshdarBoxes = allActiveBoxes,
                                            shapeSignals = hoshdarOutputs[TimeFrame.M30]?.shapes ?: emptyList(),
                                            openPositions = positions,
                                            chartState = chartState4,
                                            brokerUtcOffsetHours = brokerUtcOffset,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Collapsible Bottom Oscillator (Hoshdar Matrix up/down)
                OscillatorCanvasView(
                    candles = activeCandles,
                    upValues = activeOutput?.upValues ?: emptyList(),
                    downValues = activeOutput?.downValues ?: emptyList(),
                    chartState = activeChartState,
                    obLevel = indicatorEngine.obLevel,
                    osLevel = indicatorEngine.osLevel,
                    onCloseClick = { activeChartState.isOscillatorCollapsed = true }
                )
            }

            // Sliding Trading Panel (anchored on right side)
            TradingPanel(
                isOpen = activeChartState.isTradingPanelOpen,
                onClose = { activeChartState.isTradingPanelOpen = false },
                symbolInfo = currentQuote,
                accountInfo = accountInfo,
                positions = positions,
                onBuy = { lot, sl, tp ->
                    client.sendOrder(currentSymbol, com.example.model.OrderType.BUY, lot, sl, tp)
                },
                onSell = { lot, sl, tp ->
                    client.sendOrder(currentSymbol, com.example.model.OrderType.SELL, lot, sl, tp)
                },
                onClosePosition = { ticket ->
                    client.closePosition(ticket)
                },
                onCloseAll = {
                    client.closeAll()
                },
                onSetBreakEven = { ticket ->
                    client.setBreakEven(ticket)
                },
                modifier = Modifier.align(Alignment.CenterEnd)
            )

            // MT5 Configuration & Expert Advisor Setup Dialog
            if (showMt5Dialog) {
                Mt5SetupDialog(
                    client = client,
                    onDismiss = { showMt5Dialog = false }
                )
            }
        }
    }
}

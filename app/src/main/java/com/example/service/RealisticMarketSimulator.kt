package com.example.service

import com.example.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.round
import kotlin.random.Random

/**
 * Realistic high-speed market simulator that replicates MT5 behavior:
 * - Generates ticks every 150-300ms
 * - Builds M1, M3, M5, M30 candles simultaneously
 * - Tracks balance, equity, and positions
 */
class RealisticMarketSimulator(
    private val scope: CoroutineScope
) {
    private var job: Job? = null

    val symbols = listOf(
        SymbolInfo("XAUUSD", "Gold vs US Dollar", digits = 2, pipSize = 0.01, bid = 2652.40, ask = 2652.65, spread = 0.25),
        SymbolInfo("EURUSD", "Euro vs US Dollar", digits = 5, pipSize = 0.0001, bid = 1.04250, ask = 1.04265, spread = 0.00015),
        SymbolInfo("BTCUSD", "Bitcoin vs US Dollar", digits = 2, pipSize = 1.0, bid = 96450.00, ask = 96470.00, spread = 20.0),
        SymbolInfo("GBPUSD", "British Pound vs US Dollar", digits = 5, pipSize = 0.0001, bid = 1.25800, ask = 1.25818, spread = 0.00018),
        SymbolInfo("US30", "Dow Jones 30 Index", digits = 1, pipSize = 1.0, bid = 43250.0, ask = 43252.5, spread = 2.5)
    )

    private val _currentSymbol = MutableStateFlow("XAUUSD")
    val currentSymbol = _currentSymbol.asStateFlow()

    // Multi-Timeframe Candle storage: Symbol -> TimeFrame -> List<Candle>
    private val candleStorage = ConcurrentHashMap<String, ConcurrentHashMap<TimeFrame, MutableList<Candle>>>()

    private val _accountInfo = MutableStateFlow(
        AccountInfo(
            balance = 10000.0,
            equity = 10000.0,
            margin = 0.0,
            freeMargin = 10000.0,
            marginLevel = 0.0,
            currency = "USD",
            serverName = "TradeCanvas-Simulation",
            accountNumber = 8802914
        )
    )
    val accountInfo = _accountInfo.asStateFlow()

    private val _positions = MutableStateFlow<List<Position>>(emptyList())
    val positions = _positions.asStateFlow()

    private val _symbolQuotes = MutableStateFlow<Map<String, SymbolInfo>>(
        symbols.associateBy { it.symbol }
    )
    val symbolQuotes = _symbolQuotes.asStateFlow()

    // Event emitted on tick or candle update
    private val _dataUpdates = MutableSharedFlow<Pair<String, TimeFrame>>(extraBufferCapacity = 64)
    val dataUpdates = _dataUpdates.asSharedFlow()

    init {
        // Initialize historical bars for all symbols and timeframes
        initHistoricalData()
    }

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(Random.nextLong(120, 260))
                generateTick()
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    fun selectSymbol(symbol: String) {
        _currentSymbol.value = symbol
    }

    fun getCandles(symbol: String, tf: TimeFrame): List<Candle> {
        return candleStorage[symbol]?.get(tf)?.toList() ?: emptyList()
    }

    fun getAllTimeframeCandles(symbol: String): Map<TimeFrame, List<Candle>> {
        val tfMap = candleStorage[symbol] ?: return emptyMap()
        return TimeFrame.entries.associateWith { tf -> tfMap[tf]?.toList() ?: emptyList() }
    }

    private fun initHistoricalData() {
        val now = System.currentTimeMillis()

        for (sym in symbols) {
            val map = ConcurrentHashMap<TimeFrame, MutableList<Candle>>()
            candleStorage[sym.symbol] = map

            var basePrice = sym.bid
            val volatility = when (sym.symbol) {
                "XAUUSD" -> 1.2
                "BTCUSD" -> 85.0
                "US30" -> 15.0
                else -> 0.0004
            }

            for (tf in TimeFrame.entries) {
                val list = mutableListOf<Candle>()
                val count = 180
                var simTime = now - (count * tf.durationMillis)
                var prevClose = basePrice

                for (i in 0 until count) {
                    val change = (Random.nextDouble() - 0.49) * volatility * (tf.durationSeconds / 60.0)
                    val open = prevClose
                    val close = open + change
                    val high = maxOf(open, close) + Random.nextDouble() * volatility * 0.4
                    val low = minOf(open, close) - Random.nextDouble() * volatility * 0.4
                    val vol = Random.nextLong(20, 450)

                    list.add(
                        Candle(
                            timestamp = simTime,
                            open = roundToDigits(open, sym.digits),
                            high = roundToDigits(high, sym.digits),
                            low = roundToDigits(low, sym.digits),
                            close = roundToDigits(close, sym.digits),
                            volume = vol
                        )
                    )
                    simTime += tf.durationMillis
                    prevClose = close
                }
                map[tf] = list
            }
        }
    }

    private fun generateTick() {
        val currentSymMap = _symbolQuotes.value.toMutableMap()
        val now = System.currentTimeMillis()

        for (sym in symbols) {
            val current = currentSymMap[sym.symbol] ?: sym
            val delta = when (sym.symbol) {
                "XAUUSD" -> (Random.nextDouble() - 0.495) * 0.35
                "BTCUSD" -> (Random.nextDouble() - 0.495) * 14.0
                "US30" -> (Random.nextDouble() - 0.495) * 4.0
                else -> (Random.nextDouble() - 0.495) * 0.00008
            }

            val newBid = roundToDigits(current.bid + delta, sym.digits)
            val newAsk = roundToDigits(newBid + current.spread, sym.digits)
            val updatedSym = current.copy(bid = newBid, ask = newAsk)
            currentSymMap[sym.symbol] = updatedSym

            // Update candles for all 4 timeframes simultaneously
            val tfMap = candleStorage[sym.symbol] ?: continue
            for (tf in TimeFrame.entries) {
                val list = tfMap[tf] ?: continue
                if (list.isEmpty()) continue

                val lastIdx = list.size - 1
                val lastCandle = list[lastIdx]

                // Check if timeframe has expired and new bar should open
                if (now - lastCandle.timestamp >= tf.durationMillis) {
                    // Create new bar
                    val newBar = Candle(
                        timestamp = lastCandle.timestamp + tf.durationMillis,
                        open = newBid,
                        high = newBid,
                        low = newBid,
                        close = newBid,
                        volume = 1L
                    )
                    list.add(newBar)
                    if (list.size > 300) {
                        list.removeAt(0)
                    }
                } else {
                    // Update active forming bar
                    val updatedBar = lastCandle.copy(
                        high = maxOf(lastCandle.high, newBid),
                        low = minOf(lastCandle.low, newBid),
                        close = newBid,
                        volume = lastCandle.volume + 1
                    )
                    list[lastIdx] = updatedBar
                }
            }
        }

        _symbolQuotes.value = currentSymMap

        // Update positions floating PnL
        updatePositionsAndAccount(currentSymMap)
    }

    private fun updatePositionsAndAccount(quotes: Map<String, SymbolInfo>) {
        val currentPositions = _positions.value
        if (currentPositions.isEmpty()) {
            val acc = _accountInfo.value
            _accountInfo.value = acc.copy(equity = acc.balance, margin = 0.0, freeMargin = acc.balance)
            return
        }

        var totalFloatingProfit = 0.0
        var totalMargin = 0.0
        val updatedList = mutableListOf<Position>()

        for (pos in currentPositions) {
            val quote = quotes[pos.symbol] ?: continue
            val currentPrice = if (pos.type == OrderType.BUY) quote.bid else quote.ask
            val pipDiff = if (pos.type == OrderType.BUY) {
                (currentPrice - pos.openPrice) / quote.pipSize
            } else {
                (pos.openPrice - currentPrice) / quote.pipSize
            }

            val profit = when (pos.symbol) {
                "XAUUSD" -> (if (pos.type == OrderType.BUY) currentPrice - pos.openPrice else pos.openPrice - currentPrice) * (pos.lot * 100.0)
                "BTCUSD" -> (if (pos.type == OrderType.BUY) currentPrice - pos.openPrice else pos.openPrice - currentPrice) * pos.lot
                else -> pipDiff * pos.lot * 10.0
            }

            val margin = (pos.openPrice * pos.lot * 100.0) / 100.0 // assume 1:100 leverage
            totalMargin += margin
            totalFloatingProfit += profit

            val updatedPos = pos.copy(
                currentPrice = currentPrice,
                profit = roundToDigits(profit, 2),
                pips = roundToDigits(pipDiff, 1)
            )
            updatedList.add(updatedPos)
        }

        _positions.value = updatedList
        val acc = _accountInfo.value
        val newEquity = roundToDigits(acc.balance + totalFloatingProfit, 2)
        val freeMargin = roundToDigits(newEquity - totalMargin, 2)
        val marginLevel = if (totalMargin > 0) roundToDigits((newEquity / totalMargin) * 100.0, 1) else 0.0

        _accountInfo.value = acc.copy(
            equity = newEquity,
            margin = roundToDigits(totalMargin, 2),
            freeMargin = freeMargin,
            marginLevel = marginLevel
        )
    }

    /**
     * Executes order: BUY or SELL.
     */
    fun openOrder(symbol: String, type: OrderType, lot: Double, sl: Double = 0.0, tp: Double = 0.0): Position? {
        val quote = _symbolQuotes.value[symbol] ?: return null
        val price = if (type == OrderType.BUY) quote.ask else quote.bid
        val ticket = Random.nextLong(100000, 999999)

        val newPos = Position(
            ticket = ticket,
            symbol = symbol,
            type = type,
            lot = lot,
            openPrice = price,
            currentPrice = price,
            sl = sl,
            tp = tp,
            profit = 0.0,
            pips = 0.0,
            openTime = System.currentTimeMillis()
        )

        val list = _positions.value.toMutableList()
        list.add(newPos)
        _positions.value = list
        return newPos
    }

    /**
     * Closes an existing position by ticket.
     */
    fun closePosition(ticket: Long): Boolean {
        val list = _positions.value.toMutableList()
        val index = list.indexOfFirst { it.ticket == ticket }
        if (index != -1) {
            val pos = list.removeAt(index)
            val acc = _accountInfo.value
            _accountInfo.value = acc.copy(balance = roundToDigits(acc.balance + pos.profit, 2))
            _positions.value = list
            return true
        }
        return false
    }

    /**
     * Closes all open positions.
     */
    fun closeAllPositions(): Int {
        val count = _positions.value.size
        var totalProfit = 0.0
        for (p in _positions.value) {
            totalProfit += p.profit
        }
        val acc = _accountInfo.value
        _accountInfo.value = acc.copy(balance = roundToDigits(acc.balance + totalProfit, 2))
        _positions.value = emptyList()
        return count
    }

    /**
     * Sets position Stop Loss to Breakeven (entry price + small spread buffer).
     */
    fun setBreakEven(ticket: Long) {
        val list = _positions.value.toMutableList()
        val index = list.indexOfFirst { it.ticket == ticket }
        if (index != -1) {
            val pos = list[index]
            list[index] = pos.copy(sl = pos.openPrice)
            _positions.value = list
        }
    }

    private fun roundToDigits(value: Double, digits: Int): Double {
        var factor = 1.0
        repeat(digits) { factor *= 10.0 }
        return round(value * factor) / factor
    }
}

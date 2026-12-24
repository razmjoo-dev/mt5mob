package com.example

import com.example.indicator.HoshdarIndicatorEngine
import com.example.model.Candle
import com.example.model.OrderType
import com.example.model.TimeFrame
import com.example.service.RealisticMarketSimulator
import com.example.util.IranTimeUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.*
import org.junit.Test

class TradingTerminalTest {

    @Test
    fun testIranTimeConversion() {
        // Assume broker time is 12:00:00 (UTC+2)
        // Iran is UTC+3:30, so time in Iran must be 13:30:00
        val baseTime = 1735041600000L // arbitrary timestamp
        val iranTime = IranTimeUtils.formatIranTime(baseTime, brokerUtcOffsetHours = 2)
        assertNotNull(iranTime)
        assertTrue(iranTime.contains(":"))
    }

    @Test
    fun testHoshdarIndicatorEngine() {
        val engine = HoshdarIndicatorEngine(
            smoother = 5,
            obLevel = 100.0,
            osLevel = -100.0
        )

        val candles = mutableListOf<Candle>()
        var price = 2650.0
        val now = System.currentTimeMillis()

        for (i in 0 until 50) {
            val high = price + 5.0
            val low = price - 5.0
            val open = price
            val close = price + (if (i % 2 == 0) 3.0 else -3.0)
            candles.add(
                Candle(
                    timestamp = now + (i * 60_000L),
                    open = open,
                    high = high,
                    low = low,
                    close = close,
                    volume = 100L
                )
            )
            price += (if (i > 30) 20.0 else -2.0)
        }

        val (up, down) = engine.computeUpDownBuffers(candles)
        assertEquals(candles.size, up.size)
        assertEquals(candles.size, down.size)

        val output = engine.processSingleTimeframe(TimeFrame.M1, candles)
        assertNotNull(output.boxes)
        assertNotNull(output.shapes)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun testSimulatorOrderExecutionAndMultiTimeframeCandles() {
        val testDispatcher = UnconfinedTestDispatcher()
        val scope = TestScope(testDispatcher)
        val simulator = RealisticMarketSimulator(scope)

        // Verify all 4 timeframes exist for XAUUSD
        val candlesM1 = simulator.getCandles("XAUUSD", TimeFrame.M1)
        val candlesM3 = simulator.getCandles("XAUUSD", TimeFrame.M3)
        val candlesM5 = simulator.getCandles("XAUUSD", TimeFrame.M5)
        val candlesM30 = simulator.getCandles("XAUUSD", TimeFrame.M30)

        assertTrue(candlesM1.isNotEmpty())
        assertTrue(candlesM3.isNotEmpty())
        assertTrue(candlesM5.isNotEmpty())
        assertTrue(candlesM30.isNotEmpty())

        // Test BUY Order
        val pos = simulator.openOrder("XAUUSD", OrderType.BUY, lot = 0.10)
        assertNotNull(pos)
        assertEquals(1, simulator.positions.value.size)

        // Test Close Order
        val closed = simulator.closePosition(pos!!.ticket)
        assertTrue(closed)
        assertEquals(0, simulator.positions.value.size)
    }
}

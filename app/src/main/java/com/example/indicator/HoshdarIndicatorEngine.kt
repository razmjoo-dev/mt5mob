package com.example.indicator

import com.example.model.Candle
import com.example.model.HoshdarBox
import com.example.model.ShapeSignal
import com.example.model.TimeFrame
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Kotlin port of HoshdarBox.mq5 (HboxMTF_v2.mq5).
 * Multi-Timeframe (M1/M3/M5/M30) Box & Matrix Indicator engine.
 */
class HoshdarIndicatorEngine(
    var smoother: Int = 5,
    var obLevel: Double = 200.0,
    var osLevel: Double = -200.0,
    var distPips: Double = 500.0,
    var showShapes: Boolean = true,
    var showBoxes: Boolean = true,
    var showMidLine: Boolean = true,
    var enabledTfs: MutableMap<TimeFrame, Boolean> = mutableMapOf(
        TimeFrame.M1 to true,
        TimeFrame.M3 to true,
        TimeFrame.M5 to true,
        TimeFrame.M30 to true
    ),
    var tfColors: Map<TimeFrame, Long> = mapOf(
        TimeFrame.M1 to 0xFF1E90FF, // DodgerBlue
        TimeFrame.M3 to 0xFF00E676, // Bright Lime
        TimeFrame.M5 to 0xFFFFD700, // Gold
        TimeFrame.M30 to 0xFFFF3B30 // High-contrast Red
    )
) {

    data class IndicatorOutput(
        val boxes: List<HoshdarBox>,
        val shapes: List<ShapeSignal>,
        val upValues: List<Double>,
        val downValues: List<Double>
    )

    /**
     * Computes the up and down smoothed oscillator buffers for a chronological list of candles.
     * candles[0] = oldest, candles[N-1] = newest.
     */
    fun computeUpDownBuffers(candles: List<Candle>): Pair<DoubleArray, DoubleArray> {
        val n = candles.size
        if (n < smoother + 2) {
            return Pair(DoubleArray(n), DoubleArray(n))
        }

        val period = max(1, smoother)
        val alpha = 2.0 / (period + 1.0)

        val ys1 = DoubleArray(n)
        for (i in 0 until n) {
            val c = candles[i]
            ys1[i] = (c.high + c.low + c.close * 2.0) / 4.0
        }

        // rk3: EMA of ys1
        val rk3 = DoubleArray(n)
        var sumYs1 = 0.0
        for (i in 0 until period) {
            sumYs1 += ys1[i]
        }
        rk3[period - 1] = sumYs1 / period
        for (i in period until n) {
            rk3[i] = alpha * ys1[i] + (1.0 - alpha) * rk3[i - 1]
        }

        // rk4: Standard deviation of ys1 over period
        val rk4 = DoubleArray(n)
        for (i in (period - 1) until n) {
            var sum = 0.0
            for (k in 0 until period) {
                sum += ys1[i - k]
            }
            val mean = sum / period
            var sqSum = 0.0
            for (k in 0 until period) {
                val diff = ys1[i - k] - mean
                sqSum += diff * diff
            }
            rk4[i] = sqrt(sqSum / period)
        }

        // rk5: Normalized oscillator
        val rk5 = DoubleArray(n)
        for (i in (period - 1) until n) {
            rk5[i] = if (rk4[i] > 1e-9) {
                (ys1[i] - rk3[i]) * 200.0 / rk4[i]
            } else {
                0.0
            }
        }

        // rk6: EMA of rk5
        val rk6 = DoubleArray(n)
        var sumRk5 = 0.0
        for (i in (period - 1) until (period * 2 - 1).coerceAtMost(n)) {
            sumRk5 += rk5[i]
        }
        val firstRk6Idx = (period * 2 - 2).coerceAtMost(n - 1)
        if (firstRk6Idx >= 0) {
            rk6[firstRk6Idx] = sumRk5 / period
            for (i in (firstRk6Idx + 1) until n) {
                rk6[i] = alpha * rk5[i] + (1.0 - alpha) * rk6[i - 1]
            }
        }

        // up: EMA of rk6
        val up = DoubleArray(n)
        val firstUpIdx = (period * 3 - 3).coerceAtMost(n - 1)
        if (firstUpIdx >= 0) {
            var sumRk6 = 0.0
            for (i in (firstRk6Idx) until (firstUpIdx + 1).coerceAtMost(n)) {
                sumRk6 += rk6[i]
            }
            up[firstUpIdx] = sumRk6 / period
            for (i in (firstUpIdx + 1) until n) {
                up[i] = alpha * rk6[i] + (1.0 - alpha) * up[i - 1]
            }
        }

        // down: EMA of up
        val down = DoubleArray(n)
        val firstDownIdx = (period * 4 - 4).coerceAtMost(n - 1)
        if (firstDownIdx >= 0) {
            var sumUp = 0.0
            for (i in (firstUpIdx) until (firstDownIdx + 1).coerceAtMost(n)) {
                sumUp += up[i]
            }
            down[firstDownIdx] = sumUp / period
            for (i in (firstDownIdx + 1) until n) {
                down[i] = alpha * up[i] + (1.0 - alpha) * down[i - 1]
            }
        }

        return Pair(up, down)
    }

    /**
     * Processes candles for a single timeframe and returns boxes and shape signals.
     */
    fun processSingleTimeframe(
        tf: TimeFrame,
        candles: List<Candle>,
        pipSize: Double = 0.01
    ): IndicatorOutput {
        if (candles.isEmpty()) {
            return IndicatorOutput(emptyList(), emptyList(), emptyList(), emptyList())
        }

        val (up, down) = computeUpDownBuffers(candles)
        val boxes = mutableListOf<HoshdarBox>()
        val shapes = mutableListOf<ShapeSignal>()
        val cmbDistance = distPips * pipSize * 10.0
        val tfColor = tfColors[tf] ?: 0xFF1E90FF

        var inCluster = false
        var clusterStartTime = 0L
        var clusterHi = 0.0
        var clusterLo = 0.0

        for (i in candles.indices) {
            val candle = candles[i]
            val upVal = up[i]
            val downVal = down[i]

            val upShape = upVal > obLevel
            val downShape = downVal < osLevel
            val hasShape = upShape || downShape

            if (hasShape) {
                if (showShapes) {
                    if (upShape) {
                        shapes.add(ShapeSignal(candle.timestamp, candle.high, isUp = true, timeFrame = tf))
                    }
                    if (downShape) {
                        shapes.add(ShapeSignal(candle.timestamp, candle.low, isUp = false, timeFrame = tf))
                    }
                }

                if (!inCluster) {
                    inCluster = true
                    clusterStartTime = candle.timestamp
                    clusterHi = candle.high
                    clusterLo = candle.low
                } else {
                    clusterHi = max(clusterHi, candle.high)
                    clusterLo = min(clusterLo, candle.low)
                }
            } else if (inCluster) {
                // Finalize cluster box
                val rightTime = candle.timestamp
                val newBox = HoshdarBox(
                    id = "box_${tf.tag}_$clusterStartTime",
                    timeFrame = tf,
                    leftTime = clusterStartTime,
                    rightTime = rightTime,
                    top = clusterHi,
                    bot = clusterLo,
                    mid = (clusterHi + clusterLo) / 2.0,
                    live = true,
                    colorArgb = tfColor
                )

                // Fade any overlapping live boxes
                for (b in boxes) {
                    if (b.live && clusterLo <= b.top && clusterHi >= b.bot) {
                        b.live = false
                    }
                }

                boxes.add(newBox)
                inCluster = false
            }

            // Update live boxes for this bar
            for (box in boxes) {
                if (!box.live) continue
                val isFrozen = (candle.close - box.top > cmbDistance) || (box.bot - candle.close > cmbDistance)
                if (isFrozen) {
                    box.live = false
                } else {
                    box.rightTime = candle.timestamp
                }
            }
        }

        // If currently still in a cluster at the newest bar, create an active live box
        if (inCluster && candles.isNotEmpty()) {
            val lastCandle = candles.last()
            val liveBox = HoshdarBox(
                id = "box_${tf.tag}_${clusterStartTime}_active",
                timeFrame = tf,
                leftTime = clusterStartTime,
                rightTime = lastCandle.timestamp + tf.durationMillis,
                top = clusterHi,
                bot = clusterLo,
                mid = (clusterHi + clusterLo) / 2.0,
                live = true,
                colorArgb = tfColor
            )
            boxes.add(liveBox)
        }

        return IndicatorOutput(
            boxes = boxes,
            shapes = shapes,
            upValues = up.toList(),
            downValues = down.toList()
        )
    }

    /**
     * Multi-Timeframe processor: Calculates boxes across all 4 timeframes (M1, M3, M5, M30).
     */
    fun processMultiTimeframes(
        candleMap: Map<TimeFrame, List<Candle>>,
        pipSize: Double = 0.01
    ): Map<TimeFrame, IndicatorOutput> {
        val result = mutableMapOf<TimeFrame, IndicatorOutput>()
        for ((tf, candles) in candleMap) {
            if (enabledTfs[tf] == true) {
                result[tf] = processSingleTimeframe(tf, candles, pipSize)
            }
        }
        return result
    }
}

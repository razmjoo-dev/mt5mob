package com.example.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Utility for converting broker server timestamps to Iran Standard Time (IRST / UTC+3:30).
 */
object IranTimeUtils {
    // Iran Standard Time offset is UTC+3:30 (210 minutes = 12,600,000 ms)
    const val IRAN_OFFSET_MILLIS = (3 * 60 + 30) * 60 * 1000L

    private val timeFormat = SimpleDateFormat("HH:mm", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("Asia/Tehran")
    }

    private val timeWithSecondsFormat = SimpleDateFormat("HH:mm:ss", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("Asia/Tehran")
    }

    private val dateFormat = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("Asia/Tehran")
    }

    private val shortDateFormat = SimpleDateFormat("MM/dd HH:mm", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("Asia/Tehran")
    }

    /**
     * Converts a broker timestamp (in epoch milliseconds) into Iran Time (epoch milliseconds).
     * @param brokerMillis timestamp received from MT5 broker
     * @param brokerUtcOffsetHours broker's UTC offset (usually +2 or +3)
     */
    fun brokerToIranMillis(brokerMillis: Long, brokerUtcOffsetHours: Int = 2): Long {
        val brokerOffsetMillis = brokerUtcOffsetHours * 3600_000L
        val utcMillis = brokerMillis - brokerOffsetMillis
        return utcMillis + IRAN_OFFSET_MILLIS
    }

    /**
     * Formats timestamp in Iran Standard Time: "14:35"
     */
    fun formatIranTime(timestampMillis: Long, brokerUtcOffsetHours: Int = 2): String {
        val iranMillis = brokerToIranMillis(timestampMillis, brokerUtcOffsetHours)
        return synchronized(timeFormat) {
            timeFormat.format(Date(iranMillis))
        }
    }

    /**
     * Formats timestamp in Iran Standard Time with seconds: "14:35:22"
     */
    fun formatIranTimeWithSeconds(timestampMillis: Long, brokerUtcOffsetHours: Int = 2): String {
        val iranMillis = brokerToIranMillis(timestampMillis, brokerUtcOffsetHours)
        return synchronized(timeWithSecondsFormat) {
            timeWithSecondsFormat.format(Date(iranMillis))
        }
    }

    /**
     * Formats timestamp as short date and time: "10/24 14:35"
     */
    fun formatIranShortDateTime(timestampMillis: Long, brokerUtcOffsetHours: Int = 2): String {
        val iranMillis = brokerToIranMillis(timestampMillis, brokerUtcOffsetHours)
        return synchronized(shortDateFormat) {
            shortDateFormat.format(Date(iranMillis))
        }
    }

    /**
     * Formats full date and time: "2026/12/24 14:35"
     */
    fun formatIranDateTime(timestampMillis: Long, brokerUtcOffsetHours: Int = 2): String {
        val iranMillis = brokerToIranMillis(timestampMillis, brokerUtcOffsetHours)
        return synchronized(dateFormat) {
            dateFormat.format(Date(iranMillis))
        }
    }
}

package com.digitalsafety.app.core.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Time and formatting utilities used across the app.
 */
object TimeUtils {

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    /** Format epoch millis to "yyyy-MM-dd" */
    fun formatDate(millis: Long): String = dateFormat.format(Date(millis))

    /** Get today's date as "yyyy-MM-dd" */
    fun today(): String = formatDate(System.currentTimeMillis())

    /** Get start of day (00:00:00.000) for a given date string */
    fun startOfDay(date: String): Long {
        val cal = Calendar.getInstance()
        cal.time = dateFormat.parse(date) ?: Date()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    /** Get end of day (23:59:59.999) for a given date string */
    fun endOfDay(date: String): Long {
        val cal = Calendar.getInstance()
        cal.time = dateFormat.parse(date) ?: Date()
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        return cal.timeInMillis
    }

    /** Get start of today in epoch millis */
    fun startOfToday(): Long = startOfDay(today())

    /** Get the date N days ago as "yyyy-MM-dd" */
    fun daysAgo(n: Int): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -n)
        return formatDate(cal.timeInMillis)
    }

    /** Get the first day of the current month as "yyyy-MM-dd" */
    fun startOfMonth(): String {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        return formatDate(cal.timeInMillis)
    }

    /** Get the first day of N months ago as "yyyy-MM-dd" */
    fun startOfMonthsAgo(n: Int): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.MONTH, -n)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        return formatDate(cal.timeInMillis)
    }

    /**
     * Format duration in millis to a human-readable string.
     *
     * Examples:
     *   "3h 42m"
     *   "45m"
     *   "2m 30s"
     *   "<1m"
     */
    fun formatDuration(millis: Long): String {
        if (millis < 0) return "0m"

        val hours = TimeUnit.MILLISECONDS.toHours(millis)
        val minutes = TimeUnit.MILLISECONDS.toMinutes(millis) % 60
        val seconds = TimeUnit.MILLISECONDS.toSeconds(millis) % 60

        return when {
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m${if (minutes < 10 && seconds > 0) " ${seconds}s" else ""}"
            seconds > 0 -> "<1m"
            else -> "0m"
        }
    }

    /**
     * Format duration as a short label for charts/cards.
     * Examples: "3.7h", "45m", "<1m"
     */
    fun formatDurationShort(millis: Long): String {
        if (millis < 0) return "0m"

        val totalMinutes = TimeUnit.MILLISECONDS.toMinutes(millis)
        return when {
            totalMinutes >= 60 -> {
                val hours = totalMinutes / 60.0
                String.format(Locale.US, "%.1fh", hours)
            }
            totalMinutes > 0 -> "${totalMinutes}m"
            else -> "<1m"
        }
    }

    /** Check if a timestamp falls in the "late night" window (11 PM – 6 AM) */
    fun isLateNight(millis: Long): Boolean {
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        return hour >= 23 || hour < 6
    }
}

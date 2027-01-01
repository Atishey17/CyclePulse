package com.cyclepulse.app.ui.components

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FormatUtils {
    fun formatDistanceKm(meters: Double): String = "%.2f km".format(meters / 1000.0)

    fun formatSpeed(kmh: Double): String = "%.1f km/h".format(kmh)

    fun formatDurationMs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        return formatDurationSec(totalSec)
    }

    fun formatDurationSec(totalSec: Long): String {
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }

    fun formatDurationCompact(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return when {
            h > 0 -> "${h}h ${m}m"
            m > 0 -> "${m}m ${s}s"
            else -> "${s}s"
        }
    }

    fun formatSplitSec(sec: Double): String {
        if (sec <= 0.0) return "--:--"
        val total = sec.toLong()
        val m = total / 60
        val s = total % 60
        return "%d:%02d".format(m, s)
    }

    fun formatDateTime(ms: Long): String {
        val fmt = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
        return fmt.format(Date(ms))
    }
}

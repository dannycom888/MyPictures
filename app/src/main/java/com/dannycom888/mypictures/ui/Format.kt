package com.dannycom888.mypictures.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Format {
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun date(millis: Long): String =
        if (millis <= 0) "" else dateFmt.format(Date(millis))

    fun dateTime(millis: Long): String =
        if (millis <= 0) "未知" else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(millis))

    /** 754000 ms -> "12:34"; 3723000 -> "1:02:03". */
    fun duration(millis: Long): String {
        val totalSec = millis / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%d:%02d", m, s)
    }

    fun size(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        bytes < 1024 * 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024))
        else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024 * 1024))
    }
}

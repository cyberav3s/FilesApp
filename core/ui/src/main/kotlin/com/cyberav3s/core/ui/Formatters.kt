package com.cyberav3s.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import java.text.DecimalFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

private val units = listOf("B", "KB", "MB", "GB", "TB")

fun formatFileSize(bytes: Long, locale: Locale = Locale.getDefault()): String {
    if (bytes < 1000) return "$bytes${units[0]}"
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1000 && unit < units.lastIndex) {
        value /= 1000
        unit++
    }
    val df = DecimalFormat("#.##", java.text.DecimalFormatSymbols(locale))
    return df.format(value) + units[unit]
}

@Composable
fun formatModified(millis: Long, nowMillis: Long = System.currentTimeMillis()): String {
    val age = (nowMillis - millis).coerceAtLeast(0)
    val minutes = TimeUnit.MILLISECONDS.toMinutes(age).toInt()
    val hours = TimeUnit.MILLISECONDS.toHours(age).toInt()
    return when {
        minutes < 1 -> stringResource(R.string.time_just_now)
        hours < 1 -> pluralStringResource(R.plurals.time_minutes_ago, minutes, minutes)
        hours < 24 -> pluralStringResource(R.plurals.time_hours_ago, hours, hours)
        else -> DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(java.util.Locale.getDefault(), "MMMdd"), java.util.Locale.getDefault())
            .format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
    }
}

fun formatStorage(bytes: Long, locale: Locale = Locale.getDefault()): String {
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1000 && unit < units.lastIndex) { value /= 1000; unit++ }
    return DecimalFormat("#.#", java.text.DecimalFormatSymbols(locale)).format(value) + " " + units[unit]
}

fun formatDuration(ms: Long, forceHours: Boolean = false): String {
    val total = (ms.coerceAtLeast(0) / 1000)
    val h = total / 3600; val m = (total % 3600) / 60; val sec = total % 60
    return if (h > 0 || forceHours) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

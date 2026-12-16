package com.example.homevault.util

import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val inr: NumberFormat = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN")).apply {
    maximumFractionDigits = 0
}
private val dateFmt = DateTimeFormatter.ofPattern("d MMM yyyy")

fun Double.money(): String = inr.format(this)

fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()

fun Long.asDate(): String = toLocalDate().format(dateFmt)

fun LocalDate.toMillis(): Long = atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

fun todayMillis(): Long = LocalDate.now().toMillis()

/** Whole days from today until this date; negative once it has passed. */
fun Long.daysFromToday(): Long = ChronoUnit.DAYS.between(LocalDate.now(), toLocalDate())

fun Long.relative(): String {
    val d = daysFromToday()
    return when {
        d == 0L -> "today"
        d == 1L -> "tomorrow"
        d == -1L -> "yesterday"
        d in 2..60 -> "in $d days"
        d in -60..-2 -> "${-d} days ago"
        else -> "on ${asDate()}"
    }
}

fun Long.plusMonths(months: Long): Long = toLocalDate().plusMonths(months).toMillis()

/** Parses user-entered numbers, tolerating thousands separators. */
fun String.toAmount(): Double? = replace(",", "").trim().toDoubleOrNull()

fun Double.plain(): String = if (this % 1.0 == 0.0) toLong().toString() else toString()

/** "just now", "5 min ago", "today 14:05", "yesterday", or a date: for edit times (epoch millis). */
fun Long.relativeTime(): String {
    val mins = (System.currentTimeMillis() - this) / 60_000
    return when {
        mins < 1 -> "just now"
        mins < 60 -> "$mins min ago"
        daysFromToday() == 0L -> "today " + java.time.Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalTime()
            .format(DateTimeFormatter.ofPattern("HH:mm"))
        daysFromToday() == -1L -> "yesterday"
        else -> asDate()
    }
}

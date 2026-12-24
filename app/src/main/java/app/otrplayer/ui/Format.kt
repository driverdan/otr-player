package app.otrplayer.ui

import app.otrplayer.data.Availability
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

fun displayTitle(title: String?) = title ?: "Untitled episode"

/** Formats a catalog date such as `1948-10-xx`, showing only the parts that are known. */
fun displayDate(dateText: String): String {
    val (year, month, day) = dateText.split('-').takeIf { it.size == 3 } ?: return "Date unknown"
    fun number(part: String) = part.toIntOrNull()?.takeIf { it > 0 }
    val monthName = number(month)?.takeIf { it <= 12 }?.let { Month.of(it).getDisplayName(TextStyle.SHORT, Locale.ENGLISH) }
    val dayNumber = number(day)
    return when {
        number(year) != null -> listOfNotNull(monthName, dayNumber?.takeIf { monthName != null }?.let { "$it," }, year)
            .joinToString(" ")
        year.take(3).toIntOrNull() != null -> "${year.take(3)}0s"
        monthName != null && dayNumber != null -> "$monthName $dayNumber, year unknown"
        else -> "Date unknown"
    }
}

fun displayAvailability(availability: Availability) = when (availability) {
    Availability.PLAYABLE -> "Playable"
    Availability.SURVIVES -> "Survives, but not available here"
    Availability.NOT_KNOWN_TO_SURVIVE -> "Not known to survive"
}

fun displayDuration(ms: Long): String {
    val seconds = ms / 1000
    val rest = "%02d:%02d".format((seconds / 60) % 60, seconds % 60)
    return if (seconds >= 3600) "${seconds / 3600}:$rest" else rest.removePrefix("0")
}

fun displaySize(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> "%.1f GB".format(bytes / 1e9)
    bytes >= 10_000_000 -> "%.0f MB".format(bytes / 1e6)
    else -> "%.1f MB".format(bytes / 1e6)
}

fun displayPlayedAt(time: Long, zone: ZoneId = ZoneId.systemDefault(), today: LocalDate = LocalDate.now(zone)): String {
    val at = Instant.ofEpochMilli(time).atZone(zone)
    val clock = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(at)
    return when (at.toLocalDate()) {
        today -> "Today, $clock"
        today.minusDays(1) -> "Yesterday, $clock"
        else -> DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(at)
    }
}

fun plural(count: Int, noun: String) = "%,d %s".format(count, if (count == 1) noun else "${noun}s")

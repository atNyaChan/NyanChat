package me.rerere.rikkahub.utils

import android.text.format.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

fun Instant.toLocalDate(): String {
    val zoneId = ZoneId.systemDefault()
    val localDateTime = this.atZone(zoneId).toLocalDateTime()

    return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        .withLocale(Locale.getDefault())
        .format(localDateTime)
}

fun Instant.toLocalDateTime(): String {
    val zoneId = ZoneId.systemDefault()
    val localDateTime = this.atZone(zoneId).toLocalDateTime()

    return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
        .withLocale(Locale.getDefault())
        .format(localDateTime)
}

fun Instant.toLocalTime(): String {
    val zoneId = ZoneId.systemDefault()
    val localDateTime = this.atZone(zoneId).toLocalDateTime()

    return DateTimeFormatter.ofLocalizedTime(FormatStyle.MEDIUM)
        .withLocale(Locale.getDefault())
        .format(localDateTime)
}

fun LocalDateTime.toLocalString(): String {
    val locale = Locale.getDefault()
    val formatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withLocale(locale)
    return formatter.format(this)
}

/** 消息创建时间优先显示今天/昨天，其余日期显示为 yyyy/MM/dd。 */
fun LocalDateTime.toMessageTimeString(todayLabel: String, yesterdayLabel: String): String {
    val today = LocalDate.now()
    val dateLabel = when (toLocalDate()) {
        today -> todayLabel
        today.minusDays(1) -> yesterdayLabel
        else -> DateTimeFormatter.ofPattern("yyyy/MM/dd").format(this)
    }
    return "$dateLabel ${DateTimeFormatter.ofPattern("HH:mm").format(this)}"
}

/**
 * 日期显示：带年份时用系统的中等长度日期格式；不带年份时按当前语言习惯显示月日，
 * 比如中文「12月2日」、美式英语「Dec 2」、德语「2. Dez.」。
 */
fun LocalDate.toLocalString(includeYear: Boolean): String {
    val locale = Locale.getDefault()
    val formatter = if (includeYear) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    } else {
        // 月和日的先后、分隔符和后缀因语言而异，交给系统按骨架生成格式
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMd"), locale)
    }
    return formatter.format(this)
}

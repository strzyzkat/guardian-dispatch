package com.checkyoursenior.guardian.designsystem

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

object GuardianWhen {
    fun formatCheckedAt(
        epochMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): String = format(FormatStyle.SHORT, FormatStyle.SHORT, epochMillis, zone, locale)

    fun formatVerifiedOn(
        epochMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): String = DateTimeFormatter
        .ofLocalizedDate(FormatStyle.MEDIUM)
        .withLocale(locale)
        .format(Instant.ofEpochMilli(epochMillis).atZone(zone))

    fun formatIncidentAt(
        epochMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): String = format(FormatStyle.MEDIUM, FormatStyle.SHORT, epochMillis, zone, locale)

    private fun format(
        date: FormatStyle,
        time: FormatStyle,
        epochMillis: Long,
        zone: ZoneId,
        locale: Locale,
    ): String = DateTimeFormatter
        .ofLocalizedDateTime(date, time)
        .withLocale(locale)
        .format(Instant.ofEpochMilli(epochMillis).atZone(zone))
}

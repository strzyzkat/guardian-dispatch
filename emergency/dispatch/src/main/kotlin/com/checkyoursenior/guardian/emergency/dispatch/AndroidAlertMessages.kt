package com.checkyoursenior.guardian.emergency.dispatch

import android.content.Context
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.contract.GeoFix
import com.checkyoursenior.contract.IncidentSnapshot
import com.checkyoursenior.guardian.emergency.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

class AndroidAlertMessages(
    private val context: Context,
    private val subjectName: String? = null,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val countdownSeconds: () -> Int = { DEFAULT_COUNTDOWN_SECONDS },
) : AlertMessageFactory {
    override fun messageFor(incident: IncidentSnapshot, target: DispatchTarget, kind: AlertKind): String {
        val who = subjectName?.takeIf { it.isNotBlank() } ?: context.getString(R.string.alert_sms_subject_unknown)
        val time = TIME_FORMAT.withZone(zone).format(Instant.ofEpochMilli(incident.impactEpochMillis))
        return when (kind) {
            AlertKind.ALERT -> alert(incident, who, time)
            AlertKind.LOCATION_UPDATE -> locationUpdate(incident, who, time)
            AlertKind.RETRACTION -> context.getString(R.string.alert_sms_retraction, who, time)
        }
    }

    private fun alert(incident: IncidentSnapshot, who: String, time: String): String {
        val battery = incident.batteryPercent.coerceIn(0, MAX_BATTERY_PERCENT)
        val seconds = countdownSeconds()
        val fix = incident.location
            ?: return context.resources.getQuantityString(
                R.plurals.alert_sms_without_location,
                seconds,
                seconds,
                who,
                time,
                battery,
            )

        val template =
            if (fix.isStale) R.plurals.alert_sms_with_last_known_location else R.plurals.alert_sms_with_location
        return context.resources.getQuantityString(
            template,
            seconds,
            seconds,
            who,
            time,
            mapsUrl(fix),
            fix.accuracyMetres.roundToInt(),
            battery,
        )
    }

    private fun locationUpdate(incident: IncidentSnapshot, who: String, time: String): String {
        val fix = incident.location ?: return alert(incident, who, time)
        return context.getString(
            R.string.alert_sms_location_update,
            who,
            time,
            mapsUrl(fix),
            fix.accuracyMetres.roundToInt(),
        )
    }

    private fun mapsUrl(fix: GeoFix): String =
        String.format(Locale.ROOT, MAPS_URL, fix.latitude, fix.longitude)
}

private const val MAX_BATTERY_PERCENT = 100

private const val MAPS_URL = "https://maps.google.com/?q=%.5f,%.5f"

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

private const val DEFAULT_COUNTDOWN_SECONDS = 30

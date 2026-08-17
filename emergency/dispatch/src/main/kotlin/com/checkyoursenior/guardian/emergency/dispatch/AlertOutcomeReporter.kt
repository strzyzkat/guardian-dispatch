package com.checkyoursenior.guardian.emergency.dispatch

interface AlertOutcomeReporter {
    fun onContactsNotReached(alert: UndeliveredAlert)

    fun onRetractionNotReached(retraction: UndeliveredRetraction)

    companion object {
        val None: AlertOutcomeReporter = object : AlertOutcomeReporter {
            override fun onContactsNotReached(alert: UndeliveredAlert) = Unit
            override fun onRetractionNotReached(retraction: UndeliveredRetraction) = Unit
        }
    }
}

data class UndeliveredAlert(
    val incidentId: String,
    val contactsTried: Int,
    val localAlarmSounded: Boolean,
)

data class UndeliveredRetraction(
    val incidentId: String,
    val contactsStillBelieving: Int,
)

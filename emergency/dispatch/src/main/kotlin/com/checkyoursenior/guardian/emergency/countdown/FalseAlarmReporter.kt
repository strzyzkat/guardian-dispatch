package com.checkyoursenior.guardian.emergency.countdown

interface FalseAlarmReporter {
    fun onFalseAlarm(incidentId: String)

    fun onRealFall(incidentId: String)

    object None : FalseAlarmReporter {
        override fun onFalseAlarm(incidentId: String) = Unit

        override fun onRealFall(incidentId: String) = Unit
    }
}

interface FalseAlarmReporterOwner {
    val falseAlarmReporter: FalseAlarmReporter
}

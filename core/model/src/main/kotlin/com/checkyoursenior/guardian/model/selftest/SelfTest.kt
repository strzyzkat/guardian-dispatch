package com.checkyoursenior.guardian.model.selftest

fun interface SelfTest {
    suspend fun run(): SelfTestOutcome
}

sealed interface SelfTestOutcome {
    data class Completed(
        val messagePreview: String,
        val checkTimeSaved: Boolean = true,
    ) : SelfTestOutcome

    data class Unavailable(val reason: SelfTestBlocker) : SelfTestOutcome
}

enum class SelfTestBlocker {
    NO_SENSORS,

    NO_CONTACTS,

    CONTACTS_UNREADABLE,

    NOT_MONITORING,

    INCIDENT_IN_PROGRESS,
}

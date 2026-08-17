package com.checkyoursenior.guardian.emergency.dispatch

object SelfTestIncidents {
    const val ID_PREFIX: String = "selftest-"

    fun idFor(seed: String): String = ID_PREFIX + seed

    fun isDrill(incidentId: String): Boolean = incidentId.startsWith(ID_PREFIX)
}

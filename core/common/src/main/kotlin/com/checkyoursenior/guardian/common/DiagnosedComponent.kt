package com.checkyoursenior.guardian.common

interface DiagnosedComponent {
    val diagnosticName: String

    val diagnosticFailure: String?
}

class RecordedFailure(override val diagnosticName: String) : DiagnosedComponent {
    @Volatile
    override var diagnosticFailure: String? = null

    fun record(failure: Any?) {
        diagnosticFailure = failure?.toString()
    }
}

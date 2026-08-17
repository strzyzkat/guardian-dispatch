package com.checkyoursenior.guardian.service

import com.checkyoursenior.guardian.common.DiagnosedComponent
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ServiceDiagnostics @Inject constructor() {
    @Volatile
    var lastPublishFailure: Throwable? = null

    @Volatile
    var lastForegroundFailure: RuntimeException? = null

    val publishing: DiagnosedComponent = object : DiagnosedComponent {
        override val diagnosticName: String = "publishing what Guardian is doing"

        override val diagnosticFailure: String?
            get() = lastPublishFailure?.toString()
    }

    val foreground: DiagnosedComponent = object : DiagnosedComponent {
        override val diagnosticName: String = "staying switched on in the background"

        override val diagnosticFailure: String?
            get() = lastForegroundFailure?.toString()
    }
}

interface ServiceDiagnosticsOwner {
    val serviceDiagnostics: ServiceDiagnostics

    val monitorNotifications: MonitorNotifications
}

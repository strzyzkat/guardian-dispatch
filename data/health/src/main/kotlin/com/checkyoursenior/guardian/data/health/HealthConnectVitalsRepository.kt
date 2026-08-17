package com.checkyoursenior.guardian.data.health

import android.content.Context
import com.checkyoursenior.contract.VitalsSnapshot
import com.checkyoursenior.guardian.common.DiagnosedComponent
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

class HealthConnectVitalsRepository internal constructor(
    private val gateway: HealthConnectGateway,
    val config: VitalsConfig = VitalsConfig(),
) : VitalsRepository, DiagnosedComponent {
    constructor(context: Context, config: VitalsConfig = VitalsConfig()) :
        this(AndroidHealthConnectGateway(context), config)

    @Suppress("TooGenericExceptionCaught")
    override suspend fun availability(): VitalsAvailability =
        withTimeoutOrNull(config.readTimeoutMillis) {
            try {
                availabilityNow()
            } catch (e: RuntimeException) {
                unreachable(e)
            } catch (e: IOException) {
                unreachable(e)
            }
        } ?: unreachable()

    @Suppress("TooGenericExceptionCaught")
    override suspend fun read(impactEpochMillis: Long): VitalsSnapshot =
        withTimeoutOrNull(config.readTimeoutMillis) {
            try {
                readNow(impactEpochMillis)
            } catch (e: RuntimeException) {
                threw(e)
            } catch (e: IOException) {
                threw(e)
            }
        } ?: timedOut()

    private suspend fun availabilityNow(): VitalsAvailability = when (gateway.status()) {
        HealthConnectStatus.NOT_INSTALLED -> VitalsAvailability.NOT_INSTALLED
        HealthConnectStatus.UPDATE_REQUIRED -> VitalsAvailability.UPDATE_REQUIRED
        HealthConnectStatus.AVAILABLE ->
            if (HealthPermissions.HEART_RATE in gateway.grantedPermissions()) {
                VitalsAvailability.AVAILABLE
            } else {
                VitalsAvailability.PERMISSION_DENIED
            }
    }

    private suspend fun readNow(impactEpochMillis: Long): VitalsSnapshot {
        when (gateway.status()) {
            HealthConnectStatus.NOT_INSTALLED -> return vitalsUnavailable(NOT_INSTALLED)
            HealthConnectStatus.UPDATE_REQUIRED -> return vitalsUnavailable(UPDATE_REQUIRED)
            HealthConnectStatus.AVAILABLE -> Unit
        }

        val granted = gateway.grantedPermissions()
        if (HealthPermissions.HEART_RATE !in granted) return vitalsUnavailable(PERMISSION_DENIED)

        val readings = gateway.readHeartRate(config.heartRateWindow(impactEpochMillis))
        val steps = if (HealthPermissions.STEPS in granted) {
            gateway.readSteps(config.stepsWindow(impactEpochMillis))
        } else {
            null
        }
        return vitalsFrom(impactEpochMillis, readings, steps)
    }

    private fun unreachable(cause: Exception? = null): VitalsAvailability {
        lastFailure = cause?.let { "$THREW ($it)" } ?: TIMED_OUT
        return VitalsAvailability.UNREACHABLE
    }

    private fun threw(cause: Exception): VitalsSnapshot {
        lastFailure = "$THREW ($cause)"
        return vitalsUnavailable("$THREW ($cause)")
    }

    private fun timedOut(): VitalsSnapshot {
        lastFailure = TIMED_OUT
        return vitalsUnavailable(TIMED_OUT)
    }

    var lastFailure: String? = null
        private set

    override val diagnosticName: String = "reading your health data"

    override val diagnosticFailure: String?
        get() = lastFailure

    companion object {
        const val NOT_INSTALLED: String = "Health Connect is not set up on this phone"

        const val UPDATE_REQUIRED: String = "Health Connect needs updating before it can be read"

        const val PERMISSION_DENIED: String = "Guardian has not been allowed to read heart rate"

        const val TIMED_OUT: String = "Health Connect did not answer in time"

        const val THREW: String = "Health Connect could not be read"
    }
}

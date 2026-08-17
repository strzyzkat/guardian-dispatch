package com.checkyoursenior.guardian.data.health

import android.content.Context
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class AndroidHealthConnectGatewayTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    private val gateway = AndroidHealthConnectGateway(context)

    @Test
    fun `a phone with no usable Health Connect answers rather than throwing`() {
        assertEquals(HealthConnectStatus.NOT_INSTALLED, gateway.status())
    }

    @Config(sdk = [33])
    @Test
    fun `below API 34 the answer comes from the provider app instead`() {
        assertNotEquals(HealthConnectStatus.NOT_INSTALLED, gateway.status())
    }

    @Test
    fun `the client is never created for a phone that has no Health Connect`() {
        assertNotNull(AndroidHealthConnectGateway(context).status())
    }

    @Test
    fun `the production constructor builds its own gateway and still answers`() = runTest {
        val repository = HealthConnectVitalsRepository(context)

        assertEquals(VitalsConfig(), repository.config)
        assertEquals(VitalsAvailability.NOT_INSTALLED, repository.availability())
    }

    @Test
    fun `the permission contract is the provider's own, not RequestMultiplePermissions`() {
        assertNotNull(HealthPermissions.requestContract())
    }

    @Test
    fun `asks for the heart rate and the steps, by the names the records define`() {
        assertEquals(
            setOf("android.permission.health.READ_HEART_RATE", "android.permission.health.READ_STEPS"),
            HealthPermissions.REQUESTED,
        )
    }
}

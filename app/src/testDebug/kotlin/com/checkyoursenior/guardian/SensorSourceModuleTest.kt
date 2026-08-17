package com.checkyoursenior.guardian

import android.os.Handler
import android.os.Looper
import com.checkyoursenior.guardian.sensing.injection.SensorInjection
import com.checkyoursenior.guardian.sensing.injection.SensorInjectionSource
import com.checkyoursenior.guardian.service.ElapsedRealtimeSource
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SensorSourceModuleTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val handler get() = Handler(Looper.getMainLooper())

    @After
    fun resetInjection() = SensorInjection.reset()

    @Test
    fun `a debug build reads from hardware until a harness asks otherwise`() {
        val factory = SensorSourceModule.sensorSourceFactory(context)

        val source = factory.create(handler, ElapsedRealtimeSource())

        assertFalse(
            "a debug build that read from injection by default would be a build nobody could use " +
                "to check anything about the app",
            source is SensorInjectionSource,
        )
    }

    @Test
    fun `enabling injection swaps the source the engine will read`() {
        SensorInjection.enabled = true
        val factory = SensorSourceModule.sensorSourceFactory(context)

        val source = factory.create(handler, ElapsedRealtimeSource())

        assertTrue("the engine is still reading hardware after injection was enabled", source is SensorInjectionSource)
    }

    @Test
    fun `the registry publishes the very source the engine was given`() {
        SensorInjection.enabled = true
        val factory = SensorSourceModule.sensorSourceFactory(context)

        val source = factory.create(handler, ElapsedRealtimeSource())

        assertSame(source, SensorInjection.active)
    }

    @Test
    fun `reset puts the sensors back`() {
        SensorInjection.enabled = true
        SensorSourceModule.sensorSourceFactory(context).create(handler, ElapsedRealtimeSource())

        SensorInjection.reset()
        val afterReset = SensorSourceModule.sensorSourceFactory(context).create(handler, ElapsedRealtimeSource())

        assertFalse(afterReset is SensorInjectionSource)
    }
}

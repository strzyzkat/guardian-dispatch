package com.checkyoursenior.guardian.sensing.injection

import android.os.Handler
import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.SensorRequest
import com.checkyoursenior.contract.SensorSource
import com.checkyoursenior.contract.SensorSourceError
import com.checkyoursenior.contract.SensorSourceListener

class SensorInjectionSource(
    private val handler: Handler,
    override val profile: DeviceSensorProfile,
) : SensorSource {
    private var listener: SensorSourceListener? = null

    @Volatile
    override var currentTier: SamplingTier = SamplingTier.VIGILANT
        private set

    val requestedTiers: List<SamplingTier> get() = tiers.toList()
    private val tiers = mutableListOf<SamplingTier>()

    override fun start(request: SensorRequest, listener: SensorSourceListener) {
        this.listener = listener
        currentTier = request.tier
        tiers += request.tier
    }

    override fun requestTier(tier: SamplingTier) {
        currentTier = tier
        tiers += tier
    }

    fun inject(sample: ImuSample) {
        val target = listener ?: return
        handler.post { target.onSample(sample) }
    }

    fun injectAll(samples: List<ImuSample>) = samples.forEach(::inject)

    fun endOfTrace() {
        val target = listener ?: return
        handler.post { target.onSourceError(SensorSourceError.STREAM_ENDED) }
    }

    override fun stop() {
        listener = null
    }
}

package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.SensorChannel
import kotlin.math.abs
import kotlin.math.sqrt

enum class DormancyAction {
    STAY,

    ENTER_DORMANT,

    WAKE,
}

class DormancyController(
    private val settings: DormancySettings,
    private val platform: DormancyPlatform,
    config: EngineConfig = EngineConfig(),
) {
    private var config: EngineConfig = config

    var dormant: Boolean = false
        private set

    private var stillSinceNanos: Long = UNSET

    private var stationaryDetected = false

    private var tiers: ((SamplingTier) -> Unit)? = null
    private var post: ((() -> Unit) -> Unit) = DIRECT
    private var motionArmed = false
    private var stationaryArmed = false

    fun start(
        config: EngineConfig,
        tiers: (SamplingTier) -> Unit,
        post: ((() -> Unit) -> Unit) = DIRECT,
    ) {
        this.config = config
        this.tiers = tiers
        this.post = post
        dormant = false
        stillSinceNanos = UNSET
        stationaryDetected = false
        armStationaryDetect()
    }

    fun stop() {
        tiers = null
        post = DIRECT
        dormant = false
        stillSinceNanos = UNSET
        stationaryDetected = false
        disarmMotionWakeUp()
        if (stationaryArmed) {
            stationaryArmed = false
            platform.cancelStationaryDetect()
        }
    }

    fun onSample(sample: ImuSample) {
        if (sample.channel != SensorChannel.ACCELEROMETER) return
        val svmG =
            sqrt(sample.v0 * sample.v0 + sample.v1 * sample.v1 + sample.v2 * sample.v2) / GRAVITY
        if (!svmG.isFinite()) return
        if (abs(svmG - 1f) > config.immobilityAccelBandG) {
            stillSinceNanos = UNSET
            if (stationaryDetected) {
                stationaryDetected = false
                armStationaryDetect()
            }
        } else if (stillSinceNanos == UNSET) {
            stillSinceNanos = sample.timestampNanos
        }
    }

    fun noteTier(tier: SamplingTier) {
        if (tier == SamplingTier.ARMED) stillSinceNanos = UNSET
    }

    fun onTick(nowNanos: Long) {
        when (assess(nowNanos)) {
            DormancyAction.STAY -> Unit
            DormancyAction.ENTER_DORMANT -> enterDormant()
            DormancyAction.WAKE -> wake()
        }
    }

    fun assess(nowNanos: Long): DormancyAction {
        if (!settings.dormantTierEnabled) {
            return if (dormant) DormancyAction.WAKE else DormancyAction.STAY
        }
        if (dormant) return DormancyAction.STAY
        return if (isOnTheNightstand(nowNanos)) DormancyAction.ENTER_DORMANT else DormancyAction.STAY
    }

    private fun isOnTheNightstand(nowNanos: Long): Boolean =
        tiers != null &&
            !platform.isScreenOn &&
            (platform.isCharging || stationaryDetected) &&
            stillSinceNanos != UNSET &&
            nowNanos - stillSinceNanos >= STILLNESS_REQUIRED_NANOS

    private fun enterDormant() {
        if (!armMotionWakeUp()) return
        dormant = true
        tiers?.invoke(SamplingTier.DORMANT)
    }

    private fun wake() {
        disarmMotionWakeUp()
        dormant = false
        stillSinceNanos = UNSET
        stationaryDetected = false
        armStationaryDetect()
        tiers?.invoke(SamplingTier.VIGILANT)
    }

    private fun armMotionWakeUp(): Boolean {
        if (motionArmed) return true
        motionArmed = platform.armMotionWakeUp {
            post {
                motionArmed = false
                if (dormant) wake()
            }
        }
        return motionArmed
    }

    private fun disarmMotionWakeUp() {
        if (!motionArmed) return
        motionArmed = false
        platform.cancelMotionWakeUp()
    }

    private fun armStationaryDetect() {
        if (stationaryArmed || tiers == null) return
        stationaryArmed = platform.armStationaryDetect {
            post {
                stationaryArmed = false
                stationaryDetected = true
            }
        }
    }

    private companion object {
        const val UNSET = -1L

        const val STILLNESS_REQUIRED_NANOS = 600_000_000_000L

        const val GRAVITY = 9.80665f

        val DIRECT: (() -> Unit) -> Unit = { it() }
    }
}

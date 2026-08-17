package com.checkyoursenior.guardian.engine.detection

import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.FallDetectionEngine
import com.checkyoursenior.contract.FallDetectionEngineFactory
import com.checkyoursenior.contract.Scheduler
import com.checkyoursenior.contract.TimeSource

class GuardianEngineFactory : FallDetectionEngineFactory {
    override val id: String = "guardian-rules-v1"

    override fun create(config: EngineConfig, timeSource: TimeSource, scheduler: Scheduler): FallDetectionEngine =
        FallDetectionEngineImpl(config, timeSource, scheduler)
}

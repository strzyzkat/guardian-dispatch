package com.checkyoursenior.guardian

import com.checkyoursenior.guardian.service.BatteryDrainSource
import com.checkyoursenior.guardian.service.MonitorController
import com.checkyoursenior.guardian.service.MonitorStatus
import com.checkyoursenior.guardian.service.MonitorUiState
import kotlinx.coroutines.flow.MutableStateFlow

internal class RecordingMonitorController(
    initial: MonitorUiState = MonitorUiState(MonitorStatus.MONITORING),
) : MonitorController {
    override val state = MutableStateFlow(initial)

    val calls = mutableListOf<String>()

    override fun start() {
        calls += "start"
    }

    override fun stop() {
        calls += "stop"
    }

    override fun restart() {
        calls += "restart"
    }
}

internal class RecordingBatteryDrainSource(
    var drain: Double = Double.NaN,
) : BatteryDrainSource {
    override val batteryDrainPercentPerHour: Double get() = drain
}

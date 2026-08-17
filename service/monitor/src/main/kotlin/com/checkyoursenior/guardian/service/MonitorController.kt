package com.checkyoursenior.guardian.service

import kotlinx.coroutines.flow.StateFlow

interface MonitorController {
    val state: StateFlow<MonitorUiState>

    fun start()

    fun stop()

    fun restart()
}

interface MonitorControllerOwner {
    val monitorController: MonitorController
}

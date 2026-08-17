package com.checkyoursenior.guardian.feature.home

import androidx.compose.runtime.Immutable
import com.checkyoursenior.guardian.model.onboarding.SetupGap
import com.checkyoursenior.guardian.service.MonitorDetail
import com.checkyoursenior.guardian.service.MonitorStatus
import com.checkyoursenior.guardian.service.MonitorUiState

enum class HomeStatus {
    MONITORING,

    PAUSED,

    DEGRADED,

    PROBLEM,
}

@Immutable
sealed interface HomeReason {
    @JvmInline
    value class Platform(val detail: MonitorDetail) : HomeReason

    @JvmInline
    value class Setup(val gap: SetupGap) : HomeReason

    data object ContactsUnreadable : HomeReason
}

enum class ContactsKnowledge {
    SOME,

    NONE,

    UNREADABLE,
}

@Immutable
data class HomeState(
    val status: HomeStatus,
    val reason: HomeReason?,
    val gaps: List<SetupGap>,
    val lastSelfTestAtEpochMillis: Long?,
    val batteryDrainPercentPerHour: Double?,
) {
    companion object {
        fun from(
            monitor: MonitorUiState,
            gaps: List<SetupGap>,
            lastSelfTestAtEpochMillis: Long?,
            batteryDrainPercentPerHour: Double,
            contacts: ContactsKnowledge = ContactsKnowledge.SOME,
        ): HomeState {
            val gaps = if (contacts == ContactsKnowledge.SOME) gaps else listOf(SetupGap.NO_CONTACTS) + gaps
            val elevated = monitor.status == MonitorStatus.MONITORING && gaps.isNotEmpty()
            return HomeState(
                status = if (elevated) HomeStatus.DEGRADED else monitor.status.toHomeStatus(),
                reason = when {
                    elevated && contacts == ContactsKnowledge.UNREADABLE -> HomeReason.ContactsUnreadable
                    elevated -> HomeReason.Setup(gaps.first())
                    monitor.status == MonitorStatus.MONITORING -> null
                    else -> monitor.detail?.let(HomeReason::Platform)
                },
                gaps = gaps,
                lastSelfTestAtEpochMillis = lastSelfTestAtEpochMillis,
                batteryDrainPercentPerHour = batteryDrainPercentPerHour.takeIf { it.isFinite() && it > 0.0 },
            )
        }

        private fun MonitorStatus.toHomeStatus(): HomeStatus = when (this) {
            MonitorStatus.MONITORING -> HomeStatus.MONITORING
            MonitorStatus.PAUSED -> HomeStatus.PAUSED
            MonitorStatus.DEGRADED -> HomeStatus.DEGRADED
            MonitorStatus.PROBLEM -> HomeStatus.PROBLEM
        }
    }
}

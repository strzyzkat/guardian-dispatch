package com.checkyoursenior.guardian.feature.home

import com.checkyoursenior.guardian.model.onboarding.SetupGap
import com.checkyoursenior.guardian.service.MonitorDetail
import com.checkyoursenior.guardian.service.MonitorStatus
import com.checkyoursenior.guardian.service.MonitorUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeStateTest {
    @Test
    fun `a working phone with nothing skipped is green`() {
        val state = homeState(MonitorUiState(MonitorStatus.MONITORING))

        assertEquals(HomeStatus.MONITORING, state.status)
        assertNull("§3's green row has no reason; its sub-line is the check time", state.reason)
    }

    @Test
    fun `a skipped permission takes a working phone to amber`() {
        val state = homeState(MonitorUiState(MonitorStatus.MONITORING), gaps = listOf(SetupGap.NO_LOCATION_IN_ALERT))

        assertEquals(HomeStatus.DEGRADED, state.status)
        assertEquals(HomeReason.Setup(SetupGap.NO_LOCATION_IN_ALERT), state.reason)
    }

    @Test
    fun `a service that was restarted is green with nothing to report`() {
        val state = homeState(MonitorUiState(MonitorStatus.MONITORING, MonitorDetail.SERVICE_RESTARTED))

        assertEquals(HomeStatus.MONITORING, state.status)
        assertNull(state.reason)
    }

    @Test
    fun `a paused phone stays grey however much was skipped`() {
        val state = homeState(
            MonitorUiState(MonitorStatus.PAUSED, MonitorDetail.PAUSED_BY_USER),
            gaps = listOf(SetupGap.MAY_BE_KILLED, SetupGap.NO_VITALS_IN_ALERT),
        )

        assertEquals(HomeStatus.PAUSED, state.status)
        assertEquals(HomeReason.Platform(MonitorDetail.PAUSED_BY_USER), state.reason)
    }

    @Test
    fun `a broken phone stays red, and says what is broken`() {
        val state = homeState(
            MonitorUiState(MonitorStatus.PROBLEM, MonitorDetail.NO_ACCELEROMETER),
            gaps = listOf(SetupGap.SMS_NEEDS_A_TAP),
        )

        assertEquals(HomeStatus.PROBLEM, state.status)
        assertEquals(HomeReason.Platform(MonitorDetail.NO_ACCELEROMETER), state.reason)
    }

    @Test
    fun `a degraded phone reports its own fault, and still carries the gaps`() {
        val state = homeState(
            MonitorUiState(MonitorStatus.DEGRADED, MonitorDetail.NO_BAROMETER),
            gaps = listOf(SetupGap.NO_GAIT_CONTEXT),
        )

        assertEquals(HomeStatus.DEGRADED, state.status)
        assertEquals(HomeReason.Platform(MonitorDetail.NO_BAROMETER), state.reason)
        assertEquals(listOf(SetupGap.NO_GAIT_CONTEXT), state.gaps)
    }

    @Test
    fun `every gap is carried, not just the one that is shown`() {
        val gaps = listOf(SetupGap.NO_GAIT_CONTEXT, SetupGap.MAY_BE_KILLED, SetupGap.SMS_NEEDS_A_TAP)

        val state = homeState(MonitorUiState(MonitorStatus.MONITORING), gaps = gaps)

        assertEquals(gaps, state.gaps)
        assertEquals("§3 has one sub-line, and it is the first", HomeReason.Setup(gaps.first()), state.reason)
    }

    @Test
    fun `an unmeasured battery drain is absent rather than NaN`() {
        val state = homeState(MonitorUiState(MonitorStatus.MONITORING), batteryDrainPercentPerHour = Double.NaN)

        assertNull(state.batteryDrainPercentPerHour)
    }

    @Test
    fun `a measured battery drain is what Home shows`() {
        val state = homeState(MonitorUiState(MonitorStatus.MONITORING), batteryDrainPercentPerHour = 1.4)

        assertEquals(1.4, state.batteryDrainPercentPerHour!!, 0.0001)
    }

    @Test
    fun `a phone that was charging has no drain figure to show`() {
        val state = homeState(MonitorUiState(MonitorStatus.MONITORING), batteryDrainPercentPerHour = -3.0)

        assertNull(state.batteryDrainPercentPerHour)
    }

    @Test
    fun `a phone whose self-test has never run says so rather than showing an epoch`() {
        assertNull(homeState(MonitorUiState(MonitorStatus.MONITORING)).lastSelfTestAtEpochMillis)
    }

    @Test
    fun `the last self-check travels to the screen`() {
        val state = homeState(MonitorUiState(MonitorStatus.MONITORING), lastSelfTestAtEpochMillis = WHEN_TESTED)

        assertEquals(WHEN_TESTED, state.lastSelfTestAtEpochMillis)
    }

    private fun homeState(
        monitor: MonitorUiState,
        gaps: List<SetupGap> = emptyList(),
        lastSelfTestAtEpochMillis: Long? = null,
        batteryDrainPercentPerHour: Double = Double.NaN,
    ) = HomeState.from(monitor, gaps, lastSelfTestAtEpochMillis, batteryDrainPercentPerHour)

    private companion object {
        const val WHEN_TESTED = 1_753_705_920_000L
    }

    @Test
    fun `a monitoring phone with no contacts is amber, not green`() {
        val state = HomeState.from(
            monitor = MonitorUiState(MonitorStatus.MONITORING),
            gaps = emptyList(),
            lastSelfTestAtEpochMillis = null,
            batteryDrainPercentPerHour = 1.2,
            contacts = ContactsKnowledge.NONE,
        )

        assertEquals(HomeStatus.DEGRADED, state.status)
        assertEquals(HomeReason.Setup(SetupGap.NO_CONTACTS), state.reason)
    }

    @Test
    fun `having nobody to tell is the reason shown, ahead of any permission gap`() {
        val state = HomeState.from(
            monitor = MonitorUiState(MonitorStatus.MONITORING),
            gaps = listOf(SetupGap.NO_LOCATION_WHEN_CLOSED, SetupGap.MAY_BE_KILLED),
            lastSelfTestAtEpochMillis = null,
            batteryDrainPercentPerHour = 1.2,
            contacts = ContactsKnowledge.NONE,
        )

        assertEquals(HomeReason.Setup(SetupGap.NO_CONTACTS), state.reason)
    }

    @Test
    fun `a phone with contacts is unaffected`() {
        val state = HomeState.from(
            monitor = MonitorUiState(MonitorStatus.MONITORING),
            gaps = emptyList(),
            lastSelfTestAtEpochMillis = null,
            batteryDrainPercentPerHour = 1.2,
            contacts = ContactsKnowledge.SOME,
        )

        assertEquals(HomeStatus.MONITORING, state.status)
        assertEquals(null, state.reason)
    }

    @Test
    fun `an empty contact list does not override a paused phone`() {
        val state = HomeState.from(
            monitor = MonitorUiState(MonitorStatus.PAUSED, MonitorDetail.PAUSED_BY_USER),
            gaps = emptyList(),
            lastSelfTestAtEpochMillis = null,
            batteryDrainPercentPerHour = 1.2,
            contacts = ContactsKnowledge.NONE,
        )

        assertEquals(HomeStatus.PAUSED, state.status)
    }

    @Test
    fun `R26 a table that will not open is not reported as a list somebody emptied`() {
        val state = HomeState.from(
            monitor = MonitorUiState(MonitorStatus.MONITORING),
            gaps = emptyList(),
            lastSelfTestAtEpochMillis = null,
            batteryDrainPercentPerHour = 1.2,
            contacts = ContactsKnowledge.UNREADABLE,
        )

        assertEquals(HomeStatus.DEGRADED, state.status)
        assertEquals(HomeReason.ContactsUnreadable, state.reason)
    }

    @Test
    fun `R26 an unreadable table still offers the way back to the contacts screen`() {
        val state = HomeState.from(
            monitor = MonitorUiState(MonitorStatus.MONITORING),
            gaps = emptyList(),
            lastSelfTestAtEpochMillis = null,
            batteryDrainPercentPerHour = 1.2,
            contacts = ContactsKnowledge.UNREADABLE,
        )

        assertEquals(listOf(SetupGap.NO_CONTACTS), state.gaps)
    }

    @Test
    fun `R26 an unreadable table is the reason shown, ahead of any permission gap`() {
        val state = HomeState.from(
            monitor = MonitorUiState(MonitorStatus.MONITORING),
            gaps = listOf(SetupGap.NO_LOCATION_WHEN_CLOSED, SetupGap.MAY_BE_KILLED),
            lastSelfTestAtEpochMillis = null,
            batteryDrainPercentPerHour = 1.2,
            contacts = ContactsKnowledge.UNREADABLE,
        )

        assertEquals(HomeReason.ContactsUnreadable, state.reason)
    }

    @Test
    fun `R26 an unreadable table does not override a paused phone`() {
        val state = HomeState.from(
            monitor = MonitorUiState(MonitorStatus.PAUSED, MonitorDetail.PAUSED_BY_USER),
            gaps = emptyList(),
            lastSelfTestAtEpochMillis = null,
            batteryDrainPercentPerHour = 1.2,
            contacts = ContactsKnowledge.UNREADABLE,
        )

        assertEquals(HomeStatus.PAUSED, state.status)
        assertEquals(HomeReason.Platform(MonitorDetail.PAUSED_BY_USER), state.reason)
    }
}

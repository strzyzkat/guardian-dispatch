package com.checkyoursenior.guardian.feature.countdown

import org.junit.Assert.assertEquals
import org.junit.Test

class AnnouncedSecondsTest {
    @Test
    fun it_changes_exactly_at_the_multiples_of_five() {
        val announcements = (60 downTo 1).map(::announcedSeconds)
        val changes = announcements.zipWithNext().count { (a, b) -> a != b }

        assertEquals(11, changes)
    }

    @Test
    fun every_announcement_is_true_at_the_instant_it_is_made() {
        (60 downTo 1)
            .filter { it % Spec.ANNOUNCE_EVERY_SECONDS == 0 }
            .forEach { assertEquals(it, announcedSeconds(it)) }
    }

    @Test
    fun between_announcements_it_holds_the_last_thing_that_was_said() {
        assertEquals(30, announcedSeconds(29))
        assertEquals(30, announcedSeconds(26))
        assertEquals(25, announcedSeconds(25))
        assertEquals(25, announcedSeconds(21))
        assertEquals(20, announcedSeconds(20))
    }

    @Test
    fun the_last_four_seconds_do_not_earn_a_sixth_announcement() {
        listOf(4, 3, 2, 1).forEach { assertEquals(5, announcedSeconds(it)) }
    }

    @Test
    fun zero_and_below_announce_nothing_rather_than_rounding_up_to_five() {
        assertEquals(0, announcedSeconds(0))
        assertEquals(0, announcedSeconds(-1))
    }
}

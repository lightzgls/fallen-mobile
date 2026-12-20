package com.fallen.platform.reminders

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderTimeTest {
    private fun at(hour: Int, minute: Int, second: Int = 0, day: Int = 20) =
        ZonedDateTime.of(2026, 12, day, hour, minute, second, 0, ZoneId.of("Asia/Ho_Chi_Minh"))

    private fun millis(time: ZonedDateTime) = time.toInstant().toEpochMilli()

    @Test
    fun `opening the app seconds after the time still shows the reminder`() {
        assertTrue(reminderIsDue(millis(at(12, 41)), millis(at(12, 41, 4)), fired = false))
    }

    @Test
    fun `a reminder that is not due or not set is not shown`() {
        assertFalse(reminderIsDue(millis(at(12, 41)), millis(at(12, 40, 59)), fired = false))
        assertFalse(reminderIsDue(null, millis(at(12, 41)), fired = true))
    }

    @Test
    fun `only the alarm itself may show a reminder hours late`() {
        val due = millis(at(19, 0))
        assertFalse(reminderIsDue(due, millis(at(22, 0)), fired = false))
        assertTrue(reminderIsDue(due, millis(at(22, 0)), fired = true))
    }

    @Test
    fun `the next reminder is today before the time and tomorrow from then on`() {
        assertEquals(at(12, 41), nextReminder(at(12, 40, 11), 12 * 60 + 41))
        assertEquals(at(12, 41, day = 21), nextReminder(at(12, 41), 12 * 60 + 41))
        assertEquals(at(12, 41, day = 21), nextReminder(at(12, 41, 4), 12 * 60 + 41))
    }
}

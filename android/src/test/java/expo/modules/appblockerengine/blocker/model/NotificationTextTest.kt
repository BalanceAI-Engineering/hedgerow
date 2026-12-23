package expo.modules.appblockerengine.blocker.model

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationTextTest {
    private val config = OverlayConfig(
        notificationText = "Locked until check-in",
        notificationTextUnlocked = "Unlocked until tomorrow",
        notificationTextUnlockedFocus = "Unlocked now. Focus hours still apply."
    )
    private val locked = BlockerState(isBlocking = true)
    private val midnight = time(day = 2, hour = 0)

    @Test
    fun lockedBeforeCheckIn() {
        assertEquals("Locked until check-in", textAt(locked, time(hour = 8)))
    }

    @Test
    fun notificationUsesUnlockedTextWhileABlockingScheduleIsInactive() {
        val start = time(hour = 10)
        val pending = BlockerState(scheduledAtMillis = start)
        val activated = pending.copy(scheduleActivated = true)

        assertEquals("Unlocked until tomorrow", textAt(pending, start - 1))
        assertEquals("Unlocked until tomorrow", textAt(activated, start - 1))
        assertEquals("Locked until check-in", textAt(activated, start))
        assertEquals("Locked until check-in", textAt(pending.copy(isBlocking = true), start - 1))
    }

    @Test
    fun checkInUnlocksUntilMidnight() {
        val checkedIn = locked.copy(pausedUntilMillis = midnight)

        assertEquals("Unlocked until tomorrow", textAt(checkedIn, midnight - 1))
        assertEquals("Locked until check-in", textAt(checkedIn, midnight))
    }

    @Test
    fun pausingForTodayUnlocksEvenDuringFocusHours() {
        val paused = withFocusHours().copy(windowsPausedUntilMillis = midnight)

        assertEquals("Unlocked until tomorrow", textAt(paused, time(hour = 12)))
        assertEquals("Locked until check-in", textAt(paused, midnight))
    }

    @Test
    fun checkInKeepsFocusHours() {
        val checkedIn = withFocusHours()

        assertEquals("Unlocked now. Focus hours still apply.", textAt(checkedIn, time(hour = 8)))
        assertEquals("Locked until check-in", textAt(checkedIn, time(hour = 9)))
        assertEquals("Unlocked until tomorrow", textAt(checkedIn, time(hour = 17)))
    }

    @Test
    fun shortFocusPauseStillAllowsTheWindowToResume() {
        val paused = withFocusHours().copy(windowsPausedUntilMillis = time(hour = 13))

        assertEquals("Unlocked now. Focus hours still apply.", textAt(paused, time(hour = 12)))
        assertEquals("Locked until check-in", textAt(paused, time(hour = 13)))
    }

    @Test
    fun lateFocusHoursStillApplyOnTheSpringClockChange() {
        val previousZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        try {
            val now = time(day = 8, hour = 1, month = Calendar.MARCH)
            val checkedIn = locked.copy(
                pausedUntilMillis = time(day = 9, hour = 0, month = Calendar.MARCH),
                windows = listOf(BlockWindow(startMinute = 23 * 60 + 30, endMinute = 24 * 60))
            )

            assertEquals("Unlocked now. Focus hours still apply.", textAt(checkedIn, now))
        } finally {
            TimeZone.setDefault(previousZone)
        }
    }

    @Test
    fun configSavedBeforeUnlockedCopyWasAddedFallsBackToItsExistingText() {
        val oldConfig = OverlayConfig(notificationText = "Blocking is enabled")
        val now = midnight - 1
        val checkedIn = locked.copy(pausedUntilMillis = midnight)

        assertEquals("Blocking is enabled", oldConfig.notificationTextAt(checkedIn, now, checkedIn.isBlockingAt(now)))
    }

    private fun withFocusHours() = locked.copy(
        pausedUntilMillis = midnight,
        windows = listOf(BlockWindow(startMinute = 9 * 60, endMinute = 17 * 60))
    )

    private fun textAt(state: BlockerState, now: Long) =
        config.notificationTextAt(state, now, state.isBlockingAt(now))

    private fun time(day: Int = 1, hour: Int, month: Int = Calendar.DECEMBER): Long =
        Calendar.getInstance().apply {
            clear()
            set(2026, month, day, hour, 0)
        }.timeInMillis
}

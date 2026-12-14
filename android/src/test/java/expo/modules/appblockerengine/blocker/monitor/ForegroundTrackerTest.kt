package expo.modules.appblockerengine.blocker.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ForegroundTrackerTest {
    private val clock = "com.google.android.deskclock"
    private val launcher = "com.google.android.apps.nexuslauncher"
    private val tracker = ForegroundTracker()

    @Test
    fun knowsNothingBeforeTheFirstResume() {
        assertNull(tracker.foregroundPackage)
    }

    // BAL-2827: recents resumes the launcher over an app that never pauses.
    @Test
    fun returnsToTheAppBehindRecents() {
        tracker.onResumed(clock, "DeskClock")
        tracker.onResumed(launcher, "RecentsActivity")
        assertEquals(launcher, tracker.foregroundPackage)

        tracker.onPaused(launcher, "RecentsActivity")

        assertEquals(clock, tracker.foregroundPackage)
    }

    @Test
    fun followsAnOrdinarySwitchInEitherEventOrder() {
        tracker.onResumed(clock, "DeskClock")
        tracker.onPaused(clock, "DeskClock")
        tracker.onResumed(launcher, "Home")
        assertEquals(launcher, tracker.foregroundPackage)

        tracker.onResumed(clock, "DeskClock")
        tracker.onPaused(launcher, "Home")
        assertEquals(clock, tracker.foregroundPackage)
    }

    @Test
    fun keepsTheLastAppWhenEverythingPauses() {
        tracker.onResumed(clock, "DeskClock")
        tracker.onPaused(clock, "DeskClock")

        assertEquals(clock, tracker.foregroundPackage)
    }

    // The screen turns off on the app that came back from recents.
    @Test
    fun keepsTheAppBehindRecentsWhenItPausesLast() {
        tracker.onResumed(clock, "DeskClock")
        tracker.onResumed(launcher, "RecentsActivity")
        tracker.onPaused(launcher, "RecentsActivity")
        tracker.onPaused(clock, "DeskClock")

        assertEquals(clock, tracker.foregroundPackage)

        tracker.onResumed(launcher, "RecentsActivity")
        tracker.onPaused(launcher, "RecentsActivity")
        tracker.onPaused(clock, "DeskClock")

        assertEquals(clock, tracker.foregroundPackage)
    }

    @Test
    fun aLateStopDoesNotChangeWhatWasInFront() {
        tracker.onResumed(launcher, "Home")
        tracker.onResumed(clock, "DeskClock")
        tracker.onPaused(launcher, "Home")
        tracker.onPaused(clock, "DeskClock")
        tracker.onStopped(launcher, "Home")

        assertEquals(clock, tracker.foregroundPackage)
    }

    @Test
    fun aLateStopLeavesANewerActivityOfTheSameClass() {
        tracker.onResumed(launcher, "Home")
        tracker.onPaused(launcher, "Home")
        tracker.onResumed(clock, "DeskClock")
        tracker.onPaused(clock, "DeskClock")
        tracker.onResumed(launcher, "Home")
        tracker.onResumed(clock, "DeskClock")
        tracker.onStopped(clock, "DeskClock")

        assertEquals(clock, tracker.foregroundPackage)
    }

    @Test
    fun aStopWithoutItsPauseStandsInForIt() {
        tracker.onResumed(launcher, "Home")
        tracker.onResumed(clock, "DeskClock")
        tracker.onStopped(clock, "DeskClock")

        assertEquals(launcher, tracker.foregroundPackage)
    }

    @Test
    fun knowsNothingAfterAShutdownUntilTheNextResume() {
        tracker.onResumed(clock, "DeskClock")
        tracker.onPaused(clock, "DeskClock")
        tracker.onShutdown()

        assertNull(tracker.foregroundPackage)
    }

    @Test
    fun endsInTheSamePlaceWhenRecentEventsReplay() {
        tracker.onResumed(clock, "DeskClock")
        tracker.onResumed(launcher, "RecentsActivity")
        tracker.onPaused(launcher, "RecentsActivity")

        tracker.onResumed(launcher, "RecentsActivity")
        tracker.onPaused(launcher, "RecentsActivity")

        assertEquals(clock, tracker.foregroundPackage)
    }

    @Test
    fun forgetsWhatWasResumedBeforeAShutdown() {
        tracker.onResumed(clock, "DeskClock")
        tracker.onResumed(launcher, "Home")
        tracker.onShutdown()
        tracker.onResumed(launcher, "Home")
        tracker.onPaused(launcher, "Home")

        assertEquals(launcher, tracker.foregroundPackage)
    }
}

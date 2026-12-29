package expo.modules.appblockerengine.blocker.monitor

import expo.modules.appblockerengine.blocker.model.ScreenSession
import org.junit.Assert.assertEquals
import org.junit.Test

class AppSessionCounterTest {
    private val clock = "com.google.android.deskclock"
    private val maps = "com.google.android.apps.maps"
    private val launcher = "com.google.android.apps.nexuslauncher"
    private val counter = AppSessionCounter(setOf(clock, maps))

    private fun sessions(vararg spans: Pair<Long, Long>) = spans.map { ScreenSession(it.first, it.second) }

    @Test
    fun countsFromResumeToPause() {
        counter.onResumed(clock, "DeskClock", 100)
        counter.onPaused(clock, "DeskClock", 400)
        counter.onResumed(launcher, "Home", 410)

        assertEquals(sessions(100L to 400L), counter.finish(1000))
    }

    @Test
    fun leavesOutAppsThatWereNotAskedFor() {
        counter.onResumed(launcher, "Home", 100)
        counter.onPaused(launcher, "Home", 400)

        assertEquals(sessions(), counter.finish(1000))
    }

    // Recents resumes the launcher over an app that never pauses, and going
    // back logs only the launcher's pause.
    @Test
    fun keepsCountingAfterATripThroughRecents() {
        counter.onResumed(clock, "DeskClock", 100)
        counter.onResumed(launcher, "RecentsActivity", 200)
        counter.onPaused(launcher, "RecentsActivity", 210)
        counter.onPaused(clock, "DeskClock", 600)

        assertEquals(sessions(100L to 200L, 210L to 600L), counter.finish(1000))
    }

    @Test
    fun switchesBetweenTwoChosenApps() {
        counter.onResumed(clock, "DeskClock", 100)
        counter.onResumed(maps, "Maps", 300)
        counter.onPaused(clock, "DeskClock", 310)
        counter.onPaused(maps, "Maps", 500)

        assertEquals(sessions(100L to 300L, 300L to 500L), counter.finish(1000))
    }

    @Test
    fun staysOpenWhileAnotherActivityOfTheAppIsInFront() {
        counter.onResumed(clock, "DeskClock", 100)
        counter.onResumed(clock, "Settings", 200)
        counter.onPaused(clock, "DeskClock", 210)
        counter.onPaused(clock, "Settings", 500)

        assertEquals(sessions(100L to 500L), counter.finish(1000))
    }

    @Test
    fun endsWhenTheScreenGoesOffAndWaitsForTheNextResume() {
        counter.onResumed(clock, "DeskClock", 100)
        counter.onScreenOff(300)
        counter.onPaused(clock, "DeskClock", 320)
        counter.onScreenOn()
        counter.onResumed(clock, "DeskClock", 700)
        counter.onPaused(clock, "DeskClock", 800)

        assertEquals(sessions(100L to 300L, 700L to 800L), counter.finish(1000))
    }

    @Test
    fun aMissedPauseDoesNotCountTimeWithTheScreenOff() {
        counter.onResumed(clock, "DeskClock", 100)
        counter.onScreenOff(300)
        counter.onStopped(launcher, "Home", 400)

        assertEquals(sessions(100L to 300L), counter.finish(1000))
    }

    @Test
    fun afterAMissedPauseCountingWaitsForTheNextEventOnceTheScreenIsOn() {
        counter.onResumed(clock, "DeskClock", 100)
        counter.onScreenOff(300)
        counter.onScreenOn()
        counter.onStopped(launcher, "Home", 700)

        assertEquals(sessions(100L to 300L, 700L to 1000L), counter.finish(1000))
    }

    @Test
    fun endsAtAShutdownNotAtTheNextBoot() {
        counter.onResumed(clock, "DeskClock", 100)
        counter.onShutdown(200)
        counter.onResumed(launcher, "Home", 900)
        counter.onPaused(launcher, "Home", 950)

        assertEquals(sessions(100L to 200L), counter.finish(1000))
    }

    @Test
    fun closesASessionStillOpenAtTheEnd() {
        counter.onResumed(clock, "DeskClock", 100)

        assertEquals(sessions(100L to 1000L), counter.finish(1000))
    }
}

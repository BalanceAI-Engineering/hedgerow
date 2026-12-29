package expo.modules.appblockerengine.blocker.monitor

import expo.modules.appblockerengine.blocker.model.ScreenSession

// Periods one of the given apps was in front, from a run of usage events in
// time order. Another app in front or the screen going off ends a session, so
// time in recents or behind the lock screen isn't counted.
class AppSessionCounter(private val packageNames: Set<String>) {
    private val tracker = ForegroundTracker()
    private val sessions = mutableListOf<ScreenSession>()
    private var openPackage: String? = null
    private var openSince = 0L
    private var isScreenOff = false

    fun onResumed(packageName: String, className: String?, at: Long) {
        // Nothing resumes with the screen off, so its coming on was missed.
        isScreenOff = false
        tracker.onResumed(packageName, className)
        settle(at)
    }

    fun onPaused(packageName: String, className: String?, at: Long) {
        tracker.onPaused(packageName, className)
        settle(at)
    }

    fun onStopped(packageName: String, className: String?, at: Long) {
        tracker.onStopped(packageName, className)
        settle(at)
    }

    // The app in front may only pause later, or not at all.
    fun onScreenOff(at: Long) {
        isScreenOff = true
        close(at)
    }

    fun onScreenOn() {
        isScreenOff = false
    }

    // Without this a session open at power-off would run until the next boot.
    fun onShutdown(at: Long) {
        tracker.onShutdown()
        close(at)
    }

    fun finish(at: Long): List<ScreenSession> {
        close(at)
        return sessions
    }

    private fun settle(at: Long) {
        if (isScreenOff) return
        val inFront = tracker.resumedPackage?.takeIf { it in packageNames }
        if (inFront == openPackage) return

        close(at)
        if (inFront != null) {
            openPackage = inFront
            openSince = at
        }
    }

    private fun close(at: Long) {
        if (openPackage != null && at > openSince) {
            sessions += ScreenSession(openSince, at)
        }
        openPackage = null
    }
}

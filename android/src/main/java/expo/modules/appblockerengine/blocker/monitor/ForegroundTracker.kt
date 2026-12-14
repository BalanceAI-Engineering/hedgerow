package expo.modules.appblockerengine.blocker.monitor

// Which app is in front, from activity resume and pause events. The last
// resume alone is not enough: opening recents resumes the launcher over an app
// that never pauses, and going back to that app logs only the launcher's pause.
class ForegroundTracker {
    // Activities resumed and not paused since, oldest first.
    private val resumed = LinkedHashSet<Pair<String, String?>>()
    // The last app to pause with nothing left resumed, as when the screen
    // turns off. Set from the pause itself, whether or not its resume was
    // seen, so replayed events end in the same place.
    private var lastInFront: String? = null

    fun onResumed(packageName: String, className: String?) {
        val activity = packageName to className
        resumed.remove(activity)
        resumed.add(activity)
    }

    fun onPaused(packageName: String, className: String?) {
        resumed.remove(packageName to className)
        if (resumed.isEmpty()) {
            lastInFront = packageName
        }
    }

    // A stop trails the pause, sometimes after another app's; it says nothing
    // new about what was in front.
    fun onStopped(packageName: String, className: String?) {
        resumed.remove(packageName to className)
    }

    // A shutdown logs no pauses, so nothing from before it still holds.
    fun onShutdown() {
        resumed.clear()
        lastInFront = null
    }

    val foregroundPackage: String?
        get() = resumed.lastOrNull()?.first ?: lastInFront
}

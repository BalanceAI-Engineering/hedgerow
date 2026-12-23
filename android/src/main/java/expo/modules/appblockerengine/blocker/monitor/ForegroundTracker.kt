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
    // Paused activities whose stop is still to come. Events carry no instance
    // id, so this is what tells a late stop from one for a missed pause.
    private val awaitingStop = HashSet<Pair<String, String?>>()

    fun onResumed(packageName: String, className: String?) {
        val activity = packageName to className
        resumed.remove(activity)
        resumed.add(activity)
    }

    fun onPaused(packageName: String, className: String?) {
        val activity = packageName to className
        resumed.remove(activity)
        awaitingStop.add(activity)
        if (resumed.isEmpty()) {
            lastInFront = packageName
        }
    }

    // A stop trails its pause, sometimes after a newer activity of the same
    // class has resumed, and then it must not take that one down. Without a
    // pause before it, the pause was missed.
    fun onStopped(packageName: String, className: String?) {
        val activity = packageName to className
        if (!awaitingStop.remove(activity)) {
            resumed.remove(activity)
        }
    }

    // A shutdown logs no pauses, so nothing from before it still holds.
    fun onShutdown() {
        resumed.clear()
        awaitingStop.clear()
        lastInFront = null
    }

    val foregroundPackage: String?
        get() = resumedPackage ?: lastInFront

    // Null once everything has paused, where foregroundPackage keeps the last.
    val resumedPackage: String?
        get() = resumed.lastOrNull()?.first
}

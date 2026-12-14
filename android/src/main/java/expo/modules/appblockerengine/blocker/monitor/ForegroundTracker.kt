package expo.modules.appblockerengine.blocker.monitor

// Which app is in front, from activity resume and pause events. The last
// resume alone is not enough: opening recents resumes the launcher over an app
// that never pauses, and going back to that app logs only the launcher's pause.
class ForegroundTracker {
    // Activities resumed and not paused since, oldest first.
    private val resumed = LinkedHashSet<Pair<String, String?>>()
    private var lastResumedPackage: String? = null

    fun onResumed(packageName: String, className: String?) {
        val activity = packageName to className
        resumed.remove(activity)
        resumed.add(activity)
        lastResumedPackage = packageName
    }

    fun onPaused(packageName: String, className: String?) {
        resumed.remove(packageName to className)
    }

    // A shutdown logs no pauses, so what was resumed before it no longer is.
    fun onShutdown() {
        resumed.clear()
    }

    // With everything paused, as with the screen off, the last app in front
    // still counts.
    val foregroundPackage: String?
        get() = resumed.lastOrNull()?.first ?: lastResumedPackage
}

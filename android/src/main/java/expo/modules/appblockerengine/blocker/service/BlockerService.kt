package expo.modules.appblockerengine.blocker.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import expo.modules.appblockerengine.blocker.controller.OverlayController
import expo.modules.appblockerengine.blocker.monitor.AppMonitor
import expo.modules.appblockerengine.blocker.model.AppInfo
import expo.modules.appblockerengine.blocker.storage.PreferencesManager

class BlockerService : Service() {
    
    private lateinit var appMonitor: AppMonitor
    private lateinit var overlayController: OverlayController
    private lateinit var preferencesManager: PreferencesManager
    
    private val handler = Handler(Looper.getMainLooper())
    private var isMonitoring = false
    
    private var lastBlockedPackage: String? = null
    private var lastConfigHash: Int = 0
    private var lastNotificationCopy: Pair<String, String>? = null
    
    private val monitorRunnable = object : Runnable {
        override fun run() {
            if (isMonitoring) {
                handler.postDelayed(this, checkAndBlock())
            }
        }
    }
    
    companion object {
        const val CHANNEL_ID = "app_blocker_channel"
        const val NOTIFICATION_ID = 1001
        const val POLLING_INTERVAL = 1000L
        // While paused nothing is blocked, so poll only often enough to resume on time.
        const val PAUSED_POLLING_INTERVAL = 30_000L
        
        const val ACTION_START = "expo.modules.appblockerengine.action.START"
        const val ACTION_STOP = "expo.modules.appblockerengine.action.STOP"
        
        fun startService(context: Context) {
            val intent = Intent(context, BlockerService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
        
        fun stopService(context: Context) {
            val intent = Intent(context, BlockerService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
    
    override fun onCreate() {
        super.onCreate()
        
        appMonitor = AppMonitor(this)
        overlayController = OverlayController(this)
        preferencesManager = PreferencesManager.getInstance(this)
        
        // Update overlay config from preferences
        val config = preferencesManager.loadOverlayConfig()
        overlayController.updateConfig(config)
        
        createNotificationChannel()
    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopMonitoring()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                // Re-read on every start, so copy set by the app after the
                // service was created reaches the channel and the notification.
                createNotificationChannel()
                val config = preferencesManager.loadOverlayConfig()
                val state = preferencesManager.loadState()
                val now = System.currentTimeMillis()
                val text = config.notificationTextAt(state, now, state.isHeldOpenAt(now))
                startForeground(NOTIFICATION_ID, createNotification(config.notificationTitle, text))
                lastNotificationCopy = config.notificationTitle to text
                startMonitoring()
            }
        }
        
        return START_STICKY
    }
    
    override fun onBind(intent: Intent?): IBinder? = null
    
    override fun onDestroy() {
        super.onDestroy()
        stopMonitoring()
        overlayController.hideOverlay()
    }
    
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                preferencesManager.loadOverlayConfig().notificationChannelName,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows when app blocking is active"
                setShowBadge(false)
            }
            
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }
    
    private fun createNotification(title: String, text: String): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            packageManager.getLaunchIntentForPackage(packageName),
            PendingIntent.FLAG_IMMUTABLE
        )
        
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOnlyAlertOnce(true)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
    
    // A start while running re-checks now, so a resume or new list does not wait
    // out the paused polling interval.
    private fun startMonitoring() {
        isMonitoring = true
        handler.removeCallbacks(monitorRunnable)
        handler.post(monitorRunnable)
    }
    
    private fun stopMonitoring() {
        isMonitoring = false
        handler.removeCallbacks(monitorRunnable)
    }
    
    // Returns the delay until the next check.
    private fun checkAndBlock(): Long {
        val state = preferencesManager.loadState()
        val now = System.currentTimeMillis()
        
        val heldOpen = state.isHeldOpenAt(now)
        val latestConfig = preferencesManager.loadOverlayConfig()
        val text = latestConfig.notificationTextAt(state, now, heldOpen)
        val title = latestConfig.notificationTitle
        val lastCopy = lastNotificationCopy
        if (lastCopy == null || lastCopy.first != title || lastCopy.second != text) {
            getSystemService(NotificationManager::class.java)
                .notify(NOTIFICATION_ID, createNotification(title, text))
            lastNotificationCopy = title to text
        }

        if (heldOpen) {
            if (overlayController.isOverlayShowing()) {
                overlayController.hideOverlay()
                lastBlockedPackage = null
            }
            val untilWindow = state.millisUntilNextWindowStart(now) ?: PAUSED_POLLING_INTERVAL
            // A paused window blocks again when that pause ends.
            val untilWindowPauseEnds = state.windowsPausedUntilMillis
                ?.let { it - now }?.takeIf { it > 0 } ?: PAUSED_POLLING_INTERVAL
            return minOf(
                PAUSED_POLLING_INTERVAL,
                state.pausedUntilMillis!! - now,
                untilWindow,
                untilWindowPauseEnds
            ).coerceAtLeast(POLLING_INTERVAL)
        }
        
        if (!state.isBlocking && !state.scheduleActivated) {
            if (overlayController.isOverlayShowing()) {
                overlayController.hideOverlay()
                lastBlockedPackage = null
            }
            return POLLING_INTERVAL
        }
        
        if (state.scheduleActivated) {
            val scheduledAt = state.scheduledAtMillis
            val active = scheduledAt != null && System.currentTimeMillis() >= scheduledAt
            
            if (!active) {
                if (overlayController.isOverlayShowing()) {
                    overlayController.hideOverlay()
                    lastBlockedPackage = null
                }
                return POLLING_INTERVAL
            }
        }
        
        val currentApp = appMonitor.getCurrentForegroundApp() ?: run {
            if (overlayController.isOverlayShowing()) {
                overlayController.hideOverlay()
                lastBlockedPackage = null
            }
            return POLLING_INTERVAL
        }
        
        val shouldBlock = appMonitor.shouldBlockPackage(
            currentApp,
            state.blockedApps,
            state.blockAll,
            state.excludeApps
        )
        
        if (shouldBlock) {
            val configHash = latestConfig.hashCode()
            
            if (lastBlockedPackage == currentApp && 
                overlayController.isOverlayShowing() && 
                configHash == lastConfigHash) {
                return POLLING_INTERVAL
            }
            
            lastBlockedPackage = currentApp
            lastConfigHash = configHash
            
            overlayController.updateConfig(latestConfig)
            
            val appName = appMonitor.getAppName(currentApp)
            val usageTime = appMonitor.getUsageTimeForPackage(currentApp)
            
            val appInfo = AppInfo(
                packageName = currentApp,
                appName = appName,
                iconBase64 = appMonitor.getAppIconBase64(currentApp),
                usageTime = usageTime
            )
            
            overlayController.showOverlayWithInfo(appInfo)
        } else {
            if (overlayController.isOverlayShowing()) {
                overlayController.hideOverlay()
                lastBlockedPackage = null
            }
        }
        
        return POLLING_INTERVAL
    }
    
    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        
        val state = preferencesManager.loadState()
        if (state.isBlocking || state.scheduledAtMillis != null) {
            val restartIntent = Intent(this, BlockerService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(restartIntent)
            } else {
                startService(restartIntent)
            }
        }
    }
}

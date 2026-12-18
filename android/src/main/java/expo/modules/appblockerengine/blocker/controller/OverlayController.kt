package expo.modules.appblockerengine.blocker.controller

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import expo.modules.appblockerengine.blocker.model.AppInfo
import expo.modules.appblockerengine.blocker.model.OverlayConfig
import expo.modules.appblockerengine.blocker.model.toColorInt

class OverlayController(private val context: Context) {
    
    private var overlayView: FrameLayout? = null
    private val handler = Handler(Looper.getMainLooper())
    private val windowManager by lazy {
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }
    private var currentConfig: OverlayConfig = OverlayConfig()
    private var currentAppInfo: AppInfo? = null
    private var buttonClickReceiver: BroadcastReceiver? = null
    private var hideRunnable: Runnable? = null
    private var isHidePending = false
    private val hideDelayMs = 300L
    
    private val layoutParams: WindowManager.LayoutParams by lazy {
        WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
        }
    }
    
    fun updateConfig(config: OverlayConfig) {
        currentConfig = config
        if (overlayView != null) {
            val appInfo = currentAppInfo
            hideOverlay()
            if (appInfo != null) {
                showOverlayWithInfo(appInfo)
            }
        }
    }
    
    fun showOverlay(packageName: String, appName: String, usageTime: Long) {
        val appInfo = AppInfo(
            packageName = packageName,
            appName = appName,
            iconBase64 = null,
            usageTime = usageTime
        )
        showOverlayWithInfo(appInfo)
    }
    
    fun showOverlayWithInfo(appInfo: AppInfo) {
        hideRunnable?.let { handler.removeCallbacks(it) }
        isHidePending = false
        
        currentAppInfo = appInfo
        handler.post {
            if (overlayView != null) {
                return@post
            }
            
            try {
                overlayView = createOverlayView(appInfo)
                windowManager.addView(overlayView, layoutParams)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
    
    private fun createOverlayView(appInfo: AppInfo): FrameLayout {
        val config = currentConfig
        
        val container = FrameLayout(context).apply {
            setBackgroundColor(config.backgroundColor.toColorInt())
        }
        
        val mainLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL or Gravity.TOP
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            }
            setPadding(40, 80, 40, 40)
        }
        
        val contentLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 100
            }
        }
        
        val iconSize = config.iconSize.toInt()
        val customIcon = if (config.showAppIcon) decodeCustomIcon(config.iconPath, iconSize) else null
        if (config.showAppIcon && (customIcon != null || appInfo.iconBase64 != null)) {
            val iconImageView = ImageView(context).apply {
                layoutParams = LinearLayout.LayoutParams(iconSize, iconSize).apply {
                    bottomMargin = 24
                    gravity = Gravity.CENTER_HORIZONTAL
                }
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            
            try {
                val bitmap = customIcon ?: Base64.decode(appInfo.iconBase64, Base64.NO_WRAP).let {
                    BitmapFactory.decodeByteArray(it, 0, it.size)
                }
                iconImageView.setImageBitmap(bitmap)
            } catch (e: Exception) {
            }
            
            contentLayout.addView(iconImageView)
        }
        
        if (config.title.isNotEmpty()) {
            val titleText = TextView(context).apply {
                text = config.title
                textSize = config.titleTextSize
                setTextColor(config.textColor.toColorInt())
                gravity = Gravity.CENTER
                setTypeface(typeface, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = 16
                    gravity = Gravity.CENTER_HORIZONTAL
                }
            }
            contentLayout.addView(titleText)
        }

        if (config.showAppName) {
            val appNameText = TextView(context).apply {
                text = "${appInfo.appName} is blocked"
                textSize = 28f
                setTextColor(config.textColor.toColorInt())
                gravity = Gravity.CENTER
                setTypeface(typeface, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = 16
                    gravity = Gravity.CENTER_HORIZONTAL
                }
            }
            contentLayout.addView(appNameText)
        }

        if (!config.message.isNullOrEmpty()) {
            val messageText = TextView(context).apply {
                text = config.message
                textSize = config.messageTextSize
                setTextColor(config.textColor.toColorInt())
                gravity = Gravity.CENTER
                alpha = 0.85f
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = 12
                    gravity = Gravity.CENTER_HORIZONTAL
                }
            }
            contentLayout.addView(messageText)
        }
        
        if (!config.description.isNullOrEmpty()) {
            val descriptionText = TextView(context).apply {
                text = config.description
                textSize = config.descriptionTextSize
                setTextColor(config.textColor.toColorInt())
                gravity = Gravity.CENTER
                alpha = 0.65f
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = 16
                    gravity = Gravity.CENTER_HORIZONTAL
                }
            }
            contentLayout.addView(descriptionText)
        }
        
        if (config.showTodayUsage && appInfo.usageTime > 0) {
            val usageText = TextView(context).apply {
                text = "Today's usage: ${formatUsageTime(appInfo.usageTime)}"
                textSize = 15f
                setTextColor(config.textColor.toColorInt())
                gravity = Gravity.CENTER
                alpha = 0.7f
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = 16
                    gravity = Gravity.CENTER_HORIZONTAL
                }
            }
            contentLayout.addView(usageText)
        }
        
        mainLayout.addView(contentLayout)
        
        val hasButton = !config.buttonText.isNullOrEmpty()
        if (hasButton || config.showCloseButton) {
            val buttonWrapper = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                ).apply {
                    gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                }
            }
            
            if (hasButton) {
                val button = Button(context).apply {
                    text = config.buttonText
                    setTextColor(config.buttonTextColor.toColorInt())
                    textSize = 16f
                    setTypeface(typeface, Typeface.BOLD)
                    gravity = Gravity.CENTER
                
                    val drawable = GradientDrawable().apply {
                        setColor(config.buttonColor.toColorInt())
                        cornerRadius = config.buttonBorderRadius
                    }
                    background = drawable
                
                    layoutParams = LinearLayout.LayoutParams(
                        config.buttonWidth.toInt(),
                        config.buttonHeight.toInt()
                    ).apply {
                        gravity = Gravity.CENTER_HORIZONTAL
                        topMargin = config.buttonMarginTop.toInt()
                        bottomMargin = if (config.showCloseButton) 16 else 60
                    }
                    setPadding(30, 0, 30, 0)
                }
            
                button.setOnClickListener {
                    val link = config.buttonLink
                    if (!link.isNullOrEmpty()) {
                        try {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link))
                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        
                            val resolveInfo = context.packageManager.resolveActivity(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
                            if (resolveInfo != null) {
                                context.startActivity(intent)
                            } else {
                                val chooserIntent = Intent.createChooser(intent, "Open with")
                                chooserIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(chooserIntent)
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                    // Fire event for JS callback
                    // Explicit, so no other app can register for the action and learn
                    // which app was blocked.
                    val eventIntent = Intent(ACTION_BUTTON_CLICKED).setPackage(context.packageName)
                    eventIntent.putExtra("packageName", appInfo.packageName)
                    context.sendBroadcast(eventIntent)
                }
            
                buttonWrapper.addView(button)
            }
            
            if (config.showCloseButton) {
                val closeButton = Button(context).apply {
                    text = config.closeButtonText
                    setTextColor(config.closeButtonColor.toColorInt())
                    textSize = 16f
                    isAllCaps = false
                    gravity = Gravity.CENTER
                    background = null
                    layoutParams = LinearLayout.LayoutParams(
                        config.buttonWidth.toInt(),
                        config.buttonHeight.toInt()
                    ).apply {
                        gravity = Gravity.CENTER_HORIZONTAL
                        bottomMargin = 60
                    }
                }
                
                // The launcher coming to the front hides the overlay.
                closeButton.setOnClickListener {
                    try {
                        context.startActivity(
                            Intent(Intent.ACTION_MAIN)
                                .addCategory(Intent.CATEGORY_HOME)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
                
                buttonWrapper.addView(closeButton)
            }
            
            mainLayout.addView(buttonWrapper)
        }
        
        // On a window too short for the content, the buttons stay reachable.
        container.addView(ScrollView(context).apply {
            isFillViewport = true
            addView(mainLayout)
        })
        return container
    }
    
    // Decoded no larger than about twice the size it is drawn at.
    private fun decodeCustomIcon(iconPath: String?, size: Int): Bitmap? {
        val path = iconPath?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching {
            val resId = drawableId(path)
            val decode = { options: BitmapFactory.Options ->
                if (resId != 0) BitmapFactory.decodeResource(context.resources, resId, options)
                else BitmapFactory.decodeFile(path.removePrefix("file://"), options)
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            decode(bounds)
            var sample = 1
            while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= size) sample *= 2
            decode(BitmapFactory.Options().apply {
                inSampleSize = sample
                inScaled = false
            })
        }.getOrNull()
    }

    // A release build bundles a React Native image as a drawable, and its
    // asset URI is then the resource's name, not a file.
    private fun drawableId(path: String): Int {
        val isFile = path.startsWith("/") ||
            (path.startsWith("file://") && !path.contains("/android_res/"))
        if (isFile) return 0
        val name = path.substringAfterLast('/').substringBeforeLast('.')
        return listOf("drawable", "raw")
            .map { context.resources.getIdentifier(name, it, context.packageName) }
            .firstOrNull { it != 0 } ?: 0
    }
    
    private fun formatUsageTime(millis: Long): String {
        val seconds = millis / 1000
        val minutes = seconds / 60
        val hours = minutes / 60
        
        return when {
            hours > 0 -> "${hours}h ${minutes % 60}m"
            minutes > 0 -> "${minutes}m ${seconds % 60}s"
            else -> "${seconds}s"
        }
    }
    
    fun hideOverlay() {
        if (isHidePending) {
            return
        }
        
        isHidePending = true
        
        hideRunnable = Runnable {
            handler.post {
                overlayView?.let {
                    try {
                        windowManager.removeView(it)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                    overlayView = null
                }
                currentAppInfo = null
                isHidePending = false
            }
        }
        
        handler.postDelayed(hideRunnable!!, hideDelayMs)
    }
    
    fun hideOverlayImmediate() {
        hideRunnable?.let { handler.removeCallbacks(it) }
        isHidePending = false
        
        handler.post {
            overlayView?.let {
                try {
                    windowManager.removeView(it)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
                overlayView = null
            }
            currentAppInfo = null
        }
    }
    
    fun isOverlayShowing(): Boolean {
        return overlayView != null
    }
    
    companion object {
        const val ACTION_BUTTON_CLICKED = "expo.modules.appblockerengine.action.BUTTON_CLICKED"
    }
}

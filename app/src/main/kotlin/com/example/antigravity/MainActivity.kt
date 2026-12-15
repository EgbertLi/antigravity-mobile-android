package com.example.antigravity

import android.Manifest
import android.animation.Animator
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.util.Base64
import android.view.*
import android.view.animation.AccelerateDecelerateInterpolator
import android.webkit.*
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.antigravity.ui.ClientOverlayCallbacks
import com.example.antigravity.ui.ClientOverlayRoot
import com.example.antigravity.ui.ClientUiState
import com.example.antigravity.ui.ControlCenterPresentation
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

class MainActivity : ComponentActivity() {

    companion object {
        const val PREFS_NAME = "antigravity_prefs"
        const val KEY_KEEP_ALIVE_ENABLED = "keep_alive_enabled"
        const val KEY_SMART_NOTIFY_ENABLED = "smart_notify_enabled"
        const val KEY_TOUCH_COMFORT_ENABLED = "touch_comfort_enabled"
        private const val KEY_SESSION_URL = "session_target_url"
        private const val KEY_USAGE_DASHBOARD_URL = "usage_dashboard_url"
        private const val KEY_NOTIFICATION_PROMPTED = "notification_prompted"
        private const val DEFAULT_TEMPLATE_URL = "https://antigravity.google.com"
        private const val SPLASH_FALLBACK_TIMEOUT_MS = 3500L
        private const val SPLASH_FADE_DURATION_MS = 260L
        private const val MAX_BLOB_DOWNLOAD_BYTES = 50 * 1024 * 1024
        private const val CHROME_UA =
            "Mozilla/5.0 (Linux; Android 14; 25102RKBEC) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.6723.107 Mobile Safari/537.36"
    }

    private lateinit var rootContainer: FrameLayout
    private lateinit var webView: WebView
    private var usageDashboardWebView: WebView? = null
    private var splashOverlay: FrameLayout? = null
    private var splashAnimators: MutableList<Animator> = mutableListOf()
    private var splashDismissed = false

    @Volatile
    private var isAppInBackground = false

    @Volatile
    private var currentWebUrl: String = DEFAULT_TEMPLATE_URL

    @Volatile
    private var syncedBarColor: Int? = null

    @Volatile
    private var syncedIsDark: Boolean? = null

    private var lastRootBackPressedAt = 0L
    private var lastImeBottomInset = 0

    private var uiState by mutableStateOf(ClientUiState())
    private var loadCompleteHideRunnable: Runnable? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val splashTimeoutRunnable = Runnable {
        dismissSplashOverlay()
    }
    private val bgStatusCheckRunnable = object : Runnable {
        override fun run() {
            if (!isAppInBackground || isFinishing || isDestroyed) return
            if (isSmartNotifyEnabled() && NotificationHelper.hasNotificationPermission(this@MainActivity)) {
                try {
                    webView.resumeTimers()
                    webView.evaluateJavascript("window.__agCheckStatus && window.__agCheckStatus();", null)
                } catch (_: Exception) {}
                mainHandler.postDelayed(this, 2000L)
            }
        }
    }

    private fun startBackgroundStatusPolling() {
        mainHandler.removeCallbacks(bgStatusCheckRunnable)
        if (isSmartNotifyEnabled() && NotificationHelper.hasNotificationPermission(this)) {
            mainHandler.postDelayed(bgStatusCheckRunnable, 1500L)
        }
    }

    private fun stopBackgroundStatusPolling() {
        mainHandler.removeCallbacks(bgStatusCheckRunnable)
    }

    private var fileUploadCallback: ValueCallback<Array<Uri>>? = null
    private var pendingCameraImageUri: Uri? = null
    @Volatile
    private var nextUploadMode: String = "files"
    @Volatile
    private var nextUploadModeSetAt: Long = 0L
    private var pendingWebPermissionRequest: PermissionRequest? = null
    private var pendingWebResources: List<String> = emptyList()

    private val webPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val request = pendingWebPermissionRequest
        val requestedResources = pendingWebResources
        pendingWebPermissionRequest = null
        pendingWebResources = emptyList()
        if (request == null) return@registerForActivityResult

        val allowed = mutableListOf<String>()
        for (res in requestedResources) {
            when (res) {
                PermissionRequest.RESOURCE_AUDIO_CAPTURE -> {
                    val ok = grants[Manifest.permission.RECORD_AUDIO] == true ||
                        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    if (ok) allowed.add(res)
                }
                PermissionRequest.RESOURCE_VIDEO_CAPTURE -> {
                    val ok = grants[Manifest.permission.CAMERA] == true ||
                        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                    if (ok) allowed.add(res)
                }
                PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID -> allowed.add(res)
            }
        }

        try {
            if (allowed.isNotEmpty()) {
                request.grant(allowed.toTypedArray())
            } else {
                request.deny()
                Toast.makeText(this, "未授予麦克风/相机权限，语音或拍摄功能暂不可用", Toast.LENGTH_SHORT).show()
            }
        } catch (_: Exception) {}
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (isKeepAliveEnabled()) {
                KeepAliveService.start(this)
            }
            Toast.makeText(this, "已开启系统通知提醒", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "未开启通知权限，可在系统设置中随时打开", Toast.LENGTH_SHORT).show()
        }
        uiState = uiState.copy(
            keepAliveEnabled = isKeepAliveEnabled() && NotificationHelper.hasNotificationPermission(this)
        )
    }

    private val photoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(20)
    ) { uris ->
        deliverFileUploadResult(if (uris.isNotEmpty()) uris.toTypedArray() else null)
    }

    private val cameraCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraImageUri
        pendingCameraImageUri = null
        deliverFileUploadResult(if (success && uri != null) arrayOf(uri) else null)
    }

    private var pendingInstallApkUri: Uri? = null

    private val installPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val apkUri = pendingInstallApkUri
        pendingInstallApkUri = null
        if (apkUri != null && (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || packageManager.canRequestPackageInstalls())) {
            launchApkInstaller(apkUri)
        }
    }

    private val cameraPermissionForCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            deliverFileUploadResult(null)
            Toast.makeText(this, "未授予相机权限，无法拍照上传", Toast.LENGTH_SHORT).show()
        }
    }

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        var uris: Array<Uri>? = null
        try {
            if (result.resultCode == Activity.RESULT_OK) {
                val data = result.data
                if (data != null) {
                    val clipData = data.clipData
                    if (clipData != null && clipData.itemCount > 0) {
                        val uriList = ArrayList<Uri>(clipData.itemCount)
                        for (i in 0 until clipData.itemCount) {
                            clipData.getItemAt(i)?.uri?.let { uriList.add(it) }
                        }
                        if (uriList.isNotEmpty()) {
                            uris = uriList.toTypedArray()
                        }
                    } else if (data.data != null) {
                        uris = arrayOf(data.data!!)
                    }
                }
            }
        } catch (_: Exception) {
            uris = null
        }
        deliverFileUploadResult(uris)
    }

    private fun deliverFileUploadResult(uris: Array<Uri>?) {
        val callback = fileUploadCallback
        fileUploadCallback = null
        if (callback == null) return
        try {
            callback.onReceiveValue(uris)
        } catch (_: Exception) {
            // Ignore if WebView already detached
        }
    }

    private fun isDarkMode(): Boolean {
        val nightModeFlags = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return nightModeFlags == Configuration.UI_MODE_NIGHT_YES
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        NotificationHelper.ensureChannels(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val isDark = isDarkMode()
        val adaptiveBgColor = if (isDark) Color.parseColor("#0B0B0D") else Color.parseColor("#FFFFFF")

        uiState = ClientUiState(
            isDark = isDark,
            isControlCenterVisible = false,
            savedUrl = getSavedSessionUrl() ?: DEFAULT_TEMPLATE_URL,
            defaultUrl = DEFAULT_TEMPLATE_URL,
            usageDashboardUrl = getSavedUsageDashboardUrl(),
            versionLabel = getAppVersionLabel(),
            keepAliveEnabled = isKeepAliveEnabled() && NotificationHelper.hasNotificationPermission(this),
            smartNotifyEnabled = isSmartNotifyEnabled(),
            touchComfortEnabled = isTouchComfortEnabled()
        )

        rootContainer = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(adaptiveBgColor)
            isFocusable = true
            isFocusableInTouchMode = true
        }

        webView = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(adaptiveBgColor)
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
        }

        rootContainer.addView(webView)

        // Material 3 Compose overlay (top 2dp loading bar, clean offline error screen, bottom-sheet control center)
        val overlayComposeView = ComposeView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                ClientOverlayRoot(
                    state = uiState,
                    callbacks = overlayCallbacks
                )
            }
        }
        rootContainer.addView(overlayComposeView)

        // Native smooth splash overlay on top of WebView to eliminate cold-start flash
        val overlay = createSplashOverlay(isDark, adaptiveBgColor)
        splashOverlay = overlay
        rootContainer.addView(overlay)

        setContentView(rootContainer)

        // Single-shot window insets padding (avoids per-frame Chromium WebView reflow backlog on IME open/close)
        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { view, windowInsets ->
            val sysBars = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime())
            val bottomInset = maxOf(sysBars.bottom, ime.bottom)
            if (view.paddingLeft != sysBars.left ||
                view.paddingTop != sysBars.top ||
                view.paddingRight != sysBars.right ||
                view.paddingBottom != bottomInset
            ) {
                view.setPadding(sysBars.left, sysBars.top, sysBars.right, bottomInset)
            }
            if (ime.bottom > 0 && ime.bottom != lastImeBottomInset) {
                webView.evaluateJavascript("window.__agOnImeShown && window.__agOnImeShown();", null)
            }
            lastImeBottomInset = ime.bottom
            windowInsets
        }
        ViewCompat.requestApplyInsets(rootContainer)

        // Keep system status bar & navigation bar visible with proper light/dark icon contrast
        window.decorView.post {
            applyImmersiveFullScreen()
        }

        // Unified Back handler for both edge-swipe gestures and 3-button navigation
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleSmartBack()
            }
        })

        setupWebView()
        initNotificationsAndKeepAlive()

        // Safety fallback timeout for splash dismissal (3.5s)
        mainHandler.postDelayed(splashTimeoutRunnable, SPLASH_FALLBACK_TIMEOUT_MS)

        // Dynamic session URL loading: restore state or load configured session URL
        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState)
        } else {
            val savedUrl = getSavedSessionUrl()
            if (!savedUrl.isNullOrBlank()) {
                currentWebUrl = savedUrl
                webView.loadUrl(savedUrl)
            } else {
                dismissSplashOverlay(immediate = true)
                openControlCenter(isFirstLaunch = true, expandAdvanced = true)
            }
        }

        handleLaunchIntent(intent)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        uiState = uiState.copy(isDark = syncedIsDark ?: isDarkMode())
        applyImmersiveFullScreen()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        if (intent?.action != NotificationHelper.ACTION_OPEN_DOWNLOADED_APK) return
        val uriStr = intent.getStringExtra(NotificationHelper.EXTRA_APK_URI) ?: return
        val apkUri = try {
            Uri.parse(uriStr)
        } catch (_: Exception) {
            return
        }
        openDownloadedApk(apkUri)
    }

    private fun openDownloadedApk(apkUri: Uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            pendingInstallApkUri = apkUri
            try {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:$packageName")
                )
                Toast.makeText(
                    this,
                    "请开启「允许来自此来源的应用」，返回后将自动开始安装",
                    Toast.LENGTH_LONG
                ).show()
                installPermissionLauncher.launch(permIntent)
            } catch (_: Exception) {
                pendingInstallApkUri = null
                Toast.makeText(this, "请在系统设置中允许 Antigravity 安装未知应用", Toast.LENGTH_LONG).show()
            }
            return
        }
        launchApkInstaller(apkUri)
    }

    private fun launchApkInstaller(apkUri: Uri) {
        try {
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(installIntent)
        } catch (_: Exception) {
            Toast.makeText(this, "无法直接拉起安装器，请前往「文件管理 → Download」点击安装", Toast.LENGTH_LONG).show()
        }
    }

    private fun initNotificationsAndKeepAlive() {
        if (NotificationHelper.hasNotificationPermission(this)) {
            if (isKeepAliveEnabled()) {
                KeepAliveService.start(this)
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (!prefs.getBoolean(KEY_NOTIFICATION_PROMPTED, false)) {
                prefs.edit().putBoolean(KEY_NOTIFICATION_PROMPTED, true).apply()
                mainHandler.postDelayed({
                    if (!isFinishing && !isDestroyed) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }, 1200L)
            }
        }
    }

    private fun isKeepAliveEnabled(): Boolean {
        return getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_KEEP_ALIVE_ENABLED, true)
    }

    private fun setKeepAliveEnabled(enabled: Boolean) {
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_KEEP_ALIVE_ENABLED, enabled)
            .apply()
        if (enabled) {
            if (NotificationHelper.hasNotificationPermission(this)) {
                KeepAliveService.start(this)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            KeepAliveService.stop(this)
        }
    }

    private fun isSmartNotifyEnabled(): Boolean {
        return getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SMART_NOTIFY_ENABLED, true)
    }

    private fun setSmartNotifyEnabled(enabled: Boolean) {
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SMART_NOTIFY_ENABLED, enabled)
            .apply()
    }

    private fun isTouchComfortEnabled(): Boolean {
        return getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_TOUCH_COMFORT_ENABLED, true)
    }

    private fun setTouchComfortEnabled(enabled: Boolean) {
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_TOUCH_COMFORT_ENABLED, enabled)
            .apply()
        try {
            webView.evaluateJavascript(
                "window.__agSetTouchComfort && window.__agSetTouchComfort($enabled);",
                null
            )
        } catch (_: Exception) {}
    }

    private fun createSplashOverlay(isDark: Boolean, bgColor: Int): FrameLayout {
        val density = resources.displayMetrics.density
        val titleColor = if (isDark) Color.parseColor("#F1F3F5") else Color.parseColor("#1F1F1F")
        val subtitleColor = if (isDark) Color.parseColor("#9AA0A6") else Color.parseColor("#5F6368")
        val iconCardColor = if (isDark) Color.parseColor("#16171C") else Color.parseColor("#FFFFFF")
        val iconBorderColor = if (isDark) Color.parseColor("#2A2D36") else Color.parseColor("#E7ECF3")
        val dotColor = if (isDark) Color.parseColor("#8AB4F8") else Color.parseColor("#1A73E8")

        val overlay = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(bgColor)
            clipChildren = false
            clipToPadding = false
            isClickable = true
            isFocusable = true
        }

        val centerColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(16), dp(16), dp(16), dp(16))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }

        // Icon container with soft elevation shadow & subtle breathing scale animation
        val iconContainer = FrameLayout(this).apply {
            val size = dp(82)
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                bottomMargin = dp(20)
            }
            background = GradientDrawable().apply {
                setColor(iconCardColor)
                cornerRadius = 22 * density
                setStroke((1 * density).toInt().coerceAtLeast(1), iconBorderColor)
            }
            elevation = dp(10).toFloat()
            clipToOutline = true
        }

        val iconView = ImageView(this).apply {
            setImageResource(R.drawable.app_icon_512)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        iconContainer.addView(iconView)
        centerColumn.addView(iconContainer)

        // Subtle breathing animation on icon container
        val scaleXAnim = ObjectAnimator.ofFloat(iconContainer, View.SCALE_X, 0.96f, 1.04f).apply {
            duration = 1350L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }
        val scaleYAnim = ObjectAnimator.ofFloat(iconContainer, View.SCALE_Y, 0.96f, 1.04f).apply {
            duration = 1350L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }
        val iconBreathSet = AnimatorSet().apply {
            playTogether(scaleXAnim, scaleYAnim)
            start()
        }
        splashAnimators.add(iconBreathSet)

        // Brand title
        val brandTitle = TextView(this).apply {
            text = "Antigravity"
            textSize = 24f
            letterSpacing = 0.04f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(titleColor)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(6)
            }
        }
        centerColumn.addView(brandTitle)

        // Subtle minimalist subtitle
        val subtitle = TextView(this).apply {
            text = "Workspace"
            textSize = 13f
            letterSpacing = 0.08f
            setTextColor(subtitleColor)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(22)
            }
        }
        centerColumn.addView(subtitle)

        // Minimalist 3-dot subtle loading indicator
        val dotsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val dotSize = dp(6)
        val dotMargin = dp(4)
        for (i in 0 until 3) {
            val dot = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(dotSize, dotSize).apply {
                    marginStart = dotMargin
                    marginEnd = dotMargin
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(dotColor)
                }
                alpha = 0.25f
            }
            dotsRow.addView(dot)

            val dotAnim = ObjectAnimator.ofFloat(dot, View.ALPHA, 0.22f, 0.90f).apply {
                duration = 650L
                startDelay = i * 180L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                interpolator = AccelerateDecelerateInterpolator()
                start()
            }
            splashAnimators.add(dotAnim)
        }
        centerColumn.addView(dotsRow)

        overlay.addView(centerColumn)
        return overlay
    }

    private fun stopSplashAnimations() {
        splashAnimators.forEach { animator ->
            try {
                animator.cancel()
            } catch (_: Exception) {}
        }
        splashAnimators.clear()
    }

    private fun dismissSplashOverlay(immediate: Boolean = false) {
        if (splashDismissed) return
        splashDismissed = true
        mainHandler.removeCallbacks(splashTimeoutRunnable)

        val overlay = splashOverlay ?: return
        if (overlay.visibility != View.VISIBLE) {
            stopSplashAnimations()
            return
        }

        if (immediate) {
            stopSplashAnimations()
            overlay.alpha = 0f
            overlay.visibility = View.GONE
            return
        }

        overlay.animate()
            .alpha(0f)
            .setDuration(SPLASH_FADE_DURATION_MS)
            .setInterpolator(AccelerateDecelerateInterpolator())
            .withEndAction {
                stopSplashAnimations()
                overlay.visibility = View.GONE
            }
            .start()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            window.decorView.post {
                applyImmersiveFullScreen()
            }
        }
    }

    private fun applyImmersiveFullScreen() {
        try {
            val isDark = syncedIsDark ?: isDarkMode()
            val barColor = syncedBarColor
                ?: if (isDark) Color.parseColor("#0B0B0D") else Color.parseColor("#FFFFFF")
            if (::rootContainer.isInitialized) {
                rootContainer.setBackgroundColor(barColor)
            }
            if (::webView.isInitialized) {
                webView.setBackgroundColor(barColor)
            }
            @Suppress("DEPRECATION")
            run {
                window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS)
                window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
                window.statusBarColor = barColor
                window.navigationBarColor = barColor
            }
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.show(WindowInsetsCompat.Type.systemBars())
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
        } catch (_: Exception) {}
    }

    private fun getSavedSessionUrl(): String? {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_SESSION_URL, null)?.takeIf { it.isNotBlank() }
    }

    private fun saveSessionUrl(url: String) {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_SESSION_URL, url.trim()).apply()
    }

    private fun getSavedUsageDashboardUrl(): String {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_USAGE_DASHBOARD_URL, null)?.trim().orEmpty()
    }

    private fun saveUsageDashboardUrl(url: String) {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val trimmed = url.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(KEY_USAGE_DASHBOARD_URL).apply()
        } else {
            prefs.edit().putString(KEY_USAGE_DASHBOARD_URL, trimmed).apply()
        }
    }

    private fun normalizeUsageDashboardUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    /**
     * Strips sensitive query parameters (e.g. ?token=...) before saving to SharedPreferences
     * so auth tokens are never persisted on disk; the server's HttpOnly/Secure cookie keeps
     * subsequent opens authenticated seamlessly.
     */
    private fun sanitizeUsageDashboardUrlForStorage(url: String): String {
        val normalized = normalizeUsageDashboardUrl(url)
        if (normalized.isEmpty()) return ""
        return try {
            val uri = Uri.parse(normalized)
            val paramNames = uri.queryParameterNames
            if (paramNames.isNullOrEmpty()) return normalized

            val sensitiveKeys = setOf("token", "key", "secret", "auth", "access_token")
            val hasSensitive = paramNames.any { it.lowercase() in sensitiveKeys }
            if (!hasSensitive) return normalized

            val builder = uri.buildUpon().clearQuery()
            for (name in paramNames) {
                if (name.lowercase() !in sensitiveKeys) {
                    for (value in uri.getQueryParameters(name)) {
                        builder.appendQueryParameter(name, value)
                    }
                }
            }
            builder.build().toString()
        } catch (_: Exception) {
            normalized
        }
    }

    private fun getAppVersionLabel(): String {
        return try {
            val pInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0)
            }
            val ver = pInfo.versionName?.takeIf { it.isNotBlank() } ?: "1.3.0"
            if (ver.startsWith("v", ignoreCase = true)) ver else "v$ver"
        } catch (_: Exception) {
            "v1.3.0"
        }
    }

    private fun performLightHaptic() {
        try {
            if (::rootContainer.isInitialized) {
                val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    HapticFeedbackConstants.CLOCK_TICK
                } else {
                    HapticFeedbackConstants.VIRTUAL_KEY
                }
                rootContainer.performHapticFeedback(constant)
            }
        } catch (_: Exception) {}
    }

    private fun updateLoadingProgress(newProgress: Int) {
        val clamped = newProgress.coerceIn(0, 100)
        loadCompleteHideRunnable?.let { mainHandler.removeCallbacks(it) }
        loadCompleteHideRunnable = null

        if (clamped < 100) {
            uiState = uiState.copy(
                isPageLoading = true,
                loadProgress = (clamped / 100f).coerceAtLeast(0.08f)
            )
        } else {
            uiState = uiState.copy(
                isPageLoading = true,
                loadProgress = 1f
            )
            val hideRunnable = Runnable {
                uiState = uiState.copy(isPageLoading = false)
            }
            loadCompleteHideRunnable = hideRunnable
            mainHandler.postDelayed(hideRunnable, 220L)
        }
    }

    private fun openControlCenter(
        isFirstLaunch: Boolean = false,
        expandAdvanced: Boolean = false,
        presentation: ControlCenterPresentation = ControlCenterPresentation.SHEET
    ) {
        if (!isFirstLaunch) {
            performLightHaptic()
        }
        uiState = uiState.copy(
            isDark = syncedIsDark ?: isDarkMode(),
            isControlCenterVisible = true,
            controlCenterPresentation = presentation,
            isFirstLaunch = isFirstLaunch,
            initialExpandAdvanced = expandAdvanced,
            savedUrl = getSavedSessionUrl() ?: DEFAULT_TEMPLATE_URL,
            usageDashboardUrl = getSavedUsageDashboardUrl(),
            versionLabel = getAppVersionLabel(),
            keepAliveEnabled = isKeepAliveEnabled() && NotificationHelper.hasNotificationPermission(this),
            smartNotifyEnabled = isSmartNotifyEnabled(),
            touchComfortEnabled = isTouchComfortEnabled()
        )
    }

    private fun dismissControlCenter() {
        uiState = uiState.copy(
            isControlCenterVisible = false,
            isFirstLaunch = false,
            initialExpandAdvanced = false
        )
        applyImmersiveFullScreen()
    }

    private fun openUsageDashboard(editUrlFirst: Boolean = false) {
        val saved = getSavedUsageDashboardUrl()
        val keepControlCenterBeneath =
            uiState.isControlCenterVisible &&
                uiState.controlCenterPresentation == ControlCenterPresentation.SUBPAGE
        uiState = uiState.copy(
            isDark = syncedIsDark ?: isDarkMode(),
            isControlCenterVisible = keepControlCenterBeneath,
            isFirstLaunch = false,
            initialExpandAdvanced = false,
            usageDashboardUrl = saved,
            usageDashboardLaunchUrl = saved,
            isUsageDashboardVisible = true,
            isUsageDashboardEditingUrl = editUrlFirst || saved.isBlank()
        )
    }

    private fun dismissUsageDashboard() {
        uiState = uiState.copy(
            isUsageDashboardVisible = false,
            isUsageDashboardEditingUrl = false,
            usageDashboardLaunchUrl = ""
        )
        applyImmersiveFullScreen()
    }

    private val overlayCallbacks = object : ClientOverlayCallbacks {
        override fun onDismissControlCenter() {
            dismissControlCenter()
        }

        override fun onReloadPage() {
            dismissControlCenter()
            uiState = uiState.copy(errorMessage = null, errorDetail = null)
            webView.reload()
        }

        override fun onSwitchAccount() {
            dismissControlCenter()
            uiState = uiState.copy(errorMessage = null, errorDetail = null)
            val chooserUrl = "https://accounts.google.com/AccountChooser?continue=https://antigravity.google.com/"
            saveSessionUrl(DEFAULT_TEMPLATE_URL)
            currentWebUrl = chooserUrl
            webView.loadUrl(chooserUrl)
        }

        override fun onOpenUsageDashboard(editUrlFirst: Boolean) {
            openUsageDashboard(editUrlFirst = editUrlFirst)
        }

        override fun onDismissUsageDashboard() {
            dismissUsageDashboard()
        }

        override fun onSaveAndOpenUsageDashboard(url: String) {
            val launchUrl = normalizeUsageDashboardUrl(url)
            if (launchUrl.isEmpty()) {
                Toast.makeText(this@MainActivity, "请输入有效的看板网址", Toast.LENGTH_SHORT).show()
                return
            }
            val sanitizedForStorage = sanitizeUsageDashboardUrlForStorage(launchUrl)
            saveUsageDashboardUrl(sanitizedForStorage)
            if (sanitizedForStorage != launchUrl) {
                Toast.makeText(
                    this@MainActivity,
                    "已保存基础地址，首次打开将自动完成免密 Cookie 鉴权",
                    Toast.LENGTH_SHORT
                ).show()
            }
            uiState = uiState.copy(
                usageDashboardUrl = sanitizedForStorage,
                usageDashboardLaunchUrl = launchUrl,
                isUsageDashboardVisible = true,
                isUsageDashboardEditingUrl = false
            )
        }

        override fun onClearUsageDashboardUrl() {
            saveUsageDashboardUrl("")
            uiState = uiState.copy(
                usageDashboardUrl = "",
                usageDashboardLaunchUrl = "",
                isUsageDashboardEditingUrl = true
            )
            Toast.makeText(this@MainActivity, "已清除看板网址配置", Toast.LENGTH_SHORT).show()
        }

        override fun onSetUsageDashboardEditing(editing: Boolean) {
            uiState = uiState.copy(
                isUsageDashboardEditingUrl = editing,
                usageDashboardLaunchUrl = if (!editing && uiState.usageDashboardLaunchUrl.isBlank()) {
                    uiState.usageDashboardUrl
                } else {
                    uiState.usageDashboardLaunchUrl
                }
            )
        }

        override fun onUsageWebViewChanged(webView: WebView?) {
            usageDashboardWebView = webView
        }

        override fun onToggleTouchComfort(enabled: Boolean) {
            setTouchComfortEnabled(enabled)
            uiState = uiState.copy(touchComfortEnabled = enabled)
        }

        override fun onToggleKeepAlive(enabled: Boolean) {
            setKeepAliveEnabled(enabled)
            uiState = uiState.copy(
                keepAliveEnabled = enabled && NotificationHelper.hasNotificationPermission(this@MainActivity)
            )
        }

        override fun onToggleSmartNotify(enabled: Boolean) {
            setSmartNotifyEnabled(enabled)
            uiState = uiState.copy(smartNotifyEnabled = enabled)
        }

        override fun onConnectUrl(url: String) {
            var target = url.trim()
            if (target.isEmpty()) {
                target = DEFAULT_TEMPLATE_URL
            } else if (!target.startsWith("http://") && !target.startsWith("https://")) {
                target = "https://$target"
            }
            saveSessionUrl(target)
            currentWebUrl = target
            uiState = uiState.copy(
                savedUrl = target,
                errorMessage = null,
                errorDetail = null,
                isControlCenterVisible = false,
                isFirstLaunch = false,
                initialExpandAdvanced = false
            )
            webView.loadUrl(target)
            applyImmersiveFullScreen()
        }

        override fun onTestNotification() {
            if (!NotificationHelper.hasNotificationPermission(this@MainActivity)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    openAppNotificationSettings()
                }
            } else {
                val sent = NotificationHelper.showAlertNotification(
                    context = this@MainActivity,
                    rawTitle = "Antigravity 任务已完成",
                    rawBody = "这是一条悬浮提醒测试：若仅出现在下拉栏，请点「悬浮设置」开启允许悬浮通知。",
                    tag = "ag_test_alert",
                    bypassDedup = true
                )
                Toast.makeText(
                    this@MainActivity,
                    if (sent) "已发送测试通知（如未顶部弹窗，请点「悬浮设置」开启）" else "通知发送失败，请检查系统通知权限",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        override fun onOpenFloatingNotifySettings() {
            if (NotificationHelper.openAlertChannelSettings(this@MainActivity)) {
                Toast.makeText(this@MainActivity, "请开启「悬浮通知 / 横幅通知」与锁屏显示", Toast.LENGTH_LONG).show()
            } else {
                openAppNotificationSettings()
            }
        }

        override fun onOpenBatterySettings() {
            openBatteryOptimizationSettings()
        }

        override fun onClearSessionAndRelogin() {
            dismissControlCenter()
            uiState = uiState.copy(errorMessage = null, errorDetail = null)
            CookieManager.getInstance().removeAllCookies {
                CookieManager.getInstance().flush()
                saveSessionUrl(DEFAULT_TEMPLATE_URL)
                runOnUiThread {
                    val chooserUrl = "https://accounts.google.com/AccountChooser?continue=https://antigravity.google.com/"
                    currentWebUrl = chooserUrl
                    webView.clearCache(true)
                    webView.loadUrl(chooserUrl)
                    applyImmersiveFullScreen()
                }
            }
        }

        override fun onRetryFromError() {
            val target = currentWebUrl.takeIf { it.isNotBlank() && !it.startsWith("about:") }
                ?: getSavedSessionUrl()
                ?: DEFAULT_TEMPLATE_URL
            uiState = uiState.copy(
                errorMessage = null,
                errorDetail = null,
                isPageLoading = true,
                loadProgress = 0.12f
            )
            webView.loadUrl(target)
        }

        override fun onOpenSettingsFromError() {
            openControlCenter(isFirstLaunch = false, expandAdvanced = true)
        }
    }

    private fun openAppNotificationSettings() {
        try {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            }
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "请前往系统设置中开启通知权限", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openBatteryOptimizationSettings() {
        try {
            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            startActivity(intent)
            Toast.makeText(this, "将 Antigravity 设为“无限制”可大幅提升后台推送稳定性", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            try {
                val appSettings = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(appSettings)
            } catch (_: Exception) {}
        }
    }

    private fun isTrustedAntigravityUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = try {
            Uri.parse(url)
        } catch (_: Exception) {
            return false
        }
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host?.lowercase() ?: return false
        if (host == "localhost" || host == "127.0.0.1") return true
        if (scheme != "https") return false
        if (host == "antigravity.google.com" ||
            host == "antigravity.google" ||
            host.endsWith(".antigravity.google") ||
            host.endsWith(".google.com") ||
            host.endsWith(".googleusercontent.com") ||
            host.endsWith(".goog")
        ) {
            return true
        }
        val savedHost = try {
            getSavedSessionUrl()?.let { Uri.parse(it).host?.lowercase() }
        } catch (_: Exception) {
            null
        }
        return !savedHost.isNullOrBlank() && host == savedHost
    }

    private fun syncBackgroundFlagToWebView(inBackground: Boolean) {
        try {
            webView.evaluateJavascript(
                """
                (function() {
                    window.__agInBackground = $inBackground;
                    try {
                        var frames = document.querySelectorAll('iframe');
                        for (var i = 0; i < frames.length; i++) {
                            try { frames[i].contentWindow.postMessage({ __agCmd: 'setInBackground', inBackground: $inBackground }, '*'); } catch (e) {}
                        }
                    } catch (e) {}
                })();
                """.trimIndent(),
                null
            )
        } catch (_: Exception) {}
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.setSupportZoom(false)
        settings.builtInZoomControls = false
        settings.displayZoomControls = false
        settings.allowContentAccess = true
        settings.allowFileAccess = true
        settings.setSupportMultipleWindows(false)
        settings.javaScriptCanOpenWindowsAutomatically = true
        settings.mediaPlaybackRequiresUserGesture = false

        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.userAgentString = CHROME_UA

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)

        webView.addJavascriptInterface(AntigravityJsBridge(), "AntigravityNative")

        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                WebViewCompat.addDocumentStartJavaScript(
                    webView,
                    WebBridgeScript.DOCUMENT_START_PROJECT_SETTINGS_JS,
                    setOf("*")
                )
                WebViewCompat.addDocumentStartJavaScript(
                    webView,
                    WebBridgeScript.DOCUMENT_START_ALL_FRAMES_SHIM_JS,
                    setOf("*")
                )
            }
        } catch (_: Exception) {}

        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            handleWebDownload(url, userAgent, contentDisposition, mimeType)
        }

        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                if (!url.isNullOrBlank()) {
                    currentWebUrl = url
                }
                uiState = uiState.copy(
                    errorMessage = null,
                    errorDetail = null,
                    isPageLoading = true,
                    loadProgress = 0.12f
                )
                if (isTrustedAntigravityUrl(url)) {
                    view?.evaluateJavascript(WebBridgeScript.NOTIFICATION_AND_DOWNLOAD_SHIM_JS, null)
                }
            }

            override fun onPageCommitVisible(view: WebView?, url: String?) {
                super.onPageCommitVisible(view, url)
                dismissSplashOverlay()
                if (isTrustedAntigravityUrl(url)) {
                    view?.evaluateJavascript(WebBridgeScript.NOTIFICATION_AND_DOWNLOAD_SHIM_JS, null)
                    view?.evaluateJavascript(
                        "window.__agSetTouchComfort && window.__agSetTouchComfort(${isTouchComfortEnabled()});",
                        null
                    )
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                dismissSplashOverlay()
                if (uiState.errorMessage == null) {
                    updateLoadingProgress(100)
                }

                if (!url.isNullOrBlank()) {
                    currentWebUrl = url
                }

                CookieManager.getInstance().flush()

                // Persist current account base portal (e.g. /u/1/ or /) without locking onto temporary dead /r/ sessions
                url?.let { currentUrl ->
                    if (currentUrl.startsWith("https://antigravity.google.com") &&
                        !currentUrl.contains("/signin/") &&
                        !currentUrl.contains("/oauth") &&
                        !currentUrl.contains("accounts.google.com")) {
                        val baseAccountUrl = if (currentUrl.contains("/u/")) {
                            val match = Regex("""(https://antigravity\.google\.com/u/\d+/)""").find(currentUrl)
                            match?.value ?: DEFAULT_TEMPLATE_URL
                        } else {
                            DEFAULT_TEMPLATE_URL
                        }
                        saveSessionUrl(baseAccountUrl)
                    }
                }

                if (isTrustedAntigravityUrl(url)) {
                    view?.evaluateJavascript(WebBridgeScript.NOTIFICATION_AND_DOWNLOAD_SHIM_JS, null)
                    syncBackgroundFlagToWebView(isAppInBackground)
                    view?.evaluateJavascript(
                        "window.__agSetTouchComfort && window.__agSetTouchComfort(${isTouchComfortEnabled()});",
                        null
                    )
                }

                // Inject AGY chat panel auto-expansion script
                view?.evaluateJavascript(
                    """
                    (function() {
                        // 1. Hide scrollbars
                        if (!document.getElementById('ag-hide-scrollbar')) {
                            var style = document.createElement('style');
                            style.id = 'ag-hide-scrollbar';
                            style.textContent = '::-webkit-scrollbar { display: none !important; }';
                            document.head.appendChild(style);
                        }

                        // 2. Auto-expand AGY panel if on desktop download welcome screen
                        setTimeout(function() {
                            var menuBtns = document.querySelectorAll('button, div[role="button"], a');
                            for (var i = 0; i < menuBtns.length; i++) {
                                var btn = menuBtns[i];
                                var aria = (btn.getAttribute('aria-label') || '').toLowerCase();
                                var text = (btn.innerText || '').toLowerCase();
                                if (aria.indexOf('menu') !== -1 || aria.indexOf('sidebar') !== -1 || aria.indexOf('agent') !== -1 || text.indexOf('agy') !== -1) {
                                    btn.click();
                                    break;
                                }
                            }
                        }, 1200);
                    })();
                    """.trimIndent(),
                    null
                )
            }

            override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                try {
                    val urlToReload = getSavedSessionUrl() ?: DEFAULT_TEMPLATE_URL
                    view?.loadUrl(urlToReload)
                } catch (_: Exception) {}
                return true
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame == true) {
                    val errorCode = error?.errorCode ?: WebViewClient.ERROR_UNKNOWN
                    val rawDesc = error?.description?.toString().orEmpty()
                    // Ignore benign redirect/aborted navigation cancellations
                    if (rawDesc.contains("ERR_ABORTED", ignoreCase = true)) {
                        return
                    }
                    dismissSplashOverlay()
                    loadCompleteHideRunnable?.let { mainHandler.removeCallbacks(it) }
                    loadCompleteHideRunnable = null

                    val friendlyMessage = when (errorCode) {
                        ERROR_HOST_LOOKUP -> "无法解析服务器地址，请检查 Wi-Fi / 移动网络或代理设置。"
                        ERROR_CONNECT, ERROR_FAILED_SSL_HANDSHAKE -> "无法建立安全连接，请检查网络代理或稍后重试。"
                        ERROR_TIMEOUT -> "连接服务器超时，请检查当前网络环境后重试。"
                        ERROR_IO, ERROR_TOO_MANY_REQUESTS -> "网络传输异常，请稍后重试。"
                        else -> "无法连接到 Antigravity 服务，请检查网络或代理设置后重试。"
                    }
                    val detailText = if (rawDesc.isNotBlank()) {
                        "$rawDesc (code $errorCode)"
                    } else {
                        "Error code $errorCode"
                    }
                    uiState = uiState.copy(
                        isPageLoading = false,
                        errorMessage = friendlyMessage,
                        errorDetail = detailText
                    )
                }
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return false
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    return false
                }
                if (url.startsWith("mailto:") || url.startsWith("tel:") || url.startsWith("intent:")) {
                    return try {
                        val intent = if (url.startsWith("intent:")) {
                            Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                        } else {
                            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                        }
                        startActivity(intent)
                        true
                    } catch (_: Exception) {
                        true
                    }
                }
                return false
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                super.onProgressChanged(view, newProgress)
                if (uiState.errorMessage == null) {
                    updateLoadingProgress(newProgress)
                }
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request == null) return
                runOnUiThread {
                    handleWebPermissionRequest(request)
                }
            }

            override fun onPermissionRequestCanceled(request: PermissionRequest?) {
                super.onPermissionRequestCanceled(request)
                if (pendingWebPermissionRequest === request) {
                    pendingWebPermissionRequest = null
                    pendingWebResources = emptyList()
                }
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                // Always release any pending callback first to prevent <input type="file"> lockup
                deliverFileUploadResult(null)
                fileUploadCallback = filePathCallback

                val now = System.currentTimeMillis()
                val mode = if ((now - nextUploadModeSetAt) <= 5000L) nextUploadMode else "files"
                nextUploadMode = "files"
                nextUploadModeSetAt = 0L

                return try {
                    when (mode) {
                        "photos" -> launchPhotoPicker()
                        "camera" -> {
                            if (ContextCompat.checkSelfPermission(
                                    this@MainActivity,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                            ) {
                                launchCameraCapture()
                            } else {
                                cameraPermissionForCaptureLauncher.launch(Manifest.permission.CAMERA)
                            }
                        }
                        else -> {
                            val contentIntent = buildFileChooserIntent(fileChooserParams)
                            val chooserTitle = fileChooserParams?.title?.toString()?.takeIf { it.isNotBlank() } ?: "选择文件"
                            fileChooserLauncher.launch(Intent.createChooser(contentIntent, chooserTitle))
                        }
                    }
                    true
                } catch (_: Exception) {
                    deliverFileUploadResult(null)
                    false
                }
            }
        }
    }

    private fun launchPhotoPicker() {
        try {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
            )
        } catch (_: Exception) {
            // Fallback for older devices without system Photo Picker
            try {
                val galleryIntent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI).apply {
                    type = "image/*"
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }
                fileChooserLauncher.launch(Intent.createChooser(galleryIntent, "选择照片"))
            } catch (_: Exception) {
                deliverFileUploadResult(null)
            }
        }
    }

    private fun launchCameraCapture() {
        try {
            val cameraDir = File(cacheDir, "camera").apply { if (!exists()) mkdirs() }
            val photoFile = File(cameraDir, "capture_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", photoFile)
            pendingCameraImageUri = uri
            cameraCaptureLauncher.launch(uri)
        } catch (_: Exception) {
            pendingCameraImageUri = null
            deliverFileUploadResult(null)
            Toast.makeText(this, "无法启动相机", Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleWebPermissionRequest(request: PermissionRequest) {
        val originStr = request.origin?.toString()
        if (!isTrustedAntigravityUrl(originStr)) {
            try { request.deny() } catch (_: Exception) {}
            return
        }

        val supportedResources = request.resources.filter {
            it == PermissionRequest.RESOURCE_AUDIO_CAPTURE ||
                it == PermissionRequest.RESOURCE_VIDEO_CAPTURE ||
                it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
        }
        if (supportedResources.isEmpty()) {
            try { request.deny() } catch (_: Exception) {}
            return
        }

        val missingPermissions = mutableListOf<String>()
        if (supportedResources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE) &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        ) {
            missingPermissions.add(Manifest.permission.RECORD_AUDIO)
        }
        if (supportedResources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE) &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
        ) {
            missingPermissions.add(Manifest.permission.CAMERA)
        }

        if (missingPermissions.isEmpty()) {
            try {
                request.grant(supportedResources.toTypedArray())
            } catch (_: Exception) {}
        } else {
            try { pendingWebPermissionRequest?.deny() } catch (_: Exception) {}
            pendingWebPermissionRequest = request
            pendingWebResources = supportedResources
            webPermissionLauncher.launch(missingPermissions.toTypedArray())
        }
    }

    private fun handleWebDownload(
        url: String?,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?,
        preferredFilename: String? = null
    ) {
        if (url.isNullOrBlank()) return
        val safeMime = mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
        val guessedName = sanitizeFileName(
            preferredFilename?.takeIf { it.isNotBlank() }
                ?: URLUtil.guessFileName(url, contentDisposition, safeMime)
        )
        val effectiveMime = inferMimeType(guessedName, safeMime)

        when {
            url.startsWith("blob:") -> {
                val jsCall = "window.__agDownloadBlob && window.__agDownloadBlob(" +
                    "${JSONObject.quote(url)}, ${JSONObject.quote(guessedName)}, ${JSONObject.quote(effectiveMime)});"
                webView.evaluateJavascript(jsCall, null)
            }
            url.startsWith("data:") -> {
                saveBase64DataUrlAsync(url, guessedName, effectiveMime)
            }
            url.startsWith("http://") || url.startsWith("https://") -> {
                try {
                    val request = DownloadManager.Request(Uri.parse(url)).apply {
                        setMimeType(effectiveMime)
                        val cookies = CookieManager.getInstance().getCookie(url)
                        if (!cookies.isNullOrBlank()) {
                            addRequestHeader("Cookie", cookies)
                        }
                        addRequestHeader("User-Agent", userAgent?.takeIf { it.isNotBlank() } ?: CHROME_UA)
                        setTitle(guessedName)
                        setDescription("Antigravity 文件下载")
                        setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, guessedName)
                    }
                    val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                    dm.enqueue(request)
                    Toast.makeText(this, "开始下载: $guessedName", Toast.LENGTH_SHORT).show()
                } catch (_: Exception) {
                    Toast.makeText(this, "下载失败，请检查存储权限或网络状态", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun sanitizeFileName(raw: String?): String {
        val cleaned = raw?.trim()
            ?.replace(Regex("""[\\/:*?"<>|\r\n]"""), "_")
            ?.takeIf { it.isNotBlank() && it != "." && it != ".." }
            ?: "antigravity_${System.currentTimeMillis()}.bin"
        return cleaned.take(120)
    }

    private fun inferMimeType(filename: String, fallbackMime: String?): String {
        val ext = filename.substringAfterLast('.', "").lowercase()
        if (ext == "apk") return "application/vnd.android.package-archive"
        if (ext.isNotEmpty()) {
            val fromMap = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            if (!fromMap.isNullOrBlank()) return fromMap
        }
        return fallbackMime?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: "application/octet-stream"
    }

    private fun saveBase64DataUrlAsync(dataUrl: String, filename: String, mimeType: String) {
        Thread {
            try {
                val commaIndex = dataUrl.indexOf(',')
                val base64Part = if (commaIndex >= 0) dataUrl.substring(commaIndex + 1) else dataUrl
                if (base64Part.length > MAX_BLOB_DOWNLOAD_BYTES * 4 / 3) {
                    runOnUiThread {
                        Toast.makeText(this, "文件过大（超过 50MB），无法直接保存", Toast.LENGTH_SHORT).show()
                    }
                    return@Thread
                }
                val bytes = Base64.decode(base64Part, Base64.DEFAULT)
                val safeName = sanitizeFileName(filename)
                val safeMime = inferMimeType(safeName, mimeType)

                var savedUri: Uri? = null
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                        put(MediaStore.Downloads.MIME_TYPE, safeMime)
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    }
                    val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: throw IllegalStateException("MediaStore insert failed")
                    contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                    } ?: throw IllegalStateException("Unable to open output stream")
                    savedUri = uri
                } else {
                    @Suppress("DEPRECATION")
                    val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                    if (!downloadsDir.exists()) downloadsDir.mkdirs()
                    val outFile = File(downloadsDir, safeName)
                    FileOutputStream(outFile).use { it.write(bytes) }
                }

                runOnUiThread {
                    NotificationHelper.showDownloadCompleteNotification(
                        context = this,
                        filename = safeName,
                        fileUri = savedUri,
                        mimeType = safeMime
                    )
                    Toast.makeText(this, "已保存到手机 Download 目录: $safeName", Toast.LENGTH_LONG).show()
                }
            } catch (_: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "保存文件失败", Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    inner class AntigravityJsBridge {

        @JavascriptInterface
        fun getNotificationPermission(): String {
            return if (NotificationHelper.hasNotificationPermission(this@MainActivity)) "granted" else "default"
        }

        @JavascriptInterface
        fun requestNotificationPermission() {
            runOnUiThread {
                if (!NotificationHelper.hasNotificationPermission(this@MainActivity) &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }

        @JavascriptInterface
        fun isSmartFallbackEnabled(): Boolean {
            return isSmartNotifyEnabled()
        }

        @JavascriptInterface
        fun isTouchComfortEnabled(): Boolean {
            return this@MainActivity.isTouchComfortEnabled()
        }

        @JavascriptInterface
        fun syncThemeColor(colorHex: String?, isDarkBg: Boolean) {
            if (!isTrustedAntigravityUrl(currentWebUrl)) return
            val trimmed = colorHex?.trim() ?: return
            if (!Regex("""^#[0-9a-fA-F]{6}$""").matches(trimmed)) return
            val parsedColor = try {
                Color.parseColor(trimmed)
            } catch (_: Exception) {
                return
            }
            if (syncedBarColor == parsedColor && syncedIsDark == isDarkBg) return
            syncedBarColor = parsedColor
            syncedIsDark = isDarkBg
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    uiState = uiState.copy(isDark = isDarkBg)
                    applyImmersiveFullScreen()
                }
            }
        }

        @JavascriptInterface
        fun openClientSettings() {
            if (!isTrustedAntigravityUrl(currentWebUrl)) return
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    openControlCenter(
                        isFirstLaunch = false,
                        expandAdvanced = false,
                        presentation = ControlCenterPresentation.SUBPAGE
                    )
                }
            }
        }

        @JavascriptInterface
        fun setNextUploadMode(mode: String?) {
            if (!isTrustedAntigravityUrl(currentWebUrl)) return
            val normalized = when (mode?.lowercase()) {
                "photos" -> "photos"
                "camera" -> "camera"
                else -> "files"
            }
            nextUploadMode = normalized
            nextUploadModeSetAt = System.currentTimeMillis()
        }

        @JavascriptInterface
        fun notify(title: String?, body: String?, tag: String?, source: String?) {
            if (!isTrustedAntigravityUrl(currentWebUrl)) return
            val src = source ?: "web_api"
            // Heuristic & task-completion notifications only fire while app is in background / unfocused
            if ((src == "dom_fallback" || src == "title_change" || src == "turn_complete") &&
                (!isAppInBackground || !isSmartNotifyEnabled())
            ) {
                return
            }
            NotificationHelper.showAlertNotification(
                context = this@MainActivity,
                rawTitle = title,
                rawBody = body,
                tag = tag
            )
        }

        @JavascriptInterface
        fun saveBase64File(dataUrl: String?, filename: String?, mimeType: String?) {
            if (!isTrustedAntigravityUrl(currentWebUrl)) return
            if (dataUrl.isNullOrBlank()) return
            saveBase64DataUrlAsync(
                dataUrl = dataUrl,
                filename = filename ?: "antigravity_download",
                mimeType = mimeType ?: "application/octet-stream"
            )
        }

        @JavascriptInterface
        fun downloadHttpFile(url: String?, filename: String?, mimeType: String?) {
            if (!isTrustedAntigravityUrl(currentWebUrl)) return
            val target = url?.trim().orEmpty()
            if (!target.startsWith("https://", ignoreCase = true) &&
                !target.startsWith("http://", ignoreCase = true)
            ) {
                return
            }
            runOnUiThread {
                handleWebDownload(
                    url = target,
                    userAgent = CHROME_UA,
                    contentDisposition = null,
                    mimeType = mimeType,
                    preferredFilename = filename
                )
            }
        }
    }

    private fun buildFileChooserIntent(fileChooserParams: WebChromeClient.FileChooserParams?): Intent {
        val rawAcceptTypes = fileChooserParams?.acceptTypes.orEmpty()
        val resolvedMimeTypes = LinkedHashSet<String>()

        for (raw in rawAcceptTypes) {
            for (token in raw.split(",")) {
                val trimmed = token.trim()
                if (trimmed.isEmpty()) continue
                if (trimmed == "*" || trimmed == "*/*") {
                    resolvedMimeTypes.clear()
                    resolvedMimeTypes.add("*/*")
                    break
                }
                if (trimmed.startsWith(".")) {
                    val ext = trimmed.removePrefix(".").lowercase()
                    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                    if (!mime.isNullOrBlank()) {
                        resolvedMimeTypes.add(mime)
                    }
                } else if (trimmed.contains("/")) {
                    resolvedMimeTypes.add(trimmed)
                }
            }
            if (resolvedMimeTypes.contains("*/*")) break
        }

        return Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            when {
                resolvedMimeTypes.isEmpty() || resolvedMimeTypes.contains("*/*") -> {
                    type = "*/*"
                }
                resolvedMimeTypes.size == 1 -> {
                    type = resolvedMimeTypes.first()
                }
                else -> {
                    type = "*/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, resolvedMimeTypes.toTypedArray())
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        webView.restoreState(savedInstanceState)
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        if (ev != null && ev.actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
            if (ev.pointerCount >= 3 && !uiState.isControlCenterVisible) {
                openControlCenter(isFirstLaunch = false)
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onStart() {
        super.onStart()
        isAppInBackground = false
        stopBackgroundStatusPolling()
        syncBackgroundFlagToWebView(false)
        if (isKeepAliveEnabled() && NotificationHelper.hasNotificationPermission(this)) {
            KeepAliveService.start(this)
        }
    }

    override fun onResume() {
        super.onResume()
        isAppInBackground = false
        stopBackgroundStatusPolling()
        webView.resumeTimers()
        syncBackgroundFlagToWebView(false)
    }

    override fun onPause() {
        super.onPause()
        isAppInBackground = true
        syncBackgroundFlagToWebView(true)
        try {
            webView.evaluateJavascript("window.__agCaptureBackgroundSnapshot && window.__agCaptureBackgroundSnapshot();", null)
        } catch (_: Exception) {}
        startBackgroundStatusPolling()
        webView.url?.let { currentUrl ->
            currentWebUrl = currentUrl
            if (currentUrl.startsWith("https://antigravity.google.com") &&
                !currentUrl.contains("/signin/") &&
                !currentUrl.contains("/oauth") &&
                !currentUrl.contains("accounts.google.com")) {
                val baseAccountUrl = if (currentUrl.contains("/u/")) {
                    val match = Regex("""(https://antigravity\.google\.com/u/\d+/)""").find(currentUrl)
                    match?.value ?: DEFAULT_TEMPLATE_URL
                } else {
                    DEFAULT_TEMPLATE_URL
                }
                saveSessionUrl(baseAccountUrl)
            }
        }
        CookieManager.getInstance().flush()
    }

    override fun onStop() {
        super.onStop()
        isAppInBackground = true
        syncBackgroundFlagToWebView(true)
        startBackgroundStatusPolling()
        CookieManager.getInstance().flush()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(splashTimeoutRunnable)
        loadCompleteHideRunnable?.let { mainHandler.removeCallbacks(it) }
        loadCompleteHideRunnable = null
        stopBackgroundStatusPolling()
        stopSplashAnimations()
        try {
            fileUploadCallback?.onReceiveValue(null)
        } catch (_: Exception) {}
        fileUploadCallback = null
        try {
            pendingWebPermissionRequest?.deny()
        } catch (_: Exception) {}
        pendingWebPermissionRequest = null
        pendingWebResources = emptyList()
        if (isFinishing) {
            KeepAliveService.stop(this)
        }
        CookieManager.getInstance().flush()
        super.onDestroy()
    }

    private fun canWebViewGoBackSafely(): Boolean {
        if (!webView.canGoBack()) return false
        val history = webView.copyBackForwardList()
        val prevIndex = history.currentIndex - 1
        if (prevIndex < 0) return false
        val prevUrl = history.getItemAtIndex(prevIndex)?.url ?: return false
        // Avoid bouncing back into stale Google OAuth/login pages
        if (prevUrl.contains("accounts.google.com") ||
            prevUrl.contains("/oauth") ||
            prevUrl.contains("/signin/")
        ) {
            return false
        }
        return true
    }

    private fun handleDoubleBackToBackground() {
        val now = System.currentTimeMillis()
        if (now - lastRootBackPressedAt < 2000L) {
            lastRootBackPressedAt = 0L
            moveTaskToBack(true)
        } else {
            lastRootBackPressedAt = now
            performLightHaptic()
            Toast.makeText(this, "再返回一次退到后台", Toast.LENGTH_SHORT).show()
        }
    }

    private fun canUsageWebViewGoBackSafely(): Boolean {
        val wv = usageDashboardWebView ?: return false
        if (!wv.canGoBack()) return false
        val list = wv.copyBackForwardList()
        val prevIndex = list.currentIndex - 1
        if (prevIndex < 0) return false
        val prevUrl = list.getItemAtIndex(prevIndex)?.url.orEmpty()
        if (prevUrl.isBlank() || prevUrl.startsWith("about:")) return false
        if (prevUrl.contains("token=", ignoreCase = true)) return false
        return true
    }

    private fun handleSmartBack() {
        if (uiState.isUsageDashboardVisible) {
            if (uiState.isUsageDashboardEditingUrl) {
                if (uiState.usageDashboardUrl.isNotBlank()) {
                    uiState = uiState.copy(isUsageDashboardEditingUrl = false)
                } else {
                    dismissUsageDashboard()
                }
                return
            }
            if (canUsageWebViewGoBackSafely()) {
                usageDashboardWebView?.goBack()
            } else {
                dismissUsageDashboard()
            }
            return
        }
        if (uiState.isControlCenterVisible) {
            if (!uiState.isFirstLaunch) {
                dismissControlCenter()
            } else {
                finish()
            }
            return
        }
        if (uiState.errorMessage != null) {
            handleDoubleBackToBackground()
            return
        }
        webView.evaluateJavascript("window.__agHandleBack ? window.__agHandleBack() : 'none'") { rawResult ->
            val result = rawResult?.trim('"') ?: "none"
            when (result) {
                "closed_modal", "clicked_back", "clicked_top_left" -> {
                    // Handled cleanly inside the web app (closed dialog or navigated back to sidebar/list)
                    lastRootBackPressedAt = 0L
                }
                "at_root" -> {
                    // Already on Home / Sidebar root — never bounce back into a closed conversation via webView.goBack()
                    handleDoubleBackToBackground()
                }
                else -> {
                    if (canWebViewGoBackSafely()) {
                        lastRootBackPressedAt = 0L
                        webView.goBack()
                    } else if (result == "has_sidebar_btn") {
                        lastRootBackPressedAt = 0L
                        webView.evaluateJavascript(
                            "window.__agOpenSidebarFallback && window.__agOpenSidebarFallback();",
                            null
                        )
                    } else {
                        // Double-back protection so an accidental edge swipe never kicks you out of the app
                        handleDoubleBackToBackground()
                    }
                }
            }
        }
    }

    override fun onKeyLongPress(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            openControlCenter(isFirstLaunch = false)
            return true
        }
        return super.onKeyLongPress(keyCode, event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            openControlCenter(isFirstLaunch = false)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }
}

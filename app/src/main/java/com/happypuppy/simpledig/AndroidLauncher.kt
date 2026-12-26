package com.happypuppy.simpledig

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.Surface
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.happypuppy.simpledig.input.EmulatorArrowKeyRemapper
import com.happypuppy.simpledig.ui.AppBuildInfo
import com.happypuppy.simpledig.ui.SafeAreaInsetsHolder

class AndroidLauncher : AndroidApplication() {
    @Volatile
    private var firstFrameRendered: Boolean = false
    private val safeAreaInsetsHolder = SafeAreaInsetsHolder()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        val splashStartMs = SystemClock.uptimeMillis()
        splashScreen.setKeepOnScreenCondition {
            !firstFrameRendered && (SystemClock.uptimeMillis() - splashStartMs) < SPLASH_MAX_HOLD_MS
        }
        super.onCreate(savedInstanceState)
        configureEdgeToEdgeDarkSystemBars()
        val config = AndroidApplicationConfiguration().apply {
            useAccelerometer = false
            useCompass = false
            useImmersiveMode = true
        }
        initialize(
            SimpleDigGdxGame(
                buildInfo = readBuildInfo(),
                onRateApp = { openPlayStore() },
                onOpenPrivacyPolicy = { openExternalUrl(SimpleDigGdxGame.PRIVACY_POLICY_URL) },
                onFirstFrameRendered = { firstFrameRendered = true },
                safeAreaInsetsHolder = safeAreaInsetsHolder,
            ),
            config,
        )
        installSafeAreaInsetsListener()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            configureEdgeToEdgeDarkSystemBars()
            window.decorView.requestApplyInsets()
        }
    }

    private fun installSafeAreaInsetsListener() {
        window.decorView.setOnApplyWindowInsetsListener { view, insets ->
            updateSafeAreaInsets(insets)
            view.onApplyWindowInsets(insets)
        }
        window.decorView.rootWindowInsets?.let { updateSafeAreaInsets(it) }
        window.decorView.requestApplyInsets()
    }

    private fun updateSafeAreaInsets(insets: WindowInsets) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val cutout = insets.getInsets(WindowInsets.Type.displayCutout())
            val gestures = insets.getInsets(WindowInsets.Type.systemGestures())
            val mandatoryGestures = insets.getInsets(WindowInsets.Type.mandatorySystemGestures())
            safeAreaInsetsHolder.leftPx = maxOf(cutout.left, gestures.left)
            safeAreaInsetsHolder.rightPx = maxOf(cutout.right, gestures.right)
            safeAreaInsetsHolder.topPx = cutout.top
            safeAreaInsetsHolder.bottomPx = maxOf(cutout.bottom, mandatoryGestures.bottom)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val cutout = insets.displayCutout
            safeAreaInsetsHolder.leftPx = cutout?.safeInsetLeft ?: 0
            safeAreaInsetsHolder.rightPx = cutout?.safeInsetRight ?: 0
            safeAreaInsetsHolder.topPx = cutout?.safeInsetTop ?: 0
            safeAreaInsetsHolder.bottomPx = cutout?.safeInsetBottom ?: 0
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val mappedCode = EmulatorArrowKeyRemapper.remapKeyCode(
            keyCode = event.keyCode,
            displayRotation = currentDisplayRotation(),
            deviceName = event.device?.name,
        )
        if (mappedCode != event.keyCode) {
            val remapped = KeyEvent(
                event.downTime,
                event.eventTime,
                event.action,
                mappedCode,
                event.repeatCount,
                event.metaState,
                event.deviceId,
                event.scanCode,
                event.flags,
                event.source,
            )
            return super.dispatchKeyEvent(remapped)
        }
        return super.dispatchKeyEvent(event)
    }

    private fun currentDisplayRotation(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display?.rotation ?: Surface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay?.rotation ?: Surface.ROTATION_0
        }

    private fun configureEdgeToEdgeDarkSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.apply {
                setSystemBarsAppearance(
                    0,
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                        WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                )
                systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                )
        }
    }

    private fun openPlayStore() {
        runOnUiThread {
            val marketIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse(SimpleDigGdxGame.playStoreMarketUri(packageName)),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                startActivity(marketIntent)
            } catch (_: ActivityNotFoundException) {
                openExternalUrl(SimpleDigGdxGame.playStoreWebUrl(packageName))
            }
        }
    }

    private fun openExternalUrl(url: String) {
        runOnUiThread {
            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                startActivity(webIntent)
            } catch (_: ActivityNotFoundException) {
                // No browser installed; ignore safely.
            }
        }
    }

    private fun readBuildInfo(): AppBuildInfo {
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0)
        }
        val vName = pkgInfo.versionName ?: "1.0.0"
        val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.versionCode.toLong()
        }
        return AppBuildInfo(
            versionName = vName,
            versionCode = vCode,
            systemReducedMotion = readSystemReducedMotion(),
            systemReducedMotionProvider = ::readSystemReducedMotion,
        )
    }

    private fun readSystemReducedMotion(): Boolean {
        val animScale = try {
            Settings.Global.getFloat(
                contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1.0f,
            )
        } catch (_: Exception) {
            1.0f
        }
        return animScale == 0f
    }

    companion object {
        private const val SPLASH_MAX_HOLD_MS = 1_200L
    }
}

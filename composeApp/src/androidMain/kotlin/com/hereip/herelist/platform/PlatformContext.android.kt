package com.hereip.herelist.platform

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner

object AndroidContextHolder {
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun requireContext(): Context =
        checkNotNull(appContext) { "AndroidContextHolder is not initialized yet." }
}

object AndroidPermissionBridge {
    @Volatile
    var requestNotificationPermissionHandler: (() -> Unit)? = null

    @Volatile
    var onPermissionResult: (() -> Unit)? = null
}

@Composable
actual fun BindPlatformContext() {
    val context = LocalContext.current
    AndroidContextHolder.init(context)
}

@Composable
actual fun SyncPlatformSystemBars(isDarkTheme: Boolean) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = findActivity(view.context)?.window ?: return@SideEffect
            // Explicitly ensure the app window never keeps the device screen awake
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            view.keepScreenOn = false
            val useLightIcons = !isDarkTheme
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val controller = window.insetsController ?: return@SideEffect
                val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                controller.setSystemBarsAppearance(if (useLightIcons) mask else 0, mask)
            } else {
                @Suppress("DEPRECATION")
                var flags = view.systemUiVisibility
                @Suppress("DEPRECATION")
                flags = if (useLightIcons) {
                    flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                } else {
                    flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
                }
                @Suppress("DEPRECATION")
                view.systemUiVisibility = flags
            }
        }
    }
}

private tailrec fun findActivity(context: Context): Activity? = when (context) {
    is Activity -> context
    is ContextWrapper -> findActivity(context.baseContext)
    else -> null
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
actual fun rememberIsAppInForeground(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = remember(context) { findActivity(context) as? LifecycleOwner }
    var inForeground by remember { mutableStateOf(true) }

    DisposableEffect(lifecycleOwner) {
        val lifecycle = lifecycleOwner?.lifecycle
        if (lifecycle == null) {
            onDispose {}
        } else {
            inForeground = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> inForeground = true
                    Lifecycle.Event.ON_STOP -> inForeground = false
                    else -> Unit
                }
            }
            lifecycle.addObserver(observer)
            onDispose { lifecycle.removeObserver(observer) }
        }
    }
    return inForeground
}

@Composable
actual fun rememberPlatformResumeTick(): Int {
    val context = LocalContext.current
    val lifecycleOwner = remember(context) { findActivity(context) as? LifecycleOwner }
    var tick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        AndroidPermissionBridge.onPermissionResult = { tick += 1 }
        val lifecycle = lifecycleOwner?.lifecycle
        if (lifecycle == null) {
            onDispose {
                AndroidPermissionBridge.onPermissionResult = null
            }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    tick += 1
                }
            }
            lifecycle.addObserver(observer)
            onDispose {
                AndroidPermissionBridge.onPermissionResult = null
                lifecycle.removeObserver(observer)
            }
        }
    }
    return tick
}

actual val isAndroidPlatform: Boolean = true

actual fun isNotificationPermissionGranted(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    val ctx = runCatching { AndroidContextHolder.requireContext() }.getOrNull() ?: return false
    return ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
}

actual fun requestNotificationPermission() {
    val handler = AndroidPermissionBridge.requestNotificationPermissionHandler
    if (handler != null) {
        handler()
        return
    }
    runCatching {
        val ctx = AndroidContextHolder.requireContext()
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
    }
}

actual fun isBatteryOptimizationIgnored(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
    val ctx = runCatching { AndroidContextHolder.requireContext() }.getOrNull() ?: return false
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
    return pm.isIgnoringBatteryOptimizations(ctx.packageName)
}

@SuppressLint("BatteryLife")
actual fun requestIgnoreBatteryOptimizations() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
    val ctx = runCatching { AndroidContextHolder.requireContext() }.getOrNull() ?: return
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
    if (pm?.isIgnoringBatteryOptimizations(ctx.packageName) == true) return

    val directStarted = runCatching {
        val intent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${ctx.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
        true
    }.getOrDefault(false)

    if (!directStarted) {
        runCatching {
            val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(fallback)
        }
    }
}

actual fun openExternalUrl(url: String) {
    runCatching {
        val ctx = AndroidContextHolder.requireContext()
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
    }
}

actual fun inspectDesktopEnvironment(): DesktopEnvironmentInfo = DesktopEnvironmentInfo()

actual fun refreshDesktopMatugenPalette() = Unit

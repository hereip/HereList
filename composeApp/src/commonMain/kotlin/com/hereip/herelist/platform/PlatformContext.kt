package com.hereip.herelist.platform

import androidx.compose.runtime.Composable

@Composable
expect fun BindPlatformContext()

@Composable
expect fun SyncPlatformSystemBars(isDarkTheme: Boolean)

@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

@Composable
expect fun rememberIsAppInForeground(): Boolean

@Composable
expect fun rememberPlatformResumeTick(): Int

expect val isAndroidPlatform: Boolean

expect fun isNotificationPermissionGranted(): Boolean

expect fun requestNotificationPermission()

expect fun isBatteryOptimizationIgnored(): Boolean

expect fun requestIgnoreBatteryOptimizations()

expect fun openExternalUrl(url: String)

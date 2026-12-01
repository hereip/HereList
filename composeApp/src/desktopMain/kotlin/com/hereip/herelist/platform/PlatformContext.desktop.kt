package com.hereip.herelist.platform

import androidx.compose.runtime.Composable
import com.hereip.herelist.player.resolveFfplayExecutable
import com.hereip.herelist.theme.DesktopMatugenThemeManager
import java.awt.Desktop
import java.net.URI

@Composable
actual fun BindPlatformContext() {
    // No-op on Desktop JVM
}

@Composable
actual fun SyncPlatformSystemBars(isDarkTheme: Boolean) {
    // No-op on Desktop JVM
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // No system back button on Desktop JVM
}

@Composable
actual fun rememberIsAppInForeground(): Boolean = true

@Composable
actual fun rememberPlatformResumeTick(): Int = 0

actual val isAndroidPlatform: Boolean = false

actual fun isNotificationPermissionGranted(): Boolean = true

actual fun requestNotificationPermission() = Unit

actual fun isBatteryOptimizationIgnored(): Boolean = true

actual fun requestIgnoreBatteryOptimizations() = Unit

actual fun inspectDesktopEnvironment(): DesktopEnvironmentInfo {
    val matugen = DesktopMatugenThemeManager.inspectStatus()
    val ffplayOk = resolveFfplayExecutable() != null
    return DesktopEnvironmentInfo(
        matugenAvailable = matugen.matugenExecutable != null,
        matugenVersion = matugen.matugenVersion,
        ffplayAvailable = ffplayOk
    )
}

actual fun refreshDesktopMatugenPalette() {
    DesktopMatugenThemeManager.requestRefresh()
}

actual fun openExternalUrl(url: String) {
    val openedDesktop = runCatching {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            Desktop.getDesktop().browse(URI(url))
            true
        } else {
            false
        }
    }.getOrDefault(false)
    if (!openedDesktop && System.getProperty("os.name").orEmpty().contains("Linux", ignoreCase = true)) {
        runCatching { ProcessBuilder("xdg-open", url).start() }
    }
}

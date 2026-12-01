package com.hereip.herelist.auth

import androidx.compose.runtime.Composable

@Composable
expect fun YouTubeSignInDialog(
    onCookiesCaptured: (cookieHeader: String, sapisid: String) -> Unit,
    onDismiss: () -> Unit
)

expect fun clearPlatformYouTubeCookies()

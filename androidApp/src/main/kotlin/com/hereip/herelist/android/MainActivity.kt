package com.hereip.herelist.android

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.hereip.herelist.App
import com.hereip.herelist.platform.AndroidContextHolder
import com.hereip.herelist.platform.AndroidPermissionBridge

class MainActivity : ComponentActivity() {
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            AndroidPermissionBridge.onPermissionResult?.invoke()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AndroidContextHolder.init(applicationContext)
        enforceNormalScreenSleepBehavior()
        AndroidPermissionBridge.requestNotificationPermissionHandler = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
        enableEdgeToEdge()
        setContent {
            App()
        }
    }

    override fun onResume() {
        super.onResume()
        enforceNormalScreenSleepBehavior()
    }

    override fun onPause() {
        enforceNormalScreenSleepBehavior()
        super.onPause()
    }

    override fun onDestroy() {
        AndroidPermissionBridge.requestNotificationPermissionHandler = null
        super.onDestroy()
    }

    private fun enforceNormalScreenSleepBehavior() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.keepScreenOn = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setTurnScreenOn(false)
            setShowWhenLocked(false)
        }
    }
}

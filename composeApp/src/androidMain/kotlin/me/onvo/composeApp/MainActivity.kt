package me.onvo.composeApp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import me.onvo.platform.push.handleNotificationTap
import me.onvo.ui.feature.notifications.LocalEnableAlerts
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import me.onvo.platform.auth.onOAuthRedirectIntent
import me.onvo.platform.system.AndroidActivityHolder

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleOAuthRedirect(intent)
        if (savedInstanceState == null) handleNotificationTap(intent)
        setContent {
            val needsPermission = remember {
                mutableStateOf(Build.VERSION.SDK_INT >= 33 &&
                    com.google.firebase.FirebaseApp.getApps(this).isNotEmpty() &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            }
            val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                needsPermission.value = false
            }
            val enable: (() -> Unit)? = if (needsPermission.value) {
                { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
            } else null
            CompositionLocalProvider(LocalEnableAlerts provides enable) { App() }
        }
    }

    override fun onResume() {
        super.onResume()
        // Surface the foreground Activity to platform services that need it
        // (AdMob interstitial show, biometric prompt).
        AndroidActivityHolder.setCurrent(this)
    }

    override fun onPause() {
        super.onPause()
        AndroidActivityHolder.setCurrent(null)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNotificationTap(intent)
        handleOAuthRedirect(intent)
    }

    private fun handleOAuthRedirect(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "onvo") {
            onOAuthRedirectIntent(data.toString())
        }
    }
}

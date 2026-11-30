package com.pawar47.scanly

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity

/**
 * The single activity.
 *
 * It extends FragmentActivity rather than ComponentActivity purely so BiometricPrompt can be
 * shown: the platform's prompt is built against a FragmentActivity, and the alternative would be
 * a second activity or a hand-rolled fingerprint callback.
 */
class MainActivity : FragmentActivity() {

    private var sharedImage: Uri? by mutableStateOf(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Installed before super.onCreate so the system splash is this app's, on Android 10 and 11
        // as well as the platform's own on 12+: the launch frame is never a blank canvas.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        sharedImage = extractSharedImage(intent)
        val container = (application as ScanlyApp).container
        setContent {
            ScanlyRoot(
                container = container,
                sharedImage = sharedImage,
                onSharedImageConsumed = { sharedImage = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        sharedImage = extractSharedImage(intent)
    }

    private fun extractSharedImage(intent: Intent?): Uri? {
        if (intent?.action != Intent.ACTION_SEND) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
        }
    }
}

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

    /**
     * A launcher shortcut asks for a destination, not a screen. The shell reads these once and
     * remembers that it did, so a rotation does not open the scanner or the picker again.
     */
    private var startWithScan: Boolean by mutableStateOf(false)
    private var startWithImport: Boolean by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Installed before super.onCreate so the system splash is this app's, on Android 10 and 11
        // as well as the platform's own on 12+: the launch frame is never a blank canvas.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        sharedImage = extractSharedImage(intent)
        startWithScan = intent?.action == ACTION_SCAN
        startWithImport = intent?.action == ACTION_IMPORT
        val container = (application as ScanlyApp).container
        setContent {
            ScanlyRoot(
                container = container,
                sharedImage = sharedImage,
                onSharedImageConsumed = { sharedImage = null },
                startWithScan = startWithScan,
                startWithImport = startWithImport,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        sharedImage = extractSharedImage(intent)
        // singleTop: a shortcut tapped while the app runs arrives here, not in onCreate.
        if (intent.action == ACTION_SCAN) startWithScan = true
        if (intent.action == ACTION_IMPORT) startWithImport = true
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

    companion object {
        /** Sent by the Scan launcher shortcut; the shell opens Google's scanner for it. */
        const val ACTION_SCAN = "com.pawar47.scanly.action.SCAN"

        /** Sent by the Import launcher shortcut; the shell opens the system file picker. */
        const val ACTION_IMPORT = "com.pawar47.scanly.action.IMPORT"
    }
}

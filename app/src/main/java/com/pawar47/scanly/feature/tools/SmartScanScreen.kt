package com.pawar47.scanly.feature.tools

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.pawar47.scanly.R
import com.pawar47.scanly.core.designsystem.ScanlyTheme
import com.pawar47.scanly.core.designsystem.components.Glyph
import com.pawar47.scanly.core.designsystem.components.SIconButton
import com.pawar47.scanly.core.designsystem.components.SLoadingRing
import com.pawar47.scanly.core.designsystem.components.SText
import com.pawar47.scanly.data.repo.ImportManager
import com.pawar47.scanly.data.scan.SmartScanner
import com.pawar47.scanly.di.AppContainer
import kotlinx.coroutines.launch

/**
 * The scan action: Google's ML Kit document scanner, opened straight away.
 *
 * There is no screen of its own here — no paragraph to read, no button to press. The scan tap lands
 * on a blank canvas for the moment the Play services task takes to answer, then Google's scanner is
 * on screen. What it returns is imported through the same [ImportManager] as the picker, so the pages
 * are an ordinary document: editable, OCR-able, exportable, redactable.
 *
 * Two things have to be handled rather than shown: a cancelled scan closes this screen, because
 * there is nothing to look at, and a device without Play services gets one line saying so, because
 * that is the only case where the scan cannot happen at all.
 */
@Composable
fun SmartScanScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onImported: (Long) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = ScanlyTheme.colors

    // Remembered across a rotation: turning the phone must not open the scanner twice.
    var started by rememberSaveable { mutableStateOf(false) }
    var unavailable by rememberSaveable { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val data = result.data
        if (result.resultCode != Activity.RESULT_OK || data == null) {
            // Cancelled in Google's scanner: close rather than leave an empty screen behind.
            onBack()
            return@rememberLauncherForActivityResult
        }
        val uris = runCatching { GmsDocumentScanningResult.fromActivityResultIntent(data) }
            .getOrNull()
            ?.pages
            .orEmpty()
            .mapNotNull { page -> page.imageUri }
        if (uris.isEmpty()) {
            onBack()
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val outcome = container.imports.importImages(uris, titlePrefix = "Scan")
            when (outcome) {
                is ImportManager.Outcome.Imported -> onImported(outcome.documentId)
                is ImportManager.Outcome.Failed -> onBack()
            }
        }
    }

    val start: () -> Unit = {
        val activity = context.findActivity()
        if (activity == null) {
            unavailable = true
        } else {
            runCatching { SmartScanner.startIntent(activity) }
                .onSuccess { task ->
                    task.addOnSuccessListener { intentSender ->
                        launcher.launch(IntentSenderRequest.Builder(intentSender).build())
                    }.addOnFailureListener {
                        // No Play services, or one too old to carry the scanner.
                        unavailable = true
                    }
                }
                .onFailure { unavailable = true }
        }
    }

    LaunchedEffect(Unit) {
        if (!started) {
            started = true
            start()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas),
        contentAlignment = Alignment.Center,
    ) {
        if (unavailable) {
            Column(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(ScanlyTheme.spacing.page),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(ScanlyTheme.spacing.md),
            ) {
                SText(
                    text = stringResource(R.string.smart_scan_failed),
                    style = ScanlyTheme.typography.body,
                    color = colors.inkSecondary,
                )
                SIconButton(
                    glyph = Glyph.Back,
                    contentDescription = stringResource(R.string.cd_back),
                    onClick = onBack,
                )
            }
        } else {
            SLoadingRing(size = 32.dp)
        }
    }
}

/** The Activity behind a Compose context, which may be wrapped. */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

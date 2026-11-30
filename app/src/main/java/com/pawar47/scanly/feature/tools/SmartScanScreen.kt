package com.pawar47.scanly.feature.tools

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.pawar47.scanly.core.designsystem.components.SPrimaryButton
import com.pawar47.scanly.core.designsystem.components.SText
import com.pawar47.scanly.data.repo.ImportManager
import com.pawar47.scanly.data.scan.SmartScanner
import com.pawar47.scanly.di.AppContainer
import kotlinx.coroutines.launch

/**
 * The ML Kit smart-scan flow, and the app's default scan action.
 *
 * Google's scanner is the default because a trained model does the work classical geometry cannot:
 * it finds the page, crops it, straightens it and cleans the paper, and the user can fix its
 * suggestions before it finishes. Scanly's own viewfinder is still there — for the live overlay,
 * the coaching, the automatic shutter and the devices Play services refuses — and it is where this
 * screen sends the user when the flow cannot start at all.
 *
 * Everything it returns is imported through the same [ImportManager] as the picker, so the result
 * is an ordinary document: editable, OCR-able, exportable, redactable.
 */
@Composable
fun SmartScanScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onImported: (Long) -> Unit,
    /** Opens Google's flow the moment the screen appears, which is what the scan action wants. */
    autoStart: Boolean = false,
    /**
     * Where to go when Google's scanner cannot run on this device. `null` shows the reason in
     * place instead, which is what a screen the user opened on purpose should do.
     */
    onFallback: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = ScanlyTheme.colors
    val spacing = ScanlyTheme.spacing

    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val data = result.data
        if (result.resultCode != Activity.RESULT_OK || data == null) {
            busy = false
            return@rememberLauncherForActivityResult
        }
        val scanned = runCatching { GmsDocumentScanningResult.fromActivityResultIntent(data) }
            .getOrNull()
        val uris = scanned?.pages.orEmpty().mapNotNull { page -> page.imageUri }
        if (uris.isEmpty()) {
            busy = false
            failed = true
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val outcome = container.imports.importImages(uris, titlePrefix = "Smart scan")
            busy = false
            when (outcome) {
                is ImportManager.Outcome.Imported -> onImported(outcome.documentId)
                is ImportManager.Outcome.Failed -> failed = true
            }
        }
    }

    /**
     * What to do when Google's scanner cannot run here at all.
     *
     * Because this is the default scan action, a device without Play services must not be left on a
     * screen that cannot do the job: the caller hands back the own viewfinder. Only a caller with
     * nowhere to go shows the failure in place.
     */
    val cannotStart: () -> Unit = {
        busy = false
        val fallback = onFallback
        if (fallback != null) fallback() else failed = true
    }

    val startScan: () -> Unit = {
        val activity = context.findActivity()
        if (activity == null) {
            cannotStart()
        } else {
            busy = true
            failed = false
            runCatching { SmartScanner.startIntent(activity) }
                .onSuccess { task ->
                    task.addOnSuccessListener { intentSender ->
                        launcher.launch(IntentSenderRequest.Builder(intentSender).build())
                    }.addOnFailureListener {
                        // No Play services, or a Play services too old to carry the scanner.
                        cannotStart()
                    }
                }
                .onFailure { cannotStart() }
        }
    }

    // Started once, and remembered across a rotation: turning the phone must not reopen the
    // scanner on top of the page the user is already reviewing.
    var autoStarted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(autoStart) {
        if (autoStart && !autoStarted) {
            autoStarted = true
            startScan()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = spacing.page),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SIconButton(
                glyph = Glyph.Back,
                contentDescription = stringResource(R.string.cd_back),
                onClick = onBack,
            )
            SText(
                text = stringResource(R.string.smart_scan_title),
                style = ScanlyTheme.typography.bodyStrong,
                color = colors.ink,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = spacing.sm),
            )
            if (busy) SLoadingRing(size = 20.dp)
        }

        Spacer(Modifier.height(spacing.lg))

        SText(
            text = stringResource(R.string.smart_scan_body),
            style = ScanlyTheme.typography.body,
            color = colors.inkSecondary,
        )

        Spacer(Modifier.height(spacing.lg))

        SPrimaryButton(
            text = stringResource(R.string.smart_scan_start),
            onClick = startScan,
            enabled = !busy,
            loading = busy,
        )

        if (failed) {
            Spacer(Modifier.height(spacing.md))
            SText(
                text = stringResource(R.string.smart_scan_failed),
                style = ScanlyTheme.typography.caption,
                color = colors.danger,
            )
        }

        Spacer(Modifier.height(spacing.lg))

        SText(
            text = stringResource(R.string.smart_scan_privacy),
            style = ScanlyTheme.typography.caption,
            color = colors.inkTertiary,
        )

        Spacer(Modifier.height(spacing.xl))
    }
}

/** The Activity behind a Compose context, which may be wrapped. */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

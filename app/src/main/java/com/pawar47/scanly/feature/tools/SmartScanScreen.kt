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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
 * The ML Kit smart-scan flow.
 *
 * Scanly's own viewfinder is the default because it is the only way to have live detection,
 * coaching, auto-capture and the frame-quality gate. This screen exists for the cases where a
 * trained model simply does better than classical geometry — a page with a stain, a finger across
 * a corner, a curled receipt — and it says plainly what it is and what it needs.
 *
 * Everything it returns is imported through the same [ImportManager] as the picker, so the result
 * is an ordinary document: editable, OCR-able, exportable, redactable.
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

    val startScan: () -> Unit = {
        val activity = context.findActivity()
        if (activity == null) {
            failed = true
        } else {
            busy = true
            failed = false
            runCatching { SmartScanner.startIntent(activity) }
                .onSuccess { task ->
                    task.addOnSuccessListener { intentSender ->
                        launcher.launch(IntentSenderRequest.Builder(intentSender).build())
                    }.addOnFailureListener {
                        // No Play services, or a Play services too old to carry the scanner.
                        busy = false
                        failed = true
                    }
                }
                .onFailure {
                    busy = false
                    failed = true
                }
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

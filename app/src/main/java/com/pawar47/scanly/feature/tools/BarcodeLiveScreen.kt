package com.pawar47.scanly.feature.tools

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pawar47.scanly.R
import com.pawar47.scanly.core.designsystem.ScanlyTheme
import com.pawar47.scanly.core.designsystem.components.Glyph
import com.pawar47.scanly.core.designsystem.components.SEmptyState
import com.pawar47.scanly.core.designsystem.components.SGhostButton
import com.pawar47.scanly.core.designsystem.components.SLoadingRing
import com.pawar47.scanly.core.designsystem.components.SSheet
import com.pawar47.scanly.core.designsystem.components.SText
import com.pawar47.scanly.core.designsystem.components.ScanlyIcon
import com.pawar47.scanly.core.imaging.BitmapIo
import com.pawar47.scanly.data.tools.BarcodeReader
import com.pawar47.scanly.feature.scanner.CameraSession
import java.io.File
import kotlinx.coroutines.launch

/**
 * Reads a code with the rear camera.
 *
 * The camera is used as a viewfinder and a shutter, not as a video stream: a captured still is
 * decoded and handed to the same [BarcodeReader] the rest of the app uses, so one code path
 * decides what a code is and nothing needs the experimental camera frame accessor.
 */
@Composable
fun BarcodeLiveScreen(
    reader: BarcodeReader,
    onBack: () -> Unit,
) {
    val colors = ScanlyTheme.colors
    val spacing = ScanlyTheme.spacing
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted -> hasPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    var codes by remember { mutableStateOf<List<BarcodeReader.Detected>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var flashOn by remember { mutableStateOf(false) }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val session = remember {
        CameraSession(
            context = context,
            lifecycleOwner = lifecycleOwner,
            // The barcode viewfinder wants the camera and the shutter, not the page detector or the
            // frame-quality coaching, so the analysis result is discarded unread.
            onDetection = { _, _, _ -> },
            onCameraError = { failed = true },
        )
    }

    DisposableEffect(hasPermission) {
        if (hasPermission) session.attach(previewView)
        onDispose { session.detach() }
    }
    DisposableEffect(Unit) {
        onDispose { session.release() }
    }

    val readCode: () -> Unit = {
        if (!busy && hasPermission) {
            scope.launch {
                busy = true
                failed = false
                codes = emptyList()
                val target = File(context.cacheDir, "scanly_code_${System.currentTimeMillis()}.jpg")
                val saved = session.capture(
                    target,
                    if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF,
                )
                if (!saved) {
                    target.delete()
                    busy = false
                    failed = true
                    return@launch
                }
                val bitmap = BitmapIo.decodeFile(target, 2400)
                target.delete()
                val found = if (bitmap == null) {
                    emptyList()
                } else {
                    try {
                        reader.read(bitmap)
                    } finally {
                        bitmap.recycle()
                    }
                }
                busy = false
                if (found.isEmpty()) failed = true else codes = found
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (hasPermission) {
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        } else {
            Box(modifier = Modifier.fillMaxSize().background(colors.canvas)) {
                SEmptyState(
                    glyph = Glyph.Camera,
                    title = stringResource(R.string.scanner_permission_title),
                    body = stringResource(R.string.scanner_permission_body),
                    actionLabel = stringResource(R.string.scanner_allow_camera),
                    onAction = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    secondaryActionLabel = stringResource(R.string.scanner_open_settings),
                    onSecondaryAction = {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        )
                        context.startActivity(intent)
                    },
                )
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = spacing.lg, vertical = spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChromeButton(
                glyph = Glyph.Close,
                description = stringResource(R.string.cd_close),
                selected = false,
                onClick = onBack,
            )
            Spacer(Modifier.weight(1f))
            if (hasPermission) {
                ChromeButton(
                    glyph = if (flashOn) Glyph.Flash else Glyph.FlashOff,
                    description = stringResource(R.string.scanner_flash),
                    selected = flashOn,
                    onClick = {
                        val next = !flashOn
                        if (session.toggleTorch(next) || !next) flashOn = next
                    },
                )
                Spacer(Modifier.width(spacing.sm))
                ChromeButton(
                    glyph = Glyph.FlipCamera,
                    description = stringResource(R.string.scanner_switch_camera),
                    selected = false,
                    onClick = { session.switchCamera() },
                )
            }
        }

        if (hasPermission) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = spacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SText(
                    text = stringResource(R.string.tools_code_hint),
                    style = ScanlyTheme.typography.caption,
                    color = Color.White.copy(alpha = 0.8f),
                )
                if (failed) {
                    Spacer(Modifier.height(spacing.sm))
                    SText(
                        text = stringResource(R.string.tools_no_codes),
                        style = ScanlyTheme.typography.caption,
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(ScanlyTheme.radii.sm))
                            .background(colors.danger)
                            .padding(horizontal = spacing.md, vertical = spacing.xs),
                    )
                }
                Spacer(Modifier.height(spacing.md))
                Box(
                    modifier = Modifier
                        .size(78.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = !busy,
                            onClick = readCode,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .background(Color.White),
                    )
                    if (busy) SLoadingRing(size = 30.dp, color = Color.Black)
                }
            }
        }
    }

    if (codes.isNotEmpty()) {
        SSheet(onDismiss = { codes = emptyList() }) {
            SText(
                text = stringResource(R.string.tools_codes_title),
                style = ScanlyTheme.typography.section,
                modifier = Modifier.padding(horizontal = spacing.xl),
            )
            Spacer(Modifier.height(spacing.sm))
            codes.forEach { code ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.xl, vertical = spacing.sm),
                ) {
                    SText(
                        text = code.format,
                        style = ScanlyTheme.typography.overline,
                        color = colors.inkTertiary,
                    )
                    SText(
                        text = code.value,
                        style = ScanlyTheme.typography.body,
                        color = colors.ink,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        SGhostButton(
                            text = stringResource(R.string.action_copy),
                            onClick = {
                                val clipboard = context.getSystemService(ClipboardManager::class.java)
                                clipboard?.setPrimaryClip(ClipData.newPlainText(code.format, code.value))
                            },
                            tint = colors.inkSecondary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(spacing.lg))
        }
    }
}

@Composable
private fun ChromeButton(
    glyph: Glyph,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = ScanlyTheme.colors
    Box(
        modifier = Modifier
            // 48dp: the design system's minimum touch target, matching the scanner's chrome.
            .size(48.dp)
            .clip(CircleShape)
            .background(if (selected) colors.accent else Color.Black.copy(alpha = 0.42f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        ScanlyIcon(
            glyph = glyph,
            contentDescription = description,
            tint = if (selected) colors.onAccent else Color.White,
            size = 21.dp,
        )
    }
}

package com.pawar47.scanly.feature.scanner

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.camera.core.ImageCapture
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pawar47.scanly.R
import com.pawar47.scanly.domain.scanner.CaptureGuide
import com.pawar47.scanly.domain.scanner.CaptureMode
import com.pawar47.scanly.domain.scanner.Coaching
import com.pawar47.scanly.core.designsystem.ScanlyTheme
import com.pawar47.scanly.core.designsystem.components.Glyph
import com.pawar47.scanly.core.designsystem.components.SAlertDialog
import com.pawar47.scanly.core.designsystem.components.SEmptyState
import com.pawar47.scanly.core.designsystem.components.SListItem
import com.pawar47.scanly.core.designsystem.components.SLoadingRing
import com.pawar47.scanly.core.designsystem.components.SPill
import com.pawar47.scanly.core.designsystem.components.SPrimaryButton
import com.pawar47.scanly.core.designsystem.components.SSheet
import com.pawar47.scanly.core.designsystem.components.SText
import com.pawar47.scanly.core.designsystem.components.ScanlyIcon
import com.pawar47.scanly.core.ui.FileImage
import com.pawar47.scanly.di.AppContainer
import com.pawar47.scanly.domain.imaging.DocumentDetector
import com.pawar47.scanly.domain.model.PointF2
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import java.io.File

/**
 * The scanning surface.
 *
 * The preview is CameraX, the overlay draws the live detected page, and capture happens
 * either on the shutter or automatically once the page has been steady for 500 ms. Every
 * captured page is processed and written to the library immediately.
 */
@Composable
fun ScannerScreen(
    container: AppContainer,
    onClose: () -> Unit,
    onOpenDocument: (Long, Long) -> Unit,
    viewModel: ScannerViewModel = viewModel(factory = ScannerViewModel.factory(container)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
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
            onDetection = { detection, aspect, quality ->
                viewModel.onFrame(detection, aspect, quality)
            },
            onCameraError = { message -> viewModel.onCameraError(message) },
            // The same instance the still uses, so the outline on the preview and the crop of the
            // saved page come from one model and one arbitration rule.
            model = container.modelDetector,
        )
    }

    DisposableEffect(hasPermission) {
        if (hasPermission) session.attach(previewView)
        onDispose { session.detach() }
    }
    DisposableEffect(Unit) {
        onDispose { session.release() }
    }

    // The camera's own low-light boost, asked for only when the frames say the room is dim. It is
    // a no-op on every device without the capability, which is most of them.
    LaunchedEffect(state.lowLight) {
        session.setLowLightBoost(state.lowLight)
    }

    // The camera's night extension is bound at the session level, so it is applied here; the session
    // refuses it, with a stated reason, on a device or a lens that has none.
    LaunchedEffect(state.nightMode) {
        session.setNightMode(state.nightMode)
    }

    LaunchedEffect(state.hdrMode) {
        session.setHdrMode(state.hdrMode)
    }

    var linearZoom by remember { mutableFloatStateOf(0f) }

    // Where the last tap focused, drawn as a ring that fades: without it a tap on a page that was
    // already sharp says nothing, and the user cannot tell a focus from a missed touch.
    var focusRing by remember { mutableStateOf<Offset?>(null) }
    LaunchedEffect(focusRing) {
        if (focusRing != null) {
            delay(FOCUS_RING_MS)
            focusRing = null
        }
    }

    val capturePage: () -> Unit = {
        // The lock is taken here — synchronously, before anything is launched — so a second shutter
        // press or a second automatic request cannot start a capture while one is in flight. It
        // used to be taken inside saveCapture, which only runs after the JPEG exists.
        if (hasPermission && viewModel.beginCapture()) {
            // Nothing analysed before the shutter may reach the detector after it.
            session.setAnalysisEnabled(false)
            scope.launch {
                val target = File(context.cacheDir, "scanly_capture_${System.currentTimeMillis()}.jpg")
                val flashMode = if (state.flashOn) {
                    ImageCapture.FLASH_MODE_ON
                } else {
                    ImageCapture.FLASH_MODE_OFF
                }
                try {
                    if (session.capture(target, flashMode)) {
                        // saveCapture processes and saves the still, then releases the lock.
                        viewModel.saveCapture(target)
                    } else {
                        target.delete()
                        viewModel.abortCapture()
                        viewModel.onCameraError(context.getString(R.string.scanner_capture_failed))
                    }
                } catch (cancellation: CancellationException) {
                    target.delete()
                    viewModel.abortCapture()
                    throw cancellation
                } catch (error: Exception) {
                    target.delete()
                    viewModel.abortCapture()
                    viewModel.onCameraError(context.getString(R.string.scanner_capture_failed))
                } finally {
                    // Detection resumes on the next frame, with the throttle cleared, so the
                    // preview and the outline come back from the scene in front of the camera.
                    session.setAnalysisEnabled(true)
                }
            }
        }
    }
    val latestCapture by rememberUpdatedState(capturePage)

    LaunchedEffect(Unit) {
        viewModel.autoCaptureRequests.collect { latestCapture() }
    }

    var flashAlpha by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(state.flashAt) {
        if (state.flashAt > 0L) {
            flashAlpha = 0.8f
            animate(initialValue = 0f, targetValue = 1f, animationSpec = tween(240)) { fraction, _ ->
                flashAlpha = 0.8f * (1f - fraction)
            }
        }
    }

    var showExitSheet by remember { mutableStateOf(false) }
    var pageActionTarget by remember { mutableStateOf<ScannedPage?>(null) }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (hasPermission) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, _, zoom, _ ->
                            linearZoom = (linearZoom + (1f - zoom) * 0.6f).coerceIn(0f, 1f)
                            session.setLinearZoom(linearZoom)
                        }
                    }
                    .pointerInput(Unit) {
                        // Focus and meter where the finger lands: the far side of a page held at an
                        // angle is the part that comes out soft, and it is never the frame's centre.
                        detectTapGestures { position ->
                            if (session.focusAt(position.x, position.y)) {
                                focusRing = position
                            }
                        }
                    },
            )
            DetectionOverlay(
                detection = state.detection,
                aspect = state.frameAspect,
                ready = state.readyToCapture,
                modifier = Modifier.fillMaxSize(),
            )
            ModeGuide(
                mode = state.mode,
                aspect = state.frameAspect,
                modifier = Modifier.fillMaxSize(),
            )
            GridGuides(modifier = Modifier.fillMaxSize())

            val ring = focusRing
            if (ring != null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.9f),
                        radius = 26.dp.toPx(),
                        center = ring,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                    drawCircle(color = Color.White, radius = 3.dp.toPx(), center = ring)
                }
            }
        } else {
            CameraPermissionPanel(
                onRequest = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                onOpenSettings = {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    )
                    context.startActivity(intent)
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Top controls
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = ScanlyTheme.spacing.lg, vertical = ScanlyTheme.spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CameraChromeButton(
                glyph = Glyph.Close,
                description = stringResource(R.string.cd_close),
                onClick = {
                    if (state.pages.isEmpty()) onClose() else showExitSheet = true
                },
            )
            Spacer(Modifier.width(ScanlyTheme.spacing.sm))
            // The brief's privacy rule, made visible rather than buried in Settings: everything
            // this screen does happens on the device, and there is no upload to turn on.
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.42f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                SText(
                    text = stringResource(R.string.scanner_on_device),
                    style = ScanlyTheme.typography.caption,
                    color = Color.White.copy(alpha = 0.85f),
                )
            }
            Spacer(Modifier.weight(1f))
            if (hasPermission) {
                CameraChromeButton(
                    glyph = if (state.flashOn) Glyph.Flash else Glyph.FlashOff,
                    description = stringResource(R.string.scanner_flash),
                    selected = state.flashOn,
                    onClick = {
                        val next = !state.flashOn
                        if (session.toggleTorch(next) || !next) viewModel.setFlash(next)
                    },
                )
                Spacer(Modifier.width(ScanlyTheme.spacing.sm))
                // The still path: a vendor extension combines a burst into one cleaner image, which is
                // what low-light boost cannot do because it must keep a live stream going.
                SPill(
                    text = stringResource(R.string.scanner_night),
                    selected = state.nightMode,
                    onClick = { viewModel.setNightMode(!state.nightMode) },
                )
                Spacer(Modifier.width(ScanlyTheme.spacing.sm))
                SPill(
                    text = stringResource(R.string.scanner_hdr),
                    selected = state.hdrMode,
                    onClick = { viewModel.setHdrMode(!state.hdrMode) },
                )
                Spacer(Modifier.width(ScanlyTheme.spacing.sm))
                SPill(
                    text = stringResource(
                        if (state.autoCapture) R.string.scanner_auto else R.string.scanner_manual,
                    ),
                    selected = state.autoCapture,
                    onClick = { viewModel.setAutoCapture(!state.autoCapture) },
                )
                Spacer(Modifier.width(ScanlyTheme.spacing.sm))
                CameraChromeButton(
                    glyph = Glyph.FlipCamera,
                    description = stringResource(R.string.scanner_switch_camera),
                    onClick = { session.switchCamera() },
                )
            }
        }

        // Bottom controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = ScanlyTheme.spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (hasPermission) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = ScanlyTheme.spacing.xl,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(ScanlyTheme.spacing.sm),
                ) {
                    items(CaptureMode.entries.size) { index ->
                        val mode = CaptureMode.entries[index]
                        SPill(
                            text = modeLabel(mode),
                            selected = state.mode == mode,
                            onClick = { viewModel.setMode(mode) },
                        )
                    }
                }
                if (state.mode == CaptureMode.IdCard) {
                    Spacer(Modifier.height(ScanlyTheme.spacing.xs))
                    SText(
                        text = stringResource(R.string.scanner_id_note),
                        style = ScanlyTheme.typography.caption,
                        color = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.padding(horizontal = ScanlyTheme.spacing.xl),
                    )
                }
                Spacer(Modifier.height(ScanlyTheme.spacing.sm))
            }

            if (state.pages.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = ScanlyTheme.spacing.xl,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(ScanlyTheme.spacing.sm),
                ) {
                    items(state.pages, key = { it.pageId }) { page ->
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(10.dp))
                                // Tap opens the capture for review in the editor, which is the
                                // step the brief's workflow puts after auto-crop and enhancement;
                                // removing a page is the deliberate long press.
                                .pointerInput(page.pageId) {
                                    detectTapGestures(
                                        onTap = {
                                            val documentId = viewModel.documentIdOrNull()
                                            if (documentId != null) onOpenDocument(documentId, page.pageId)
                                        },
                                        onLongPress = { pageActionTarget = page },
                                    )
                                },
                        ) {
                            FileImage(
                                path = page.thumbnailPath,
                                contentDescription = stringResource(R.string.cd_document_thumbnail),
                                modifier = Modifier.fillMaxSize(),
                                maxDimension = 200,
                                shape = RoundedCornerShape(10.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(ScanlyTheme.spacing.md))
            }

            // A blank page is kept, not dropped: a divider or a back side can be deliberate. The line
            // says what was noticed and how to redo it, which is the whole of the intervention.
            if (state.pages.lastOrNull()?.blank == true) {
                SText(
                    text = stringResource(R.string.scanner_blank_page),
                    style = ScanlyTheme.typography.caption,
                    color = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.padding(horizontal = ScanlyTheme.spacing.xl),
                )
                Spacer(Modifier.height(ScanlyTheme.spacing.xs))
            }

            if (hasPermission) {
                // Detection, readiness and the frame's own quality are separate signals: the
                // outline says a page is there, the accent says it is confident enough to be taken
                // on its own, and this line says the one thing that would get it there — which may
                // be the light rather than the page.
                if (state.autoCapture && !state.busy) {
                    val hint = coachingHint(state.coaching)
                    if (hint != null) {
                        SText(
                            text = stringResource(hint),
                            style = ScanlyTheme.typography.caption,
                            color = if (state.readyToCapture) {
                                ScanlyTheme.colors.accent
                            } else {
                                Color.White.copy(alpha = 0.8f)
                            },
                        )
                        Spacer(Modifier.height(ScanlyTheme.spacing.xs))
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ScanlyTheme.spacing.xl),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(modifier = Modifier.width(96.dp)) {
                        if (state.pages.isNotEmpty()) {
                            SText(
                                text = stringResource(R.string.scanner_pages_taken, state.pages.size),
                                style = ScanlyTheme.typography.caption,
                                color = Color.White.copy(alpha = 0.85f),
                            )
                        }
                    }

                    ShutterButton(
                        busy = state.busy,
                        enabled = hasPermission,
                        onClick = capturePage,
                    )

                    Box(modifier = Modifier.width(96.dp), contentAlignment = Alignment.CenterEnd) {
                        if (state.pages.isNotEmpty()) {
                            SPrimaryButton(
                                text = stringResource(R.string.scanner_done),
                                onClick = {
                                    val id = viewModel.documentIdOrNull()
                                    if (id != null) {
                                        state.pages.lastOrNull()?.let { page -> onOpenDocument(id, page.pageId) }
                                            ?: onClose()
                                    } else {
                                        onClose()
                                    }
                                },
                                enabled = !state.busy,
                            )
                        }
                    }
                }
            } else {
                SText(
                    text = stringResource(R.string.scanner_alignment_hint),
                    style = ScanlyTheme.typography.caption,
                    color = Color.White.copy(alpha = 0.7f),
                )
            }
        }

        if (state.busy) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(ScanlyTheme.radii.md))
                    .background(Color.Black.copy(alpha = 0.62f))
                    .padding(horizontal = ScanlyTheme.spacing.xl, vertical = ScanlyTheme.spacing.lg),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SLoadingRing(color = Color.White)
                    Spacer(Modifier.width(ScanlyTheme.spacing.md))
                    SText(
                        text = stringResource(R.string.scanner_processing),
                        style = ScanlyTheme.typography.caption,
                        color = Color.White,
                    )
                }
            }
        }

        if (state.error != null) {
            val message = state.error
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 72.dp, start = ScanlyTheme.spacing.xl, end = ScanlyTheme.spacing.xl)
                    .clip(RoundedCornerShape(ScanlyTheme.radii.sm))
                    .background(ScanlyTheme.colors.danger)
                    .padding(horizontal = ScanlyTheme.spacing.lg, vertical = ScanlyTheme.spacing.md),
            ) {
                SText(
                    text = message ?: "",
                    style = ScanlyTheme.typography.caption,
                    color = Color.White,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { viewModel.clearError() },
                    ),
                )
            }
        }

        // Capture feedback flash
        if (flashAlpha > 0.01f) {
            Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flashAlpha)))
        }
    }

    if (showExitSheet) {
        SSheet(onDismiss = { showExitSheet = false }) {
            Column(modifier = Modifier.padding(bottom = ScanlyTheme.spacing.sm)) {
                SText(
                    text = stringResource(R.string.scanner_exit_title),
                    style = ScanlyTheme.typography.section,
                    modifier = Modifier.padding(horizontal = ScanlyTheme.spacing.xl),
                )
                Spacer(Modifier.height(ScanlyTheme.spacing.xs))
                SText(
                    text = stringResource(R.string.scanner_exit_body),
                    style = ScanlyTheme.typography.caption,
                    color = ScanlyTheme.colors.inkSecondary,
                    modifier = Modifier.padding(horizontal = ScanlyTheme.spacing.xl),
                )
                Spacer(Modifier.height(ScanlyTheme.spacing.sm))
                SListItem(
                    title = stringResource(R.string.scanner_keep_pages),
                    glyph = Glyph.CheckCircle,
                    onClick = {
                        showExitSheet = false
                        viewModel.documentIdOrNull()?.let { id ->
                            state.pages.lastOrNull()?.let { page -> onOpenDocument(id, page.pageId) } ?: onClose()
                        } ?: onClose()
                    },
                )
                SListItem(
                    title = stringResource(R.string.scanner_discard_pages),
                    glyph = Glyph.Trash,
                    tint = ScanlyTheme.colors.danger,
                    onClick = {
                        showExitSheet = false
                        viewModel.discard()
                        onClose()
                    },
                )
            }
        }
    }

    val actionTarget = pageActionTarget
    if (actionTarget != null) {
        SAlertDialog(
            title = stringResource(R.string.scanner_page_actions),
            message = stringResource(R.string.scanner_remove_page),
            confirmLabel = stringResource(R.string.scanner_remove_page),
            onConfirm = {
                scope.launch { viewModel.retake(actionTarget.pageId) }
                pageActionTarget = null
            },
            onDismiss = { pageActionTarget = null },
            destructive = true,
        )
    }
}

@Composable
private fun CameraChromeButton(
    glyph: Glyph,
    description: String,
    onClick: () -> Unit,
    selected: Boolean = false,
) {
    Box(
        modifier = Modifier
            // 48dp: the design system's minimum touch target. The glyph inside stays 21dp, so the
            // control changes only in how easy it is to hit.
            .size(48.dp)
            .clip(CircleShape)
            .background(if (selected) ScanlyTheme.colors.accent else Color.Black.copy(alpha = 0.42f))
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
            tint = if (selected) ScanlyTheme.colors.onAccent else Color.White,
            size = 21.dp,
        )
    }
}

@Composable
private fun ShutterButton(busy: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(78.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.22f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled && !busy,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = if (enabled) 1f else 0.45f)),
        )
        if (busy) SLoadingRing(size = 30.dp, color = Color.Black)
    }
}

@Composable
private fun DetectionOverlay(
    detection: DocumentDetector.Detection?,
    aspect: Float,
    ready: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = ScanlyTheme.colors.accent
    // The outline only takes the accent colour once the page is confident enough for the
    // automatic path. A shape that is merely visible stays white, so "found" and "ready to be
    // taken" are not the same signal on screen.
    val outline = if (ready) accent else Color.White.copy(alpha = 0.85f)
    Canvas(modifier = modifier) {
        val result = detection ?: return@Canvas
        val viewAspect = size.width / size.height
        val drawWidth: Float
        val drawHeight: Float
        if (aspect > viewAspect) {
            drawHeight = size.height
            drawWidth = drawHeight * aspect
        } else {
            drawWidth = size.width
            drawHeight = drawWidth / aspect
        }
        val offsetX = (size.width - drawWidth) / 2f
        val offsetY = (size.height - drawHeight) / 2f
        fun map(point: PointF2) = Offset(offsetX + point.x * drawWidth, offsetY + point.y * drawHeight)

        val points = result.quad.points.map { map(it) }
        val quadPath = Path().apply {
            moveTo(points[0].x, points[0].y)
            lineTo(points[1].x, points[1].y)
            lineTo(points[2].x, points[2].y)
            lineTo(points[3].x, points[3].y)
            close()
        }
        val outside = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, size))
            addPath(quadPath)
        }
        drawPath(outside, Color.Black.copy(alpha = 0.22f))
        drawPath(
            path = quadPath,
            color = outline,
            style = Stroke(width = 2.5.dp.toPx(), join = StrokeJoin.Round),
        )
        points.forEach { point ->
            drawCircle(color = outline, radius = 4.5.dp.toPx(), center = point)
            drawCircle(
                color = if (ready) Color.White else Color.Black.copy(alpha = 0.35f),
                radius = 2.dp.toPx(),
                center = point,
            )
        }
    }
}

@Composable
private fun GridGuides(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val color = Color.White.copy(alpha = 0.12f)
        val step = size.width / 3f
        var index = 1
        while (index < 3) {
            drawLine(color, Offset(step * index, 0f), Offset(step * index, size.height), 1f)
            drawLine(color, Offset(0f, step * index), Offset(size.width, step * index), 1f)
            index++
        }
    }
}

@Composable
private fun CameraPermissionPanel(
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.background(ScanlyTheme.colors.canvas),
        contentAlignment = Alignment.Center,
    ) {
        SEmptyState(
            glyph = Glyph.Camera,
            title = stringResource(R.string.scanner_permission_title),
            body = stringResource(R.string.scanner_permission_body),
            actionLabel = stringResource(R.string.scanner_allow_camera),
            onAction = onRequest,
            secondaryActionLabel = stringResource(R.string.scanner_open_settings),
            onSecondaryAction = onOpenSettings,
        )
    }
}


/** Dashed outline for the current capture mode; the plain document mode draws none. */
@Composable
private fun ModeGuide(mode: CaptureMode, aspect: Float, modifier: Modifier = Modifier) {
    if (mode == CaptureMode.Document) return
    val accent = ScanlyTheme.colors.accent
    Canvas(modifier = modifier) {
        val frame = modeFrameRect(size, aspect)
        if (frame.width <= 0f || frame.height <= 0f) return@Canvas
        val guide = CaptureGuide.box(mode, aspect)
        drawRoundRect(
            color = accent.copy(alpha = 0.9f),
            topLeft = androidx.compose.ui.geometry.Offset(
                frame.left + guide.left * frame.width,
                frame.top + guide.top * frame.height,
            ),
            size = androidx.compose.ui.geometry.Size(
                guide.width * frame.width,
                guide.height * frame.height,
            ),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(14.dp.toPx()),
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 2.dp.toPx(),
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                    floatArrayOf(16f, 12f),
                ),
            ),
        )
    }
}

/** Where the camera frame lands inside the preview box, matching FILL_CENTER cropping. */
private fun modeFrameRect(
    size: androidx.compose.ui.geometry.Size,
    aspect: Float,
): androidx.compose.ui.geometry.Rect {
    if (size.width <= 0f || size.height <= 0f || aspect <= 0f) {
        return androidx.compose.ui.geometry.Rect.Zero
    }
    val viewAspect = size.width / size.height
    return if (aspect > viewAspect) {
        val height = size.width / aspect
        val top = (size.height - height) / 2f
        androidx.compose.ui.geometry.Rect(0f, top, size.width, top + height)
    } else {
        val width = size.height * aspect
        val left = (size.width - width) / 2f
        androidx.compose.ui.geometry.Rect(left, 0f, left + width, size.height)
    }
}

/**
 * The one thing the user should do next, or null when there is nothing useful to say.
 *
 * One line rather than a list: the capture screen is a viewfinder, and four simultaneous hints
 * read the same as none.
 */
@StringRes
private fun coachingHint(coaching: Coaching): Int? = when (coaching) {
    Coaching.Idle -> null
    Coaching.NoPage -> R.string.scanner_hint_align
    Coaching.Align -> R.string.scanner_hint_move_closer
    Coaching.HoldSteady -> R.string.scanner_hint_hold_steady
    Coaching.Ready -> R.string.scanner_hint_hold_steady
    Coaching.TooDark -> R.string.scanner_hint_more_light
    Coaching.TooBright -> R.string.scanner_hint_less_light
    Coaching.Glare -> R.string.scanner_hint_glare
    Coaching.Blurred -> R.string.scanner_hint_blurred
}

/** How long the focus ring stays on screen after a tap. */
private const val FOCUS_RING_MS = 700L

@Composable
private fun modeLabel(mode: CaptureMode): String = stringResource(
    when (mode) {
        CaptureMode.Document -> R.string.scanner_mode_document
        CaptureMode.IdCard -> R.string.scanner_mode_id
        CaptureMode.Passport -> R.string.scanner_mode_passport
        CaptureMode.BusinessCard -> R.string.scanner_mode_card
        CaptureMode.Receipt -> R.string.scanner_mode_receipt
        CaptureMode.Invoice -> R.string.scanner_mode_invoice
        CaptureMode.Whiteboard -> R.string.scanner_mode_whiteboard
        CaptureMode.Spread -> R.string.scanner_mode_spread
    },
)

package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Size
import android.view.MotionEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size as ComposeSize
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.R
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.util.EnumMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Full-screen offline CameraX + multi-pass ZXing QR code scanner supporting:
 * - Stride-safe YUV luminance extraction (works reliably across all camera hardware)
 * - Normal + GlobalHistogram + Inverted dark-mode screen QR decoding
 * - Tap-to-focus, torch toggle, front/back camera switch
 * - Zero-permission Android Photo Picker "Scan from Gallery"
 */
@Composable
fun QrScannerDialog(
    onQrScanned: (String) -> Unit,
    onDismiss: () -> Unit,
    title: String = stringResource(R.string.qr_default_title),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDenied by remember { mutableStateOf(false) }
    var imageStatus by remember { mutableStateOf<String?>(null) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
        permissionDenied = !granted
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        imageStatus = context.getString(R.string.qr_scanning_image)
        scope.launch {
            val decoded = withContext(Dispatchers.IO) { decodeQrFromUri(context, uri) }
            if (!decoded.isNullOrBlank()) {
                imageStatus = null
                onQrScanned(decoded)
            } else {
                imageStatus = context.getString(R.string.qr_image_not_found)
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
                hasPermission = granted
                if (granted) permissionDenied = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) launcher.launch(Manifest.permission.CAMERA)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize().testTag("qr_scanner_dialog"),
            color = Color.Black,
        ) {
            if (!hasPermission) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(56.dp),
                        )
                        Text(
                            text = stringResource(
                                if (permissionDenied) R.string.qr_camera_denied else R.string.qr_camera_needed,
                            ),
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                        )
                        Text(
                            text = imageStatus ?: stringResource(R.string.qr_privacy_note),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.78f),
                            textAlign = TextAlign.Center,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { launcher.launch(Manifest.permission.CAMERA) },
                                modifier = Modifier.testTag("qr_grant_camera_button"),
                            ) {
                                Text(stringResource(R.string.qr_allow_camera))
                            }
                            FilledTonalButton(
                                onClick = {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.testTag("qr_pick_image_button"),
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.qr_gallery))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (permissionDenied) {
                                TextButton(
                                    onClick = {
                                        context.startActivity(
                                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                data = Uri.fromParts("package", context.packageName, null)
                                            }
                                        )
                                    },
                                    modifier = Modifier.testTag("qr_open_settings_button"),
                                ) {
                                    Text(stringResource(R.string.qr_open_settings), color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("qr_close_permission_button"),
                            ) {
                                Text(stringResource(R.string.common_cancel), color = Color.White.copy(alpha = 0.85f))
                            }
                        }
                    }
                }
            } else {
                QrCameraPreviewContent(
                    title = title,
                    statusOverride = imageStatus,
                    onPickImage = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onQrScanned = onQrScanned,
                    onDismiss = onDismiss,
                )
            }
        }
    }
}

@Composable
private fun QrCameraPreviewContent(
    title: String,
    statusOverride: String?,
    onPickImage: () -> Unit,
    onQrScanned: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val delivered = remember { AtomicBoolean(false) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    var useFrontCamera by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var providerRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val infinite = rememberInfiniteTransition(label = "qr_scan")
    val scanLineY by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1750, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "scan_line",
    )

    fun triggerCenterFocus(cam: Camera?, pv: PreviewView?) {
        val c = cam ?: return
        val v = pv ?: return
        if (v.width <= 0 || v.height <= 0) return
        val point = v.meteringPointFactory.createPoint(v.width / 2f, v.height / 2f)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .setAutoCancelDuration(3, TimeUnit.SECONDS)
            .build()
        runCatching { c.cameraControl.startFocusAndMetering(action) }
    }

    fun bindCamera(provider: ProcessCameraProvider, pv: PreviewView, front: Boolean) {
        runCatching {
            val selector = if (front && provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }
            val resolutionSelector = androidx.camera.core.resolutionselector.ResolutionSelector.Builder()
                .setAspectRatioStrategy(
                    androidx.camera.core.resolutionselector.AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                )
                .setResolutionFilter { supportedSizes, _ ->
                    val capped = supportedSizes.filter { maxOf(it.width, it.height) <= 1920 }
                    val pool = capped.ifEmpty { supportedSizes }
                    pool.sortedBy { kotlin.math.abs((it.width * it.height) - (1280 * 960)) }
                }
                .setResolutionStrategy(
                    androidx.camera.core.resolutionselector.ResolutionStrategy(
                        Size(1280, 960),
                        androidx.camera.core.resolutionselector.ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                    )
                )
                .build()
            val preview = Preview.Builder()
                .setResolutionSelector(resolutionSelector)
                .build()
                .also {
                    it.surfaceProvider = pv.surfaceProvider
                }
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(resolutionSelector)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also {
                    it.setAnalyzer(analysisExecutor, ZxingQrAnalyzer { decoded ->
                        if (delivered.compareAndSet(false, true)) {
                            ContextCompat.getMainExecutor(context).execute {
                                onQrScanned(decoded)
                            }
                        }
                    })
                }
            provider.unbindAll()
            val cam = provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
            cameraRef = cam
            cameraError = null
            if (front) torchOn = false
            pv.post { triggerCenterFocus(cam, pv) }
        }.onFailure { e ->
            cameraError = e.localizedMessage ?: context.getString(R.string.qr_camera_unavailable)
        }
    }

    LaunchedEffect(useFrontCamera, providerRef, previewViewRef) {
        val provider = providerRef ?: return@LaunchedEffect
        val pv = previewViewRef ?: return@LaunchedEffect
        bindCamera(provider, pv, useFrontCamera)
    }

    LaunchedEffect(cameraRef, previewViewRef) {
        val cam = cameraRef ?: return@LaunchedEffect
        val pv = previewViewRef ?: return@LaunchedEffect
        while (!delivered.get()) {
            delay(2500L)
            if (!delivered.get()) triggerCenterFocus(cam, pv)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { cameraRef?.cameraControl?.enableTorch(false) }
            runCatching { providerRef?.unbindAll() }
            analysisExecutor.shutdown()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    setOnTouchListener { v, event ->
                        if (event.action == MotionEvent.ACTION_UP) {
                            val point = meteringPointFactory.createPoint(event.x, event.y)
                            val action = FocusMeteringAction.Builder(point)
                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                .build()
                            runCatching { cameraRef?.cameraControl?.startFocusAndMetering(action) }
                            v.performClick()
                        }
                        true
                    }
                }
                previewViewRef = previewView
                val providerFuture = ProcessCameraProvider.getInstance(ctx)
                providerFuture.addListener({
                    runCatching {
                        providerRef = providerFuture.get()
                    }.onFailure { e ->
                        cameraError = e.localizedMessage ?: context.getString(R.string.qr_camera_unavailable)
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
        )

        // Viewfinder scrim with ClipOp.Difference
        Canvas(modifier = Modifier.fillMaxSize()) {
            val boxSize = minOf(size.width, size.height) * 0.70f
            val left = (size.width - boxSize) / 2f
            val top = (size.height - boxSize) / 2f
            val radius = 24.dp.toPx()

            val cutoutPath = Path().apply {
                addRoundRect(
                    RoundRect(
                        rect = Rect(left, top, left + boxSize, top + boxSize),
                        cornerRadius = CornerRadius(radius, radius),
                    )
                )
            }
            clipPath(cutoutPath, clipOp = ClipOp.Difference) {
                drawRect(color = Color.Black.copy(alpha = 0.56f))
            }
            drawRoundRect(
                color = primaryColor,
                topLeft = Offset(left, top),
                size = ComposeSize(boxSize, boxSize),
                cornerRadius = CornerRadius(radius, radius),
                style = Stroke(width = 3.dp.toPx()),
            )
            val beamY = top + 16.dp.toPx() + scanLineY * (boxSize - 32.dp.toPx())
            drawLine(
                color = primaryColor.copy(alpha = 0.92f),
                start = Offset(left + 16.dp.toPx(), beamY),
                end = Offset(left + boxSize - 16.dp.toPx(), beamY),
                strokeWidth = 2.5.dp.toPx(),
            )
        }

        // Top controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .systemBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(48.dp)
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                    .testTag("qr_scanner_close_button"),
            ) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.qr_close_cd), tint = Color.White)
            }
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = { useFrontCamera = !useFrontCamera },
                    modifier = Modifier
                        .size(48.dp)
                        .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                        .testTag("qr_scanner_flip_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cameraswitch,
                        contentDescription = stringResource(R.string.qr_switch_camera_cd),
                        tint = Color.White,
                    )
                }
                IconButton(
                    onClick = {
                        val next = !torchOn
                        runCatching { cameraRef?.cameraControl?.enableTorch(next) }
                        torchOn = next
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                        .testTag("qr_scanner_torch_button"),
                ) {
                    Icon(
                        imageVector = if (torchOn) Icons.Rounded.FlashOff else Icons.Rounded.FlashOn,
                        contentDescription = stringResource(
                            if (torchOn) R.string.qr_torch_off_cd else R.string.qr_torch_on_cd,
                        ),
                        tint = if (torchOn) primaryColor else Color.White,
                    )
                }
            }
        }

        // Bottom controls: status hint + Scan from Gallery pill
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .systemBarsPadding()
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FilledTonalButton(
                onClick = onPickImage,
                shape = CircleShape,
                modifier = Modifier.testTag("qr_scan_gallery_button"),
            ) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.qr_scan_from_image))
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.65f),
            ) {
                Text(
                    text = cameraError
                        ?: statusOverride
                        ?: stringResource(R.string.qr_hint_point),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (cameraError != null) MaterialTheme.colorScheme.error else Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}

internal object QrBitmapDecoder {
    private val qrHints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
        put(DecodeHintType.POSSIBLE_FORMATS, listOf(BarcodeFormat.QR_CODE))
        put(DecodeHintType.TRY_HARDER, true)
        put(DecodeHintType.ALSO_INVERTED, true)
        put(DecodeHintType.CHARACTER_SET, "UTF-8")
    }

    private val allBarcodeHints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
        put(
            DecodeHintType.POSSIBLE_FORMATS,
            listOf(
                BarcodeFormat.QR_CODE,
                BarcodeFormat.AZTEC,
                BarcodeFormat.DATA_MATRIX,
                BarcodeFormat.PDF_417,
                BarcodeFormat.CODE_128,
                BarcodeFormat.CODE_39,
                BarcodeFormat.EAN_13,
                BarcodeFormat.EAN_8,
                BarcodeFormat.UPC_A,
                BarcodeFormat.UPC_E,
                BarcodeFormat.ITF,
            ),
        )
        put(DecodeHintType.TRY_HARDER, true)
        put(DecodeHintType.ALSO_INVERTED, true)
        put(DecodeHintType.CHARACTER_SET, "UTF-8")
    }

    /**
     * Copies a CameraX Y-plane cleanly respecting arbitrary rowStride, pixelStride,
     * and devices whose final row omits trailing padding bytes.
     */
    fun extractTightLuminance(
        buffer: ByteBuffer,
        width: Int,
        height: Int,
        rowStride: Int,
        pixelStride: Int,
    ): ByteArray {
        val dup = buffer.duplicate()
        val out = ByteArray(width * height)
        val total = dup.limit()
        var dest = 0
        for (y in 0 until height) {
            val rowStart = y * rowStride
            if (pixelStride == 1 && rowStart + width <= total) {
                dup.position(rowStart)
                dup.get(out, dest, width)
                dest += width
            } else {
                for (x in 0 until width) {
                    val idx = rowStart + x * pixelStride
                    out[dest++] = if (idx in 0 until total) dup.get(idx) else 0
                }
            }
        }
        return out
    }

    fun decodeLiveFrame(luminance: ByteArray, width: Int, height: Int, frameIndex: Long): String? {
        if (width <= 0 || height <= 0 || luminance.size < width * height) return null
        val (workLum, w, h) = if (maxOf(width, height) > 1280) {
            downsample2x(luminance, width, height)
        } else {
            Triple(luminance, width, height)
        }
        val full = PlanarYUVLuminanceSource(workLum, w, h, 0, 0, w, h, false)
        // Fast path every frame: centered reticle crop + full frame for QR codes
        decodeCenterAndFull(full, w, h, qrHints)?.let { return it }

        // Cycle heavier passes across frames to keep CameraX frame rate smooth (~15-20 fps)
        when ((frameIndex % 3L).toInt()) {
            0 -> if (minOf(w, h) >= 360) {
                val (dsLum, dw, dh) = downsample2x(workLum, w, h)
                val dsSource = PlanarYUVLuminanceSource(dsLum, dw, dh, 0, 0, dw, dh, false)
                decodeCenterAndFull(dsSource, dw, dh, qrHints)?.let { return it }
            }
            1 -> {
                val roiSide = ((minOf(w, h) * 0.76f).toInt()).coerceIn(1, minOf(w, h))
                val roiX = ((w - roiSide) / 2).coerceAtLeast(0)
                val roiY = ((h - roiSide) / 2).coerceAtLeast(0)
                val stretchedLum = extractStretchedCrop(workLum, w, roiX, roiY, roiSide, roiSide)
                if (stretchedLum != null) {
                    val stretchedSource = PlanarYUVLuminanceSource(stretchedLum, roiSide, roiSide, 0, 0, roiSide, roiSide, false)
                    decodeSingleSource(stretchedSource, qrHints)?.let { return it }
                }
            }
            else -> {
                decodeCenterAndFull(full, w, h, allBarcodeHints)?.let { return it }
                val (rotLum, rw, rh) = rotate90(workLum, w, h)
                val rotSource = PlanarYUVLuminanceSource(rotLum, rw, rh, 0, 0, rw, rh, false)
                decodeCenterAndFull(rotSource, rw, rh, allBarcodeHints)?.let { return it }
            }
        }
        return null
    }

    fun decodeLuminance(luminance: ByteArray, width: Int, height: Int): String? {
        if (width <= 0 || height <= 0 || luminance.size < width * height) return null
        val (workLum, w, h) = if (maxOf(width, height) > 1440) {
            downsample2x(luminance, width, height)
        } else {
            Triple(luminance, width, height)
        }
        val full = PlanarYUVLuminanceSource(workLum, w, h, 0, 0, w, h, false)
        decodeCenterAndFull(full, w, h, qrHints)?.let { return it }

        // Downscale 2x helps LCD subpixel moire & slightly soft close-up QRs
        if (minOf(w, h) >= 360) {
            val (dsLum, dw, dh) = downsample2x(workLum, w, h)
            val dsSource = PlanarYUVLuminanceSource(dsLum, dw, dh, 0, 0, dw, dh, false)
            decodeCenterAndFull(dsSource, dw, dh, qrHints)?.let { return it }
        }

        // Contrast-stretched center ROI rescues dim or washed-out screens
        val roiSide = ((minOf(w, h) * 0.76f).toInt()).coerceIn(1, minOf(w, h))
        val roiX = ((w - roiSide) / 2).coerceAtLeast(0)
        val roiY = ((h - roiSide) / 2).coerceAtLeast(0)
        val stretchedLum = extractStretchedCrop(workLum, w, roiX, roiY, roiSide, roiSide)
        if (stretchedLum != null) {
            val stretchedSource = PlanarYUVLuminanceSource(stretchedLum, roiSide, roiSide, 0, 0, roiSide, roiSide, false)
            decodeSingleSource(stretchedSource, qrHints)?.let { return it }
        }

        // Broader 1D/2D barcode fallback (incl. 90-degree rotation for portrait 1D barcodes)
        decodeCenterAndFull(full, w, h, allBarcodeHints)?.let { return it }
        val (rotLum, rw, rh) = rotate90(workLum, w, h)
        val rotSource = PlanarYUVLuminanceSource(rotLum, rw, rh, 0, 0, rw, rh, false)
        return decodeCenterAndFull(rotSource, rw, rh, allBarcodeHints)
    }

    fun decodeArgb(pixels: IntArray, width: Int, height: Int): String? {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return null
        val lum = ByteArray(width * height)
        for (i in 0 until width * height) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            lum[i] = ((r * 77 + g * 150 + b * 29) shr 8).toByte()
        }
        decodeLuminance(lum, width, height)?.let { return it }
        // Very small QR screenshots (< 260px) often need 2x upscale to clear finder thresholds
        if (maxOf(width, height) < 260) {
            val upW = width * 2
            val upH = height * 2
            val upLum = ByteArray(upW * upH)
            for (y in 0 until upH) {
                val sy = y / 2
                for (x in 0 until upW) {
                    upLum[y * upW + x] = lum[sy * width + (x / 2)]
                }
            }
            return decodeLuminance(upLum, upW, upH)
        }
        return null
    }

    private fun decodeCenterAndFull(
        full: com.google.zxing.LuminanceSource,
        w: Int,
        h: Int,
        hints: Map<DecodeHintType, Any>,
    ): String? {
        val side = ((minOf(w, h) * 0.74f).toInt()).coerceIn(1, minOf(w, h))
        val left = ((w - side) / 2).coerceAtLeast(0)
        val top = ((h - side) / 2).coerceAtLeast(0)
        if (full.isCropSupported && side < maxOf(w, h)) {
            decodeSingleSource(full.crop(left, top, side, side), hints)?.let { return it }
        }
        return decodeSingleSource(full, hints)
    }

    private fun decodeSingleSource(
        source: com.google.zxing.LuminanceSource,
        hints: Map<DecodeHintType, Any>,
    ): String? {
        val reader = MultiFormatReader()
        val candidates = listOf(source, source.invert())
        for (src in candidates) {
            for (bin in listOf(HybridBinarizer(src), GlobalHistogramBinarizer(src))) {
                try {
                    val res = reader.decode(BinaryBitmap(bin), hints)
                    val txt = res?.text?.trim().orEmpty()
                    if (txt.isNotEmpty()) return txt
                } catch (_: Exception) {
                    // Try next pass
                } finally {
                    reader.reset()
                }
            }
        }
        return null
    }

    private fun downsample2x(lum: ByteArray, w: Int, h: Int): Triple<ByteArray, Int, Int> {
        val dw = (w / 2).coerceAtLeast(1)
        val dh = (h / 2).coerceAtLeast(1)
        val out = ByteArray(dw * dh)
        for (y in 0 until dh) {
            val r0 = (y * 2) * w
            val r1 = (y * 2 + 1).coerceAtMost(h - 1) * w
            for (x in 0 until dw) {
                val c0 = x * 2
                val c1 = (c0 + 1).coerceAtMost(w - 1)
                val sum = (lum[r0 + c0].toInt() and 0xFF) +
                    (lum[r0 + c1].toInt() and 0xFF) +
                    (lum[r1 + c0].toInt() and 0xFF) +
                    (lum[r1 + c1].toInt() and 0xFF)
                out[y * dw + x] = (sum shr 2).toByte()
            }
        }
        return Triple(out, dw, dh)
    }

    private fun extractStretchedCrop(
        lum: ByteArray,
        stride: Int,
        rx: Int,
        ry: Int,
        rw: Int,
        rh: Int,
    ): ByteArray? {
        var minL = 255
        var maxL = 0
        for (y in 0 until rh step 2) {
            val rowOff = (ry + y) * stride + rx
            for (x in 0 until rw step 2) {
                val v = lum[rowOff + x].toInt() and 0xFF
                if (v < minL) minL = v
                if (v > maxL) maxL = v
            }
        }
        val span = maxL - minL
        if (span <= 10 || span >= 200) return null
        val out = ByteArray(rw * rh)
        for (y in 0 until rh) {
            val rowOff = (ry + y) * stride + rx
            val destOff = y * rw
            for (x in 0 until rw) {
                val v = lum[rowOff + x].toInt() and 0xFF
                out[destOff + x] = (((v - minL) * 255) / span).coerceIn(0, 255).toByte()
            }
        }
        return out
    }

    private fun rotate90(lum: ByteArray, w: Int, h: Int): Triple<ByteArray, Int, Int> {
        val out = ByteArray(w * h)
        for (y in 0 until h) {
            val rowOff = y * w
            val destX = h - 1 - y
            for (x in 0 until w) {
                out[x * h + destX] = lum[rowOff + x]
            }
        }
        return Triple(out, h, w)
    }
}

private fun decodeQrFromUri(context: android.content.Context, uri: Uri): String? = runCatching {
    val rawBmp: Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val src = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val maxDim = 1400
            val w = info.size.width
            val h = info.size.height
            if (maxOf(w, h) > maxDim) {
                val scale = maxDim.toFloat() / maxOf(w, h).toFloat()
                decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
            }
        }
    } else {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
        var sampleSize = 1
        while (maxOf(boundsOpts.outWidth / sampleSize, boundsOpts.outHeight / sampleSize) > 1600) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return@runCatching null
    }
    val bmp = if (rawBmp.config != Bitmap.Config.ARGB_8888) {
        rawBmp.copy(Bitmap.Config.ARGB_8888, false).also { rawBmp.recycle() }
    } else {
        rawBmp
    }
    try {
        val w = bmp.width
        val h = bmp.height
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        QrBitmapDecoder.decodeArgb(pixels, w, h)
    } finally {
        bmp.recycle()
    }
}.getOrNull()

private class ZxingQrAnalyzer(
    private val onDecoded: (String) -> Unit,
) : ImageAnalysis.Analyzer {
    private var frameCounter = 0L

    @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
    override fun analyze(image: ImageProxy) {
        val idx = frameCounter++
        try {
            val plane = image.planes.firstOrNull() ?: return
            val width = image.width
            val height = image.height
            val lum = QrBitmapDecoder.extractTightLuminance(
                buffer = plane.buffer,
                width = width,
                height = height,
                rowStride = plane.rowStride,
                pixelStride = plane.pixelStride,
            )
            val text = QrBitmapDecoder.decodeLiveFrame(lum, width, height, idx)
            if (!text.isNullOrEmpty()) onDecoded(text)
        } catch (_: Exception) {
            // Frame had no readable barcode
        } finally {
            image.close()
        }
    }
}


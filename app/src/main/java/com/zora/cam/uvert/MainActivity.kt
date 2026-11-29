package com.zora.cam.uvert

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.HapticFeedbackConstants
import android.hardware.camera2.CaptureRequest
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.camera.core.FocusMeteringAction
import androidx.camera.camera2.interop.Camera2Interop
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executor

private val Ink = Color(0xFF070B12)
private val Ice = Color(0xFFEAFBFF)
private val Cyan = Color(0xFF8CEBFF)
private val Glass = Color(0xA91B2938)
private val Line = Color(0x55FFFFFF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        window.decorView.systemUiVisibility =
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        setContent { CamUvertApp() }
    }
}

private enum class ShootMode(val label: String) {
    PHOTO("FOTO"), LIVE("LIVE"), VIDEO("VIDEO"), PRO("PRO")
}

private data class GalleryEntry(val uri: Uri, val name: String, val type: String, val date: Long)

@Composable
private fun CamUvertApp() {
    val context = LocalContext.current
    val view = LocalView.current
    val executor: Executor = remember { ContextCompat.getMainExecutor(context) }
    val scope = rememberCoroutineScope()
    var permission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permission = it
    }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var provider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var lens by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var mode by remember { mutableStateOf(ShootMode.PHOTO) }
    var flash by remember { mutableStateOf(false) }
    var grid by remember { mutableStateOf(false) }
    var proPanel by remember { mutableStateOf(false) }
    var light by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var minZoom by remember { mutableFloatStateOf(1f) }
    var maxZoom by remember { mutableFloatStateOf(5f) }
    var stabilizer by remember { mutableStateOf(true) }
    var exposure by remember { mutableIntStateOf(0) }
    var timer by remember { mutableIntStateOf(0) }
    var countdown by remember { mutableIntStateOf(0) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var galleryOpen by remember { mutableStateOf(false) }
    var gallery by remember { mutableStateOf<List<GalleryEntry>>(emptyList()) }
    var notice by remember { mutableStateOf("CAPTURE EVERY MOMENT") }
    var captureBusy by remember { mutableStateOf(false) }
    val background = if (light) Color(0xFFE8F0F5) else Ink
    val foreground = if (light) Color(0xFF142331) else Ice
    val glass = if (light) Color(0xBDECF5FA) else Glass

    fun bindCamera(pv: PreviewView) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val p = future.get()
            provider = p
            val previewBuilder = Preview.Builder()
            Camera2Interop.Extender(previewBuilder).setCaptureRequestOption(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, if (stabilizer) CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON else CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF)
            val preview = previewBuilder.build().also { it.setSurfaceProvider(pv.surfaceProvider) }
            val photo = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .setFlashMode(if (flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF)
                .build()
            val recorder = Recorder.Builder()
                .setQualitySelector(QualitySelector.from(Quality.FHD, androidx.camera.video.FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)))
                .build()
            val video = VideoCapture.withOutput(recorder)
            try {
                p.unbindAll()
                val selector = CameraSelector.Builder().requireLensFacing(lens).build()
                camera = p.bindToLifecycle(context as ComponentActivity, selector, preview, photo, video)
                imageCapture = photo
                videoCapture = video
                val zoomInfo = camera?.cameraInfo?.zoomState?.value
                minZoom = zoomInfo?.minZoomRatio ?: 1f
                maxZoom = zoomInfo?.maxZoomRatio ?: 5f
                zoom = zoom.coerceIn(minZoom, maxZoom)
                camera?.cameraControl?.setZoomRatio(zoom)
                camera?.cameraControl?.setExposureCompensationIndex(exposure)
            } catch (_: Exception) {
                notice = "Kamera tidak mendukung konfigurasi ini"
            }
        }, executor)
    }

    LaunchedEffect(previewView, permission, lens, flash, stabilizer) {
        val pv = previewView
        if (permission && pv != null) bindCamera(pv)
    }

    fun refreshGallery() {
        val result = mutableListOf<GalleryEntry>()
        val collections = listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "FOTO",
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI to "VIDEO"
        )
        collections.forEach { (collection, type) ->
            context.contentResolver.query(
                collection,
                arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATE_ADDED),
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
                arrayOf("%Pictures/CAM UVERT%"),
                "${MediaStore.MediaColumns.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                while (cursor.moveToNext()) {
                    val itemUri = Uri.withAppendedPath(collection, cursor.getLong(idColumn).toString())
                    result += GalleryEntry(itemUri, cursor.getString(nameColumn) ?: "CAM UVERT", type, cursor.getLong(dateColumn))
                }
            }
        }
        gallery = result.map { item -> if (item.name.startsWith("CAM_UVERT_LIVE")) item.copy(type = "LIVE PHOTO") else item }.sortedByDescending { it.date }
    }

    fun fileStamp(): String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    fun takeStill(prefix: String = "CAM_UVERT", stampOverride: String? = null) {
        val capture = imageCapture ?: return
        val stamp = stampOverride ?: fileStamp()
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "${prefix}_${stamp}.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/CAM UVERT")
        }
        val output = ImageCapture.OutputFileOptions.Builder(
            context.contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
        ).build()
        capture.takePicture(output, executor, object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                notice = if (prefix == "CAM_UVERT_LIVE") "LIVE PHOTO TERSIMPAN" else "FOTO TERSIMPAN"
                captureBusy = false
                refreshGallery()
            }
            override fun onError(exception: ImageCaptureException) {
                notice = "GAGAL MENYIMPAN FOTO"
                captureBusy = false
            }
        })
    }

    fun startVideo(live: Boolean = false, stampOverride: String? = null): Boolean {
        val video = videoCapture ?: return false
        val stamp = stampOverride ?: fileStamp()
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "CAM_UVERT_${if (live) "LIVE_" else "VIDEO_"}${stamp}.mp4")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/CAM UVERT")
        }
        val output = MediaStoreOutputOptions.Builder(context.contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            .setContentValues(values).build()
        recording = video.output.prepareRecording(context, output).start(executor) { event ->
            if (event is VideoRecordEvent.Finalize) {
                isRecording = false
                recording = null
                notice = if (event.hasError()) "VIDEO GAGAL DISIMPAN" else if (live) "LIVE PHOTO TERSIMPAN" else "VIDEO TERSIMPAN"
                refreshGallery()
            }
        }
        isRecording = true
        return true
    }

    fun performCapture() {
        when (mode) {
            ShootMode.PHOTO, ShootMode.PRO -> {
                captureBusy = true
                takeStill()
            }
            ShootMode.VIDEO -> {
                if (isRecording) recording?.stop() else startVideo()
            }
            ShootMode.LIVE -> {
                captureBusy = true
                val pairStamp = fileStamp()
                if (!startVideo(live = true, stampOverride = pairStamp)) {
                    captureBusy = false
                    notice = "LIVE PHOTO TIDAK DIDUKUNG"
                    return
                }
                // Let CameraX begin the motion clip before taking its paired still.
                scope.launch {
                    delay(350)
                    takeStill("CAM_UVERT_LIVE", pairStamp)
                    delay(1850)
                    recording?.stop()
                }
            }
        }
    }

    fun captureAction() {
        if (captureBusy || countdown > 0) return
        if (timer == 0 || mode == ShootMode.VIDEO && isRecording) {
            performCapture()
        } else {
            scope.launch {
                for (seconds in timer downTo 1) {
                    countdown = seconds
                    delay(1000)
                }
                countdown = 0
                performCapture()
            }
        }
    }

    Box(Modifier.fillMaxSize().background(background)) {
        if (permission) {
            AndroidView(
                factory = { ctx -> PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    implementationMode = PreviewView.ImplementationMode.PERFORMANCE
                    previewView = this
                } },
                modifier = Modifier.fillMaxSize(),
                update = { previewView = it }
            )
            if (grid) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly) {
                    repeat(2) { Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = .32f))) }
                }
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    repeat(2) { Box(Modifier.fillMaxHeight().width(1.dp).background(Color.White.copy(alpha = .32f))) }
                }
            }
        } else {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.CameraAlt, null, tint = foreground, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(16.dp))
                Text("Izinkan kamera untuk mulai", color = foreground)
                Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) { Text("IZINKAN KAMERA") }
            }
        }

        Box(Modifier.fillMaxSize().pointerInput(camera, previewView) {
            detectTapGestures { tap ->
                val point = previewView?.meteringPointFactory?.createPoint(tap.x, tap.y)
                if (point != null) {
                    val action = FocusMeteringAction.Builder(point).build()
                    camera?.cameraControl?.startFocusAndMetering(action)
                    notice = "FOKUS DIATUR"
                }
            }
        })

        if (countdown > 0) {
            Text(countdown.toString(), modifier = Modifier.align(Alignment.Center), color = Color.White, fontSize = 88.sp, fontWeight = FontWeight.Light)
        }

        Row(
            Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(start = 22.dp, end = 16.dp, top = 42.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("CAM UVERT", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp)
                Text("Capture Every Moment", color = Color.White.copy(alpha = .72f), fontSize = 11.sp)
            }
            Row(
                Modifier.background(glass, CircleShape).border(BorderStroke(1.dp, Line), CircleShape).padding(horizontal = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassIcon(if (flash) Icons.Default.FlashOn else Icons.Default.FlashOff, "Flash", light) { flash = !flash }
                GlassIcon(Icons.Default.Timer, "Timer ${if (timer == 0) "mati" else "${timer}s"}", light) { timer = when (timer) { 0 -> 3; 3 -> 10; else -> 0 } }
                GlassIcon(Icons.Default.GridOn, "Grid", light) { grid = !grid }
                GlassIcon(Icons.Default.Videocam, if (stabilizer) "Stabilizer ON" else "Stabilizer OFF", light) { stabilizer = !stabilizer; notice = if (stabilizer) "STABILIZER AKTIF" else "STABILIZER NONAKTIF" }
                GlassIcon(if (light) Icons.Default.DarkMode else Icons.Default.LightMode, "Tema", light) { light = !light }
            }
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD908111B), Color(0xF20A121D))))
                .padding(bottom = 22.dp, top = 46.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (mode == ShootMode.PRO && proPanel) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("EV  ${if (exposure > 0) "+" else ""}$exposure", color = Color.White, fontSize = 12.sp)
                    Text("ZOOM  ${"%.1f".format(zoom)}×", color = Color.White, fontSize = 12.sp)
                }
                Slider(value = exposure.toFloat(), onValueChange = {
                    exposure = it.toInt()
                    camera?.cameraControl?.setExposureCompensationIndex(exposure)
                }, valueRange = -3f..3f, steps = 5, modifier = Modifier.padding(horizontal = 22.dp))
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp)
                    .background(glass, CircleShape).border(BorderStroke(1.dp, Line), CircleShape).padding(4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ShootMode.values().forEach { item ->
                    val selected = mode == item
                    Text(
                        item.label,
                        color = if (selected) Cyan else Color.White.copy(alpha = .62f),
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier
                            .background(if (selected) Color.White.copy(alpha = .13f) else Color.Transparent, CircleShape)
                            .clickable { mode = item; proPanel = item == ShootMode.PRO }
                            .padding(horizontal = 15.dp, vertical = 10.dp)
                    )
                }
            }
            Spacer(Modifier.height(15.dp))
            if (mode != ShootMode.VIDEO) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 34.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    listOf(0.5f, 1f, 2f, 3f).forEach { preset ->
                        val supported = preset >= minZoom && preset <= maxZoom
                        val selected = kotlin.math.abs(zoom - preset) < 0.06f
                        Text(
                            text = if (preset == 0.5f) "0.5×" else preset.toInt().toString() + "×",
                            color = if (!supported) Color.White.copy(alpha = .3f) else if (selected) Cyan else Color.White,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 7.dp)
                                .background(if (selected) Color.White.copy(alpha = .16f) else Color.Transparent, CircleShape)
                                .clickable(enabled = supported && !isRecording) {
                                    zoom = preset
                                    camera?.cameraControl?.setZoomRatio(preset)
                                    notice = if (preset == 0.5f) "ULTRA WIDE 0.5×" else "ZOOM " + preset + "×"
                                }.padding(horizontal = 8.dp, vertical = 7.dp)
                        )
                    }
                }
                Slider(value = zoom.coerceIn(minZoom, maxZoom), onValueChange = {
                    zoom = it
                    camera?.cameraControl?.setZoomRatio(it)
                }, valueRange = minZoom..maxZoom.coerceAtLeast(minZoom + 0.01f), modifier = Modifier.fillMaxWidth(.72f).height(24.dp), enabled = !isRecording)
            } else {
                Text(if (isRecording) "● MEREKAM VIDEO" else "VIDEO • FHD OTOMATIS", color = if (isRecording) Color(0xFFFF6868) else Color.White, fontSize = 11.sp)
            }
            Spacer(Modifier.height(15.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 34.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassIcon(Icons.Default.PhotoLibrary, "Galeri", light, size = 48.dp) {
                    refreshGallery()
                    galleryOpen = true
                }
                val shutterScale by animateFloatAsState(if (captureBusy) .9f else 1f, animationSpec = spring(), label = "shutter")
                Box(
                    Modifier.size(82.dp).scale(shutterScale)
                        .background(Color.White.copy(alpha = .12f), CircleShape)
                        .border(BorderStroke(1.dp, Color.White.copy(alpha = .75f)), CircleShape)
                        .padding(7.dp)
                        .background(if (isRecording) Color(0xFFFF5555) else Color.White, CircleShape)
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            captureAction()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (mode == ShootMode.VIDEO && isRecording) {
                        Box(Modifier.size(25.dp).background(Color(0xFFFF5555), RoundedCornerShape(6.dp)))
                    } else {
                        Box(Modifier.size(25.dp).background(Color(0xFF172432), CircleShape))
                    }
                }
                GlassIcon(Icons.Default.Cameraswitch, "Ganti kamera", light, size = 48.dp) {
                    if (!isRecording) lens = if (lens == CameraSelector.LENS_FACING_BACK) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
                }
            }
            Spacer(Modifier.height(13.dp))
            Text(notice, color = Color.White.copy(alpha = .72f), fontSize = 10.sp, letterSpacing = 1.6.sp)
        }

        if (galleryOpen) {
            AlertDialog(
                onDismissRequest = { galleryOpen = false },
                containerColor = if (light) Color(0xFFF3F8FB) else Color(0xF0182634),
                title = { Text("GALERI CAM UVERT", color = foreground) },
                text = {
                    if (gallery.isEmpty()) Text("Belum ada foto atau video.", color = foreground)
                    else LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(gallery) { entry ->
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(entry.uri, if (entry.type == "FOTO") "image/*" else "video/*")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    runCatching { context.startActivity(intent) }
                                    galleryOpen = false
                                }.padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(if (entry.type == "FOTO") Icons.Default.Image else Icons.Default.PlayCircle, null, tint = Cyan)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(entry.name, color = foreground, maxLines = 1)
                                    Text(entry.type, color = foreground.copy(alpha = .6f), fontSize = 10.sp)
                                }
                                Icon(Icons.Default.OpenInNew, null, tint = foreground.copy(alpha = .6f))
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { galleryOpen = false }) { Text("TUTUP") } }
            )
        }
    }
}

@Composable
private fun GlassIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    light: Boolean,
    size: androidx.compose.ui.unit.Dp = 42.dp,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(size).background(
            if (light) Color(0xBDEAF3F8) else Color(0x661C2B3B),
            CircleShape
        ).border(BorderStroke(1.dp, if (light) Color(0xAAFFFFFF) else Line), CircleShape)
    ) {
        Icon(icon, description, tint = if (light) Color(0xFF152737) else Color.White, modifier = Modifier.size(21.dp))
    }
}

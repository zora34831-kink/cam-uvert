package com.zora.cam.uvert

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Night = Color(0xFF080D14)
private val Glass = Color(0xCC172330)
private val Accent = Color(0xFF9AEAFF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CameraScreen() }
    }
}

@Composable
private fun CameraScreen() {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPermission = it }
    var lens by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var flash by remember { mutableStateOf(false) }
    var lightMode by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("CAM UVERT") }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    val bg = if (lightMode) Color(0xFFF1F5F8) else Night
    val fg = if (lightMode) Color(0xFF101923) else Color.White

    LaunchedEffect(hasPermission, lens, flash) {
        if (!hasPermission) return@LaunchedEffect
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val provider = future.get()
            cameraProvider = provider
            val preview = Preview.Builder().build()
            val photo = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .setFlashMode(if (flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF)
                .build()
            val selector = CameraSelector.Builder().requireLensFacing(lens).build()
            try {
                provider.unbindAll()
                val previewView = previewViewRef
                if (previewView != null) {
                    preview.setSurfaceProvider(previewView.surfaceProvider)
                    provider.bindToLifecycle(context as ComponentActivity, selector, preview, photo)
                    capture = photo
                }
            } catch (_: Exception) {
                message = "Kamera tidak tersedia"
            }
        }, ContextCompat.getMainExecutor(context))
    }

    var previewView by remember { mutableStateOf<PreviewView?>(null) }

    Box(Modifier.fillMaxSize().background(bg)) {
        if (hasPermission) {
            AndroidView(
                factory = { ctx -> PreviewView(ctx).also { it.scaleType = PreviewView.ScaleType.FILL_CENTER; previewView = it } },
                modifier = Modifier.fillMaxSize(),
                update = { previewView = it }
            )
            LaunchedEffect(previewView, hasPermission, lens, flash) {
                val view = previewView ?: return@LaunchedEffect
                val future = ProcessCameraProvider.getInstance(context)
                future.addListener({
                    val provider = future.get()
                    val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                    val photo = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                        .setFlashMode(if (flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF)
                        .build()
                    try {
                        provider.unbindAll()
                        provider.bindToLifecycle(context as ComponentActivity, CameraSelector.Builder().requireLensFacing(lens).build(), preview, photo)
                        capture = photo
                        cameraProvider = provider
                    } catch (_: Exception) { message = "Kamera tidak tersedia" }
                }, ContextCompat.getMainExecutor(context))
            }
        } else {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.CameraAlt, null, tint = fg, modifier = Modifier.size(54.dp))
                Spacer(Modifier.height(14.dp))
                Text("Izinkan akses kamera untuk mulai", color = fg)
                Spacer(Modifier.height(12.dp))
                Button(onClick = { permission.launch(Manifest.permission.CAMERA) }) { Text("Izinkan kamera") }
            }
        }

        Row(
            Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("CAM UVERT", color = Color.White, fontSize = 19.sp)
                Text("Capture Every Moment", color = Color.White.copy(alpha = .72f), fontSize = 11.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IconButton(onClick = { flash = !flash }) {
                    Icon(if (flash) Icons.Default.FlashOn else Icons.Default.FlashOff, "Flash", tint = Color.White)
                }
                IconButton(onClick = { lightMode = !lightMode }) {
                    Icon(if (lightMode) Icons.Default.DarkMode else Icons.Default.LightMode, "Tema", tint = Color.White)
                }
            }
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Glass, RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(message, color = Color.White.copy(alpha = .8f), fontSize = 12.sp)
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { message = "Galeri akan tersedia pada pembaruan berikutnya" }) {
                    Icon(Icons.Default.PhotoLibrary, "Galeri", tint = Color.White, modifier = Modifier.size(27.dp))
                }
                IconButton(
                    onClick = {
                        val photo = capture ?: return@IconButton
                        val name = "CAM_UVERT_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".jpg"
                        val values = ContentValues().apply {
                            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/CAM UVERT")
                        }
                        val options = ImageCapture.OutputFileOptions.Builder(
                            context.contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
                        ).build()
                        photo.takePicture(options, ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(result: ImageCapture.OutputFileResults) { message = "Foto tersimpan • Pictures/CAM UVERT" }
                            override fun onError(exception: ImageCaptureException) { message = "Gagal menyimpan foto" }
                        })
                    },
                    modifier = Modifier.size(76.dp).background(Color.White, CircleShape)
                ) {
                    Box(Modifier.size(62.dp).background(Color(0xFF101820), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.CameraAlt, "Ambil foto", tint = Accent, modifier = Modifier.size(30.dp))
                    }
                }
                IconButton(onClick = {
                    lens = if (lens == CameraSelector.LENS_FACING_BACK) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
                }) {
                    Icon(Icons.Default.Cameraswitch, "Ganti kamera", tint = Color.White, modifier = Modifier.size(29.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("FOTO", color = Accent, fontSize = 11.sp, letterSpacing = 3.sp)
        }
    }
}

private var previewViewRef: PreviewView? = null

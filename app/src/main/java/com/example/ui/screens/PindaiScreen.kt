package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.ai.getAppCheckDebugToken
import com.example.data.AiMode
import com.example.data.AnswerKeyItemEntity
import com.example.data.ExamEntity
import com.example.ui.ScanUiState
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.CrimsonFail
import com.example.ui.theme.CrimsonFailContainer
import com.example.ui.theme.EmeraldPass
import com.example.ui.theme.EmeraldPassContainer
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnCrimsonFailContainer
import com.example.ui.theme.OnEmeraldPassContainer
import com.example.ui.theme.SignalOrange
import com.example.ui.theme.SignalOrangeContainer
import com.example.ui.theme.SignalOrangeLight
import com.example.utils.CompressedImageResult
import com.example.utils.ImageProcessor

@Composable
fun PindaiScreen(
    activeExam: ExamEntity?,
    answerKeys: List<AnswerKeyItemEntity>,
    selectedImage: CompressedImageResult?,
    scanState: ScanUiState,
    aiMode: AiMode,
    onImageSelected: (Uri) -> Unit,
    onClearImage: () -> Unit,
    onClearError: () -> Unit,
    onStartGrading: () -> Unit,
    onGoToSetup: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var pendingCaptureUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var permissionDeniedNote by remember { mutableStateOf(false) }
    var cameraErrorNote by remember { mutableStateOf<String?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCaptureUri
        if (success && uri != null) {
            permissionDeniedNote = false
            cameraErrorNote = null
            onImageSelected(uri)
        }
    }

    fun launchCamera() {
        try {
            val (_, uri) = ImageProcessor.createTempCaptureFile(context)
            pendingCaptureUri = uri
            cameraErrorNote = null
            takePictureLauncher.launch(uri)
        } catch (e: Exception) {
            cameraErrorNote = "Gagal membuka kamera (${e.localizedMessage ?: "tidak tersedia"}). Silakan gunakan Pilih Galeri."
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedNote = false
            launchCamera()
        } else {
            permissionDeniedNote = true
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            permissionDeniedNote = false
            onImageSelected(uri)
        }
    }

    val isReadyToGrade = activeExam != null && answerKeys.isNotEmpty()
    val isBusy = scanState is ScanUiState.Compressing || scanState is ScanUiState.Scanning

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Active Exam Status Banner
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isReadyToGrade) MaterialTheme.colorScheme.surfaceContainer else AmberContainer
                ),
                border = BorderStroke(
                    1.dp,
                    if (isReadyToGrade) MaterialTheme.colorScheme.outlineVariant else AmberGlow.copy(alpha = 0.45f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = if (isReadyToGrade) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = if (isReadyToGrade) EmeraldPass else AmberGlow
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeExam?.title ?: "Belum Ada Ujian Aktif",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isReadyToGrade) MaterialTheme.colorScheme.onSurface else OnAmberContainer
                        )
                        Text(
                            text = if (isReadyToGrade) {
                                "${activeExam.subject} • ${answerKeys.size} soal • KKTP ${activeExam.kkm} • Mode ${aiMode.label}"
                            } else {
                                "Lengkapi nama ujian & kunci jawaban di tab Beranda terlebih dahulu."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isReadyToGrade) MaterialTheme.colorScheme.onSurfaceVariant else OnAmberContainer.copy(alpha = 0.85f)
                        )
                    }
                    if (!isReadyToGrade) {
                        TextButton(onClick = onGoToSetup) {
                            Text("Atur", color = AmberGlow, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Viewfinder / Image Preview Area
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(
                    1.5.dp,
                    if (selectedImage != null) SignalOrange.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                    contentAlignment = Alignment.Center
                ) {
                    if (selectedImage != null) {
                        Image(
                            bitmap = selectedImage.bitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.preview_photo_cd),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                            shape = RoundedCornerShape(50.dp),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(12.dp)
                        ) {
                            Text(
                                text = "Terkompresi • ${selectedImage.sizeLabel} (${selectedImage.width}×${selectedImage.height})",
                                style = MaterialTheme.typography.labelSmall,
                                color = OnEmeraldPassContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        if (!isBusy) {
                            IconButton(
                                onClick = onClearImage,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .background(
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                                        RoundedCornerShape(50.dp)
                                    )
                                    .testTag("clear_photo_button")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Hapus foto terpilih")
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(SignalOrangeContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DocumentScanner,
                                    contentDescription = null,
                                    tint = SignalOrange,
                                    modifier = Modifier.size(38.dp)
                                )
                            }
                            Text(
                                text = "Siap Memindai Lembar Jawaban",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Bisa baca silang, lingkaran, centang, arsiran, coretan revisi, serta esai tulisan tangan tanpa format LJK khusus.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Overlay while compressing or scanning
                    if (isBusy) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.82f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = SignalOrange,
                                    strokeWidth = 4.dp,
                                    modifier = Modifier.size(48.dp)
                                )
                                Text(
                                    text = when (scanState) {
                                        is ScanUiState.Compressing -> "Mengompresi gambar di perangkat..."
                                        is ScanUiState.Scanning -> scanState.statusMessage
                                        else -> "Memproses..."
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SignalOrangeLight
                                )
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth(0.7f)
                                        .clip(RoundedCornerShape(8.dp)),
                                    color = SignalOrange,
                                    trackColor = SignalOrangeContainer
                                )
                            }
                        }
                    }
                }
            }
        }

        // Camera & Gallery Action Buttons
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val hasPerm = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasPerm) launchCamera()
                        else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("open_camera_button")
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.open_camera_label), maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("pick_gallery_button")
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.pick_gallery_label), maxLines = 1)
                }
            }
        }

        // Permission denied / camera error helper
        item {
            AnimatedVisibility(visible = permissionDeniedNote || cameraErrorNote != null) {
                Surface(
                    color = AmberContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = cameraErrorNote
                            ?: "Izin kamera ditolak. Bapak/Ibu tetap dapat mengunggah foto lembar jawaban menggunakan tombol Pilih Galeri.",
                        style = MaterialTheme.typography.bodySmall,
                        color = OnAmberContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // Friendly AI Error Card
        item {
            AnimatedVisibility(visible = scanState is ScanUiState.Error) {
                val errMsg = (scanState as? ScanUiState.Error)?.message.orEmpty()
                Surface(
                    color = CrimsonFailContainer,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CrimsonFail.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = CrimsonFail
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pemindaian Belum Berhasil",
                                style = MaterialTheme.typography.titleSmall,
                                color = OnCrimsonFailContainer
                            )
                            Text(
                                text = errMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = OnCrimsonFailContainer.copy(alpha = 0.9f)
                            )
                            val showTokenBtn = errMsg.contains("App Check", ignoreCase = true) ||
                                errMsg.contains("403")
                            if (showTokenBtn) {
                                val debugToken = remember(errMsg) { getAppCheckDebugToken(context) }
                                if (!debugToken.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Token: $debugToken",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OnCrimsonFailContainer.copy(alpha = 0.85f)
                                    )
                                    TextButton(
                                        onClick = {
                                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cb.setPrimaryClip(ClipData.newPlainText("App Check Debug Token", debugToken))
                                            Toast.makeText(context, "Token Debug App Check disalin!", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.testTag("copy_appcheck_token_button")
                                    ) {
                                        Text(
                                            text = "Salin Token Debug App Check",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SignalOrangeLight
                                        )
                                    }
                                }
                            }
                        }
                        IconButton(onClick = onClearError) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Tutup pesan error",
                                tint = OnCrimsonFailContainer
                            )
                        }
                    }
                }
            }
        }

        // Primary Grade CTA
        item {
            Button(
                onClick = onStartGrading,
                enabled = isReadyToGrade && selectedImage != null && !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("start_ai_grading_button")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isBusy) "Sedang Mengoreksi..." else stringResource(R.string.start_scan_label),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        // Classroom Photography Tips
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = SignalOrangeLight, modifier = Modifier.size(20.dp))
                        Text("Tips Foto Jelas di Ruang Kelas", style = MaterialTheme.typography.titleSmall)
                    }
                    TipLine("Pastikan Nama & No. Absen siswa di bagian atas kertas ikut terfoto.")
                    TipLine("Ambil dari sudut tegak lurus agar tulisan tangan dan coretan mudah dibedakan.")
                    TipLine("Gambar otomatis dikompresi di HP agar hemat kuota & proses lebih cepat.")
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun TipLine(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("•", color = SignalOrange, style = MaterialTheme.typography.bodySmall)
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

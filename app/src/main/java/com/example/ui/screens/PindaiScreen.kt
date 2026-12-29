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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.CrimsonFail
import com.example.ui.theme.CrimsonFailContainer
import com.example.ui.theme.EmeraldPass
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnCrimsonFailContainer
import com.example.ui.theme.OnEmeraldPassContainer
import com.example.ui.theme.SignalOrange
import com.example.ui.theme.SignalOrangeContainer
import com.example.ui.theme.SignalOrangeLight
import com.example.utils.CompressedImageResult
import com.example.utils.ImageProcessor
import kotlin.math.roundToInt

private const val MAX_MULTI_PAGES = 10

@Composable
fun PindaiScreen(
    activeExam: ExamEntity?,
    answerKeys: List<AnswerKeyItemEntity>,
    selectedImages: List<CompressedImageResult>,
    scanState: ScanUiState,
    aiMode: AiMode,
    onSelectAiMode: (AiMode) -> Unit,
    onImageSelected: (Uri) -> Unit,
    onMultipleImagesSelected: (List<Uri>) -> Unit,
    onRemoveImage: (Int) -> Unit,
    onClearAllImages: () -> Unit,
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
    var previewIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(selectedImages.size) {
        if (selectedImages.isEmpty()) {
            previewIndex = 0
        } else if (previewIndex >= selectedImages.size) {
            previewIndex = selectedImages.lastIndex
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCaptureUri
        if (success && uri != null) {
            permissionDeniedNote = false
            cameraErrorNote = null
            onImageSelected(uri)
            previewIndex = selectedImages.size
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

    val multiPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = MAX_MULTI_PAGES)
    ) { uris ->
        if (uris.isNotEmpty()) {
            permissionDeniedNote = false
            onMultipleImagesSelected(uris)
        }
    }

    fun triggerCamera() {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) launchCamera()
        else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    fun triggerGallery() {
        multiPhotoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val isReadyToGrade = activeExam != null && answerKeys.isNotEmpty()
    val isBusy = scanState is ScanUiState.Compressing || scanState is ScanUiState.Scanning
    val hasImages = selectedImages.isNotEmpty()
    val canAddMore = selectedImages.size < MAX_MULTI_PAGES
    val activePreview = selectedImages.getOrNull(previewIndex) ?: selectedImages.firstOrNull()
    val totalCompressedBytes = selectedImages.sumOf { it.compressedBytes }
    val totalSizeLabel = if (totalCompressedBytes >= 1024 * 1024) {
        String.format("%.1f MB", totalCompressedBytes / (1024f * 1024f))
    } else {
        "${(totalCompressedBytes / 1024f).roundToInt().coerceAtLeast(1)} KB"
    }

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

        // Viewfinder / Active Page Preview Area
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(
                    1.5.dp,
                    if (hasImages) SignalOrange.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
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
                    if (activePreview != null) {
                        Image(
                            bitmap = activePreview.bitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.preview_photo_cd),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                        // Page indicator badge top-left
                        Surface(
                            color = SignalOrange,
                            shape = RoundedCornerShape(50.dp),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(12.dp)
                        ) {
                            Text(
                                text = "Hal. ${previewIndex + 1} / ${selectedImages.size}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1C0C00),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        // Compression info badge bottom-left
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                            shape = RoundedCornerShape(50.dp),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(12.dp)
                        ) {
                            Text(
                                text = "Terkompresi • ${activePreview.sizeLabel} (${activePreview.width}×${activePreview.height})",
                                style = MaterialTheme.typography.labelSmall,
                                color = OnEmeraldPassContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        // Remove current page button top-right
                        if (!isBusy) {
                            IconButton(
                                onClick = { onRemoveImage(previewIndex) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .background(
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                                        RoundedCornerShape(50.dp)
                                    )
                                    .testTag("remove_current_photo_button")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Hapus halaman ini")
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
                                text = "Siap Memindai Multi-Halaman",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Ambil atau pilih hingga $MAX_MULTI_PAGES foto sekaligus untuk 1 siswa. Mendukung PG, coretan revisi, serta esai.",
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

        // Multi-Page Thumbnail Strip
        if (hasImages) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${selectedImages.size} halaman • Total $totalSizeLabel",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = onClearAllImages,
                            enabled = !isBusy,
                            modifier = Modifier.testTag("clear_all_photos_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = CrimsonFail
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Hapus Semua", color = CrimsonFail, style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        itemsIndexed(selectedImages) { index, img ->
                            val isSelected = index == previewIndex
                            Box(
                                modifier = Modifier
                                    .size(width = 72.dp, height = 88.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) SignalOrange else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable { previewIndex = index }
                                    .testTag("page_thumb_$index")
                            ) {
                                Image(
                                    bitmap = img.bitmap.asImageBitmap(),
                                    contentDescription = "Halaman ${index + 1}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Surface(
                                    color = if (isSelected) SignalOrange else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                    shape = RoundedCornerShape(topEnd = 8.dp),
                                    modifier = Modifier.align(Alignment.BottomStart)
                                ) {
                                    Text(
                                        text = "Hal. ${index + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) Color(0xFF1C0C00) else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        if (canAddMore && !isBusy) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = SignalOrangeContainer.copy(alpha = 0.65f),
                                    border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .size(width = 72.dp, height = 88.dp)
                                        .clickable { triggerCamera() }
                                        .testTag("add_page_camera_chip")
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AddAPhoto,
                                            contentDescription = "Tambah halaman lewat kamera",
                                            tint = SignalOrangeLight,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "+ Hal.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SignalOrangeLight,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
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
                    onClick = { triggerCamera() },
                    enabled = !isBusy && canAddMore,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("open_camera_button")
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (hasImages) "Tambah Foto" else stringResource(R.string.open_camera_label),
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = { triggerGallery() },
                    enabled = !isBusy && canAddMore,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("pick_gallery_button")
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (hasImages) "Tambah Galeri" else stringResource(R.string.pick_gallery_label),
                        maxLines = 1
                    )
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
                            ?: "Izin kamera ditolak. Bapak/Ibu tetap dapat mengunggah multi-foto lembar jawaban menggunakan tombol Pilih Galeri.",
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

        // Quick AI Speed Mode Switcher
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = aiMode == AiMode.CEPAT,
                    onClick = { onSelectAiMode(AiMode.CEPAT) },
                    enabled = !isBusy,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    label = { Text("Mode Cepat", maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SignalOrangeContainer,
                        selectedLabelColor = SignalOrangeLight,
                        selectedLeadingIconColor = SignalOrange
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("ai_mode_fast_chip")
                )
                FilterChip(
                    selected = aiMode == AiMode.AKURAT,
                    onClick = { onSelectAiMode(AiMode.AKURAT) },
                    enabled = !isBusy,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    label = { Text("Mode Akurat", maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SignalOrangeContainer,
                        selectedLabelColor = SignalOrangeLight,
                        selectedLeadingIconColor = SignalOrange
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("ai_mode_accurate_chip")
                )
            }
        }

        // Primary Grade CTA
        item {
            Button(
                onClick = onStartGrading,
                enabled = isReadyToGrade && hasImages && !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("start_ai_grading_button")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        isBusy -> "Sedang Mengoreksi..."
                        selectedImages.size > 1 -> "Koreksi ${selectedImages.size} Halaman dengan AI"
                        else -> stringResource(R.string.start_scan_label)
                    },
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
                        Text("Tips Foto Jelas & Multi-Halaman", style = MaterialTheme.typography.titleSmall)
                    }
                    TipLine("Untuk tes lebih dari 1 halaman, foto berurutan dari Hal. 1 atau pilih sekaligus lewat Galeri.")
                    TipLine("Pastikan Nama & No. Absen siswa di bagian atas Halaman 1 ikut terfoto.")
                    TipLine("Semua foto otomatis dikompresi di HP agar hemat kuota & koreksi tetap cepat.")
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

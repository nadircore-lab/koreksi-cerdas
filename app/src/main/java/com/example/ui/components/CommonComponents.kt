package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AiMode
import com.example.data.AnswerKeyItemEntity
import com.example.data.AnswerStatus
import com.example.data.DetailJawaban
import com.example.data.GradingResult
import com.example.data.QuestionType
import com.example.data.UserSettings
import com.example.data.formatScore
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
import com.example.ui.theme.WhatsAppDark
import com.example.ui.theme.WhatsAppGreen

@Composable
fun StatusBadge(
    label: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        shape = RoundedCornerShape(50.dp),
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.25f))
    ) {
        Text(
            text = label,
            color = contentColor,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ScoreRingGauge(
    score: Double,
    kkm: Int,
    size: Dp = 104.dp,
    modifier: Modifier = Modifier
) {
    val isPass = score >= kkm
    val accent = if (isPass) EmeraldPass else SignalOrange
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val sweepAngle = ((score / 100.0).coerceIn(0.0, 1.0) * 360.0).toFloat()

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 9.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            drawArc(
                color = accent,
                startAngle = -90f,
                sweepAngle = sweepAngle,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = formatScore(score),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "/ 100",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SettingsDialog(
    settings: UserSettings,
    userDisplayName: String,
    userEmail: String,
    isSyncing: Boolean,
    syncStatusText: String,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (teacherName: String, schoolName: String, defaultKkm: Int, aiMode: AiMode) -> Unit
) {
    var teacher by remember(settings) { mutableStateOf(settings.teacherName) }
    var school by remember(settings) { mutableStateOf(settings.schoolName) }
    var kkmText by remember(settings) { mutableStateOf(settings.defaultKkm.toString()) }
    var selectedMode by remember(settings) { mutableStateOf(settings.aiMode) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Pengaturan Aplikasi",
                        style = MaterialTheme.typography.titleLarge
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup")
                    }
                }

                // Signed-in Google Account Sync Card
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(SignalOrangeContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = userDisplayName.firstOrNull()?.uppercaseChar()?.toString() ?: "G",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = SignalOrangeLight
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = userDisplayName.ifBlank { "Akun Google" },
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = userEmail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.CloudDone,
                                contentDescription = "Tersinkronisasi dengan Google",
                                tint = EmeraldPass,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        if (syncStatusText.isNotBlank()) {
                            Text(
                                text = syncStatusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onSyncNow,
                                enabled = !isSyncing,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("sync_now_button")
                            ) {
                                if (isSyncing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = SignalOrange
                                    )
                                } else {
                                    Icon(
                                        Icons.Rounded.Sync,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isSyncing) "Menyinkron..." else "Sinkron", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onSignOut()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("sign_out_google_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Logout,
                                    contentDescription = null,
                                    tint = CrimsonFail,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Keluar", color = CrimsonFail, maxLines = 1)
                            }
                        }
                    }
                }

                Surface(
                    color = EmeraldPassContainer,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, EmeraldPass.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = EmeraldPass,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Gemini Vision Aktif Otomatis",
                                style = MaterialTheme.typography.titleSmall,
                                color = OnEmeraldPassContainer
                            )
                            Text(
                                text = "Koneksi AI sudah terverifikasi melalui Firebase AI Logic. Bapak/Ibu tidak perlu memasukkan API Key secara manual.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OnEmeraldPassContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }

                Text(
                    text = "Mode Model AI",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AiMode.entries.forEach { mode ->
                    Surface(
                        onClick = { selectedMode = mode },
                        color = if (selectedMode == mode) SignalOrangeContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(14.dp),
                        border = if (selectedMode == mode) {
                            BorderStroke(1.dp, SignalOrange.copy(alpha = 0.6f))
                        } else null
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedMode == mode,
                                onClick = { selectedMode = mode }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = mode.desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = teacher,
                    onValueChange = { teacher = it },
                    label = { Text("Nama Guru (opsional)") },
                    placeholder = { Text("Misal: Budi Santoso, S.Pd.") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = school,
                    onValueChange = { school = it },
                    label = { Text("Nama Sekolah (opsional)") },
                    placeholder = { Text("Misal: SMPN 1 Nusantara") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = kkmText,
                    onValueChange = { kkmText = it.filter { ch -> ch.isDigit() }.take(3) },
                    label = { Text("KKM / KKTP Bawaan (0-100)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Batal")
                    }
                    Button(
                        onClick = {
                            onSave(teacher, school, kkmText.toIntOrNull() ?: 75, selectedMode)
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_settings_button")
                    ) {
                        Text("Simpan")
                    }
                }

                Text(
                    text = "Dikembangkan oleh nadircore • com.nadircore.koreksicerdas",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        }
    }
}

@Composable
fun QuickInputDialog(
    onDismiss: () -> Unit,
    onApply: (rawText: String, weight: Double, replaceExisting: Boolean) -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    var weightText by remember { mutableStateOf("10") }
    var replaceExisting by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = SignalOrange)
                Text("Input Cepat Kunci Jawaban", style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Ketik berurutan lalu aplikasi otomatis menguraikannya menjadi daftar soal.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    label = { Text("Daftar Kunci") },
                    placeholder = { Text("1:A, 2:B, 3:C, 4:D, 5:A") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_input_field")
                )
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { weightText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Bobot Nilai per Soal") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Ganti semua soal lama",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Switch(
                        checked = replaceExisting,
                        onCheckedChange = { replaceExisting = it }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val weight = weightText.toDoubleOrNull()?.takeIf { it > 0 } ?: 10.0
                    onApply(inputText, weight, replaceExisting)
                    onDismiss()
                },
                modifier = Modifier.testTag("apply_quick_input_button")
            ) {
                Text("Uraikan Soal")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnswerKeyEditorSheet(
    initialItem: AnswerKeyItemEntity?,
    nextNumber: Int,
    onDismiss: () -> Unit,
    onSave: (AnswerKeyItemEntity) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var numberText by remember(initialItem, nextNumber) {
        mutableStateOf((initialItem?.number ?: nextNumber).toString())
    }
    var selectedType by remember(initialItem) {
        mutableStateOf(initialItem?.questionType ?: QuestionType.PG)
    }
    var keyOrRubric by remember(initialItem) {
        mutableStateOf(initialItem?.keyOrRubric ?: "")
    }
    var weightText by remember(initialItem) {
        mutableStateOf(formatScore(initialItem?.weight ?: 10.0))
    }
    var topic by remember(initialItem) {
        mutableStateOf(initialItem?.topic ?: "")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initialItem == null) "Tambah Kunci Soal" else "Edit Soal No. ${initialItem.number}",
                style = MaterialTheme.typography.titleLarge
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuestionType.entries.forEach { qType ->
                    FilterChip(
                        selected = selectedType == qType,
                        onClick = { selectedType = qType },
                        label = { Text(qType.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SignalOrangeContainer,
                            selectedLabelColor = SignalOrangeLight
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = numberText,
                    onValueChange = { numberText = it.filter { ch -> ch.isDigit() }.take(3) },
                    label = { Text("No. Soal") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { weightText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Bobot Nilai") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }

            if (selectedType == QuestionType.PG) {
                Text(
                    text = "Pilih Kunci Jawaban",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("A", "B", "C", "D", "E").forEach { option ->
                        val isSelected = keyOrRubric.equals(option, ignoreCase = true)
                        FilterChip(
                            selected = isSelected,
                            onClick = { keyOrRubric = option },
                            label = { Text(option, fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SignalOrange,
                                selectedLabelColor = Color(0xFF1C0C00)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                OutlinedTextField(
                    value = keyOrRubric,
                    onValueChange = { keyOrRubric = it },
                    label = { Text("Kunci Jawaban / Rubrik Skor Parsial") },
                    placeholder = { Text("Tulis jawaban benar dan kriteria poin parsial...") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OutlinedTextField(
                value = topic,
                onValueChange = { topic = it },
                label = { Text("Topik / Materi") },
                placeholder = { Text("Misal: Teorema Pythagoras") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = {
                    val number = numberText.toIntOrNull()?.coerceAtLeast(1) ?: nextNumber
                    val weight = weightText.toDoubleOrNull()?.takeIf { it > 0 } ?: 10.0
                    val cleanKey = keyOrRubric.trim().ifBlank { if (selectedType == QuestionType.PG) "A" else "-" }
                    onSave(
                        AnswerKeyItemEntity(
                            id = initialItem?.id ?: 0L,
                            examId = initialItem?.examId ?: 0L,
                            number = number,
                            type = selectedType.code,
                            keyOrRubric = if (selectedType == QuestionType.PG) cleanKey.uppercase() else cleanKey,
                            weight = weight,
                            topic = topic.trim()
                        )
                    )
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_answer_key_button")
            ) {
                Text("Simpan Kunci Soal")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualReviewSheet(
    detail: DetailJawaban,
    keyItem: AnswerKeyItemEntity?,
    onDismiss: () -> Unit,
    onSave: (AnswerStatus, Double, String, String) -> Unit
) {
    val maxWeight = keyItem?.weight ?: 10.0
    var selectedStatus by remember(detail) { mutableStateOf(detail.status) }
    var scoreText by remember(detail) { mutableStateOf(formatScore(detail.skorDidapat)) }
    var studentAns by remember(detail) { mutableStateOf(detail.jawabanSiswa) }
    var noteText by remember(detail) { mutableStateOf(detail.catatan) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Review Manual • Soal No. ${detail.no}",
                style = MaterialTheme.typography.titleLarge
            )
            if (keyItem != null) {
                Text(
                    text = "Kunci: ${keyItem.keyOrRubric}  •  Bobot Maks: ${formatScore(maxWeight)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AnswerStatus.entries.forEach { st ->
                    val (bg, fg) = when (st) {
                        AnswerStatus.BENAR -> EmeraldPassContainer to OnEmeraldPassContainer
                        AnswerStatus.PARSIAL -> AmberContainer to OnAmberContainer
                        AnswerStatus.SALAH -> CrimsonFailContainer to OnCrimsonFailContainer
                    }
                    FilterChip(
                        selected = selectedStatus == st,
                        onClick = {
                            selectedStatus = st
                            scoreText = when (st) {
                                AnswerStatus.BENAR -> formatScore(maxWeight)
                                AnswerStatus.SALAH -> "0"
                                AnswerStatus.PARSIAL -> formatScore(maxWeight / 2.0)
                            }
                        },
                        label = { Text(st.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = bg,
                            selectedLabelColor = fg
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            OutlinedTextField(
                value = studentAns,
                onValueChange = { studentAns = it },
                label = { Text("Jawaban Siswa") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = scoreText,
                onValueChange = { scoreText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text("Skor Didapat (0 - ${formatScore(maxWeight)})") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("Catatan Guru") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    val parsedScore = (scoreText.toDoubleOrNull() ?: 0.0).coerceIn(0.0, maxWeight)
                    onSave(selectedStatus, parsedScore, noteText, studentAns)
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_manual_review_button")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Simpan Koreksi Manual")
            }
        }
    }
}

@Composable
fun WhatsAppCardModal(
    result: GradingResult,
    bitmap: Bitmap?,
    onDismiss: () -> Unit,
    onCopyMessage: (String) -> Unit,
    onDownloadImage: () -> Unit,
    onShareWhatsApp: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pratinjau Kartu Laporan", style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup pratinjau")
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1080f / 1380f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                    contentAlignment = Alignment.Center
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "Kartu laporan siswa siap dibagikan",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = SignalOrange)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Merender kartu laporan...", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Pesan Santun untuk Wali Murid",
                            style = MaterialTheme.typography.labelMedium,
                            color = SignalOrangeLight
                        )
                        Text(
                            text = result.pesanWaOrtu,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onCopyMessage(result.pesanWaOrtu) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("copy_wa_text_button")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Salin Teks", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onDownloadImage,
                        enabled = bitmap != null,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("download_card_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Unduh PNG", maxLines = 1)
                    }
                }

                Button(
                    onClick = onShareWhatsApp,
                    enabled = bitmap != null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WhatsAppGreen,
                        contentColor = WhatsAppDark
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("send_whatsapp_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Kirim ke WhatsApp", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

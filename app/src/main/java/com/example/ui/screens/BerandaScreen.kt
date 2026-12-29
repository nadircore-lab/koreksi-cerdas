package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.ai.VoiceRubricDraft
import com.example.data.AnswerKeyItemEntity
import com.example.data.ExamEntity
import com.example.data.QuestionType
import com.example.data.formatScore
import com.example.ui.VoiceRubricUiState
import com.example.ui.components.AnswerKeyEditorSheet
import com.example.ui.components.QuickInputDialog
import com.example.ui.components.StatusBadge
import com.example.ui.components.VoiceRubricModal
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OnSignalOrange
import com.example.ui.theme.SignalOrange
import com.example.ui.theme.SignalOrangeContainer
import com.example.ui.theme.SignalOrangeLight
import com.example.ui.theme.SkyEnrichContainer
import com.example.ui.theme.OnSkyEnrichContainer

@Composable
fun BerandaScreen(
    allExams: List<ExamEntity>,
    activeExam: ExamEntity?,
    answerKeys: List<AnswerKeyItemEntity>,
    defaultKkm: Int,
    onSelectExam: (Long) -> Unit,
    onSaveExam: (existingId: Long, title: String, subject: String, kkm: Int) -> Unit,
    onCreateNewExam: () -> Unit,
    onDeleteActiveExam: () -> Unit,
    onLoadSampleData: () -> Unit,
    onApplyQuickInput: (String, Double, Boolean) -> Unit,
    onSaveAnswerKey: (AnswerKeyItemEntity) -> Unit,
    onDeleteAnswerKey: (AnswerKeyItemEntity) -> Unit,
    voiceRubricState: VoiceRubricUiState,
    onProcessVoiceTranscript: (String) -> Unit,
    onConfirmVoiceRubric: (VoiceRubricDraft) -> Unit,
    onResetVoiceRubric: () -> Unit,
    onGoToScan: () -> Unit
) {
    val context = LocalContext.current
    var title by remember(activeExam?.id, activeExam?.title) {
        mutableStateOf(activeExam?.title ?: "")
    }
    var subject by remember(activeExam?.id, activeExam?.subject) {
        mutableStateOf(activeExam?.subject ?: "")
    }
    var kkmText by remember(activeExam?.id, activeExam?.kkm, defaultKkm) {
        mutableStateOf((activeExam?.kkm ?: defaultKkm).toString())
    }

    var showQuickInput by remember { mutableStateOf(false) }
    var showKeySheet by remember { mutableStateOf(false) }
    var editingKey by remember { mutableStateOf<AnswerKeyItemEntity?>(null) }
    var showVoiceModal by remember { mutableStateOf(false) }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        onResetVoiceRubric()
        showVoiceModal = true
    }

    val totalWeight = remember(answerKeys) { answerKeys.sumOf { it.weight } }
    val nextQuestionNumber = remember(answerKeys) { (answerKeys.maxOfOrNull { it.number } ?: 0) + 1 }
    val existingNumbers = remember(answerKeys) { answerKeys.map { it.number }.toSet() }

    val heroPreviewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_scan_hero_1798506851293)
    } else null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
            ) {
                AsyncImage(
                    model = R.drawable.img_scan_hero_1798506851293,
                    contentDescription = stringResource(R.string.scan_hero_cd),
                    placeholder = heroPreviewPainter,
                    error = heroPreviewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    ObsidianBg.copy(alpha = 0.96f),
                                    ObsidianBg.copy(alpha = 0.78f),
                                    Color.Transparent
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    StatusBadge(
                        label = stringResource(R.string.hero_badge),
                        containerColor = SignalOrangeContainer.copy(alpha = 0.92f),
                        contentColor = SignalOrangeLight
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth(0.78f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.hero_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.hero_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }
            }
        }

        // Exam Switcher Row
        if (allExams.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Ujian Tersimpan",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = onCreateNewExam,
                            modifier = Modifier.testTag("create_new_exam_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Ujian Baru")
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        allExams.forEach { exam ->
                            val selected = exam.id == activeExam?.id
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectExam(exam.id) },
                                label = {
                                    Text(
                                        text = exam.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SignalOrange,
                                    selectedLabelColor = Color(0xFF1C0C00)
                                )
                            )
                        }
                    }
                }
            }
        }

        // Exam Metadata Form Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (activeExam == null) "Buat Ujian Aktif" else "Detail Ujian Aktif",
                            style = MaterialTheme.typography.titleLarge
                        )
                        if (activeExam != null) {
                            IconButton(
                                onClick = onDeleteActiveExam,
                                modifier = Modifier.testTag("delete_exam_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Hapus ujian aktif",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Nama Ujian") },
                        placeholder = { Text("Misal: UH Matematika Kelas 8A") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("exam_title_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = subject,
                            onValueChange = { subject = it },
                            label = { Text("Mata Pelajaran") },
                            placeholder = { Text("Matematika") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.7f)
                                .testTag("exam_subject_input")
                        )
                        OutlinedTextField(
                            value = kkmText,
                            onValueChange = { kkmText = it.filter { ch -> ch.isDigit() }.take(3) },
                            label = { Text("KKM/KKTP") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("exam_kkm_input")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                onSaveExam(
                                    activeExam?.id ?: 0L,
                                    title,
                                    subject,
                                    kkmText.toIntOrNull() ?: defaultKkm
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("save_exam_button")
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (activeExam == null) "Buat Ujian" else "Simpan")
                        }
                        FilledTonalButton(
                            onClick = onLoadSampleData,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("load_sample_data_button")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.sample_data_label))
                        }
                    }
                }
            }
        }

        // Answer Key Header + Quick Actions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Kunci Jawaban (${answerKeys.size} Soal)",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Total bobot nilai: ${formatScore(totalWeight)} poin",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (answerKeys.isNotEmpty()) {
                        FilledTonalButton(
                            onClick = onGoToScan,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("shortcut_scan_button")
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pindai")
                        }
                    }
                }

                // Prominent Voice-to-Rubric Action Button
                Button(
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        hasMicPermission = granted
                        if (granted) {
                            onResetVoiceRubric()
                            showVoiceModal = true
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SignalOrange,
                        contentColor = OnSignalOrange
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("record_rubric_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = "Rekam suara rubrik esai",
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.record_rubric_label),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showQuickInput = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("quick_input_button")
                    ) {
                        Icon(
                            Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = SignalOrange,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.quick_input_label), maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = {
                            if (activeExam == null) {
                                onSaveExam(0L, title.ifBlank { "Ujian Baru" }, subject.ifBlank { "Umum" }, kkmText.toIntOrNull() ?: defaultKkm)
                            }
                            editingKey = null
                            showKeySheet = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("add_question_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.add_question_label), maxLines = 1)
                    }
                }
            }
        }

        if (answerKeys.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlaylistAddCheck,
                            contentDescription = null,
                            tint = SignalOrangeLight,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "Belum Ada Kunci Jawaban",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Gunakan \"Input Cepat\" (contoh: 1:A, 2:B, 3:C), tambah soal satu per satu, atau muat \"Contoh Data\" untuk langsung mencoba.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(answerKeys, key = { it.id }) { item ->
                AnswerKeyRowCard(
                    item = item,
                    onEdit = {
                        editingKey = item
                        showKeySheet = true
                    },
                    onDelete = { onDeleteAnswerKey(item) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showQuickInput) {
        QuickInputDialog(
            onDismiss = { showQuickInput = false },
            onApply = onApplyQuickInput
        )
    }

    if (showKeySheet) {
        AnswerKeyEditorSheet(
            initialItem = editingKey,
            nextNumber = nextQuestionNumber,
            onDismiss = { showKeySheet = false },
            onSave = onSaveAnswerKey
        )
    }

    if (showVoiceModal) {
        VoiceRubricModal(
            uiState = voiceRubricState,
            hasMicPermission = hasMicPermission,
            existingQuestionNumbers = existingNumbers,
            onProcessTranscript = onProcessVoiceTranscript,
            onConfirmDraft = { draft ->
                onConfirmVoiceRubric(draft)
                showVoiceModal = false
            },
            onResetToRecord = onResetVoiceRubric,
            onDismiss = {
                onResetVoiceRubric()
                showVoiceModal = false
            }
        )
    }
}

@Composable
private fun AnswerKeyRowCard(
    item: AnswerKeyItemEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isPg = item.questionType == QuestionType.PG
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isPg) SignalOrangeContainer else SkyEnrichContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = item.number.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isPg) SignalOrangeLight else OnSkyEnrichContainer
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isPg) "Kunci: ${item.keyOrRubric}" else "Rubrik Esai",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    StatusBadge(
                        label = item.questionType.code,
                        containerColor = if (isPg) SignalOrangeContainer else SkyEnrichContainer,
                        contentColor = if (isPg) SignalOrangeLight else OnSkyEnrichContainer
                    )
                    Text(
                        text = "${formatScore(item.weight)} poin",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!isPg) {
                    Text(
                        text = item.keyOrRubric,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (item.topic.isNotBlank()) {
                    Text(
                        text = "Topik: ${item.topic}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row {
                IconButton(onClick = onEdit) {
                    Icon(
                        Icons.Rounded.Edit,
                        contentDescription = "Edit soal ${item.number}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Hapus soal ${item.number}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

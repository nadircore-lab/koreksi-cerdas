package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AnswerKeyItemEntity
import com.example.data.AnswerStatus
import com.example.data.DetailJawaban
import com.example.data.ExamEntity
import com.example.data.GradingResult
import com.example.data.formatScore
import com.example.ui.components.ManualReviewSheet
import com.example.ui.components.ScoreRingGauge
import com.example.ui.components.StatusBadge
import com.example.ui.components.WhatsAppCardModal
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
fun HasilScreen(
    activeExam: ExamEntity?,
    answerKeys: List<AnswerKeyItemEntity>,
    result: GradingResult?,
    isSaved: Boolean,
    reportCardBitmap: Bitmap?,
    onEditIdentity: (name: String, attendanceNo: String) -> Unit,
    onOverrideDetail: (questionNo: Int, status: AnswerStatus, score: Double, note: String, studentAnswer: String) -> Unit,
    onSaveToRecap: () -> Unit,
    onCopyText: (String, String) -> Unit,
    onOpenWhatsAppModal: () -> Unit,
    onDismissWhatsAppModal: () -> Unit,
    onDownloadCard: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onGoToScan: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedDetail by remember { mutableStateOf<DetailJawaban?>(null) }
    var showEditStudentDialog by remember { mutableStateOf(false) }
    var showWaModal by remember { mutableStateOf(false) }

    val keyByNo = remember(answerKeys) { answerKeys.associateBy { it.number } }
    val emptyPreviewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_recap_1798506850008)
    } else null

    if (result == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AsyncImage(
                    model = R.drawable.img_empty_recap_1798506850008,
                    contentDescription = stringResource(R.string.empty_recap_cd),
                    placeholder = emptyPreviewPainter,
                    error = emptyPreviewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(168.dp)
                        .clip(RoundedCornerShape(28.dp))
                )
                Text(
                    text = "Belum Ada Hasil Koreksi",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "Pindai lembar jawaban siswa di tab Pindai atau buka salah satu data dari tab Rekap Kelas.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onGoToScan,
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("empty_hasil_scan_button")
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Mulai Pindai Sekarang")
                }
            }
        }
        return
    }

    val kkm = activeExam?.kkm ?: 75

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Student Summary Card
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(
                    1.dp,
                    if (result.isTuntas) EmeraldPass.copy(alpha = 0.35f) else SignalOrange.copy(alpha = 0.45f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = result.namaSiswa,
                                    style = MaterialTheme.typography.headlineSmall,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                IconButton(onClick = { showEditStudentDialog = true }) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "Ubah nama dan nomor absen",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                text = "No. Absen: ${result.nomorAbsen}  •  KKTP: $kkm",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusBadge(
                                    label = result.statusKetuntasan,
                                    containerColor = if (result.isTuntas) EmeraldPassContainer else CrimsonFailContainer,
                                    contentColor = if (result.isTuntas) OnEmeraldPassContainer else OnCrimsonFailContainer
                                )
                                if (result.reviewCount > 0) {
                                    StatusBadge(
                                        label = "${result.reviewCount} Perlu Review",
                                        containerColor = AmberContainer,
                                        contentColor = OnAmberContainer
                                    )
                                }
                            }
                        }

                        ScoreRingGauge(
                            score = result.nilaiAkhir,
                            kkm = kkm,
                            size = 104.dp
                        )
                    }

                    // Primary Save & WhatsApp Share Actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onSaveToRecap,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("save_to_recap_button")
                        ) {
                            Icon(
                                if (isSaved) Icons.Rounded.BookmarkAdded else Icons.Rounded.Save,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isSaved) "Tersimpan" else "Simpan Rekap",
                                maxLines = 1
                            )
                        }
                        Button(
                            onClick = {
                                onOpenWhatsAppModal()
                                showWaModal = true
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = WhatsAppGreen,
                                contentColor = WhatsAppDark
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("share_whatsapp_card_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Kartu WA", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Kurikulum Merdeka Narrative Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = SignalOrangeContainer.copy(alpha = 0.45f)),
                border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Narasi Capaian Kurikulum Merdeka",
                            style = MaterialTheme.typography.titleSmall,
                            color = SignalOrangeLight
                        )
                        OutlinedButton(
                            onClick = { onCopyText(result.narasiRapor, "Narasi rapor disalin.") },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("copy_narrative_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.copy_narrative_label), maxLines = 1)
                        }
                    }
                    Text(
                        text = result.narasiRapor,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Detail List Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Rincian Jawaban (${result.detailJawaban.size} Soal)",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "Ketuk untuk koreksi manual",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items(result.detailJawaban, key = { it.no }) { detail ->
            val keyItem = keyByNo[detail.no]
            val maxWeight = keyItem?.weight ?: 10.0
            DetailAnswerRow(
                detail = detail,
                topic = keyItem?.topic.orEmpty(),
                maxWeight = maxWeight,
                onClick = { selectedDetail = detail }
            )
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    val editingDetail = selectedDetail
    if (editingDetail != null) {
        ManualReviewSheet(
            detail = editingDetail,
            keyItem = keyByNo[editingDetail.no],
            onDismiss = { selectedDetail = null },
            onSave = { status, score, note, ans ->
                onOverrideDetail(editingDetail.no, status, score, note, ans)
            }
        )
    }

    if (showEditStudentDialog) {
        var nameInput by remember { mutableStateOf(result.namaSiswa) }
        var absenInput by remember { mutableStateOf(result.nomorAbsen) }
        AlertDialog(
            onDismissRequest = { showEditStudentDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Perbaiki Identitas Siswa") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Nama Siswa") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = absenInput,
                        onValueChange = { absenInput = it },
                        label = { Text("Nomor Absen") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onEditIdentity(nameInput, absenInput)
                        showEditStudentDialog = false
                    }
                ) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { showEditStudentDialog = false }) { Text("Batal") }
            }
        )
    }

    if (showWaModal) {
        WhatsAppCardModal(
            result = result,
            bitmap = reportCardBitmap,
            onDismiss = {
                showWaModal = false
                onDismissWhatsAppModal()
            },
            onCopyMessage = { msg -> onCopyText(msg, "Pesan WhatsApp santun disalin.") },
            onDownloadImage = onDownloadCard,
            onShareWhatsApp = onShareWhatsApp
        )
    }
}

@Composable
private fun DetailAnswerRow(
    detail: DetailJawaban,
    topic: String,
    maxWeight: Double,
    onClick: () -> Unit
) {
    val isReview = detail.perluReviewGuru
    val (accent, container, onContainer, label) = when {
        isReview -> Quad(AmberGlow, AmberContainer, OnAmberContainer, "Perlu Review")
        detail.status == AnswerStatus.BENAR -> Quad(EmeraldPass, EmeraldPassContainer, OnEmeraldPassContainer, "Benar")
        detail.status == AnswerStatus.PARSIAL -> Quad(AmberGlow, AmberContainer, OnAmberContainer, "Parsial")
        else -> Quad(CrimsonFail, CrimsonFailContainer, OnCrimsonFailContainer, "Salah")
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = if (isReview) 0.7f else 0.3f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(container),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = detail.no.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    color = onContainer
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusBadge(
                            label = label,
                            containerColor = container,
                            contentColor = onContainer
                        )
                        if (isReview) {
                            Icon(
                                Icons.Rounded.WarningAmber,
                                contentDescription = "Perlu review guru",
                                tint = AmberGlow,
                                modifier = Modifier.size(16.dp)
                            )
                        } else if (detail.status == AnswerStatus.BENAR) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = EmeraldPass,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Text(
                        text = "${formatScore(detail.skorDidapat)}/${formatScore(maxWeight)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = onContainer
                    )
                }

                Text(
                    text = "Jawaban: ${detail.jawabanSiswa}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (topic.isNotBlank()) {
                    Text(
                        text = "Materi: $topic",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (detail.catatan.isNotBlank()) {
                    Text(
                        text = detail.catatan,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isReview) OnAmberContainer else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

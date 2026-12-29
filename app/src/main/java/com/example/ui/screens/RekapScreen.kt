package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.data.DifferentiationGroup
import com.example.data.ExamEntity
import com.example.data.GradingResult
import com.example.data.formatScore
import com.example.ui.components.StatusBadge
import com.example.ui.theme.CoralSupport
import com.example.ui.theme.CoralSupportContainer
import com.example.ui.theme.CrimsonFail
import com.example.ui.theme.CrimsonFailContainer
import com.example.ui.theme.EmeraldPass
import com.example.ui.theme.EmeraldPassContainer
import com.example.ui.theme.OnCoralSupportContainer
import com.example.ui.theme.OnCrimsonFailContainer
import com.example.ui.theme.OnEmeraldPassContainer
import com.example.ui.theme.OnSkyEnrichContainer
import com.example.ui.theme.SignalOrange
import com.example.ui.theme.SkyEnrich
import com.example.ui.theme.SkyEnrichContainer

private data class MissedQuestionStat(
    val number: Int,
    val topic: String,
    val wrongCount: Int,
    val totalStudents: Int
)

@Composable
fun RekapScreen(
    activeExam: ExamEntity?,
    answerKeys: List<AnswerKeyItemEntity>,
    results: List<GradingResult>,
    onOpenResult: (GradingResult) -> Unit,
    onDeleteResult: (GradingResult) -> Unit,
    onExportCsv: () -> Unit,
    onGoToScan: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedGroupFilter by remember { mutableStateOf<DifferentiationGroup?>(null) }
    val kkm = activeExam?.kkm ?: 75

    val emptyPreviewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_recap_1798506850008)
    } else null

    if (results.isEmpty()) {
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
                Text("Rekap Kelas Masih Kosong", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "Simpan hasil koreksi siswa dari tab Hasil agar analisis kelas dan pengelompokan Kurikulum Merdeka muncul otomatis di sini.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onGoToScan,
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("empty_rekap_scan_button")
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Pindai Lembar Jawaban")
                }
            }
        }
        return
    }

    val averageScore = remember(results) {
        results.map { it.nilaiAkhir }.average()
    }
    val passedCount = remember(results) { results.count { it.isTuntas } }
    val guidanceCount = results.size - passedCount

    val groupedCounts = remember(results, kkm) {
        DifferentiationGroup.entries.associateWith { group ->
            results.count { it.differentiationGroup(kkm) == group }
        }
    }

    val topMissedQuestions = remember(results, answerKeys) {
        val keyByNo = answerKeys.associateBy { it.number }
        val wrongMap = mutableMapOf<Int, Int>()
        results.forEach { student ->
            student.detailJawaban.forEach { detail ->
                if (detail.status != AnswerStatus.BENAR) {
                    wrongMap[detail.no] = (wrongMap[detail.no] ?: 0) + 1
                }
            }
        }
        wrongMap.entries
            .sortedByDescending { it.value }
            .take(3)
            .map { (no, count) ->
                MissedQuestionStat(
                    number = no,
                    topic = keyByNo[no]?.topic?.ifBlank { "Soal No. $no" } ?: "Soal No. $no",
                    wrongCount = count,
                    totalStudents = results.size
                )
            }
    }

    val filteredStudents = remember(results, selectedGroupFilter, kkm) {
        val base = if (selectedGroupFilter == null) results
        else results.filter { it.differentiationGroup(kkm) == selectedGroupFilter }
        base.sortedBy { it.nomorAbsen.toIntOrNull() ?: Int.MAX_VALUE }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Export Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeExam?.title ?: "Rekap Kelas",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${results.size} siswa terkoreksi • KKTP $kkm",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = onExportCsv,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("export_csv_button")
                ) {
                    Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ekspor CSV", maxLines = 1)
                }
            }
        }

        // KPI Summary Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatCard(
                    label = "Rata-rata",
                    value = formatScore(averageScore),
                    accent = SignalOrange,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = "Tuntas",
                    value = "$passedCount",
                    accent = EmeraldPass,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = "Bimbingan",
                    value = "$guidanceCount",
                    accent = CrimsonFail,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 3 Most Frequently Missed Questions
        if (topMissedQuestions.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.TrendingDown, contentDescription = null, tint = CoralSupport)
                            Text("3 Soal / Materi Paling Sering Salah", style = MaterialTheme.typography.titleMedium)
                        }
                        topMissedQuestions.forEach { stat ->
                            val fraction = (stat.wrongCount.toFloat() / stat.totalStudents.coerceAtLeast(1)).coerceIn(0f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "No. ${stat.number} • ${stat.topic}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${stat.wrongCount}/${stat.totalStudents} siswa",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OnCoralSupportContainer
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { fraction },
                                    color = CoralSupport,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(7.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                )
                            }
                        }
                    }
                }
            }
        }

        // Differentiation Grouping Chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Diferensiasi Kurikulum Merdeka",
                    style = MaterialTheme.typography.titleMedium
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedGroupFilter == null,
                        onClick = { selectedGroupFilter = null },
                        label = { Text("Semua (${results.size})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SignalOrange,
                            selectedLabelColor = Color(0xFF1C0C00)
                        )
                    )
                    DifferentiationGroup.entries.forEach { group ->
                        val (bg, fg) = when (group) {
                            DifferentiationGroup.PENGAYAAN -> SkyEnrichContainer to OnSkyEnrichContainer
                            DifferentiationGroup.REGULER -> EmeraldPassContainer to OnEmeraldPassContainer
                            DifferentiationGroup.PENDAMPINGAN -> CoralSupportContainer to OnCoralSupportContainer
                        }
                        val count = groupedCounts[group] ?: 0
                        FilterChip(
                            selected = selectedGroupFilter == group,
                            onClick = { selectedGroupFilter = group },
                            label = { Text("${group.label} ($count)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = bg,
                                selectedLabelColor = fg
                            )
                        )
                    }
                }
            }
        }

        // Student Table Rows
        items(filteredStudents, key = { it.id }) { student ->
            val group = student.differentiationGroup(kkm)
            val (badgeBg, badgeFg) = when (group) {
                DifferentiationGroup.PENGAYAAN -> SkyEnrichContainer to OnSkyEnrichContainer
                DifferentiationGroup.REGULER -> EmeraldPassContainer to OnEmeraldPassContainer
                DifferentiationGroup.PENDAMPINGAN -> CoralSupportContainer to OnCoralSupportContainer
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenResult(student) },
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = student.nomorAbsen,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = student.namaSiswa,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusBadge(
                                label = group.label,
                                containerColor = badgeBg,
                                contentColor = badgeFg
                            )
                            Text(
                                text = student.statusKetuntasan,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (student.isTuntas) OnEmeraldPassContainer else OnCrimsonFailContainer
                            )
                        }
                    }
                    Text(
                        text = formatScore(student.nilaiAkhir),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (student.isTuntas) EmeraldPass else SignalOrange
                    )
                    IconButton(onClick = { onDeleteResult(student) }) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Hapus hasil ${student.namaSiswa}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = accent
            )
        }
    }
}

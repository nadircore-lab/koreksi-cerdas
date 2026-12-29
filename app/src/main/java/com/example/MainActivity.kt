package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.AssignmentTurnedIn
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.AssignmentTurnedIn
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.ui.KoreksiViewModel
import com.example.ui.MainTab
import com.example.ui.SyncUiState
import androidx.compose.ui.text.style.TextAlign
import com.example.ui.auth.isFirebaseReady
import com.example.ui.auth.signOutGoogleAccount
import com.example.ui.components.SettingsDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BerandaScreen
import com.example.ui.screens.HasilScreen
import com.example.ui.screens.PindaiScreen
import com.example.ui.screens.RekapScreen
import com.example.ui.theme.EmeraldPass
import com.example.ui.theme.KoreksiCerdasTheme
import com.example.ui.theme.SignalOrange
import com.example.ui.theme.SignalOrangeContainer
import com.example.ui.theme.SignalOrangeLight
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class NavItemSpec(
    val tab: MainTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val NAV_ITEMS = listOf(
    NavItemSpec(MainTab.BERANDA, R.string.nav_beranda, Icons.Rounded.Home, Icons.Outlined.Home, "nav_beranda"),
    NavItemSpec(MainTab.PINDAI, R.string.nav_pindai, Icons.Rounded.DocumentScanner, Icons.Outlined.DocumentScanner, "nav_pindai"),
    NavItemSpec(MainTab.HASIL, R.string.nav_hasil, Icons.Rounded.AssignmentTurnedIn, Icons.Outlined.AssignmentTurnedIn, "nav_hasil"),
    NavItemSpec(MainTab.REKAP, R.string.nav_rekap, Icons.Rounded.Assessment, Icons.Outlined.Assessment, "nav_rekap")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or ViewModel creation.
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            KoreksiCerdasTheme {
                AppAuthGate()
            }
        }
    }
}

@Composable
private fun AppAuthGate() {
    val context = LocalContext.current
    val firebaseReady = remember(context) { isFirebaseReady(context) }
    var continueOffline by remember { mutableStateOf(false) }

    if (!firebaseReady) {
        if (continueOffline) {
            key("offline_local") {
                KoreksiCerdasApp(
                    currentUser = null,
                    viewModel = viewModel(key = "offline_local")
                )
            }
        } else {
            FirebaseConfigMissingScreen(
                onContinueLocal = { continueOffline = true }
            )
        }
        return
    }

    val firebaseAuth = remember { runCatching { Firebase.auth }.getOrNull() }
    if (firebaseAuth == null) {
        if (continueOffline) {
            key("offline_local") {
                KoreksiCerdasApp(
                    currentUser = null,
                    viewModel = viewModel(key = "offline_local")
                )
            }
        } else {
            FirebaseConfigMissingScreen(
                onContinueLocal = { continueOffline = true }
            )
        }
        return
    }

    var currentUser by remember { mutableStateOf(firebaseAuth.currentUser) }

    DisposableEffect(firebaseAuth) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        firebaseAuth.addAuthStateListener(listener)
        onDispose { firebaseAuth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = firebaseAuth.currentUser }
        )
    } else {
        // Scope ViewModel & state strictly to signed-in Google UID so account switches reset cleanly
        key(user.uid) {
            KoreksiCerdasApp(
                currentUser = user,
                viewModel = viewModel(key = user.uid)
            )
        }
    }
}

@Composable
private fun FirebaseConfigMissingScreen(
    onContinueLocal: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CloudOff,
                contentDescription = null,
                tint = SignalOrange,
                modifier = Modifier.size(56.dp)
            )
            Text(
                text = "Konfigurasi Firebase Belum Ada",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Text(
                text = "APK ini dibuat tanpa file app/google-services.json, sehingga Login Google, Sinkronisasi Cloud, dan Gemini Vision belum aktif.\n\nTambahkan isi file google-services.json ke GitHub Secret bernama GOOGLE_SERVICES_JSON lalu build ulang APK untuk mengaktifkan semua fitur cloud.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = onContinueLocal,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SignalOrange,
                    contentColor = Color(0xFF1C0C00)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("continue_local_button")
            ) {
                Text(
                    text = "Buka Mode Lokal (Offline)",
                    style = MaterialTheme.typography.titleSmall
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KoreksiCerdasApp(
    currentUser: FirebaseUser?,
    viewModel: KoreksiViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }
    val snackbarHostState = remember { SnackbarHostState() }

    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val allExams by viewModel.allExams.collectAsStateWithLifecycle()
    val activeExam by viewModel.activeExam.collectAsStateWithLifecycle()
    val answerKeys by viewModel.activeAnswerKeys.collectAsStateWithLifecycle()
    val classResults by viewModel.classResults.collectAsStateWithLifecycle()
    val selectedImages by viewModel.selectedImages.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val currentResult by viewModel.currentResult.collectAsStateWithLifecycle()
    val isSaved by viewModel.isSavedCurrentResult.collectAsStateWithLifecycle()
    val reportCardBitmap by viewModel.reportCardBitmap.collectAsStateWithLifecycle()
    val voiceRubricState by viewModel.voiceRubricState.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()

    var showSettingsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun copyToClipboard(text: String, feedback: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("KoreksiCerdas", text))
        scope.launch { snackbarHostState.showSnackbar(feedback) }
    }

    val reviewBadgeCount = currentResult?.reviewCount ?: 0
    val isSyncing = syncState is SyncUiState.Syncing
    val syncStatusText = remember(syncState) {
        when (val s = syncState) {
            is SyncUiState.Idle -> "Siap disinkronkan ke cloud Google."
            is SyncUiState.Syncing -> "Menyinkronkan ujian & nilai..."
            is SyncUiState.Synced -> {
                val time = SimpleDateFormat("HH:mm", Locale("id", "ID")).format(Date(s.summary.syncedAtMs))
                "Tersinkron pukul $time • ${s.summary.syncedExams} ujian, ${s.summary.syncedResults} nilai"
            }
            is SyncUiState.Error -> "Sinkronisasi tertunda (mode lokal aktif)."
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    ),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = SignalOrange,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { viewModel.syncNow(showToast = true) },
                            enabled = !isSyncing,
                            modifier = Modifier.testTag("topbar_sync_button")
                        ) {
                            Icon(
                                imageVector = if (syncState is SyncUiState.Synced) Icons.Rounded.CloudDone else Icons.Rounded.Sync,
                                contentDescription = "Sinkronkan ke email Google",
                                tint = if (syncState is SyncUiState.Synced) EmeraldPass else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { showSettingsDialog = true },
                            modifier = Modifier.testTag("settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = stringResource(R.string.settings_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        NAV_ITEMS.forEach { spec ->
                            val selected = currentTab == spec.tab
                            val showBadge = (spec.tab == MainTab.HASIL && reviewBadgeCount > 0) ||
                                (spec.tab == MainTab.REKAP && classResults.isNotEmpty())
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(spec.tab) },
                                modifier = Modifier.testTag(spec.testTag),
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (showBadge) {
                                                Badge(
                                                    containerColor = SignalOrange,
                                                    contentColor = Color(0xFF1C0C00)
                                                ) {
                                                    val count = if (spec.tab == MainTab.HASIL) reviewBadgeCount else classResults.size
                                                    Text(count.toString())
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) spec.selectedIcon else spec.unselectedIcon,
                                            contentDescription = stringResource(spec.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(spec.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SignalOrangeLight,
                                    selectedTextColor = SignalOrangeLight,
                                    indicatorColor = SignalOrangeContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        NAV_ITEMS.forEach { spec ->
                            val selected = currentTab == spec.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(spec.tab) },
                                modifier = Modifier.testTag(spec.testTag),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) spec.selectedIcon else spec.unselectedIcon,
                                        contentDescription = stringResource(spec.labelRes)
                                    )
                                },
                                label = { Text(stringResource(spec.labelRes)) }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .widthIn(max = 720.dp)
                    ) {
                        when (currentTab) {
                            MainTab.BERANDA -> BerandaScreen(
                                allExams = allExams,
                                activeExam = activeExam,
                                answerKeys = answerKeys,
                                defaultKkm = settings.defaultKkm,
                                onSelectExam = viewModel::selectExam,
                                onSaveExam = viewModel::saveExamDetails,
                                onCreateNewExam = { viewModel.createNewExam(settings.defaultKkm) },
                                onDeleteActiveExam = viewModel::deleteActiveExam,
                                onLoadSampleData = viewModel::loadSampleExam,
                                onApplyQuickInput = viewModel::applyQuickInput,
                                onSaveAnswerKey = viewModel::saveAnswerKeyItem,
                                onDeleteAnswerKey = viewModel::deleteAnswerKeyItem,
                                voiceRubricState = voiceRubricState,
                                onProcessVoiceTranscript = viewModel::processVoiceTranscript,
                                onConfirmVoiceRubric = viewModel::confirmVoiceRubricDraft,
                                onResetVoiceRubric = viewModel::resetVoiceRubricState,
                                onGoToScan = { viewModel.selectTab(MainTab.PINDAI) }
                            )

                            MainTab.PINDAI -> PindaiScreen(
                                activeExam = activeExam,
                                answerKeys = answerKeys,
                                selectedImages = selectedImages,
                                scanState = scanState,
                                aiMode = settings.aiMode,
                                onSelectAiMode = viewModel::setAiMode,
                                onImageSelected = viewModel::onImageSelected,
                                onMultipleImagesSelected = viewModel::onMultipleImagesSelected,
                                onRemoveImage = viewModel::removeSelectedImage,
                                onClearAllImages = viewModel::clearSelectedImages,
                                onClearError = viewModel::clearScanError,
                                onStartGrading = viewModel::startAiGrading,
                                onGoToSetup = { viewModel.selectTab(MainTab.BERANDA) },
                                onBack = { viewModel.selectTab(MainTab.BERANDA) }
                            )

                            MainTab.HASIL -> HasilScreen(
                                activeExam = activeExam,
                                answerKeys = answerKeys,
                                result = currentResult,
                                isSaved = isSaved,
                                reportCardBitmap = reportCardBitmap,
                                onEditIdentity = viewModel::updateStudentIdentity,
                                onOverrideDetail = viewModel::updateDetailOverride,
                                onSaveToRecap = viewModel::saveCurrentResultToRecap,
                                onCopyText = ::copyToClipboard,
                                onOpenWhatsAppModal = viewModel::prepareReportCard,
                                onDismissWhatsAppModal = viewModel::clearReportCard,
                                onDownloadCard = viewModel::downloadReportCardToGallery,
                                onShareWhatsApp = viewModel::shareReportCardViaWhatsApp,
                                onGoToScan = { viewModel.selectTab(MainTab.PINDAI) },
                                onBack = { viewModel.selectTab(MainTab.BERANDA) }
                            )

                            MainTab.REKAP -> RekapScreen(
                                activeExam = activeExam,
                                answerKeys = answerKeys,
                                results = classResults,
                                onOpenResult = viewModel::openResultForReview,
                                onDeleteResult = viewModel::deleteStudentResult,
                                onExportCsv = viewModel::exportCsv,
                                onGoToScan = { viewModel.selectTab(MainTab.PINDAI) },
                                onBack = { viewModel.selectTab(MainTab.BERANDA) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSettingsDialog) {
        SettingsDialog(
            settings = settings,
            userDisplayName = currentUser?.displayName ?: "Mode Lokal (Offline)",
            userEmail = currentUser?.email ?: "Belum terhubung ke Firebase",
            isSyncing = isSyncing,
            syncStatusText = syncStatusText,
            onSyncNow = { viewModel.syncNow(showToast = true) },
            onSignOut = {
                signOutGoogleAccount(
                    credentialManager = credentialManager,
                    scope = scope
                )
            },
            onDismiss = { showSettingsDialog = false },
            onSave = viewModel::updateUserSettings
        )
    }
}

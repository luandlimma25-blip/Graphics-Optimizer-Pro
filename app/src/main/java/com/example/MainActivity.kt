package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.configureAppCheck
import com.example.ui.AppContainer
import com.example.ui.MainViewModel
import com.example.ui.screens.AiScreen
import com.example.ui.screens.GameDetailScreen
import com.example.ui.screens.GamesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LabHubScreen
import com.example.ui.screens.LabToolRoute
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.lab.ApkStudioTool
import com.example.ui.screens.lab.AutomationPipelineTool
import com.example.ui.screens.lab.BackupCenterTool
import com.example.ui.screens.lab.EngineExplorerTool
import com.example.ui.screens.lab.FpsLabTool
import com.example.ui.screens.lab.GraphicsOptimizerTool
import com.example.ui.screens.lab.PerformanceLabTool
import com.example.ui.screens.lab.ShizukuTool
import com.example.ui.theme.GameForgeTheme

private enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    HOME("Início", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    GAMES("Jogos", Icons.Filled.SportsEsports, Icons.Outlined.SportsEsports, "nav_games"),
    LAB("Laboratório", Icons.Filled.Science, Icons.Outlined.Science, "nav_lab"),
    AI("IA", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_ai"),
    PROFILE("Perfil", Icons.Filled.Person, Icons.Outlined.Person, "nav_profile")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI, ViewModels, or Firebase calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        val container = AppContainer(applicationContext)

        setContent {
            val vm: MainViewModel = viewModel(
                factory = object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        return MainViewModel(application, container) as T
                    }
                }
            )
            val prefs by vm.preferences.collectAsStateWithLifecycle()
            val baseDensity = LocalDensity.current
            val customDensity = remember(baseDensity, prefs.fontScaleMultiplier) {
                Density(
                    density = baseDensity.density,
                    fontScale = baseDensity.fontScale * prefs.fontScaleMultiplier
                )
            }

            CompositionLocalProvider(LocalDensity provides customDensity) {
                GameForgeTheme(darkTheme = prefs.darkTheme) {
                    GameForgeAppShell(vm = vm)
                }
            }
        }
    }
}

@Composable
private fun GameForgeAppShell(vm: MainViewModel) {
    val haptics = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }

    val prefs by vm.preferences.collectAsStateWithLifecycle()
    val projects by vm.projects.collectAsStateWithLifecycle()
    val selectedProject by vm.selectedProject.collectAsStateWithLifecycle()
    val reports by vm.reports.collectAsStateWithLifecycle()
    val aiHistory by vm.aiHistory.collectAsStateWithLifecycle()
    val backups by vm.backups.collectAsStateWithLifecycle()
    val backupIntegrity by vm.backupIntegrity.collectAsStateWithLifecycle()
    val automationSteps by vm.automationSteps.collectAsStateWithLifecycle()
    val automationRunning by vm.automationRunning.collectAsStateWithLifecycle()

    val scannedApps by vm.scannedApps.collectAsStateWithLifecycle()
    val scanReport by vm.scanReport.collectAsStateWithLifecycle()
    val isScanning by vm.isScanning.collectAsStateWithLifecycle()
    val scannerStatus by vm.scannerStatus.collectAsStateWithLifecycle()
    val detailProjectId by vm.detailProjectId.collectAsStateWithLifecycle()
    val detailScannedInfo by vm.detailScannedInfo.collectAsStateWithLifecycle()
    val inspectionReport by vm.inspectionReport.collectAsStateWithLifecycle()
    val activeApkFile by vm.activeApkFile.collectAsStateWithLifecycle()
    val hexPreview by vm.hexPreview.collectAsStateWithLifecycle()
    val compareState by vm.compareState.collectAsStateWithLifecycle()
    val labBusy by vm.labBusy.collectAsStateWithLifecycle()
    val statusBanner by vm.statusBanner.collectAsStateWithLifecycle()

    val configDoc by vm.configDoc.collectAsStateWithLifecycle()
    val selectedProfile by vm.selectedProfile.collectAsStateWithLifecycle()
    val lastPatched by vm.lastPatchedContent.collectAsStateWithLifecycle()

    val signatureReport by vm.signatureReport.collectAsStateWithLifecycle()
    val repackResult by vm.repackResult.collectAsStateWithLifecycle()
    val telemetry by vm.telemetry.collectAsStateWithLifecycle()
    val baselineTelemetry by vm.baselineTelemetry.collectAsStateWithLifecycle()
    val shizukuStatus by vm.shizukuStatus.collectAsStateWithLifecycle()

    val chatMessages by vm.chatMessages.collectAsStateWithLifecycle()
    val isAiBusy by vm.isAiBusy.collectAsStateWithLifecycle()
    val aiProgress by vm.aiProgressNote.collectAsStateWithLifecycle()
    val selectedChatProvider by vm.selectedChatProvider.collectAsStateWithLifecycle()
    val providerStatuses by vm.providerStatuses.collectAsStateWithLifecycle()
    val consensusReport by vm.consensusReport.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(MainTab.HOME) }
    var activeLabTool by remember { mutableStateOf<LabToolRoute?>(null) }

    // SAF Launchers
    var pendingImportMode by remember { mutableStateOf("AUTO") }
    val openDocumentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importFileUriForAnalysis(uri, pendingImportMode)
    }
    val compareALauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.loadCompareFile(uri, slotA = true)
    }
    val compareBLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.loadCompareFile(uri, slotA = false)
    }
    val exportConfigLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) vm.exportPatchedConfigToUri(uri)
    }
    val exportApkLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")) { uri ->
        if (uri != null) vm.exportSignedApkToUri(uri)
    }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            vm.clearBanner()
        }
    }

    fun selectTab(tab: MainTab) {
        if (prefs.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        currentTab = tab
        if (tab != MainTab.LAB) activeLabTool = null
    }

    fun openLabTool(tool: LabToolRoute) {
        if (prefs.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        currentTab = MainTab.LAB
        activeLabTool = tool
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag(tab.tag)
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
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val contentModifier = Modifier.widthIn(max = 760.dp)
                    when (currentTab) {
                        MainTab.HOME -> HomeScreen(
                            selectedProject = selectedProject,
                            lastReport = reports.firstOrNull(),
                            shizukuStatus = shizukuStatus,
                            providerStatuses = providerStatuses.values.toList(),
                            telemetry = telemetry,
                            onOpenScanner = {
                                selectTab(MainTab.GAMES)
                            },
                            onQuickImportFile = {
                                pendingImportMode = "AUTO"
                                openDocumentLauncher.launch(arrayOf("*/*"))
                            },
                            onOpenLab = { selectTab(MainTab.LAB) },
                            onOpenAi = { selectTab(MainTab.AI) },
                            onOpenShizuku = { openLabTool(LabToolRoute.SHIZUKU) },
                            modifier = contentModifier
                        )

                        MainTab.GAMES -> {
                            val detailProject = projects.firstOrNull { it.id == detailProjectId }
                            if (detailProject != null) {
                                GameDetailScreen(
                                    project = detailProject,
                                    scannedInfo = detailScannedInfo?.takeIf { it.packageName == detailProject.packageName },
                                    reports = reports.filter { it.projectId == detailProject.id },
                                    backups = backups.filter { it.projectId == detailProject.id },
                                    aiSuggestions = aiHistory.filter { it.projectId == detailProject.id },
                                    isBusy = labBusy,
                                    onReanalyze = { vm.reanalyzeProject(detailProject) },
                                    onOpenExplorer = { openLabTool(LabToolRoute.EXPLORER) },
                                    onOpenConfigCandidate = { candidateRef ->
                                        vm.openConfigCandidateFromProject(detailProject, candidateRef)
                                        openLabTool(LabToolRoute.OPTIMIZER)
                                    },
                                    onAskAi = {
                                        vm.prefillGameAnalysisPrompt(detailProject)
                                        selectTab(MainTab.AI)
                                    },
                                    onBack = { vm.closeGameDetail() },
                                    modifier = contentModifier
                                )
                            } else {
                                GamesScreen(
                                    projects = projects,
                                    selectedProjectId = selectedProject?.id,
                                    scannedApps = scannedApps,
                                    scanReport = scanReport,
                                    isScanning = isScanning,
                                    scannerStatus = scannerStatus,
                                    isBusy = labBusy,
                                    onScan = { onlyGames -> vm.scanInstalledGames(onlyGames) },
                                    onImportArchiveOrConfig = {
                                        pendingImportMode = "AUTO"
                                        openDocumentLauncher.launch(arrayOf("*/*"))
                                    },
                                    onAnalyzeScannedApp = { vm.analyzeInstalledAppAndOpenDetail(it) },
                                    onOpenProjectDetail = { vm.openGameDetail(it) },
                                    onDeleteProject = { vm.deleteProject(it) },
                                    modifier = contentModifier
                                )
                            }
                        }

                        MainTab.LAB -> Box(modifier = contentModifier) {
                            when (activeLabTool) {
                                null -> LabHubScreen(onOpenTool = { openLabTool(it) })
                                LabToolRoute.EXPLORER -> EngineExplorerTool(
                                    report = inspectionReport,
                                    hexPreview = hexPreview,
                                    compareState = compareState,
                                    onImportApk = {
                                        pendingImportMode = "AUTO"
                                        openDocumentLauncher.launch(arrayOf("*/*"))
                                    },
                                    onImportHexFile = {
                                        pendingImportMode = "HEX"
                                        openDocumentLauncher.launch(arrayOf("*/*"))
                                    },
                                    onPreviewEntry = { vm.previewEntryFromActiveArchive(it) },
                                    onPickCompareA = { compareALauncher.launch(arrayOf("*/*")) },
                                    onPickCompareB = { compareBLauncher.launch(arrayOf("*/*")) },
                                    onBack = { activeLabTool = null }
                                )
                                LabToolRoute.OPTIMIZER -> GraphicsOptimizerTool(
                                    doc = configDoc,
                                    selectedProfile = selectedProfile,
                                    hasPatchedOutput = lastPatched != null,
                                    onImportConfig = {
                                        pendingImportMode = "CONFIG"
                                        openDocumentLauncher.launch(arrayOf("*/*"))
                                    },
                                    onSelectProfile = { vm.applyGraphicsProfile(it) },
                                    onUpdateParam = { id, v -> vm.updateConfigParameterProposed(id, v) },
                                    onApplyWithBackup = { vm.commitPatchedConfigWithBackup() },
                                    onExportConfig = {
                                        exportConfigLauncher.launch(configDoc?.fileName ?: "GameUserSettings.ini")
                                    },
                                    onBack = { activeLabTool = null }
                                )
                                LabToolRoute.FPS_LAB -> FpsLabTool(
                                    telemetry = telemetry,
                                    configDoc = configDoc,
                                    onRefreshTelemetry = { vm.refreshTelemetry() },
                                    onOpenOptimizer = { activeLabTool = LabToolRoute.OPTIMIZER },
                                    onBack = { activeLabTool = null }
                                )
                                LabToolRoute.APK_STUDIO -> ApkStudioTool(
                                    activeApkName = activeApkFile?.name,
                                    signatureReport = signatureReport,
                                    repackResult = repackResult,
                                    isBusy = labBusy,
                                    onImportApk = {
                                        pendingImportMode = "AUTO"
                                        openDocumentLauncher.launch(arrayOf("*/*"))
                                    },
                                    onVerifySignature = { vm.verifyActiveApkSignature() },
                                    onPatchAndSign = { path, txt -> vm.repackAndSignActiveApk(path, txt) },
                                    onExportSignedApk = {
                                        exportApkLauncher.launch(repackResult?.outputFile?.name ?: "gameforge_signed.apk")
                                    },
                                    onBack = { activeLabTool = null }
                                )
                                LabToolRoute.PERFORMANCE -> PerformanceLabTool(
                                    telemetry = telemetry,
                                    baseline = baselineTelemetry,
                                    onRefresh = { vm.refreshTelemetry() },
                                    onSaveBaseline = { vm.saveBaselineTelemetry() },
                                    onBack = { activeLabTool = null }
                                )
                                LabToolRoute.SHIZUKU -> ShizukuTool(
                                    status = shizukuStatus,
                                    onRefresh = { vm.refreshShizuku() },
                                    onRequestPermission = { vm.requestShizukuPermission() },
                                    onBack = { activeLabTool = null }
                                )
                                LabToolRoute.BACKUPS -> BackupCenterTool(
                                    backups = backups,
                                    integrityMap = backupIntegrity,
                                    onVerify = { vm.verifyBackup(it) },
                                    onRestore = {
                                        vm.restoreBackupIntoOptimizer(it)
                                        activeLabTool = LabToolRoute.OPTIMIZER
                                    },
                                    onDelete = { vm.deleteBackup(it) },
                                    onBack = { activeLabTool = null }
                                )
                                LabToolRoute.AUTOMATION -> AutomationPipelineTool(
                                    steps = automationSteps,
                                    isRunning = automationRunning,
                                    progressNote = aiProgress,
                                    onStart = { vm.startAutomationPipeline() },
                                    onCancel = { vm.cancelAutomation() },
                                    onBack = { activeLabTool = null }
                                )
                            }
                        }

                        MainTab.AI -> AiScreen(
                            messages = chatMessages,
                            isBusy = isAiBusy,
                            progressNote = aiProgress,
                            selectedProvider = selectedChatProvider,
                            providerStatuses = providerStatuses,
                            providerConfigs = prefs.providerConfigs,
                            consensusReport = consensusReport,
                            history = aiHistory,
                            onSelectProvider = { vm.selectChatProvider(it) },
                            onSendMessage = { vm.sendAiMessage(it) },
                            onCancelTask = { vm.cancelActiveAiTask() },
                            onRunConsensus = { vm.runConsensusAnalysis(it) },
                            onSaveProviderConfig = { pid, k, m, u -> vm.saveProviderConfig(pid, k, m, u) },
                            onTestProvider = { vm.testProviderConnection(it) },
                            onListModels = { vm.fetchModelsForProvider(it) },
                            onClearHistory = { vm.clearAiHistory() },
                            modifier = contentModifier
                        )

                        MainTab.PROFILE -> ProfileScreen(
                            preferences = prefs,
                            telemetry = telemetry,
                            onToggleDarkTheme = { vm.setDarkTheme(it) },
                            onToggleHaptics = { vm.setHapticsEnabled(it) },
                            onFontScaleChange = { vm.setFontScale(it) },
                            modifier = contentModifier
                        )
                    }
                }
            }
        }
    }
}

package com.example.ui

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiChatMessage
import com.example.ai.AiProviderId
import com.example.ai.AiProviderStatus
import com.example.ai.AiRunResult
import com.example.ai.ConsensusReport
import com.example.core.DataOrigin
import com.example.core.EvidenceLevel
import com.example.core.HashUtils
import com.example.data.local.AnalysisReportEntity
import com.example.data.local.AppPreferences
import com.example.data.local.AutomationStepEntity
import com.example.data.local.BackupRecordEntity
import com.example.data.local.GameProjectEntity
import com.example.engine.ApkInspectionReport
import com.example.engine.ApkSignatureReport
import com.example.engine.ApkStudioEngine
import com.example.engine.BinaryFormatParsers
import com.example.engine.ConfigParserAndOptimizer
import com.example.engine.GameScanner
import com.example.engine.GraphicsProfile
import com.example.engine.HardwareTelemetrySnapshot
import com.example.engine.PackageScanReport
import com.example.engine.ParsedConfigDocument
import com.example.engine.PerformanceTelemetry
import com.example.engine.RepackSignResult
import com.example.engine.ScannedAppInfo
import com.example.engine.ShizukuStatusSnapshot
import com.example.engine.ZipApkAnalyzer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.UUID

data class HexPreviewState(
    val title: String,
    val format: String,
    val sha256: String,
    val sizeBytes: Long,
    val hexDump: String
)

data class CompareFileState(
    val nameA: String = "",
    val hashA: String = "",
    val sizeA: Long = 0,
    val nameB: String = "",
    val hashB: String = "",
    val sizeB: Long = 0,
    val identical: Boolean? = null,
    val diffSummary: String = ""
)

class MainViewModel(
    application: Application,
    val container: AppContainer
) : AndroidViewModel(application) {

    private val ctx: Context get() = getApplication<Application>()

    val preferences: StateFlow<AppPreferences> = container.settingsStore.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    val projects = container.repository.projects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reports = container.repository.reports
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val aiHistory = container.repository.aiHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val backups = container.repository.backups
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val automationSteps = container.repository.automationSteps
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedProject: StateFlow<GameProjectEntity?> = combine(projects, preferences) { list, prefs ->
        list.firstOrNull { it.id == prefs.selectedProjectId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Scanner state
    private val _scannedApps = MutableStateFlow<List<ScannedAppInfo>>(emptyList())
    val scannedApps: StateFlow<List<ScannedAppInfo>> = _scannedApps.asStateFlow()

    private val _scanReport = MutableStateFlow<PackageScanReport?>(null)
    val scanReport: StateFlow<PackageScanReport?> = _scanReport.asStateFlow()

    private val _lastScanOnlyGames = MutableStateFlow(false)

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scannerStatus = MutableStateFlow("Aguardando varredura inicial...")
    val scannerStatus: StateFlow<String> = _scannerStatus.asStateFlow()

    // Dedicated Game Detail state
    private val _detailProjectId = MutableStateFlow<Long?>(null)
    val detailProjectId: StateFlow<Long?> = _detailProjectId.asStateFlow()

    private val _detailScannedInfo = MutableStateFlow<ScannedAppInfo?>(null)
    val detailScannedInfo: StateFlow<ScannedAppInfo?> = _detailScannedInfo.asStateFlow()

    // Active Engine Explorer / APK Inspection state
    private val _inspectionReport = MutableStateFlow<ApkInspectionReport?>(null)
    val inspectionReport: StateFlow<ApkInspectionReport?> = _inspectionReport.asStateFlow()

    private val _activeApkFile = MutableStateFlow<File?>(null)
    val activeApkFile: StateFlow<File?> = _activeApkFile.asStateFlow()

    private val _hexPreview = MutableStateFlow<HexPreviewState?>(null)
    val hexPreview: StateFlow<HexPreviewState?> = _hexPreview.asStateFlow()

    private val _compareState = MutableStateFlow(CompareFileState())
    val compareState: StateFlow<CompareFileState> = _compareState.asStateFlow()

    private val _labBusy = MutableStateFlow(false)
    val labBusy: StateFlow<Boolean> = _labBusy.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    // Graphics Optimizer & FPS Lab state
    private val _configDoc = MutableStateFlow<ParsedConfigDocument?>(null)
    val configDoc: StateFlow<ParsedConfigDocument?> = _configDoc.asStateFlow()

    private val _selectedProfile = MutableStateFlow(GraphicsProfile.BALANCED)
    val selectedProfile: StateFlow<GraphicsProfile> = _selectedProfile.asStateFlow()

    private val _lastPatchedContent = MutableStateFlow<String?>(null)
    val lastPatchedContent: StateFlow<String?> = _lastPatchedContent.asStateFlow()

    // APK Studio state
    private val _signatureReport = MutableStateFlow<ApkSignatureReport?>(null)
    val signatureReport: StateFlow<ApkSignatureReport?> = _signatureReport.asStateFlow()

    private val _repackResult = MutableStateFlow<RepackSignResult?>(null)
    val repackResult: StateFlow<RepackSignResult?> = _repackResult.asStateFlow()

    // Hardware & Performance Telemetry
    private val _telemetry = MutableStateFlow(PerformanceTelemetry.captureSnapshot(application))
    val telemetry: StateFlow<HardwareTelemetrySnapshot> = _telemetry.asStateFlow()

    private val _baselineTelemetry = MutableStateFlow<HardwareTelemetrySnapshot?>(null)
    val baselineTelemetry: StateFlow<HardwareTelemetrySnapshot?> = _baselineTelemetry.asStateFlow()

    // Shizuku state
    private val _shizukuStatus = MutableStateFlow(container.shizukuManager.inspectStatus())
    val shizukuStatus: StateFlow<ShizukuStatusSnapshot> = _shizukuStatus.asStateFlow()

    // Multi-AI state
    private val _chatMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<AiChatMessage>> = _chatMessages.asStateFlow()

    private val _isAiBusy = MutableStateFlow(false)
    val isAiBusy: StateFlow<Boolean> = _isAiBusy.asStateFlow()

    private val _aiProgressNote = MutableStateFlow<String?>(null)
    val aiProgressNote: StateFlow<String?> = _aiProgressNote.asStateFlow()

    private val _selectedChatProvider = MutableStateFlow(AiProviderId.GEMINI)
    val selectedChatProvider: StateFlow<AiProviderId> = _selectedChatProvider.asStateFlow()

    private val _consensusReport = MutableStateFlow<ConsensusReport?>(null)
    val consensusReport: StateFlow<ConsensusReport?> = _consensusReport.asStateFlow()

    private val _providerStatuses = MutableStateFlow<Map<AiProviderId, AiProviderStatus>>(emptyMap())
    val providerStatuses: StateFlow<Map<AiProviderId, AiProviderStatus>> = _providerStatuses.asStateFlow()

    private var activeAiJob: Job? = null
    private var automationJob: Job? = null

    private val _automationRunning = MutableStateFlow(false)
    val automationRunning: StateFlow<Boolean> = _automationRunning.asStateFlow()

    private val _backupIntegrity = MutableStateFlow<Map<Long, Boolean>>(emptyMap())
    val backupIntegrity: StateFlow<Map<Long, Boolean>> = _backupIntegrity.asStateFlow()

    private var packageReceiverRegistered = false
    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (action == Intent.ACTION_PACKAGE_ADDED ||
                action == Intent.ACTION_PACKAGE_REMOVED ||
                action == Intent.ACTION_PACKAGE_REPLACED
            ) {
                scanInstalledGames(onlyGames = _lastScanOnlyGames.value)
            }
        }
    }

    init {
        container.shizukuManager.registerListeners {
            _shizukuStatus.value = container.shizukuManager.inspectStatus()
        }
        registerPackageChangeReceiver()
        viewModelScope.launch {
            container.settingsStore.preferencesFlow.collect { prefs ->
                refreshProviderStatuses(prefs)
            }
        }
        // Automatic real package discovery on startup (all launcher-visible packages so games are flagged immediately)
        scanInstalledGames(onlyGames = false)
    }

    private fun registerPackageChangeReceiver() {
        runCatching {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addDataScheme("package")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ctx.registerReceiver(packageReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                ctx.registerReceiver(packageReceiver, filter)
            }
            packageReceiverRegistered = true
        }
    }

    override fun onCleared() {
        container.shizukuManager.unregisterListeners()
        if (packageReceiverRegistered) {
            runCatching { ctx.unregisterReceiver(packageReceiver) }
            packageReceiverRegistered = false
        }
        super.onCleared()
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { container.settingsStore.setDarkTheme(enabled) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { container.settingsStore.setHapticsEnabled(enabled) }
    }

    fun setFontScale(scale: Float) {
        viewModelScope.launch { container.settingsStore.setFontScale(scale) }
    }

    fun selectProject(projectId: Long) {
        viewModelScope.launch { container.settingsStore.setSelectedProjectId(projectId) }
    }

    fun openGameDetail(projectId: Long) {
        _detailProjectId.value = projectId
        viewModelScope.launch {
            container.settingsStore.setSelectedProjectId(projectId)
            val proj = container.repository.getProjectById(projectId) ?: return@launch
            if (proj.sourceType == "INSTALLED") {
                val matched = _scannedApps.value.firstOrNull { it.packageName == proj.packageName }
                    ?: withContext(Dispatchers.IO) { GameScanner.inspectSinglePackage(ctx, proj.packageName) }
                _detailScannedInfo.value = matched
            } else {
                _detailScannedInfo.value = null
            }
        }
    }

    fun closeGameDetail() {
        _detailProjectId.value = null
    }

    fun refreshShizuku() {
        _shizukuStatus.value = container.shizukuManager.inspectStatus()
    }

    fun requestShizukuPermission() {
        container.shizukuManager.requestPermission()
        _shizukuStatus.value = container.shizukuManager.inspectStatus()
    }

    fun refreshTelemetry() {
        _telemetry.value = PerformanceTelemetry.captureSnapshot(ctx)
    }

    fun saveBaselineTelemetry() {
        _baselineTelemetry.value = _telemetry.value
        _statusBanner.value = "Baseline de telemetria real registrado para comparação."
    }

    // --- Real Game Scanner ---
    fun scanInstalledGames(onlyGames: Boolean) {
        _lastScanOnlyGames.value = onlyGames
        viewModelScope.launch {
            _isScanning.value = true
            _scannerStatus.value = "Consultando pacotes visíveis via PackageManager..."
            try {
                val report = withContext(Dispatchers.IO) {
                    GameScanner.scanInstalledApps(ctx, onlyGames = onlyGames, includeIcons = true)
                }
                _scanReport.value = report
                _scannedApps.value = report.apps
                _scannerStatus.value = "${report.totalLauncherVisible} pacote(s) visível(is) · ${report.gamesDetectedCount} classificado(s) como jogo · ${report.readableBaseApkCount} com APK legível."
            } catch (e: Exception) {
                _scannerStatus.value = "Falha real no scanner: ${e.message}"
            } finally {
                _isScanning.value = false
            }
        }
    }

    /**
     * Performs a real structured analysis of an installed game (base APK + all accessible split APKs
     * + nativeLibraryDir + signing cert + manifest + DEX/ELF + engine detection + graphics indicators),
     * saves/updates the Room project FIRST so all reports link to the exact projectId, and opens Detail.
     */
    fun analyzeInstalledAppAndOpenDetail(app: ScannedAppInfo) {
        viewModelScope.launch {
            _labBusy.value = true
            try {
                var engineName = "Aguardando inspeção"
                var confidence = EvidenceLevel.UNCONFIRMED
                var evidenceSummary = app.accessNote
                var evidenceLines = ""
                var sha = "Indisponível (APK não lido)"
                var graphicsSummary = ""
                var configCandidates = ""
                var inspection: ApkInspectionReport? = null

                if (app.isApkReadable) {
                    val baseFile = File(app.baseApkPath)
                    val splitFiles = app.splitApkPaths.map { File(it) }
                    val nativeDir = app.nativeLibDir?.let { File(it) }

                    val report = withContext(Dispatchers.IO) {
                        ZipApkAnalyzer.inspectBundle(
                            baseApk = baseFile,
                            splitApks = splitFiles,
                            nativeLibDir = nativeDir
                        )
                    }
                    inspection = report
                    _inspectionReport.value = report
                    _activeApkFile.value = baseFile
                    engineName = report.engineResult.engineName
                    confidence = report.engineResult.confidence
                    evidenceSummary = report.engineResult.summary
                    evidenceLines = report.engineResult.evidence.joinToString("; ") { "${it.indicator} (${it.sourcePath})" }
                    sha = report.sha256
                    graphicsSummary = report.graphicsIndicators.joinToString("\n")
                    configCandidates = report.configCandidates.joinToString("\n")

                    val sig = withContext(Dispatchers.IO) { ApkStudioEngine.verifyApk(baseFile) }
                    _signatureReport.value = sig
                }

                // Upsert project FIRST so reports link accurately via projectId (audit fix!)
                val projId = container.repository.upsertProject(
                    GameProjectEntity(
                        displayName = app.displayName,
                        packageName = app.packageName,
                        versionName = app.versionName,
                        versionCode = app.versionCode,
                        minSdk = app.minSdk ?: inspection?.manifest?.minSdk?.toIntOrNull(),
                        targetSdk = app.targetSdk ?: inspection?.manifest?.targetSdk?.toIntOrNull(),
                        sourceType = "INSTALLED",
                        baseApkPath = app.baseApkPath,
                        splitApkCount = app.splitApkPaths.size,
                        splitPathsJoined = app.splitApkPaths.joinToString("\n"),
                        nativeLibDir = app.nativeLibDir.orEmpty(),
                        obbPath = app.obbPath.orEmpty(),
                        primaryAbi = inspection?.elfLibraries?.firstOrNull()?.second?.abiHint ?: app.primaryAbi,
                        isApkReadable = app.isApkReadable,
                        obbAccessible = app.obbAccessible,
                        signatureSha256 = app.signatureSha256,
                        signatureSubject = app.signatureSubject,
                        detectedEngine = engineName,
                        engineConfidence = confidence.name,
                        engineEvidenceSummary = evidenceSummary,
                        graphicsIndicatorsSummary = graphicsSummary,
                        configCandidatesJoined = configCandidates,
                        lastSha256 = sha
                    )
                )

                if (inspection != null) {
                    container.repository.addReport(
                        AnalysisReportEntity(
                            projectId = projId,
                            fileName = inspection.fileName,
                            filePath = inspection.filePath,
                            sha256 = inspection.sha256,
                            toolName = "ZipApkAnalyzer 2.0 + EngineDetector",
                            toolVersion = inspection.toolVersion,
                            method = "Varredura combinada (${inspection.archivesInspected.size} arquivo(s): base + splits)",
                            evidenceFound = evidenceLines.ifBlank { "Sem marcadores de engine pública." },
                            outcome = "${inspection.totalEntries} entradas · ${inspection.dexFiles.size} DEX · ${inspection.elfLibraries.size} ELF · ${inspection.engineResult.engineName}",
                            classification = inspection.engineResult.confidence.name
                        )
                    )
                }

                container.settingsStore.setSelectedProjectId(projId)
                _detailScannedInfo.value = app
                _detailProjectId.value = projId
                _statusBanner.value = "Análise concluída: ${app.displayName} (${confidence.labelPt})."
            } catch (e: Exception) {
                _statusBanner.value = "Erro ao analisar ${app.displayName}: ${e.message}"
            } finally {
                _labBusy.value = false
            }
        }
    }

    fun reanalyzeProject(project: GameProjectEntity) {
        viewModelScope.launch {
            if (project.sourceType == "INSTALLED") {
                val fresh = withContext(Dispatchers.IO) { GameScanner.inspectSinglePackage(ctx, project.packageName) }
                if (fresh != null) {
                    analyzeInstalledAppAndOpenDetail(fresh)
                } else {
                    _statusBanner.value = "Pacote ${project.packageName} não encontrado ou não visível atualmente."
                }
            } else {
                val f = File(project.baseApkPath)
                if (f.exists() && f.canRead()) {
                    inspectArchiveFile(f, project.displayName, f.length())
                } else {
                    _statusBanner.value = "Arquivo importado não está mais acessível: ${project.baseApkPath}"
                }
            }
        }
    }

    /**
     * Reads a real config file candidate found inside the active project's base/split APKs
     * and loads it directly into Graphics Optimizer with automatic SHA-256 backup.
     */
    fun openConfigCandidateFromProject(project: GameProjectEntity, candidateRef: String) {
        viewModelScope.launch {
            _labBusy.value = true
            try {
                val parts = candidateRef.split("::", limit = 2)
                val archiveName = if (parts.size == 2) parts[0] else ""
                val entryPath = if (parts.size == 2) parts[1] else candidateRef

                val allFiles = listOf(File(project.baseApkPath)) +
                    project.splitPathsJoined.lines().filter { it.isNotBlank() }.map { File(it) }
                val archiveFile = allFiles.firstOrNull { it.name == archiveName } ?: allFiles.first()

                val bytes = withContext(Dispatchers.IO) {
                    ZipApkAnalyzer.readEntryBytes(archiveFile, entryPath, 512 * 1024)
                } ?: throw IllegalStateException("Não foi possível ler $entryPath em ${archiveFile.name}.")

                val text = String(bytes, StandardCharsets.UTF_8)
                val simpleName = entryPath.substringAfterLast('/')
                loadConfigDocument(simpleName, text, "${archiveFile.name}::$entryPath")
            } catch (e: Exception) {
                _statusBanner.value = "Falha ao abrir configuração: ${e.message}"
            } finally {
                _labBusy.value = false
            }
        }
    }

    fun deleteProject(projectId: Long) {
        viewModelScope.launch {
            if (_detailProjectId.value == projectId) _detailProjectId.value = null
            container.repository.deleteProject(projectId)
            _statusBanner.value = "Projeto removido."
        }
    }

    // --- SAF File Import ---
    fun importFileUriForAnalysis(uri: Uri, targetMode: String = "AUTO") {
        viewModelScope.launch {
            _labBusy.value = true
            try {
                val displayName = resolveDisplayName(uri) ?: "imported_file.bin"
                val destFile = File(container.importsDir, "${System.currentTimeMillis()}_${sanitize(displayName)}")
                val copiedSize = withContext(Dispatchers.IO) {
                    val maxBytes = 350L * 1024 * 1024
                    var total = 0L
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        destFile.outputStream().use { out ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val r = input.read(buf)
                                if (r <= 0) break
                                total += r
                                if (total > maxBytes) throw IllegalStateException("Arquivo excede o limite de segurança de 350 MB.")
                                out.write(buf, 0, r)
                            }
                        }
                    } ?: throw IllegalStateException("Não foi possível abrir o arquivo selecionado.")
                    total
                }

                val lower = displayName.lowercase()
                when {
                    targetMode == "CONFIG" || lower.endsWith(".ini") || lower.endsWith(".json") || lower.endsWith(".xml") || lower.endsWith(".cfg") -> {
                        val content = withContext(Dispatchers.IO) { destFile.readText(StandardCharsets.UTF_8) }
                        loadConfigDocument(displayName, content, destFile.absolutePath)
                    }
                    targetMode == "HEX" -> {
                        inspectHexFile(destFile, displayName)
                    }
                    lower.endsWith(".apk") || lower.endsWith(".zip") || lower.endsWith(".apks") || lower.endsWith(".xapk") || lower.endsWith(".obb") -> {
                        inspectArchiveFile(destFile, displayName, copiedSize)
                    }
                    else -> {
                        inspectHexFile(destFile, displayName)
                    }
                }
            } catch (e: Exception) {
                _statusBanner.value = "Erro ao importar arquivo: ${e.message}"
            } finally {
                _labBusy.value = false
            }
        }
    }

    private suspend fun inspectArchiveFile(file: File, displayName: String, sizeBytes: Long) {
        val report = withContext(Dispatchers.IO) { ZipApkAnalyzer.inspectFile(file) }
        _inspectionReport.value = report
        _activeApkFile.value = file

        val sig = withContext(Dispatchers.IO) {
            if (displayName.lowercase().endsWith(".apk")) ApkStudioEngine.verifyApk(file) else null
        }
        _signatureReport.value = sig

        val pkgName = report.manifest?.packageName ?: "import.${sanitize(displayName)}"
        val projId = container.repository.upsertProject(
            GameProjectEntity(
                displayName = displayName,
                packageName = pkgName,
                versionName = report.manifest?.versionName ?: "N/D",
                versionCode = report.manifest?.versionCode?.toLongOrNull() ?: 0L,
                minSdk = report.manifest?.minSdk?.toIntOrNull(),
                targetSdk = report.manifest?.targetSdk?.toIntOrNull(),
                sourceType = "IMPORTED",
                baseApkPath = file.absolutePath,
                splitApkCount = 0,
                primaryAbi = report.elfLibraries.firstOrNull()?.second?.abiHint ?: "N/D",
                isApkReadable = true,
                obbAccessible = false,
                signatureSha256 = sig?.signerCertSha256?.firstOrNull() ?: "Indisponível",
                signatureSubject = sig?.signerSubjects?.firstOrNull().orEmpty(),
                detectedEngine = report.engineResult.engineName,
                engineConfidence = report.engineResult.confidence.name,
                engineEvidenceSummary = report.engineResult.summary,
                graphicsIndicatorsSummary = report.graphicsIndicators.joinToString("\n"),
                configCandidatesJoined = report.configCandidates.joinToString("\n"),
                lastSha256 = report.sha256
            )
        )
        container.settingsStore.setSelectedProjectId(projId)

        container.repository.addReport(
            AnalysisReportEntity(
                projectId = projId,
                fileName = displayName,
                filePath = file.absolutePath,
                sha256 = report.sha256,
                toolName = "ZipApkAnalyzer 2.0 + EngineDetector",
                toolVersion = report.toolVersion,
                method = "Inspeção real ZIP/AXML/DEX/ELF (${HashUtils.formatBytes(sizeBytes)})",
                evidenceFound = report.engineResult.evidence.joinToString("; ") { it.indicator }.ifBlank { "Sem marcadores públicos." },
                outcome = "${report.totalEntries} entradas; ${report.dexFiles.size} DEX; ${report.elfLibraries.size} ELF; engine=${report.engineResult.engineName}",
                classification = report.engineResult.confidence.name
            )
        )
        _detailProjectId.value = projId
        _detailScannedInfo.value = null
        _statusBanner.value = "Arquivo '$displayName' analisado (${report.totalEntries} entradas)."
    }

    private suspend fun inspectHexFile(file: File, displayName: String) {
        val state = withContext(Dispatchers.IO) {
            val sha = HashUtils.sha256(file)
            val head = file.inputStream().use { ins ->
                val buf = ByteArray(512)
                val r = ins.read(buf)
                if (r > 0) buf.copyOf(r) else ByteArray(0)
            }
            val fmt = BinaryFormatParsers.identifyFormat(head, displayName)
            HexPreviewState(
                title = displayName,
                format = fmt,
                sha256 = sha,
                sizeBytes = file.length(),
                hexDump = BinaryFormatParsers.formatHexDump(head, 512)
            )
        }
        _hexPreview.value = state
        container.repository.addReport(
            AnalysisReportEntity(
                projectId = selectedProject.value?.id,
                fileName = displayName,
                filePath = file.absolutePath,
                sha256 = state.sha256,
                toolName = "BinaryFormatParsers",
                toolVersion = "1.0",
                method = "Assinatura magic-bytes e Hex Dump (primeiros 512 B)",
                evidenceFound = state.format,
                outcome = "Inspecionado com sucesso.",
                classification = EvidenceLevel.CONFIRMED_BY_EVIDENCE.name
            )
        )
        _statusBanner.value = "Hex dump carregado: $displayName (${state.format})."
    }

    fun previewEntryFromActiveArchive(entryName: String) {
        val file = _activeApkFile.value ?: return
        viewModelScope.launch {
            try {
                val preview = withContext(Dispatchers.IO) {
                    val bytes = ZipApkAnalyzer.readEntryBytes(file, entryName, 64 * 1024) ?: return@withContext null
                    val fmt = BinaryFormatParsers.identifyFormat(bytes, entryName)
                    val sha = HashUtils.sha256(bytes)
                    HexPreviewState(
                        title = entryName,
                        format = fmt,
                        sha256 = sha,
                        sizeBytes = bytes.size.toLong(),
                        hexDump = BinaryFormatParsers.formatHexDump(bytes, 512)
                    )
                }
                if (preview != null) _hexPreview.value = preview
                else _statusBanner.value = "Não foi possível ler a entrada: $entryName"
            } catch (e: Exception) {
                _statusBanner.value = "Erro ao ler entrada: ${e.message}"
            }
        }
    }

    fun loadCompareFile(uri: Uri, slotA: Boolean) {
        viewModelScope.launch {
            try {
                val name = resolveDisplayName(uri) ?: "arquivo"
                val (sha, size) = withContext(Dispatchers.IO) {
                    val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("Stream inacessível.")
                    HashUtils.sha256(bytes) to bytes.size.toLong()
                }
                val cur = _compareState.value
                val next = if (slotA) cur.copy(nameA = name, hashA = sha, sizeA = size)
                else cur.copy(nameB = name, hashB = sha, sizeB = size)
                val finalState = if (next.hashA.isNotBlank() && next.hashB.isNotBlank()) {
                    val eq = next.hashA == next.hashB
                    next.copy(
                        identical = eq,
                        diffSummary = if (eq) "Arquivos bit-a-bit idênticos (SHA-256 igual)."
                        else "Arquivos distintos (diferença de ${next.sizeB - next.sizeA} bytes e SHA-256 divergente)."
                    )
                } else next
                _compareState.value = finalState
            } catch (e: Exception) {
                _statusBanner.value = "Erro ao comparar arquivo: ${e.message}"
            }
        }
    }

    // --- Graphics Optimizer & FPS Lab ---
    private suspend fun loadConfigDocument(fileName: String, content: String, sourcePath: String) {
        val parsed = withContext(Dispatchers.Default) {
            ConfigParserAndOptimizer.parse(fileName, content)
        }
        _configDoc.value = parsed
        _lastPatchedContent.value = null
        _selectedProfile.value = GraphicsProfile.CUSTOM

        val backupRes = withContext(Dispatchers.IO) {
            container.backupManager.createBackup(fileName, content.toByteArray(StandardCharsets.UTF_8))
        }
        container.repository.addBackup(
            BackupRecordEntity(
                projectId = selectedProject.value?.id,
                originalFileName = fileName,
                originalSourceHint = sourcePath,
                backupFilePath = backupRes.backupFile.absolutePath,
                sizeBytes = backupRes.sizeBytes,
                sha256Original = backupRes.sha256,
                operationType = "BACKUP_AUTOMATICO_IMPORTACAO",
                notes = "Cópia de segurança automática antes de qualquer edição."
            )
        )
        container.repository.addReport(
            AnalysisReportEntity(
                projectId = selectedProject.value?.id,
                fileName = fileName,
                filePath = sourcePath,
                sha256 = parsed.sha256,
                toolName = "ConfigParserAndOptimizer",
                toolVersion = "1.0",
                method = "Parse ${parsed.format}",
                evidenceFound = "${parsed.parameters.size} chave(s) lida(s); ${parsed.detectedFpsKeys.size} de FPS/VSync.",
                outcome = "Arquivo carregado com backup SHA-256.",
                classification = EvidenceLevel.CONFIRMED_BY_EVIDENCE.name
            )
        )
        _statusBanner.value = "Config '$fileName' (${parsed.format}) carregada com backup SHA-256."
    }

    fun applyGraphicsProfile(profile: GraphicsProfile) {
        val doc = _configDoc.value ?: return
        _selectedProfile.value = profile
        _configDoc.value = ConfigParserAndOptimizer.applyProfile(doc, profile)
    }

    fun updateConfigParameterProposed(paramId: String, newValue: String) {
        val doc = _configDoc.value ?: return
        _selectedProfile.value = GraphicsProfile.CUSTOM
        _configDoc.value = doc.copy(
            parameters = doc.parameters.map {
                if (it.id == paramId) it.copy(proposedValue = newValue, reason = "Editado manualmente pelo usuário.")
                else it
            }
        )
    }

    fun commitPatchedConfigWithBackup() {
        val doc = _configDoc.value ?: return
        viewModelScope.launch {
            try {
                val origBytes = doc.rawContent.toByteArray(StandardCharsets.UTF_8)
                val backupRes = withContext(Dispatchers.IO) {
                    container.backupManager.createBackup(doc.fileName, origBytes)
                }
                val patched = withContext(Dispatchers.Default) {
                    ConfigParserAndOptimizer.renderPatchedContent(doc)
                }
                val patchedSha = HashUtils.sha256(patched.toByteArray(StandardCharsets.UTF_8))
                _lastPatchedContent.value = patched

                container.repository.addBackup(
                    BackupRecordEntity(
                        projectId = selectedProject.value?.id,
                        originalFileName = doc.fileName,
                        originalSourceHint = "GraphicsOptimizer (${_selectedProfile.value.labelPt})",
                        backupFilePath = backupRes.backupFile.absolutePath,
                        sizeBytes = backupRes.sizeBytes,
                        sha256Original = backupRes.sha256,
                        sha256Modified = patchedSha,
                        operationType = "PATCH_CONFIG_APROVADO",
                        notes = "Patch aprovado pelo usuário com backup automático. Pronto para exportação SAF."
                    )
                )
                _statusBanner.value = "Patch gerado (SHA-256 novo: ${HashUtils.shortHash(patchedSha)}). Use Exportar SAF."
            } catch (e: Exception) {
                _statusBanner.value = "Erro ao gerar patch: ${e.message}"
            }
        }
    }

    fun exportPatchedConfigToUri(uri: Uri) {
        val text = _lastPatchedContent.value ?: _configDoc.value?.rawContent ?: return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(text.toByteArray(StandardCharsets.UTF_8))
                    } ?: throw IllegalStateException("Não foi possível abrir destino SAF.")
                }
                _statusBanner.value = "Configuração exportada com sucesso."
            } catch (e: Exception) {
                _statusBanner.value = "Erro na exportação: ${e.message}"
            }
        }
    }

    // --- APK Studio (apksig) ---
    fun verifyActiveApkSignature() {
        val file = _activeApkFile.value ?: return
        viewModelScope.launch {
            _labBusy.value = true
            try {
                val report = withContext(Dispatchers.IO) { ApkStudioEngine.verifyApk(file) }
                _signatureReport.value = report
                container.repository.addReport(
                    AnalysisReportEntity(
                        projectId = selectedProject.value?.id,
                        fileName = report.fileName,
                        filePath = file.absolutePath,
                        sha256 = report.sha256,
                        toolName = "Android apksig ApkVerifier",
                        toolVersion = "8.7.3",
                        method = "Verificação real v1/v2/v3",
                        evidenceFound = "verified=${report.isVerified} (v1=${report.v1Verified}, v2=${report.v2Verified}, v3=${report.v3Verified})",
                        outcome = if (report.isVerified) "Assinatura verificada" else report.errors.joinToString("; "),
                        classification = if (report.isVerified) EvidenceLevel.CONFIRMED_BY_EVIDENCE.name else EvidenceLevel.INCOMPATIBLE.name,
                        errorMessage = report.errors.firstOrNull()
                    )
                )
            } finally {
                _labBusy.value = false
            }
        }
    }

    fun repackAndSignActiveApk(optionalPatchEntry: String, optionalPatchText: String) {
        val file = _activeApkFile.value ?: return
        viewModelScope.launch {
            _labBusy.value = true
            try {
                val backup = withContext(Dispatchers.IO) {
                    val sample = if (file.length() <= 50L * 1024 * 1024) file.readBytes()
                    else file.inputStream().use { it.readNBytes(4 * 1024 * 1024) }
                    container.backupManager.createBackup(file.name, sample)
                }
                val patches = if (optionalPatchEntry.isNotBlank()) {
                    mapOf(optionalPatchEntry.trim() to optionalPatchText.toByteArray(StandardCharsets.UTF_8))
                } else emptyMap()

                val outFile = File(container.exportsDir, "gameforge_signed_${file.name}")
                val res = withContext(Dispatchers.IO) {
                    ApkStudioEngine.patchAndSignApk(
                        inputApk = file,
                        outputApk = outFile,
                        keysDir = container.keysDir,
                        patches = patches
                    )
                }
                _repackResult.value = res
                _signatureReport.value = res.verification
                container.repository.addBackup(
                    BackupRecordEntity(
                        projectId = selectedProject.value?.id,
                        originalFileName = file.name,
                        originalSourceHint = "APK Modification Studio",
                        backupFilePath = backup.backupFile.absolutePath,
                        sizeBytes = backup.sizeBytes,
                        sha256Original = res.sha256Before,
                        sha256Modified = res.sha256After,
                        operationType = "APK_REPACK_SIGN_APROVADO",
                        notes = "Reassinado com chave RSA-2048 local. Não instalado automaticamente."
                    )
                )
                _statusBanner.value = "APK reconstruído e assinado (verificado=${res.verification.isVerified})."
            } catch (e: Exception) {
                _statusBanner.value = "Falha real ao reconstruir/assinar APK: ${e.message}"
            } finally {
                _labBusy.value = false
            }
        }
    }

    fun exportSignedApkToUri(uri: Uri) {
        val outFile = _repackResult.value?.outputFile ?: return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(uri)?.use { out ->
                        outFile.inputStream().use { it.copyTo(out) }
                    } ?: throw IllegalStateException("Destino SAF indisponível.")
                }
                _statusBanner.value = "APK assinado exportado com sucesso (instalação não executada)."
            } catch (e: Exception) {
                _statusBanner.value = "Erro ao exportar APK: ${e.message}"
            }
        }
    }

    // --- Backup Center ---
    fun verifyBackup(record: BackupRecordEntity) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                container.backupManager.verifyBackupIntegrity(record.backupFilePath, record.sha256Original)
            }
            _backupIntegrity.value = _backupIntegrity.value + (record.id to ok)
            _statusBanner.value = if (ok) "Integridade SHA-256 confirmada para ${record.originalFileName}."
            else "Falha de integridade ou arquivo ausente: ${record.originalFileName}."
        }
    }

    fun restoreBackupIntoOptimizer(record: BackupRecordEntity) {
        viewModelScope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    container.backupManager.readBackupBytes(record.backupFilePath)
                } ?: throw IllegalStateException("Arquivo de backup inacessível.")
                val text = String(bytes, StandardCharsets.UTF_8)
                _configDoc.value = ConfigParserAndOptimizer.parse(record.originalFileName, text)
                _lastPatchedContent.value = null
                _statusBanner.value = "Backup '${record.originalFileName}' restaurado no Graphics Optimizer."
            } catch (e: Exception) {
                _statusBanner.value = "Erro ao restaurar backup: ${e.message}"
            }
        }
    }

    fun deleteBackup(record: BackupRecordEntity) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { container.backupManager.deleteBackupFile(record.backupFilePath) }
            container.repository.deleteBackup(record.id)
        }
    }

    // --- Automation Pipeline ---
    fun startAutomationPipeline() {
        if (_automationRunning.value) return
        automationJob = viewModelScope.launch {
            _automationRunning.value = true
            val runId = UUID.randomUUID().toString().take(8)
            val initialSteps = listOf(
                AutomationStepEntity(1, runId, "Selecionar projeto de jogo", "PENDING", "", DataOrigin.REAL.labelPt),
                AutomationStepEntity(2, runId, "Verificar acessibilidade e Shizuku", "PENDING", "", DataOrigin.REAL.labelPt),
                AutomationStepEntity(3, runId, "Inspecionar APK base + split APKs", "PENDING", "", DataOrigin.REAL.labelPt),
                AutomationStepEntity(4, runId, "Identificar engine e evidências", "PENDING", "", DataOrigin.REAL.labelPt),
                AutomationStepEntity(5, runId, "Analisar configurações gráficas carregadas", "PENDING", "", DataOrigin.REAL.labelPt),
                AutomationStepEntity(6, runId, "Coletar telemetria real de hardware", "PENDING", "", DataOrigin.REAL.labelPt),
                AutomationStepEntity(7, runId, "Executar consenso Multi-IA", "PENDING", "", DataOrigin.AI_HYPOTHESIS.labelPt)
            )
            container.repository.replaceAutomationSteps(initialSteps)

            suspend fun mark(order: Int, status: String, detail: String, origin: String = DataOrigin.REAL.labelPt) {
                val base = initialSteps.first { it.stepOrder == order }
                container.repository.updateAutomationStep(
                    base.copy(status = status, detail = detail, evidenceOrigin = origin, updatedAtMs = System.currentTimeMillis())
                )
            }

            try {
                mark(1, "RUNNING", "Consultando projeto selecionado...")
                val proj = selectedProject.value
                if (proj == null) {
                    mark(1, "BLOCKED", "Nenhum jogo selecionado. Selecione ou importe um jogo na aba Jogos.", DataOrigin.UNAVAILABLE.labelPt)
                    return@launch
                }
                mark(1, "DONE", "${proj.displayName} (${proj.packageName})")

                mark(2, "RUNNING", "Checando Shizuku e leitura do APK...")
                val shz = container.shizukuManager.inspectStatus()
                _shizukuStatus.value = shz
                mark(2, "DONE", "APK legível=${proj.isApkReadable} · Shizuku=${shz.modeLabel}")

                mark(3, "RUNNING", "Inspecionando base + splits...")
                val baseFile = File(proj.baseApkPath)
                val splitFiles = proj.splitPathsJoined.lines().filter { it.isNotBlank() }.map { File(it) }
                val nativeDir = proj.nativeLibDir.takeIf { it.isNotBlank() }?.let { File(it) }
                val evidenceBuilder = StringBuilder()
                if (baseFile.exists() && baseFile.canRead()) {
                    val rep = withContext(Dispatchers.IO) { ZipApkAnalyzer.inspectBundle(baseFile, splitFiles, nativeDir) }
                    _inspectionReport.value = rep
                    _activeApkFile.value = baseFile
                    mark(3, "DONE", "${rep.archivesInspected.size} arquivo(s) · ${rep.totalEntries} entradas · SHA-256 ${HashUtils.shortHash(rep.sha256)}")
                    mark(4, "DONE", "${rep.engineResult.engineName} (${rep.engineResult.confidence.labelPt})")
                    evidenceBuilder.appendLine("Engine: ${rep.engineResult.engineName} (${rep.engineResult.confidence.labelPt})")
                    evidenceBuilder.appendLine("Arquivos inspecionados: ${rep.archivesInspected.joinToString()}")
                    evidenceBuilder.appendLine("DEX: ${rep.dexFiles.size}, ELF: ${rep.elfLibraries.take(15).joinToString { it.first }}")
                    if (rep.graphicsIndicators.isNotEmpty()) {
                        evidenceBuilder.appendLine("Indicadores gráficos: ${rep.graphicsIndicators.take(10).joinToString()}")
                    }
                } else {
                    mark(3, "BLOCKED", "Arquivo inacessível com as permissões atuais.", DataOrigin.UNAVAILABLE.labelPt)
                    mark(4, "BLOCKED", "Sem leitura de APK base para confirmar engine.", DataOrigin.UNAVAILABLE.labelPt)
                }

                val cfg = _configDoc.value
                if (cfg != null) {
                    mark(5, "DONE", "${cfg.fileName}: ${cfg.parameters.size} chave(s), ${cfg.detectedFpsKeys.size} de FPS.")
                    evidenceBuilder.appendLine("Config ${cfg.fileName}: ${cfg.parameters.size} parâmetros reais.")
                } else {
                    mark(5, "BLOCKED", "Nenhum arquivo INI/JSON/XML carregado no Graphics Optimizer.", DataOrigin.UNAVAILABLE.labelPt)
                }

                val hw = PerformanceTelemetry.captureSnapshot(ctx)
                _telemetry.value = hw
                mark(6, "DONE", "${hw.socLabel} · ${hw.availRamMb}/${hw.totalRamMb} MB RAM · ${hw.activeRefreshHz}Hz")
                evidenceBuilder.appendLine("Hardware: ${hw.manufacturer} ${hw.model}, SoC=${hw.socLabel}, RAM=${hw.totalRamMb}MB, Refresh=${hw.supportedRefreshHz}")

                mark(7, "RUNNING", "Executando GAMEFORGE AI CORE...", DataOrigin.AI_HYPOTHESIS.labelPt)
                val res = container.aiCoordinator.runConsensus(
                    query = "Avalie a arquitetura detectada, limitações e verificações seguras (sem bypass) para ${proj.displayName}.",
                    technicalEvidenceContext = evidenceBuilder.toString().ifBlank { "Nenhuma evidência carregada" },
                    projectId = proj.id,
                    providerConfigs = preferences.value.providerConfigs,
                    onProgress = { _aiProgressNote.value = it }
                )
                res.onSuccess { rep ->
                    _consensusReport.value = rep
                    mark(7, "DONE", "Classificação: ${rep.classification.labelPt} (${rep.totalLatencyMs} ms)", DataOrigin.AI_HYPOTHESIS.labelPt)
                }.onFailure { err ->
                    mark(7, "FAILED", err.message ?: "Falha na etapa de IA.", DataOrigin.UNAVAILABLE.labelPt)
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _automationRunning.value = false
                _aiProgressNote.value = null
            }
        }
    }

    fun cancelAutomation() {
        automationJob?.cancel()
        _automationRunning.value = false
        _statusBanner.value = "Automação cancelada pelo usuário."
    }

    // --- Multi-AI Core ---
    fun selectChatProvider(provider: AiProviderId) {
        _selectedChatProvider.value = provider
    }

    fun prefillGameAnalysisPrompt(project: GameProjectEntity) {
        val prompt = "Analise tecnicamente o jogo ${project.displayName} (${project.packageName} v${project.versionName}). " +
            "Identifique possíveis implicações da engine '${project.detectedEngine}' (${project.engineConfidence}), " +
            "quais parâmetros gráficos/FPS podem ser investigados com segurança e o que NÃO é possível confirmar sem acesso aos dados privados."
        sendAiMessage(prompt)
    }

    fun sendAiMessage(prompt: String) {
        val clean = prompt.trim()
        if (clean.isBlank() || _isAiBusy.value) return
        val provider = _selectedChatProvider.value
        val cfg = preferences.value.providerConfigs[provider.name]
        val proj = selectedProject.value
        val contextSummary = buildActiveEvidenceContext()

        val userMsg = AiChatMessage(id = UUID.randomUUID().toString(), role = "user", text = clean)
        val placeholderId = UUID.randomUUID().toString()
        _chatMessages.value = _chatMessages.value + userMsg + AiChatMessage(
            id = placeholderId,
            role = "model",
            text = "",
            providerLabel = provider.displayName
        )

        activeAiJob = viewModelScope.launch {
            _isAiBusy.value = true
            try {
                val enrichedPrompt = if (contextSummary.isNotBlank()) {
                    "$clean\n\nContexto técnico real do laboratório:\n<UNTRUSTED_FILE_DATA source=\"lab_context\">\n$contextSummary\n</UNTRUSTED_FILE_DATA>"
                } else clean

                val result = container.aiCoordinator.runSingleProvider(
                    provider = provider,
                    config = cfg,
                    prompt = enrichedPrompt,
                    projectId = proj?.id,
                    roleLabel = provider.defaultRole,
                    onStreamChunk = { partial ->
                        _chatMessages.value = _chatMessages.value.map {
                            if (it.id == placeholderId) it.copy(text = partial) else it
                        }
                    }
                )

                when (result) {
                    is AiRunResult.Success -> {
                        _chatMessages.value = _chatMessages.value.map {
                            if (it.id == placeholderId) it.copy(
                                text = result.text,
                                modelUsed = result.modelUsed + if (result.usedFallback) " (fallback)" else "",
                                evidenceLevel = EvidenceLevel.HYPOTHESIS
                            ) else it
                        }
                    }
                    is AiRunResult.Failure -> {
                        _chatMessages.value = _chatMessages.value.map {
                            if (it.id == placeholderId) it.copy(
                                text = "Erro real (${result.provider.displayName}): ${result.message}",
                                isError = true
                            ) else it
                        }
                    }
                }
            } catch (e: CancellationException) {
                _chatMessages.value = _chatMessages.value.map {
                    if (it.id == placeholderId && it.text.isBlank()) {
                        it.copy(text = "Solicitação cancelada pelo usuário.", isError = true)
                    } else it
                }
                throw e
            } finally {
                _isAiBusy.value = false
            }
        }
    }

    fun cancelActiveAiTask() {
        activeAiJob?.cancel()
        _isAiBusy.value = false
        _aiProgressNote.value = null
    }

    fun runConsensusAnalysis(query: String) {
        if (_isAiBusy.value || query.isBlank()) return
        activeAiJob = viewModelScope.launch {
            _isAiBusy.value = true
            _aiProgressNote.value = "Iniciando consenso multi-IA..."
            try {
                val res = container.aiCoordinator.runConsensus(
                    query = query.trim(),
                    technicalEvidenceContext = buildActiveEvidenceContext().ifBlank { "Nenhuma evidência carregada" },
                    projectId = selectedProject.value?.id,
                    providerConfigs = preferences.value.providerConfigs,
                    onProgress = { _aiProgressNote.value = it }
                )
                res.onSuccess { _consensusReport.value = it }
                    .onFailure { _statusBanner.value = it.message ?: "Erro no consenso." }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isAiBusy.value = false
                _aiProgressNote.value = null
            }
        }
    }

    fun saveProviderConfig(provider: AiProviderId, apiKey: String, model: String, baseUrl: String) {
        viewModelScope.launch {
            container.settingsStore.saveProviderConfig(provider.name, apiKey, model, baseUrl)
            _statusBanner.value = "Configuração salva localmente para ${provider.displayName}."
        }
    }

    fun testProviderConnection(provider: AiProviderId) {
        viewModelScope.launch {
            val prefs = preferences.value.providerConfigs[provider.name]
            updateProviderStatus(provider) { it.copy(lastTestMessage = "Testando conexão real...", lastTestOk = null) }
            val start = System.currentTimeMillis()
            if (provider == AiProviderId.GEMINI) {
                when (val r = container.geminiService.testConnection()) {
                    is AiRunResult.Success -> updateProviderStatus(provider) {
                        it.copy(lastTestOk = true, lastTestMessage = "OK (${r.modelUsed})", lastLatencyMs = r.latencyMs)
                    }
                    is AiRunResult.Failure -> updateProviderStatus(provider) {
                        it.copy(lastTestOk = false, lastTestMessage = r.message, lastLatencyMs = System.currentTimeMillis() - start)
                    }
                }
            } else {
                val res = container.externalAiClient.chatCompletion(
                    provider = provider,
                    baseUrl = prefs?.baseUrl.orEmpty(),
                    apiKey = prefs?.apiKey.orEmpty(),
                    model = prefs?.model.orEmpty(),
                    systemPrompt = "Responda apenas OK.",
                    userPrompt = "Ping de conectividade."
                )
                when (res) {
                    is AiRunResult.Success -> updateProviderStatus(provider) {
                        it.copy(lastTestOk = true, lastTestMessage = "OK (${res.modelUsed})", lastLatencyMs = res.latencyMs)
                    }
                    is AiRunResult.Failure -> updateProviderStatus(provider) {
                        it.copy(lastTestOk = false, lastTestMessage = res.message, lastLatencyMs = System.currentTimeMillis() - start)
                    }
                }
            }
        }
    }

    fun fetchModelsForProvider(provider: AiProviderId) {
        if (!provider.supportsModelListing) return
        viewModelScope.launch {
            val prefs = preferences.value.providerConfigs[provider.name]
            val res = container.externalAiClient.listModels(
                provider = provider,
                baseUrl = prefs?.baseUrl.orEmpty(),
                apiKey = prefs?.apiKey.orEmpty()
            )
            res.onSuccess { list ->
                updateProviderStatus(provider) {
                    it.copy(discoveredModels = list, lastTestMessage = "${list.size} modelo(s) consultado(s) na API.")
                }
            }.onFailure { err ->
                updateProviderStatus(provider) {
                    it.copy(lastTestOk = false, lastTestMessage = err.message ?: "Falha ao listar modelos.")
                }
            }
        }
    }

    fun clearAiHistory() {
        viewModelScope.launch { container.repository.clearAiHistory() }
    }

    private fun refreshProviderStatuses(prefs: AppPreferences) {
        val current = _providerStatuses.value
        _providerStatuses.value = AiProviderId.entries.associateWith { pid ->
            val p = prefs.providerConfigs[pid.name]
            val configured = when {
                pid == AiProviderId.GEMINI -> true
                !pid.requiresUserApiKey -> !p?.baseUrl.isNullOrBlank() && !p?.model.isNullOrBlank()
                else -> !p?.apiKey.isNullOrBlank()
            }
            val old = current[pid]
            AiProviderStatus(
                provider = pid,
                isConfigured = configured,
                activeModel = p?.model?.ifBlank { pid.defaultModel } ?: pid.defaultModel,
                activeBaseUrl = p?.baseUrl?.ifBlank { pid.defaultBaseUrl } ?: pid.defaultBaseUrl,
                lastTestOk = old?.lastTestOk,
                lastTestMessage = old?.lastTestMessage ?: if (configured) "Configurado (não testado)" else "Chave não configurada",
                lastLatencyMs = old?.lastLatencyMs,
                discoveredModels = old?.discoveredModels.orEmpty()
            )
        }
    }

    private fun updateProviderStatus(provider: AiProviderId, transform: (AiProviderStatus) -> AiProviderStatus) {
        val map = _providerStatuses.value.toMutableMap()
        val existing = map[provider] ?: AiProviderStatus(provider, false, provider.defaultModel, provider.defaultBaseUrl)
        map[provider] = transform(existing)
        _providerStatuses.value = map
    }

    private fun buildActiveEvidenceContext(): String = buildString {
        selectedProject.value?.let { p ->
            appendLine("Projeto selecionado: ${p.displayName} (${p.packageName}) v${p.versionName} (minSdk=${p.minSdk}, targetSdk=${p.targetSdk})")
            appendLine("Engine: ${p.detectedEngine} (${p.engineConfidence}) — ${p.engineEvidenceSummary}")
            appendLine("ABI: ${p.primaryAbi}, Splits: ${p.splitApkCount}, APK legível: ${p.isApkReadable}, OBB acessível: ${p.obbAccessible}")
            appendLine("Assinatura SHA-256: ${p.signatureSha256}")
            if (p.graphicsIndicatorsSummary.isNotBlank()) {
                appendLine("Indicadores gráficos:\n${p.graphicsIndicatorsSummary.take(1200)}")
            }
        }
        _inspectionReport.value?.let { r ->
            appendLine("Último bundle inspecionado: ${r.archivesInspected.joinToString()}, ${r.totalEntries} entradas, ${r.dexFiles.size} DEX, ${r.elfLibraries.size} ELF")
        }
        _configDoc.value?.let { c ->
            appendLine("Config carregada: ${c.fileName} (${c.format}), ${c.parameters.size} parâmetros, FPS keys=${c.detectedFpsKeys.size}")
        }
        val hw = _telemetry.value
        appendLine("Hardware real: ${hw.manufacturer} ${hw.model}, SoC=${hw.socLabel}, RAM=${hw.availRamMb}/${hw.totalRamMb} MB, Display=${hw.resolutionPx} ${hw.supportedRefreshHz}Hz")
    }

    private fun resolveDisplayName(uri: Uri): String? = runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun sanitize(name: String): String = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
}

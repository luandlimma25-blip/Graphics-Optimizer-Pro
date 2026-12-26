package com.example

import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.os.PowerManager
import androidx.room.Room
import com.example.core.EvidenceLevel
import com.example.core.HashUtils
import com.example.data.local.AnalysisReportEntity
import com.example.data.local.GameForgeDatabase
import com.example.data.local.GameProjectEntity
import com.example.engine.ApkStudioEngine
import com.example.engine.BackupManager
import com.example.engine.BinaryFormatParsers
import com.example.engine.ConfigConfidence
import com.example.engine.ConfigEngineHint
import com.example.engine.ConfigParserAndOptimizer
import com.example.engine.EngineDetector
import com.example.engine.GameClassification
import com.example.engine.GameScanner
import com.example.engine.GraphicsProfile
import com.example.engine.PerformanceTelemetry
import com.example.engine.ShizukuEnvironmentProbe
import com.example.engine.ShizukuManager
import com.example.engine.ShizukuState
import com.example.engine.ZipApkAnalyzer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
class GameForgeCoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun sha256_computesDeterministicDigest() {
        val hash = HashUtils.sha256("gameforge2027".toByteArray())
        assertEquals(64, hash.length)
        assertEquals(hash, HashUtils.sha256("gameforge2027".toByteArray()))
    }

    @Test
    fun zipSlipProtection_blocksTraversalPaths() {
        assertFalse(ZipApkAnalyzer.isSafeEntryName("../evil.so"))
        assertFalse(ZipApkAnalyzer.isSafeEntryName("assets/../../secret"))
        assertFalse(ZipApkAnalyzer.isSafeEntryName("/absolute/path"))
        assertTrue(ZipApkAnalyzer.isSafeEntryName("lib/arm64-v8a/libUnreal.so"))
    }

    @Test
    fun dexHeaderParser_readsValidCounts() {
        val bytes = ByteArray(112)
        bytes[0] = 0x64; bytes[1] = 0x65; bytes[2] = 0x78; bytes[3] = 0x0A
        bytes[4] = '0'.code.toByte(); bytes[5] = '3'.code.toByte(); bytes[6] = '5'.code.toByte()
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(32, 4096)
        buf.putInt(56, 120)
        buf.putInt(88, 45)
        buf.putInt(96, 12)

        val info = BinaryFormatParsers.parseDexHeader(bytes)
        assertNotNull(info)
        assertEquals("035", info!!.version)
        assertEquals(4096L, info.fileSize)
        assertEquals(120, info.stringIdsSize)
        assertEquals(45, info.methodIdsSize)
        assertEquals(12, info.classDefsSize)
    }

    @Test
    fun elfHeaderParser_readsArm64SharedObject() {
        val bytes = ByteArray(64)
        bytes[0] = 0x7F; bytes[1] = 'E'.code.toByte(); bytes[2] = 'L'.code.toByte(); bytes[3] = 'F'.code.toByte()
        bytes[4] = 2 // 64-bit
        bytes[5] = 1 // little-endian
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(16, 3) // ET_DYN
        buf.putShort(18, 0xB7) // AArch64

        val elf = BinaryFormatParsers.parseElfHeader(bytes)
        assertNotNull(elf)
        assertEquals(64, elf!!.bits)
        assertEquals("arm64-v8a", elf.abiHint)
    }

    @Test
    fun formatIdentifier_andHexDump_workOnMagicBytes() {
        val elf = byteArrayOf(0x7F, 0x45, 0x4C, 0x46, 2, 1, 1, 0)
        assertTrue(BinaryFormatParsers.identifyFormat(elf, "libtest.so").contains("ELF"))
        val hex = BinaryFormatParsers.formatHexDump(elf)
        assertTrue(hex.contains("7F 45 4C 46"))
        assertTrue(hex.contains("ELF"))
    }

    @Test
    fun engineDetector_identifiesUe5UnityGodotAndUnknownHonestly() {
        val ue5 = EngineDetector.detect(
            listOf("lib/arm64-v8a/libUnreal.so", "assets/pakchunk0-Android_ASTC.utoc")
        )
        assertEquals("Unreal Engine 5", ue5.engineName)
        assertEquals(EvidenceLevel.CONFIRMED_BY_EVIDENCE, ue5.confidence)

        val unity = EngineDetector.detect(
            listOf("lib/arm64-v8a/libunity.so", "lib/arm64-v8a/libil2cpp.so", "assets/bin/Data/Managed/Metadata/global-metadata.dat"),
            listOf("2022.3.18f1")
        )
        assertEquals("Unity", unity.engineName)
        assertEquals("IL2CPP", unity.renderPipelineOrBackend)
        assertEquals("2022.3.18f1", unity.detectedVersion)

        val godot = EngineDetector.detect(listOf("lib/arm64-v8a/libgodot_android.so", "assets/game.pck"))
        assertEquals("Godot Engine", godot.engineName)

        val unknown = EngineDetector.detect(listOf("classes.dex", "res/values/strings.xml"))
        assertEquals(EvidenceLevel.UNCONFIRMED, unknown.confidence)
    }

    @Test
    fun configOptimizer_parsesIniAndPreservesUnknownKeys() {
        val ini = """
            [ScalabilityGroups]
            sg.ShadowQuality=3
            sg.FoliageQuality=3
            sg.ResolutionQuality=100.0
            MyProprietaryFlag=KEEP_ME
        """.trimIndent()
        val parsed = ConfigParserAndOptimizer.parse("GameUserSettings.ini", ini)
        assertEquals("INI", parsed.format)
        assertEquals(4, parsed.parameters.size)

        val opt = ConfigParserAndOptimizer.applyProfile(parsed, GraphicsProfile.PERFORMANCE)
        val diff = ConfigParserAndOptimizer.computeDiff(opt)
        assertEquals(3, diff.size)

        val patched = ConfigParserAndOptimizer.renderPatchedContent(opt)
        assertTrue(patched.contains("sg.ShadowQuality=1"))
        assertTrue(patched.contains("sg.FoliageQuality=1"))
        assertTrue(patched.contains("sg.ResolutionQuality=75.0"))
        assertTrue(patched.contains("MyProprietaryFlag=KEEP_ME"))
    }

    @Test
    fun configOptimizer_parsesJson() {
        val json = """{"graphics":{"shadowQuality":3,"motionBlur":true,"customToken":"abc"}}"""
        val parsed = ConfigParserAndOptimizer.parse("settings.json", json)
        assertEquals("JSON", parsed.format)
        val opt = ConfigParserAndOptimizer.applyProfile(parsed, GraphicsProfile.ULTRA_PERFORMANCE)
        val patched = ConfigParserAndOptimizer.renderPatchedContent(opt)
        assertTrue(patched.contains("\"shadowQuality\": 0"))
        assertTrue(patched.contains("\"motionBlur\": false"))
        assertTrue(patched.contains("\"customToken\": \"abc\""))
    }

    @Test
    fun backupManager_createsVerifiesAndRestores() {
        val mgr = BackupManager(tempFolder.newFolder("backups"))
        val original = "FrameRateLimit=60.0\n".toByteArray()
        val rec = mgr.createBackup("Engine.ini", original)
        assertTrue(mgr.verifyBackupIntegrity(rec.backupFile.absolutePath, rec.sha256))
        assertFalse(mgr.verifyBackupIntegrity(rec.backupFile.absolutePath, "deadbeef"))
        assertEquals("FrameRateLimit=60.0\n", String(mgr.readBackupBytes(rec.backupFile.absolutePath)!!))
        assertTrue(mgr.deleteBackupFile(rec.backupFile.absolutePath))
    }

    @Test
    fun zipAnalyzer_andApkStudio_patchSignAndVerifyRealApk() {
        val inputApk = File(tempFolder.root, "sample.apk")
        ZipOutputStream(FileOutputStream(inputApk)).use { zos ->
            zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zos.write("""<manifest package="com.test.game" android:versionName="1.2" android:versionCode="5"><uses-sdk android:minSdkVersion="24" android:targetSdkVersion="34"/></manifest>""".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("lib/arm64-v8a/libUnreal.so"))
            val elf = ByteArray(64)
            elf[0] = 0x7F; elf[1] = 'E'.code.toByte(); elf[2] = 'L'.code.toByte(); elf[3] = 'F'.code.toByte()
            elf[4] = 2; elf[5] = 1
            ByteBuffer.wrap(elf).order(ByteOrder.LITTLE_ENDIAN).apply {
                putShort(16, 3)
                putShort(18, 0xB7)
            }
            zos.write(elf)
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("assets/config/GameUserSettings.ini"))
            zos.write("[ScalabilityGroups]\nsg.ShadowQuality=3\n".toByteArray())
            zos.closeEntry()
        }

        val inspection = ZipApkAnalyzer.inspectFile(inputApk)
        assertEquals("Unreal Engine 5", inspection.engineResult.engineName)
        assertEquals("com.test.game", inspection.manifest?.packageName)
        assertEquals(1, inspection.elfLibraries.size)

        val keysDir = tempFolder.newFolder("keys")
        val outputApk = File(tempFolder.root, "sample_signed.apk")
        val signRes = ApkStudioEngine.patchAndSignApk(
            inputApk = inputApk,
            outputApk = outputApk,
            keysDir = keysDir,
            patches = mapOf("assets/config/GameUserSettings.ini" to "[ScalabilityGroups]\nsg.ShadowQuality=1\n".toByteArray())
        )
        assertTrue(
            "Verification failed: ${signRes.verification.errors} warnings=${signRes.verification.warnings}",
            signRes.verification.isVerified
        )
        assertEquals(1, signRes.entriesModified)
        assertTrue(signRes.sha256Before != signRes.sha256After)
        val patchedBytes = ZipApkAnalyzer.readEntryBytes(outputApk, "assets/config/GameUserSettings.ini")
        assertTrue(String(patchedBytes!!).contains("sg.ShadowQuality=1"))
    }

    @Test
    fun zipAnalyzer_inspectBundle_detectsUnityInSplitApkAndGraphicsIndicators() {
        val baseApk = File(tempFolder.root, "base.apk")
        ZipOutputStream(FileOutputStream(baseApk)).use { zos ->
            zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zos.write("""<manifest package="com.split.unitygame" android:versionName="2.0" android:versionCode="20"><uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35"/></manifest>""".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("classes.dex"))
            zos.write(ByteArray(112).apply {
                this[0] = 0x64; this[1] = 0x65; this[2] = 0x78; this[3] = 0x0A
                this[4] = '0'.code.toByte(); this[5] = '3'.code.toByte(); this[6] = '9'.code.toByte()
            })
            zos.closeEntry()
        }

        val splitArm64 = File(tempFolder.root, "split_config.arm64_v8a.apk")
        ZipOutputStream(FileOutputStream(splitArm64)).use { zos ->
            val elf = ByteArray(64).apply {
                this[0] = 0x7F; this[1] = 'E'.code.toByte(); this[2] = 'L'.code.toByte(); this[3] = 'F'.code.toByte()
                this[4] = 2; this[5] = 1
                ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN).apply {
                    putShort(16, 3)
                    putShort(18, 0xB7)
                }
            }
            zos.putNextEntry(ZipEntry("lib/arm64-v8a/libunity.so"))
            zos.write(elf)
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("lib/arm64-v8a/libil2cpp.so"))
            zos.write(elf)
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("lib/arm64-v8a/libvulkan.so"))
            zos.write(elf)
            zos.closeEntry()
        }

        val splitAssets = File(tempFolder.root, "split_install_pack.apk")
        ZipOutputStream(FileOutputStream(splitAssets)).use { zos ->
            zos.putNextEntry(ZipEntry("assets/bin/Data/Managed/Metadata/global-metadata.dat"))
            zos.write("metadata".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("assets/settings/graphics_quality.json"))
            zos.write("""{"shadowQuality":3,"fpsLimit":60}""".toByteArray())
            zos.closeEntry()
        }

        val report = ZipApkAnalyzer.inspectBundle(
            baseApk = baseApk,
            splitApks = listOf(splitArm64, splitAssets)
        )

        assertEquals(3, report.archivesInspected.size)
        assertTrue(report.inaccessibleSplits.isEmpty())
        assertEquals("com.split.unitygame", report.manifest?.packageName)
        assertEquals("Unity", report.engineResult.engineName)
        assertEquals("IL2CPP", report.engineResult.renderPipelineOrBackend)
        assertEquals(EvidenceLevel.CONFIRMED_BY_EVIDENCE, report.engineResult.confidence)
        assertEquals(3, report.elfLibraries.size)
        assertTrue(report.configCandidates.any { it.contains("graphics_quality.json") })
        assertTrue(report.graphicsIndicators.any { it.contains("Vulkan", ignoreCase = true) })
    }

    @Test
    fun zipAnalyzer_inspectBundle_reportsInaccessibleSplitsHonestly() {
        val baseApk = File(tempFolder.root, "base_only.apk")
        ZipOutputStream(FileOutputStream(baseApk)).use { zos ->
            zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zos.write("""<manifest package="com.partial.app"/>""".toByteArray())
            zos.closeEntry()
        }
        val missingSplit = File(tempFolder.root, "split_missing_arm64.apk")

        val report = ZipApkAnalyzer.inspectBundle(
            baseApk = baseApk,
            splitApks = listOf(missingSplit)
        )

        assertEquals(listOf("base_only.apk"), report.archivesInspected)
        assertEquals(listOf("split_missing_arm64.apk"), report.inaccessibleSplits)
    }

    @Test
    fun configOptimizer_parsesXmlAndDetectsFpsKeys() {
        val xml = """
            <settings>
                <FrameRateLimit>60</FrameRateLimit>
                <vsync>1</vsync>
                <customFlag>keep</customFlag>
            </settings>
        """.trimIndent()
        val parsed = ConfigParserAndOptimizer.parse("config.xml", xml)
        assertEquals("XML", parsed.format)
        assertTrue(parsed.parameters.any { it.key == "FrameRateLimit" })
        assertTrue(parsed.parameters.any { it.key == "vsync" })
        assertEquals(3, parsed.parameters.size)
    }

    @Test
    fun gameScanner_returnsHonestReportWithoutFabricatingGames() {
        val context = RuntimeEnvironment.getApplication()
        val report = GameScanner.scanInstalledApps(
            context = context,
            onlyGames = false,
            includeIcons = true
        )
        assertTrue(report.visibilityNotice.isNotBlank())
        assertTrue(report.totalLauncherVisible >= report.gamesDetectedCount)
        assertEquals(report.apps.size, report.totalLauncherVisible)
        assertFalse(report.apps.any { it.displayName.contains("Silver Palace", ignoreCase = true) })
    }

    @Test
    fun roomDatabaseV2_persistsProjectAndLinksAnalysisReportById() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, GameForgeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val projId = db.gameProjectDao().insert(
                GameProjectEntity(
                    displayName = "Test Unity Title",
                    packageName = "com.example.unitytitle",
                    versionName = "1.4.0",
                    versionCode = 14,
                    minSdk = 24,
                    targetSdk = 35,
                    sourceType = "INSTALLED",
                    baseApkPath = "/data/app/base.apk",
                    splitApkCount = 2,
                    splitPathsJoined = "/data/app/split1.apk\n/data/app/split2.apk",
                    nativeLibDir = "/data/app/lib/arm64",
                    obbPath = "/sdcard/Android/obb/com.example.unitytitle",
                    primaryAbi = "arm64-v8a",
                    isApkReadable = true,
                    obbAccessible = false,
                    signatureSha256 = "abc123",
                    signatureSubject = "CN=TestDev",
                    detectedEngine = "Unity",
                    engineConfidence = EvidenceLevel.CONFIRMED_BY_EVIDENCE.name,
                    engineEvidenceSummary = "libunity.so encontrado no split arm64",
                    graphicsIndicatorsSummary = "Vulkan API",
                    configCandidatesJoined = "split2.apk::assets/settings.json",
                    lastSha256 = "deadbeef"
                )
            )
            db.analysisReportDao().insert(
                AnalysisReportEntity(
                    projectId = projId,
                    fileName = "base.apk",
                    filePath = "/data/app/base.apk",
                    sha256 = "deadbeef",
                    toolName = "ZipApkAnalyzer 2.0",
                    toolVersion = "2.0",
                    method = "base + splits",
                    evidenceFound = "libunity.so",
                    outcome = "Unity IL2CPP",
                    classification = EvidenceLevel.CONFIRMED_BY_EVIDENCE.name
                )
            )

            val savedProj = db.gameProjectDao().findById(projId)
            assertNotNull(savedProj)
            assertEquals(24, savedProj!!.minSdk)
            assertEquals(35, savedProj.targetSdk)
            assertEquals("abc123", savedProj.signatureSha256)

            val linkedReports = db.analysisReportDao().observeByProject(projId).first()
            assertEquals(1, linkedReports.size)
            assertEquals(projId, linkedReports.first().projectId)
        } finally {
            db.close()
        }
    }

    @Test
    fun gameScanner_multiSignal_neverClassifiesByPackageNameAlone() {
        val fakeNamedApp = ApplicationInfo().apply {
            packageName = "com.epic.fake.battle.game.shooter"
            category = ApplicationInfo.CATEGORY_UNDEFINED
            flags = 0
        }
        val resFake = GameScanner.classifyAppMultiSignal(fakeNamedApp, emptyList())
        assertEquals(GameClassification.UNCLASSIFIED, resFake.classification)

        val confirmedGame = ApplicationInfo().apply {
            packageName = "com.vendor.title"
            category = ApplicationInfo.CATEGORY_GAME
        }
        val resConfirmed = GameScanner.classifyAppMultiSignal(confirmedGame, emptyList())
        assertEquals(GameClassification.CONFIRMED_GAME, resConfirmed.classification)

        val probableByNativeLib = ApplicationInfo().apply {
            packageName = "com.vendor.untagged"
            category = ApplicationInfo.CATEGORY_UNDEFINED
        }
        val resProbLib = GameScanner.classifyAppMultiSignal(probableByNativeLib, listOf("libunity.so", "libil2cpp.so"))
        assertEquals(GameClassification.PROBABLE_GAME, resProbLib.classification)
        assertTrue(resProbLib.reasons.any { it.contains("Unity", ignoreCase = true) })

        val probableByMetadata = ApplicationInfo().apply {
            packageName = "com.vendor.metagame"
            metaData = Bundle().apply { putString("com.google.android.gms.games.APP_ID", "12345") }
        }
        val resProbMeta = GameScanner.classifyAppMultiSignal(probableByMetadata, emptyList())
        assertEquals(GameClassification.PROBABLE_GAME, resProbMeta.classification)
    }

    @Test
    fun shizukuManager_handlesAllStatesAndDistinguishesUid0FromUid2000() {
        val ctx = RuntimeEnvironment.getApplication()

        class FakeProbe(
            var installed: Boolean = false,
            var alive: Boolean = false,
            var preV11: Boolean = false,
            var apiVersion: Int? = 13,
            var currentUid: Int? = 2000,
            var perm: Boolean = false,
            var rationale: Boolean = false
        ) : ShizukuEnvironmentProbe {
            override fun isPackageInstalled() = installed
            override fun isBinderAlive() = alive
            override fun isPreV11() = preV11
            override fun getVersion() = apiVersion
            override fun getUid() = currentUid
            override fun hasPermission() = perm
            override fun shouldShowRationale() = rationale
            override fun requestPermission(requestCode: Int) { perm = true }
        }

        val probe = FakeProbe()
        val mgr = ShizukuManager(ctx, probe)

        assertEquals(ShizukuState.NOT_INSTALLED, mgr.inspectStatus().state)

        probe.installed = true
        assertEquals(ShizukuState.STOPPED, mgr.inspectStatus().state)

        probe.alive = true
        probe.preV11 = true
        assertEquals(ShizukuState.UNSUPPORTED_VERSION, mgr.inspectStatus().state)

        probe.preV11 = false
        assertEquals(ShizukuState.PERMISSION_REQUIRED, mgr.inspectStatus().state)

        probe.rationale = true
        assertEquals(ShizukuState.PERMISSION_DENIED, mgr.inspectStatus().state)

        probe.rationale = false
        probe.perm = true
        probe.currentUid = 2000
        val shellStatus = mgr.inspectStatus()
        assertEquals(ShizukuState.CONNECTED_SHELL, shellStatus.state)
        assertTrue(shellStatus.modeLabel.contains("UID 2000"))
        assertFalse(shellStatus.capabilities.first { it.name.contains("/data/user/0") }.available)

        probe.currentUid = 0
        val rootStatus = mgr.inspectStatus()
        assertEquals(ShizukuState.CONNECTED_ROOT, rootStatus.state)
        assertTrue(rootStatus.capabilities.first { it.name.contains("/data/user/0") }.available)

        probe.alive = false
        assertEquals(ShizukuState.DISCONNECTED, mgr.inspectStatus().state)
    }

    @Test
    fun configOptimizer_distinguishesEngineConfidencePreservesCommentsAndValidatesSyntax() {
        val ueIni = """
            [ScalabilityGroups]
            sg.ShadowQuality=3 ; keep inline comment
            MyCustomKey=42 # preserve me
        """.trimIndent()
        val ueParsed = ConfigParserAndOptimizer.parse("GameUserSettings.ini", ueIni)
        assertEquals(ConfigEngineHint.UNREAL_ENGINE, ueParsed.engineHint)
        assertTrue(ueParsed.syntaxValidation.isValid)
        val shadow = ueParsed.parameters.first { it.key == "sg.ShadowQuality" }
        assertEquals(ConfigConfidence.CONFIRMED_ENGINE_SCHEMA, shadow.confidence)
        val custom = ueParsed.parameters.first { it.key == "MyCustomKey" }
        assertEquals(ConfigConfidence.UNCONFIRMED_UNKNOWN, custom.confidence)

        val ueOpt = ConfigParserAndOptimizer.applyProfile(ueParsed, GraphicsProfile.PERFORMANCE)
        val uePatched = ConfigParserAndOptimizer.renderPatchedContent(ueOpt)
        assertTrue(uePatched.contains("sg.ShadowQuality=1 ; keep inline comment"))
        assertTrue(uePatched.contains("MyCustomKey=42 # preserve me"))
        assertTrue(ConfigParserAndOptimizer.validateSyntax("INI", uePatched).isValid)

        val genericJson = """{"graphics":{"shadowLevel":3,"unknownValue":7}}"""
        val genParsed = ConfigParserAndOptimizer.parse("custom.json", genericJson)
        assertEquals(ConfigEngineHint.PROPRIETARY_OR_GENERIC, genParsed.engineHint)
        assertEquals(ConfigConfidence.IDENTIFIED_HEURISTIC, genParsed.parameters.first { it.key == "shadowLevel" }.confidence)
        assertEquals(ConfigConfidence.UNCONFIRMED_UNKNOWN, genParsed.parameters.first { it.key == "unknownValue" }.confidence)

        val unityJson = """{"QualitySettings":{"targetFrameRate":60,"vSyncCount":1,"shadowResolution":2}}"""
        val unityParsed = ConfigParserAndOptimizer.parse("unity_cfg.json", unityJson)
        assertEquals(ConfigEngineHint.UNITY, unityParsed.engineHint)
        assertEquals(ConfigConfidence.CONFIRMED_ENGINE_SCHEMA, unityParsed.parameters.first { it.key == "vSyncCount" }.confidence)

        assertFalse(ConfigParserAndOptimizer.validateSyntax("JSON", "{broken json").isValid)
        assertFalse(ConfigParserAndOptimizer.validateSyntax("XML", "<root><unclosed></root>").isValid)
        assertTrue(ConfigParserAndOptimizer.validateSyntax("XML", "<root><FrameRateLimit>60</FrameRateLimit></root>").isValid)
    }

    @Test
    fun performanceTelemetry_mapsThermalStatusAndDoesNotFakeGpu() {
        val ctx = RuntimeEnvironment.getApplication()
        assertEquals("Normal (sem throttling)", PerformanceTelemetry.mapThermalStatus(PowerManager.THERMAL_STATUS_NONE))
        assertEquals("Severo", PerformanceTelemetry.mapThermalStatus(PowerManager.THERMAL_STATUS_SEVERE))

        val snap = PerformanceTelemetry.captureSnapshot(ctx)
        assertFalse(snap.gpuLabel.equals("Mali-G615", ignoreCase = true))
        assertTrue(snap.limitations.isNotEmpty())
        assertTrue(snap.referenceProfileNote.isNotBlank())
    }
}

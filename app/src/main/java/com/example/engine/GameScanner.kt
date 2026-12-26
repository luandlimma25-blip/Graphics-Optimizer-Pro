package com.example.engine

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.os.Environment
import com.example.core.HashUtils
import com.example.core.HonestMessages
import java.io.File

enum class GameClassification(val labelPt: String) {
    CONFIRMED_GAME("Jogo confirmado"),
    PROBABLE_GAME("Provável jogo"),
    UNCLASSIFIED("Não classificado")
}

enum class GameSortMode(val labelPt: String) {
    CLASSIFICATION("Classificação"),
    NAME_ASC("Nome A–Z"),
    NAME_DESC("Nome Z–A"),
    SPLITS_DESC("Mais splits"),
    TARGET_SDK_DESC("API alvo")
}

data class AccessCheckItem(
    val label: String,
    val path: String,
    val accessible: Boolean,
    val restrictionReason: String,
    val alternative: String
)

data class ScannedAppInfo(
    val displayName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int?,
    val targetSdk: Int?,
    val baseApkPath: String,
    val splitApkPaths: List<String>,
    val accessibleSplitCount: Int,
    val nativeLibDir: String?,
    val accessibleNativeLibs: List<String>,
    val isCategoryGame: Boolean,
    val classification: GameClassification,
    val classificationReasons: List<String>,
    val categorySource: String,
    val originSource: String,
    val hasStandardLauncher: Boolean,
    val hasLeanbackLauncher: Boolean,
    val isApkReadable: Boolean,
    val obbPath: String?,
    val obbAccessible: Boolean,
    val dataDirPath: String?,
    val signatureSha256: String,
    val signatureSubject: String,
    val accessChecks: List<AccessCheckItem>,
    val accessNote: String,
    val primaryAbi: String,
    val iconBitmap: Bitmap? = null
)

data class PackageScanReport(
    val apps: List<ScannedAppInfo>,
    val visibilityNotice: String,
    val totalLauncherVisible: Int,
    val gamesDetectedCount: Int,
    val confirmedGamesCount: Int,
    val probableGamesCount: Int,
    val unclassifiedCount: Int,
    val leanbackOnlyCount: Int,
    val readableBaseApkCount: Int,
    val scannedAtMs: Long = System.currentTimeMillis()
)

data class MultiSignalResult(
    val classification: GameClassification,
    val summary: String,
    val reasons: List<String>
)

object GameScanner {

    private val ENGINE_NATIVE_LIB_MARKERS = mapOf(
        "libunreal.so" to "Biblioteca nativa Unreal Engine (libUnreal.so)",
        "libue4.so" to "Biblioteca nativa Unreal Engine 4 (libUE4.so)",
        "libunity.so" to "Biblioteca nativa Unity (libunity.so)",
        "libil2cpp.so" to "Runtime Unity IL2CPP (libil2cpp.so)",
        "libgodot_android.so" to "Biblioteca nativa Godot (libgodot_android.so)",
        "libcocos2djs.so" to "Biblioteca nativa Cocos2d-JS",
        "libcocos2dcpp.so" to "Biblioteca nativa Cocos2d-x",
        "libcocos.so" to "Biblioteca nativa Cocos",
        "libfmod.so" to "Engine de áudio de jogos FMOD",
        "libfmodstudio.so" to "Engine de áudio de jogos FMOD Studio",
        "libwwisesoundengine.so" to "Engine de áudio de jogos Wwise"
    )

    private val GAME_METADATA_MARKERS = listOf(
        "com.google.android.gms.games.APP_ID" to "Meta-data Google Play Games Services",
        "com.epicgames." to "Meta-data Epic Games / Unreal",
        "unityplayer." to "Meta-data Unity Player",
        "unity.build-id" to "Meta-data Unity build-id",
        "org.godotengine." to "Meta-data Godot Engine",
        "com.unity3d." to "Meta-data Unity3D"
    )

    /**
     * Scans installed packages visible via Play-compliant <queries> (standard launcher AND
     * LEANBACK_LAUNCHER for TV/gamepad titles without phone launcher).
     * Never uses QUERY_ALL_PACKAGES, never uses a hardcoded game list, and never classifies
     * an app solely from its package name.
     */
    fun scanInstalledApps(
        context: Context,
        onlyGames: Boolean,
        includeIcons: Boolean = true
    ): PackageScanReport {
        val pm = context.packageManager
        val launcherPkgs = queryPackagesByCategory(pm, Intent.CATEGORY_LAUNCHER)
        val leanbackPkgs = queryPackagesByCategory(pm, Intent.CATEGORY_LEANBACK_LAUNCHER)
        val allVisiblePkgs = (launcherPkgs + leanbackPkgs).filter { it != context.packageName }.sorted()

        val allScanned = mutableListOf<ScannedAppInfo>()

        for (pkg in allVisiblePkgs) {
            val appInfo = getApplicationInfoWithMetaSafe(pm, pkg) ?: continue
            val pkgInfo = getPackageInfoWithSigning(pm, pkg)

            val hasLauncher = pkg in launcherPkgs
            val hasLeanback = pkg in leanbackPkgs
            val originSource = when {
                hasLauncher && hasLeanback -> "LAUNCHER + LEANBACK"
                hasLeanback -> "LEANBACK_LAUNCHER (sem launcher padrão)"
                else -> "CATEGORY_LAUNCHER"
            }

            val nativeDir = appInfo.nativeLibraryDir
            val nativeLibs = listAccessibleNativeLibs(nativeDir)

            val multi = classifyAppMultiSignal(
                info = appInfo,
                nativeLibs = nativeLibs,
                hasLeanbackOnly = hasLeanback && !hasLauncher
            )

            val label = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(pkg)
            val versionName = pkgInfo?.versionName ?: "Desconhecida"
            val versionCode = if (pkgInfo != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkgInfo.longVersionCode
                else @Suppress("DEPRECATION") pkgInfo.versionCode.toLong()
            } else 0L

            val minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) appInfo.minSdkVersion else null
            val targetSdk = appInfo.targetSdkVersion.takeIf { it > 0 }

            val baseApk = appInfo.sourceDir.orEmpty()
            val splits = appInfo.splitSourceDirs?.toList().orEmpty()
            val isReadable = baseApk.isNotBlank() && canReadFile(baseApk)
            val accessibleSplits = splits.count { canReadFile(it) }

            val obbDir = resolveObbDir(context, pkg)
            val obbReadable = obbDir != null && runCatching {
                obbDir.exists() && obbDir.canRead() && obbDir.listFiles() != null
            }.getOrDefault(false)

            val dataDir = resolveExternalDataDir(context, pkg)
            val dataReadable = dataDir != null && runCatching {
                dataDir.exists() && dataDir.canRead() && dataDir.listFiles() != null
            }.getOrDefault(false)

            val (sigSha, sigSubj) = extractSignatureSummary(pkgInfo)

            val checks = buildList {
                add(
                    AccessCheckItem(
                        label = "APK Base",
                        path = baseApk.ifBlank { "Indisponível" },
                        accessible = isReadable,
                        restrictionReason = if (isReadable) "Leitura permitida pelo sistema." else HonestMessages.FILE_INACCESSIBLE,
                        alternative = if (isReadable) "Nenhuma necessária." else "Importe o APK manualmente via SAF."
                    )
                )
                if (splits.isNotEmpty()) {
                    add(
                        AccessCheckItem(
                            label = "Split APKs (${splits.size})",
                            path = splits.first().substringBeforeLast('/'),
                            accessible = accessibleSplits == splits.size,
                            restrictionReason = "$accessibleSplits de ${splits.size} split(s) acessíveis para leitura.",
                            alternative = "Se algum split estiver restrito, importe o bundle (.apks/.zip) via SAF."
                        )
                    )
                }
                add(
                    AccessCheckItem(
                        label = "Bibliotecas nativas (.so)",
                        path = nativeDir ?: "Indisponível",
                        accessible = nativeLibs.isNotEmpty(),
                        restrictionReason = if (nativeLibs.isNotEmpty()) "${nativeLibs.size} biblioteca(s) visível(is) no diretório nativo."
                        else "Diretório vazio ou bibliotecas embutidas/compactadas dentro dos APKs (extractNativeLibs=false).",
                        alternative = "Inspecionar lib/**/*.so dentro do APK base e dos splits."
                    )
                )
                add(
                    AccessCheckItem(
                        label = "OBB externo",
                        path = obbDir?.absolutePath ?: "Indisponível",
                        accessible = obbReadable,
                        restrictionReason = if (obbReadable) "Diretório OBB acessível."
                        else "Restrito pelo Scoped Storage (Android 11+) ou inexistente.",
                        alternative = "Importar arquivos .obb manualmente via SAF."
                    )
                )
                add(
                    AccessCheckItem(
                        label = "Android/data/<pacote>",
                        path = dataDir?.absolutePath ?: "Indisponível",
                        accessible = dataReadable,
                        restrictionReason = if (dataReadable) "Diretório acessível."
                        else "Acesso bloqueado pelo Scoped Storage (Android 11+) sem permissão especial.",
                        alternative = "Requer importação manual via SAF ou autorização específica do usuário."
                    )
                )
                add(
                    AccessCheckItem(
                        label = "Dados privados (/data/user/0/$pkg)",
                        path = "/data/user/0/$pkg",
                        accessible = false,
                        restrictionReason = "Isolamento de sandbox Android/SELinux. Shizuku (ADB Shell UID 2000) NÃO possui acesso root.",
                        alternative = "Não acessível em dispositivos sem root."
                    )
                )
            }

            val accessNote = buildString {
                if (isReadable) append("APK base legível")
                else append(HonestMessages.FILE_INACCESSIBLE)
                if (splits.isNotEmpty()) append(" · $accessibleSplits/${splits.size} splits")
                if (!obbReadable) append(" · OBB/data restritos")
            }

            val abiHint = detectAbiFromDir(nativeDir)
                ?: Build.SUPPORTED_ABIS.firstOrNull()
                ?: "Desconhecida"

            val iconBmp = if (includeIcons) {
                runCatching { drawableToBitmap(pm.getApplicationIcon(appInfo), 96) }.getOrNull()
            } else null

            allScanned.add(
                ScannedAppInfo(
                    displayName = label,
                    packageName = pkg,
                    versionName = versionName,
                    versionCode = versionCode,
                    minSdk = minSdk,
                    targetSdk = targetSdk,
                    baseApkPath = baseApk,
                    splitApkPaths = splits,
                    accessibleSplitCount = accessibleSplits,
                    nativeLibDir = nativeDir,
                    accessibleNativeLibs = nativeLibs,
                    isCategoryGame = multi.classification == GameClassification.CONFIRMED_GAME,
                    classification = multi.classification,
                    classificationReasons = multi.reasons,
                    categorySource = multi.summary,
                    originSource = originSource,
                    hasStandardLauncher = hasLauncher,
                    hasLeanbackLauncher = hasLeanback,
                    isApkReadable = isReadable,
                    obbPath = obbDir?.absolutePath,
                    obbAccessible = obbReadable,
                    dataDirPath = dataDir?.absolutePath,
                    signatureSha256 = sigSha,
                    signatureSubject = sigSubj,
                    accessChecks = checks,
                    accessNote = accessNote,
                    primaryAbi = abiHint,
                    iconBitmap = iconBmp
                )
            )
        }

        val sorted = sortApps(allScanned, GameSortMode.CLASSIFICATION)
        val filtered = if (onlyGames) {
            sorted.filter {
                it.classification == GameClassification.CONFIRMED_GAME ||
                    it.classification == GameClassification.PROBABLE_GAME
            }
        } else sorted

        val confirmedCount = allScanned.count { it.classification == GameClassification.CONFIRMED_GAME }
        val probableCount = allScanned.count { it.classification == GameClassification.PROBABLE_GAME }
        val unclassifiedCount = allScanned.count { it.classification == GameClassification.UNCLASSIFIED }
        val leanbackOnlyCount = allScanned.count { it.hasLeanbackLauncher && !it.hasStandardLauncher }

        val visibilityNotice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}): consultas direcionadas (<queries> LAUNCHER + LEANBACK_LAUNCHER). Apps sem atividade de inicialização ou ocultos pelo sistema podem não ser listados — QUERY_ALL_PACKAGES não é solicitado por política do Google Play."
        } else {
            "Android ${Build.VERSION.RELEASE}: varredura via PackageManager (LAUNCHER + LEANBACK_LAUNCHER)."
        }

        return PackageScanReport(
            apps = filtered,
            visibilityNotice = visibilityNotice,
            totalLauncherVisible = allScanned.size,
            gamesDetectedCount = confirmedCount + probableCount,
            confirmedGamesCount = confirmedCount,
            probableGamesCount = probableCount,
            unclassifiedCount = unclassifiedCount,
            leanbackOnlyCount = leanbackOnlyCount,
            readableBaseApkCount = allScanned.count { it.isApkReadable }
        )
    }

    fun sortApps(apps: List<ScannedAppInfo>, mode: GameSortMode): List<ScannedAppInfo> = when (mode) {
        GameSortMode.CLASSIFICATION -> apps.sortedWith(
            compareBy<ScannedAppInfo> {
                when (it.classification) {
                    GameClassification.CONFIRMED_GAME -> 0
                    GameClassification.PROBABLE_GAME -> 1
                    GameClassification.UNCLASSIFIED -> 2
                }
            }.thenBy { it.displayName.lowercase() }
        )
        GameSortMode.NAME_ASC -> apps.sortedBy { it.displayName.lowercase() }
        GameSortMode.NAME_DESC -> apps.sortedByDescending { it.displayName.lowercase() }
        GameSortMode.SPLITS_DESC -> apps.sortedWith(
            compareByDescending<ScannedAppInfo> { it.splitApkPaths.size }.thenBy { it.displayName.lowercase() }
        )
        GameSortMode.TARGET_SDK_DESC -> apps.sortedWith(
            compareByDescending<ScannedAppInfo> { it.targetSdk ?: 0 }.thenBy { it.displayName.lowercase() }
        )
    }

    /**
     * Multi-signal classification using official category, manifest flags, metadata bundles,
     * accessible native engine libraries, and TV/gamepad launcher signals.
     * NEVER classifies an application based solely on its package name.
     */
    fun classifyAppMultiSignal(
        info: ApplicationInfo,
        nativeLibs: List<String>,
        hasLeanbackOnly: Boolean = false
    ): MultiSignalResult {
        val reasons = mutableListOf<String>()
        var confirmed = false
        var probableScore = 0

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && info.category == ApplicationInfo.CATEGORY_GAME) {
            confirmed = true
            reasons.add("ApplicationInfo.category = CATEGORY_GAME")
        }
        @Suppress("DEPRECATION")
        if ((info.flags and ApplicationInfo.FLAG_IS_GAME) != 0) {
            confirmed = true
            reasons.add("ApplicationInfo.flags contém FLAG_IS_GAME")
        }

        // Metadata signals
        val meta: Bundle? = info.metaData
        if (meta != null) {
            val keys = runCatching { meta.keySet() }.getOrDefault(emptySet())
            for ((prefix, label) in GAME_METADATA_MARKERS) {
                if (keys.any { it.startsWith(prefix, ignoreCase = true) || it.equals(prefix, ignoreCase = true) }) {
                    probableScore += 2
                    reasons.add(label)
                }
            }
            if (meta.getBoolean("isGame", false)) {
                probableScore += 2
                reasons.add("Meta-data isGame=true")
            }
        }

        // Native library signals (real engine/game-audio .so files)
        for (lib in nativeLibs) {
            val lower = lib.lowercase()
            val match = ENGINE_NATIVE_LIB_MARKERS[lower]
            if (match != null) {
                probableScore += 3
                reasons.add(match)
            } else if (lower.startsWith("libcri_ware")) {
                probableScore += 2
                reasons.add("Middleware de áudio/vídeo CRIWARE ($lib)")
            }
        }

        if (hasLeanbackOnly && probableScore > 0) {
            probableScore += 1
            reasons.add("Atividade LEANBACK_LAUNCHER (TV/gamepad) sem launcher móvel")
        }

        return when {
            confirmed -> MultiSignalResult(
                classification = GameClassification.CONFIRMED_GAME,
                summary = reasons.firstOrNull() ?: "Categoria oficial de jogo",
                reasons = reasons.distinct()
            )
            probableScore >= 2 -> MultiSignalResult(
                classification = GameClassification.PROBABLE_GAME,
                summary = reasons.firstOrNull() ?: "Indicadores de engine/metadados detectados",
                reasons = reasons.distinct()
            )
            else -> {
                val catLabel = systemCategoryLabel(info)
                val finalReasons = if (reasons.isNotEmpty()) reasons.distinct() else listOf(catLabel)
                MultiSignalResult(
                    classification = GameClassification.UNCLASSIFIED,
                    summary = catLabel,
                    reasons = finalReasons
                )
            }
        }
    }

    private fun systemCategoryLabel(info: ApplicationInfo): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return "Sem categoria declarada (API < 26)"
        return when (info.category) {
            ApplicationInfo.CATEGORY_AUDIO -> "Categoria do sistema: Áudio"
            ApplicationInfo.CATEGORY_VIDEO -> "Categoria do sistema: Vídeo"
            ApplicationInfo.CATEGORY_SOCIAL -> "Categoria do sistema: Social"
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Categoria do sistema: Produtividade"
            ApplicationInfo.CATEGORY_MAPS -> "Categoria do sistema: Mapas"
            ApplicationInfo.CATEGORY_NEWS -> "Categoria do sistema: Notícias"
            ApplicationInfo.CATEGORY_IMAGE -> "Categoria do sistema: Imagem"
            else -> "Sem categoria de jogo ou evidência de engine acessível"
        }
    }

    fun inspectSinglePackage(context: Context, packageName: String): ScannedAppInfo? {
        return scanInstalledApps(context, onlyGames = false, includeIcons = true)
            .apps.firstOrNull { it.packageName == packageName }
    }

    private fun queryPackagesByCategory(pm: PackageManager, category: String): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
        val infos = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
        }.getOrDefault(emptyList())
        return infos.mapNotNull { it.activityInfo?.packageName }.toSet()
    }

    private fun getApplicationInfoWithMetaSafe(pm: PackageManager, pkg: String): ApplicationInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(pkg, PackageManager.GET_META_DATA)
        }
    }.getOrNull()

    private fun getPackageInfoWithSigning(pm: PackageManager, pkg: String): PackageInfo? = runCatching {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, flags)
        }
    }.getOrNull()

    private fun extractSignatureSummary(pkgInfo: PackageInfo?): Pair<String, String> {
        if (pkgInfo == null) return "Indisponível" to "PackageInfo inacessível"
        return runCatching {
            val bytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pkgInfo.signingInfo
                val sigs = if (info?.hasMultipleSigners() == true) info.apkContentsSigners else info?.signingCertificateHistory
                sigs?.firstOrNull()?.toByteArray()
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.signatures?.firstOrNull()?.toByteArray()
            }
            if (bytes != null && bytes.isNotEmpty()) {
                val cert = java.security.cert.CertificateFactory.getInstance("X.509")
                    .generateCertificate(java.io.ByteArrayInputStream(bytes)) as java.security.cert.X509Certificate
                HashUtils.sha256(bytes) to (cert.subjectX500Principal?.name ?: "Certificado X.509")
            } else {
                "Indisponível" to "Sem certificado retornado pelo sistema"
            }
        }.getOrDefault("Indisponível" to "Falha ao ler certificado do pacote")
    }

    private fun resolveObbDir(context: Context, pkg: String): File? = runCatching {
        val base = context.obbDir?.parentFile ?: File(Environment.getExternalStorageDirectory(), "Android/obb")
        File(base, pkg)
    }.getOrNull()

    private fun resolveExternalDataDir(context: Context, pkg: String): File? = runCatching {
        val base = context.getExternalFilesDir(null)?.parentFile?.parentFile
            ?: File(Environment.getExternalStorageDirectory(), "Android/data")
        File(base, pkg)
    }.getOrNull()

    private fun listAccessibleNativeLibs(nativeDir: String?): List<String> {
        if (nativeDir.isNullOrBlank()) return emptyList()
        return runCatching {
            val d = File(nativeDir)
            if (d.exists() && d.canRead()) {
                d.listFiles()?.filter { it.isFile && it.name.endsWith(".so", true) }
                    ?.map { it.name }?.sorted().orEmpty()
            } else emptyList()
        }.getOrDefault(emptyList())
    }

    private fun canReadFile(path: String): Boolean = runCatching {
        val f = File(path)
        f.exists() && f.canRead()
    }.getOrDefault(false)

    private fun detectAbiFromDir(nativeDir: String?): String? {
        if (nativeDir.isNullOrBlank()) return null
        val lower = nativeDir.lowercase()
        return when {
            lower.contains("arm64") -> "arm64-v8a"
            lower.contains("arm") -> "armeabi-v7a"
            lower.contains("x86_64") -> "x86_64"
            lower.contains("x86") -> "x86"
            else -> null
        }
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return Bitmap.createScaledBitmap(drawable.bitmap, sizePx, sizePx, true)
        }
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bmp
    }
}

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
import android.os.Environment
import com.example.core.HashUtils
import com.example.core.HonestMessages
import java.io.File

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
    val categorySource: String,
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
    val readableBaseApkCount: Int
)

object GameScanner {

    /**
     * Scans installed packages visible via Play-compliant <queries> (launcher activities).
     * Never uses a hardcoded game list and honestly discloses Android 11+ visibility limits.
     */
    fun scanInstalledApps(
        context: Context,
        onlyGames: Boolean,
        includeIcons: Boolean = true
    ): PackageScanReport {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

        val seenPackages = mutableSetOf<String>()
        val allScanned = mutableListOf<ScannedAppInfo>()

        for (ri in resolveInfos) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (!seenPackages.add(pkg)) continue
            if (pkg == context.packageName) continue

            val appInfo = getApplicationInfoSafe(pm, pkg) ?: continue
            val (isGame, catReason) = classifyGame(appInfo)
            val pkgInfo = getPackageInfoWithSigning(pm, pkg)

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

            val nativeDir = appInfo.nativeLibraryDir
            val nativeLibs = listAccessibleNativeLibs(nativeDir)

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
                        restrictionReason = "Isolamento de sandbox Android/SELinux. Shizuku (ADB Shell) NÃO possui acesso root.",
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
                    isCategoryGame = isGame,
                    categorySource = catReason,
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

        val sorted = allScanned.sortedWith(
            compareByDescending<ScannedAppInfo> { it.isCategoryGame }
                .thenBy { it.displayName.lowercase() }
        )
        val filtered = if (onlyGames) sorted.filter { it.isCategoryGame } else sorted
        val visibilityNotice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}): visibilidade limitada a apps com atividade de inicialização declarada (<queries>). Pacotes sem launcher ou ocultos pelo sistema podem não aparecer (QUERY_ALL_PACKAGES não solicitado por conformidade Play)."
        } else {
            "Android ${Build.VERSION.RELEASE}: varredura via PackageManager launcher."
        }

        return PackageScanReport(
            apps = filtered,
            visibilityNotice = visibilityNotice,
            totalLauncherVisible = allScanned.size,
            gamesDetectedCount = allScanned.count { it.isCategoryGame },
            readableBaseApkCount = allScanned.count { it.isApkReadable }
        )
    }

    fun inspectSinglePackage(context: Context, packageName: String): ScannedAppInfo? {
        return scanInstalledApps(context, onlyGames = false, includeIcons = true)
            .apps.firstOrNull { it.packageName == packageName }
    }

    private fun getApplicationInfoSafe(pm: PackageManager, pkg: String): ApplicationInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(pkg, 0)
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

    private fun classifyGame(info: ApplicationInfo): Pair<Boolean, String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && info.category == ApplicationInfo.CATEGORY_GAME) {
            return true to "CATEGORY_GAME (manifest)"
        }
        @Suppress("DEPRECATION")
        if ((info.flags and ApplicationInfo.FLAG_IS_GAME) != 0) {
            return true to "FLAG_IS_GAME (manifest)"
        }
        val catLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            when (info.category) {
                ApplicationInfo.CATEGORY_AUDIO -> "Áudio"
                ApplicationInfo.CATEGORY_VIDEO -> "Vídeo"
                ApplicationInfo.CATEGORY_SOCIAL -> "Social"
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Produtividade"
                ApplicationInfo.CATEGORY_MAPS -> "Mapas"
                ApplicationInfo.CATEGORY_NEWS -> "Notícias"
                ApplicationInfo.CATEGORY_IMAGE -> "Imagem"
                else -> "Sem categoria de jogo declarada"
            }
        } else "Sem categoria declarada"
        return false to catLabel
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

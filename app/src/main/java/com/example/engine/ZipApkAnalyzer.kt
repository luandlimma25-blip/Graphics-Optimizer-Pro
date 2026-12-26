package com.example.engine

import com.example.core.HashUtils
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

data class ZipEntrySummary(
    val name: String,
    val compressedSize: Long,
    val uncompressedSize: Long,
    val formatLabel: String,
    val isNativeLib: Boolean,
    val isDex: Boolean,
    val isConfig: Boolean,
    val sourceArchive: String = ""
)

data class ApkInspectionReport(
    val fileName: String,
    val filePath: String,
    val fileSizeBytes: Long,
    val sha256: String,
    val totalEntries: Int,
    val archivesInspected: List<String> = emptyList(),
    val inaccessibleSplits: List<String> = emptyList(),
    val entries: List<ZipEntrySummary>,
    val manifest: ManifestSummary?,
    val dexFiles: List<Pair<String, DexHeaderInfo>>,
    val elfLibraries: List<Pair<String, ElfHeaderInfo>>,
    val engineResult: EngineDetectionResult,
    val configCandidates: List<String>,
    val graphicsIndicators: List<String> = emptyList(),
    val securityWarnings: List<String>,
    val toolVersion: String = "GameForge ZipApkAnalyzer 2.0 (base + splits)"
)

object ZipApkAnalyzer {

    const val MAX_ENTRIES = 12_000
    const val MAX_SINGLE_ENTRY_READ_BYTES = 16L * 1024 * 1024 // 16 MB in-memory cap
    const val MAX_TOTAL_UNCOMPRESSED_GUARD = 4L * 1024 * 1024 * 1024 // 4 GB guard
    const val MAX_COMPRESSION_RATIO = 120.0

    fun isSafeEntryName(entryName: String): Boolean {
        if (entryName.isBlank()) return false
        if (entryName.contains('\u0000')) return false
        if (entryName.startsWith("/") || entryName.startsWith("\\")) return false
        val normalized = entryName.replace('\\', '/')
        return normalized.split('/').none { it == ".." }
    }

    fun inspectFile(file: File, maxEntriesToList: Int = 500): ApkInspectionReport =
        inspectBundle(baseApk = file, splitApks = emptyList(), nativeLibDir = null, maxEntriesToList = maxEntriesToList)

    /**
     * Inspects base APK + all accessible split APKs + optional nativeLibDir together so
     * split-APK games (AAB installs where libUnreal.so / libunity.so live in config.arm64_v8a.apk)
     * are detected accurately with real technical evidence.
     */
    fun inspectBundle(
        baseApk: File,
        splitApks: List<File>,
        nativeLibDir: File? = null,
        maxEntriesToList: Int = 600
    ): ApkInspectionReport {
        require(baseApk.exists() && baseApk.canRead()) {
            "Arquivo inacessível com as permissões atuais: ${baseApk.name}"
        }

        val baseHash = HashUtils.sha256(baseApk)
        val entries = mutableListOf<ZipEntrySummary>()
        val allPaths = mutableListOf<String>()
        val dexList = mutableListOf<Pair<String, DexHeaderInfo>>()
        val elfList = mutableListOf<Pair<String, ElfHeaderInfo>>()
        val configCandidates = mutableListOf<String>()
        val graphicsIndicators = mutableSetOf<String>()
        val warnings = mutableListOf<String>()
        val probedStrings = mutableListOf<String>()
        val inspectedArchives = mutableListOf<String>()
        val inaccessibleSplits = mutableListOf<String>()
        var manifest: ManifestSummary? = null
        var totalSizeBytes = 0L

        val archiveQueue = listOf(baseApk) + splitApks
        for (archive in archiveQueue) {
            if (!archive.exists() || !archive.canRead()) {
                if (archive != baseApk) inaccessibleSplits.add(archive.name)
                continue
            }
            inspectedArchives.add(archive.name)
            totalSizeBytes += archive.length()
            var totalUncompressed = 0L

            try {
                ZipFile(archive).use { zip ->
                    val enumEntries = zip.entries()
                    var count = 0
                    while (enumEntries.hasMoreElements()) {
                        val entry = enumEntries.nextElement()
                        count++
                        if (count > MAX_ENTRIES) {
                            warnings.add("[${archive.name}] Limite de $MAX_ENTRIES entradas atingido (proteção ZIP bomb).")
                            break
                        }
                        val name = entry.name
                        if (!isSafeEntryName(name)) {
                            warnings.add("[${archive.name}] Entrada bloqueada (Zip-Slip): $name")
                            continue
                        }
                        allPaths.add(name)
                        val uSize = entry.size.coerceAtLeast(0L)
                        val cSize = entry.compressedSize.coerceAtLeast(0L)
                        totalUncompressed += uSize
                        if (totalUncompressed > MAX_TOTAL_UNCOMPRESSED_GUARD) {
                            warnings.add("[${archive.name}] Tamanho descomprimido excede limite de segurança.")
                            break
                        }
                        if (cSize > 0 && uSize / cSize.toDouble() > MAX_COMPRESSION_RATIO && uSize > 1_048_576L) {
                            warnings.add("[${archive.name}] Alta taxa de compressão em $name (alerta ZIP bomb).")
                        }

                        val lower = name.lowercase()
                        val isNative = lower.endsWith(".so")
                        val isDex = lower.endsWith(".dex")
                        val isConfig = lower.endsWith(".ini") || lower.endsWith(".json") ||
                            lower.endsWith(".xml") || lower.endsWith(".cfg")

                        if (isConfig && !lower.startsWith("res/") && name != "AndroidManifest.xml") {
                            configCandidates.add("${archive.name}::$name")
                        }
                        collectGraphicsIndicator(lower, name, graphicsIndicators)

                        if (archive == baseApk && name == "AndroidManifest.xml" && manifest == null) {
                            readBounded(zip, entry, 2 * 1024 * 1024)?.let { bytes ->
                                manifest = BinaryFormatParsers.parseBinaryManifest(bytes)
                            }
                        } else if (isDex && dexList.size < 24) {
                            readBounded(zip, entry, 128)?.let { header ->
                                BinaryFormatParsers.parseDexHeader(header)?.let { dexList.add("${archive.name}:$name" to it) }
                            }
                        } else if (isNative && elfList.size < 60) {
                            readBounded(zip, entry, 64)?.let { header ->
                                BinaryFormatParsers.parseElfHeader(header)?.let { elfList.add(name to it) }
                            }
                        }

                        if ((lower.endsWith("globalgamemanagers") || lower.endsWith("data.unity3d") ||
                                lower.endsWith("build.properties") || lower.endsWith("ue4commandline.txt")) &&
                            probedStrings.size < 6
                        ) {
                            readBounded(zip, entry, 4096)?.let { head ->
                                val ascii = head.map { b -> if (b in 32..126) b.toInt().toChar() else ' ' }.joinToString("")
                                probedStrings.add(ascii)
                            }
                        }

                        if (entries.size < maxEntriesToList) {
                            val format = if (entry.isDirectory) "Diretório" else {
                                val magic = if (entry.size in 1..64_000_000L && (isNative || isDex || lower.endsWith(".pak") || lower.endsWith(".pck") || lower.endsWith(".unity3d"))) {
                                    readBounded(zip, entry, 16) ?: ByteArray(0)
                                } else ByteArray(0)
                                BinaryFormatParsers.identifyFormat(magic, name)
                            }
                            entries.add(
                                ZipEntrySummary(
                                    name = name,
                                    compressedSize = entry.compressedSize,
                                    uncompressedSize = entry.size,
                                    formatLabel = format,
                                    isNativeLib = isNative,
                                    isDex = isDex,
                                    isConfig = isConfig,
                                    sourceArchive = archive.name
                                )
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                warnings.add("Falha real ao ler ${archive.name}: ${e.message ?: e.javaClass.simpleName}")
            }
        }

        // Also include accessible extracted native libs from nativeLibraryDir
        if (nativeLibDir != null && nativeLibDir.exists() && nativeLibDir.canRead()) {
            nativeLibDir.listFiles()?.filter { it.isFile && it.name.endsWith(".so", true) }?.forEach { soFile ->
                val relPath = "nativeLibDir/${soFile.name}"
                if (allPaths.none { it.endsWith(soFile.name, ignoreCase = true) }) {
                    allPaths.add(relPath)
                    runCatching {
                        soFile.inputStream().use { ins ->
                            val buf = ByteArray(64)
                            val r = ins.read(buf)
                            if (r >= 52) {
                                BinaryFormatParsers.parseElfHeader(buf)?.let { elfList.add(relPath to it) }
                            }
                        }
                    }
                }
            }
        }

        val engineResult = EngineDetector.detect(allPaths, probedStrings)
        return ApkInspectionReport(
            fileName = baseApk.name,
            filePath = baseApk.absolutePath,
            fileSizeBytes = totalSizeBytes,
            sha256 = baseHash,
            totalEntries = allPaths.size,
            archivesInspected = inspectedArchives,
            inaccessibleSplits = inaccessibleSplits,
            entries = entries,
            manifest = manifest,
            dexFiles = dexList,
            elfLibraries = elfList,
            engineResult = engineResult,
            configCandidates = configCandidates.take(60),
            graphicsIndicators = graphicsIndicators.sorted().take(30),
            securityWarnings = warnings
        )
    }

    private fun collectGraphicsIndicator(lower: String, original: String, out: MutableSet<String>) {
        when {
            "vulkan" in lower -> out.add("Vulkan ($original)")
            "gles" in lower || "opengl" in lower -> out.add("OpenGL ES ($original)")
            "shader" in lower -> out.add("Shaders ($original)")
            "raytrac" in lower || "lumen" in lower -> out.add("Indício RayTracing/Lumen ($original)")
            "shadow" in lower -> out.add("Sombras ($original)")
            "reflection" in lower || "cubemap" in lower -> out.add("Reflexos ($original)")
            "texture" in lower || "astc" in lower || "etc2" in lower -> out.add("Texturas/Compressão ($original)")
            "postprocess" in lower || "bloom" in lower -> out.add("Pós-processamento ($original)")
            "scalability" in lower || "gameusersettings" in lower -> out.add("Escalabilidade gráfica ($original)")
            "fps" in lower || "framerate" in lower || "framepacing" in lower || "swappy" in lower -> out.add("Frame pacing/FPS ($original)")
            "anti" in lower && "cheat" in lower -> out.add("Componente de integridade/anti-cheat presente (não contornável): $original")
        }
    }

    fun readEntryBytes(file: File, entryName: String, maxBytes: Int = 512 * 1024): ByteArray? {
        if (!isSafeEntryName(entryName)) return null
        ZipFile(file).use { zip ->
            val entry = zip.getEntry(entryName) ?: return null
            return readBounded(zip, entry, maxBytes)
        }
    }

    fun listZipStreamSafely(inputStream: InputStream, maxEntries: Int = 200): Pair<List<String>, List<String>> {
        val names = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        ZipInputStream(inputStream).use { zis ->
            var count = 0
            while (true) {
                val entry = zis.nextEntry ?: break
                count++
                if (count > maxEntries) {
                    warnings.add("Listagem truncada em $maxEntries entradas.")
                    break
                }
                if (!isSafeEntryName(entry.name)) {
                    warnings.add("Entrada insegura ignorada: ${entry.name}")
                } else {
                    names.add(entry.name)
                }
                zis.closeEntry()
            }
        }
        return names to warnings
    }

    private fun readBounded(zip: ZipFile, entry: ZipEntry, maxBytes: Int): ByteArray? {
        if (entry.isDirectory) return null
        val limit = maxBytes.toLong().coerceAtMost(MAX_SINGLE_ENTRY_READ_BYTES).toInt()
        zip.getInputStream(entry).use { stream ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            var total = 0
            while (total < limit) {
                val toRead = (limit - total).coerceAtMost(buf.size)
                val r = stream.read(buf, 0, toRead)
                if (r <= 0) break
                out.write(buf, 0, r)
                total += r
            }
            return out.toByteArray()
        }
    }
}

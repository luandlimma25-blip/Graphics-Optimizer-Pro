package com.example.engine

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

data class DexHeaderInfo(
    val version: String,
    val fileSize: Long,
    val checksum: String,
    val stringIdsSize: Int,
    val typeIdsSize: Int,
    val protoIdsSize: Int,
    val fieldIdsSize: Int,
    val methodIdsSize: Int,
    val classDefsSize: Int
)

data class ElfHeaderInfo(
    val bits: Int,
    val endianness: String,
    val fileType: String,
    val machine: String,
    val abiHint: String
)

data class ManifestSummary(
    val packageName: String?,
    val versionName: String?,
    val versionCode: String?,
    val minSdk: String?,
    val targetSdk: String?,
    val debuggable: Boolean?,
    val permissions: List<String>,
    val note: String
)

object BinaryFormatParsers {

    fun identifyFormat(header: ByteArray, fileName: String = ""): String {
        if (header.size >= 4) {
            val b0 = header[0].toInt() and 0xFF
            val b1 = header[1].toInt() and 0xFF
            val b2 = header[2].toInt() and 0xFF
            val b3 = header[3].toInt() and 0xFF

            when {
                b0 == 0x50 && b1 == 0x4B && (b2 == 0x03 || b2 == 0x05 || b2 == 0x07) -> {
                    val lower = fileName.lowercase()
                    return when {
                        lower.endsWith(".apk") -> "APK (Android Package / ZIP)"
                        lower.endsWith(".apks") || lower.endsWith(".xapk") -> "Split APK Bundle (ZIP)"
                        lower.endsWith(".obb") -> "OBB (ZIP Archive)"
                        else -> "ZIP Archive"
                    }
                }
                b0 == 0x7F && b1 == 0x45 && b2 == 0x4C && b3 == 0x46 -> return "ELF Native Library (.so)"
                b0 == 0x64 && b1 == 0x65 && b2 == 0x78 && b3 == 0x0A -> return "Dalvik Executable (DEX)"
                b0 == 0x03 && b1 == 0x00 && b2 == 0x08 && b3 == 0x00 -> return "Android Binary XML (AXML)"
                b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47 -> return "PNG Image"
                b0 == 0xFF && b1 == 0xD8 && b2 == 0xFF -> return "JPEG Image"
                b0 == 0x4F && b1 == 0x67 && b2 == 0x67 && b3 == 0x53 -> return "OGG Audio"
                b0 == 0x47 && b1 == 0x44 && b2 == 0x50 && b3 == 0x43 -> return "Godot Resource Pack (.pck)"
                b0 == 0x55 && b1 == 0x6E && b2 == 0x69 && b3 == 0x74 -> return "UnityFS AssetBundle"
                b0 == 0x53 && b1 == 0x51 && b2 == 0x4C && b3 == 0x69 -> return "SQLite Database"
                b0 == 0xAF && b1 == 0x1B && b2 == 0xB1 && b3 == 0xFA -> return "Unity IL2CPP Metadata"
                b0 == 0xE1 && b1 == 0x12 && b2 == 0x6F && b3 == 0x5A -> return "Unreal PAK (Magic)"
            }
            if (header.size >= 12 && b0 == 0x52 && b1 == 0x49 && b2 == 0x46 && b3 == 0x46 &&
                String(header.copyOfRange(8, 12), StandardCharsets.US_ASCII) == "WEBP"
            ) {
                return "WebP Image"
            }
        }
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".pak") -> "Possível Unreal PAK (formato proprietário)"
            lower.endsWith(".utoc") || lower.endsWith(".ucas") -> "Unreal IoStore Container"
            lower.endsWith(".uasset") || lower.endsWith(".ubulk") -> "Unreal Asset"
            lower.endsWith(".ini") -> "Arquivo de Configuração INI"
            lower.endsWith(".json") -> "JSON"
            lower.endsWith(".xml") -> "XML"
            lower.endsWith(".txt") || lower.endsWith(".cfg") -> "Texto / Configuração"
            lower.endsWith(".arsc") -> "Android Resources Table (ARSC)"
            else -> "Formato binário não identificado"
        }
    }

    fun parseDexHeader(bytes: ByteArray): DexHeaderInfo? {
        if (bytes.size < 112) return null
        if (bytes[0] != 0x64.toByte() || bytes[1] != 0x65.toByte() ||
            bytes[2] != 0x78.toByte() || bytes[3] != 0x0A.toByte()
        ) return null
        val version = String(bytes, 4, 3, StandardCharsets.US_ASCII)
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val checksum = buf.getInt(8)
        val fileSize = buf.getInt(32).toLong() and 0xFFFFFFFFL
        return DexHeaderInfo(
            version = version,
            fileSize = fileSize,
            checksum = checksum.toUInt().toString(16).padStart(8, '0'),
            stringIdsSize = buf.getInt(56),
            typeIdsSize = buf.getInt(64),
            protoIdsSize = buf.getInt(72),
            fieldIdsSize = buf.getInt(80),
            methodIdsSize = buf.getInt(88),
            classDefsSize = buf.getInt(96)
        )
    }

    fun parseElfHeader(bytes: ByteArray): ElfHeaderInfo? {
        if (bytes.size < 52) return null
        if (bytes[0] != 0x7F.toByte() || bytes[1] != 'E'.code.toByte() ||
            bytes[2] != 'L'.code.toByte() || bytes[3] != 'F'.code.toByte()
        ) return null

        val bits = when (bytes[4].toInt()) {
            1 -> 32
            2 -> 64
            else -> return null
        }
        val order = when (bytes[5].toInt()) {
            1 -> ByteOrder.LITTLE_ENDIAN
            2 -> ByteOrder.BIG_ENDIAN
            else -> return null
        }
        val buf = ByteBuffer.wrap(bytes).order(order)
        val eType = buf.getShort(16).toInt() and 0xFFFF
        val eMachine = buf.getShort(18).toInt() and 0xFFFF

        val typeLabel = when (eType) {
            1 -> "Relocatable"
            2 -> "Executable"
            3 -> "Shared Object (.so)"
            4 -> "Core"
            else -> "Desconhecido ($eType)"
        }
        val (machineLabel, abi) = when (eMachine) {
            0xB7 -> "AArch64 (ARM 64-bit)" to "arm64-v8a"
            0x28 -> "ARM (32-bit)" to "armeabi-v7a"
            0x3E -> "AMD x86-64" to "x86_64"
            0x03 -> "Intel x86" to "x86"
            0xF3 -> "RISC-V" to "riscv64"
            else -> "Machine 0x${eMachine.toString(16)}" to "unknown"
        }

        return ElfHeaderInfo(
            bits = bits,
            endianness = if (order == ByteOrder.LITTLE_ENDIAN) "Little-Endian" else "Big-Endian",
            fileType = typeLabel,
            machine = machineLabel,
            abiHint = abi
        )
    }

    /**
     * Parses binary AndroidManifest.xml (AXML chunks) to extract real metadata without guessing.
     */
    fun parseBinaryManifest(bytes: ByteArray): ManifestSummary {
        if (bytes.size < 8) {
            return ManifestSummary(null, null, null, null, null, null, emptyList(), "Manifest vazio ou inválido.")
        }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val fileType = buf.getShort(0).toInt() and 0xFFFF
        if (fileType != 0x0003) {
            // Might be plain-text XML (e.g. during tests or source inspection)
            val asText = runCatching { String(bytes, StandardCharsets.UTF_8) }.getOrNull()
            if (asText != null && asText.contains("<manifest")) {
                return parsePlainTextManifest(asText)
            }
            return ManifestSummary(
                null, null, null, null, null, null, emptyList(),
                "Cabeçalho AXML não reconhecido (0x${fileType.toString(16)})."
            )
        }

        val strings = mutableListOf<String>()
        var offset = buf.getShort(2).toInt() and 0xFFFF
        var pkg: String? = null
        var verName: String? = null
        var verCode: String? = null
        var minSdk: String? = null
        var targetSdk: String? = null
        var debuggable: Boolean? = null
        val permissions = mutableListOf<String>()

        try {
            while (offset + 8 <= bytes.size) {
                val chunkType = buf.getShort(offset).toInt() and 0xFFFF
                val headerSize = buf.getShort(offset + 2).toInt() and 0xFFFF
                val chunkSize = buf.getInt(offset + 4)
                if (chunkSize < 8 || offset + chunkSize > bytes.size) break

                when (chunkType) {
                    0x0001 -> { // RES_STRING_POOL_TYPE
                        val stringCount = buf.getInt(offset + 8)
                        val flags = buf.getInt(offset + 16)
                        val stringsStart = buf.getInt(offset + 20)
                        val isUtf8 = (flags and (1 shl 8)) != 0
                        val offsetsBase = offset + headerSize
                        val poolBase = offset + stringsStart
                        for (i in 0 until stringCount.coerceAtMost(20000)) {
                            val strOffPos = offsetsBase + i * 4
                            if (strOffPos + 4 > bytes.size) break
                            val strOff = poolBase + buf.getInt(strOffPos)
                            if (strOff < 0 || strOff >= bytes.size) {
                                strings.add("")
                                continue
                            }
                            strings.add(readPoolString(bytes, strOff, isUtf8))
                        }
                    }
                    0x0102 -> { // RES_XML_START_ELEMENT_TYPE
                        if (offset + 36 <= bytes.size) {
                            val nameIdx = buf.getInt(offset + 20)
                            val tagName = strings.getOrNull(nameIdx).orEmpty()
                            val attrStart = buf.getShort(offset + 24).toInt() and 0xFFFF
                            val attrSize = buf.getShort(offset + 26).toInt() and 0xFFFF
                            val attrCount = buf.getShort(offset + 28).toInt() and 0xFFFF
                            var attrPos = offset + 16 + attrStart
                            if (attrSize >= 20) {
                                for (a in 0 until attrCount) {
                                    if (attrPos + 20 > offset + chunkSize) break
                                    val attrNameIdx = buf.getInt(attrPos + 4)
                                    val rawValIdx = buf.getInt(attrPos + 8)
                                    val dataType = bytes[attrPos + 15].toInt() and 0xFF
                                    val dataVal = buf.getInt(attrPos + 16)
                                    val attrName = strings.getOrNull(attrNameIdx).orEmpty()
                                    val attrStrVal = when {
                                        rawValIdx >= 0 -> strings.getOrNull(rawValIdx)
                                        dataType == 0x03 -> strings.getOrNull(dataVal)
                                        dataType == 0x10 || dataType == 0x11 -> dataVal.toString()
                                        dataType == 0x12 -> (dataVal != 0).toString()
                                        else -> null
                                    }

                                    when (tagName) {
                                        "manifest" -> when (attrName) {
                                            "package" -> pkg = attrStrVal
                                            "versionName" -> verName = attrStrVal
                                            "versionCode" -> verCode = attrStrVal
                                        }
                                        "uses-sdk" -> when (attrName) {
                                            "minSdkVersion" -> minSdk = attrStrVal
                                            "targetSdkVersion" -> targetSdk = attrStrVal
                                        }
                                        "uses-permission" -> if (attrName == "name" && !attrStrVal.isNullOrBlank()) {
                                            permissions.add(attrStrVal)
                                        }
                                        "application" -> if (attrName == "debuggable" && attrStrVal != null) {
                                            debuggable = attrStrVal.toBooleanStrictOrNull()
                                        }
                                    }
                                    attrPos += attrSize
                                }
                            }
                        }
                    }
                }
                offset += chunkSize
            }
        } catch (e: Exception) {
            return ManifestSummary(
                pkg, verName, verCode, minSdk, targetSdk, debuggable,
                permissions.distinct(),
                "Parse AXML parcial: ${e.message}"
            )
        }

        return ManifestSummary(
            packageName = pkg,
            versionName = verName,
            versionCode = verCode,
            minSdk = minSdk,
            targetSdk = targetSdk,
            debuggable = debuggable,
            permissions = permissions.distinct(),
            note = "Analisado diretamente dos chunks AXML reais."
        )
    }

    private fun parsePlainTextManifest(xml: String): ManifestSummary {
        fun attr(tagRegex: String, name: String): String? {
            val tagMatch = Regex(tagRegex, setOf(RegexOption.DOT_MATCHES_ALL)).find(xml) ?: return null
            return Regex("""$name\s*=\s*"([^"]+)"""").find(tagMatch.value)?.groupValues?.get(1)
        }
        val perms = Regex("""<uses-permission[^>]*android:name\s*=\s*"([^"]+)"""")
            .findAll(xml).map { it.groupValues[1] }.distinct().toList()
        return ManifestSummary(
            packageName = attr("""<manifest[^>]*>""", "package"),
            versionName = attr("""<manifest[^>]*>""", "android:versionName"),
            versionCode = attr("""<manifest[^>]*>""", "android:versionCode"),
            minSdk = attr("""<uses-sdk[^>]*>""", "android:minSdkVersion"),
            targetSdk = attr("""<uses-sdk[^>]*>""", "android:targetSdkVersion"),
            debuggable = attr("""<application[^>]*>""", "android:debuggable")?.toBooleanStrictOrNull(),
            permissions = perms,
            note = "Analisado a partir de XML em texto plano."
        )
    }

    private fun readPoolString(bytes: ByteArray, start: Int, isUtf8: Boolean): String {
        var p = start
        return if (isUtf8) {
            if (p >= bytes.size) return ""
            var len16 = bytes[p++].toInt() and 0xFF
            if ((len16 and 0x80) != 0 && p < bytes.size) {
                len16 = ((len16 and 0x7F) shl 8) or (bytes[p++].toInt() and 0xFF)
            }
            if (p >= bytes.size) return ""
            var byteLen = bytes[p++].toInt() and 0xFF
            if ((byteLen and 0x80) != 0 && p < bytes.size) {
                byteLen = ((byteLen and 0x7F) shl 8) or (bytes[p++].toInt() and 0xFF)
            }
            val safeEnd = (p + byteLen).coerceAtMost(bytes.size)
            String(bytes, p, safeEnd - p, StandardCharsets.UTF_8)
        } else {
            if (p + 2 > bytes.size) return ""
            var len = (bytes[p].toInt() and 0xFF) or ((bytes[p + 1].toInt() and 0xFF) shl 8)
            p += 2
            if ((len and 0x8000) != 0 && p + 2 <= bytes.size) {
                val low = (bytes[p].toInt() and 0xFF) or ((bytes[p + 1].toInt() and 0xFF) shl 8)
                p += 2
                len = ((len and 0x7FFF) shl 16) or low
            }
            val byteLen = len * 2
            val safeEnd = (p + byteLen).coerceAtMost(bytes.size)
            String(bytes, p, safeEnd - p, StandardCharsets.UTF_16LE)
        }
    }

    fun formatHexDump(bytes: ByteArray, maxBytes: Int = 512, startOffset: Long = 0L): String {
        val count = bytes.size.coerceAtMost(maxBytes)
        val sb = StringBuilder()
        var i = 0
        while (i < count) {
            sb.append(String.format("%06X  ", startOffset + i))
            for (j in 0 until 16) {
                if (i + j < count) {
                    sb.append(String.format("%02X ", bytes[i + j].toInt() and 0xFF))
                } else {
                    sb.append("   ")
                }
                if (j == 7) sb.append(" ")
            }
            sb.append(" |")
            for (j in 0 until 16) {
                if (i + j < count) {
                    val c = bytes[i + j].toInt() and 0xFF
                    sb.append(if (c in 32..126) c.toChar() else '.')
                }
            }
            sb.append("|\n")
            i += 16
        }
        return sb.toString().trimEnd()
    }
}

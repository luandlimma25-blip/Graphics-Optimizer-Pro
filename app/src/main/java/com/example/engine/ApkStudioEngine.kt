package com.example.engine

import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import com.example.core.HashUtils
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.math.BigInteger
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class ApkSignatureReport(
    val fileName: String,
    val sha256: String,
    val isVerified: Boolean,
    val v1Verified: Boolean,
    val v2Verified: Boolean,
    val v3Verified: Boolean,
    val signerSubjects: List<String>,
    val signerCertSha256: List<String>,
    val errors: List<String>,
    val warnings: List<String>,
    val updateCompatibilityWarning: String
)

data class RepackSignResult(
    val outputFile: File,
    val sha256Before: String,
    val sha256After: String,
    val verification: ApkSignatureReport,
    val entriesModified: Int
)

object ApkStudioEngine {

    /**
     * Verifies real APK signatures (v1/v2/v3) using official Android apksig ApkVerifier.
     */
    fun verifyApk(apkFile: File): ApkSignatureReport {
        val fileHash = HashUtils.sha256(apkFile)
        return try {
            var manifestFallbackWarning: String? = null
            val res = try {
                ApkVerifier.Builder(apkFile).build().verify()
            } catch (e: Exception) {
                if (e.message?.contains("minimum supported Android platform version", ignoreCase = true) == true) {
                    manifestFallbackWarning = "Manifest não-binário detectado; verificação executada com minSdk=24."
                    ApkVerifier.Builder(apkFile).setMinCheckedPlatformVersion(24).build().verify()
                } else {
                    throw e
                }
            }
            val subjects = res.signerCertificates.map { it.subjectX500Principal?.name ?: "Desconhecido" }
            val certHashes = res.signerCertificates.map { HashUtils.sha256(it.encoded) }
            val errors = res.errors.map { it.toString() } +
                res.v1SchemeSigners.flatMap { it.errors.map { e -> "[v1] $e" } } +
                res.v2SchemeSigners.flatMap { it.errors.map { e -> "[v2] $e" } } +
                res.v3SchemeSigners.flatMap { it.errors.map { e -> "[v3] $e" } }
            val warnings = listOfNotNull(manifestFallbackWarning) +
                res.warnings.map { it.toString() } +
                res.v1SchemeSigners.flatMap { it.warnings.map { w -> "[v1] $w" } } +
                res.v2SchemeSigners.flatMap { it.warnings.map { w -> "[v2] $w" } } +
                res.v3SchemeSigners.flatMap { it.warnings.map { w -> "[v3] $w" } }

            ApkSignatureReport(
                fileName = apkFile.name,
                sha256 = fileHash,
                isVerified = res.isVerified,
                v1Verified = res.isVerifiedUsingV1Scheme,
                v2Verified = res.isVerifiedUsingV2Scheme,
                v3Verified = res.isVerifiedUsingV3Scheme,
                signerSubjects = subjects,
                signerCertSha256 = certHashes,
                errors = errors.distinct(),
                warnings = warnings.distinct(),
                updateCompatibilityWarning = "Um APK reassinado com chave diferente não pode atualizar sobre o app original sem desinstalação prévia."
            )
        } catch (e: Exception) {
            ApkSignatureReport(
                fileName = apkFile.name,
                sha256 = fileHash,
                isVerified = false,
                v1Verified = false,
                v2Verified = false,
                v3Verified = false,
                signerSubjects = emptyList(),
                signerCertSha256 = emptyList(),
                errors = listOf("Falha real ao verificar assinatura: ${e.message ?: e.javaClass.simpleName}"),
                warnings = emptyList(),
                updateCompatibilityWarning = "Verificação falhou."
            )
        }
    }

    /**
     * Loads or generates a local device-specific RSA 2048-bit key and self-signed X.509 cert
     * inside [keysDir]. Zero hardcoded secrets or shared keys.
     */
    fun loadOrCreateSigningIdentity(keysDir: File): Pair<PrivateKey, X509Certificate> {
        keysDir.mkdirs()
        val keyFile = File(keysDir, "gf_signer_rsa2048.pk8")
        val certFile = File(keysDir, "gf_signer_cert.der")

        if (keyFile.exists() && certFile.exists()) {
            val privBytes = keyFile.readBytes()
            val certBytes = certFile.readBytes()
            val priv = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(privBytes))
            val cert = CertificateFactory.getInstance("X.509")
                .generateCertificate(ByteArrayInputStream(certBytes)) as X509Certificate
            return priv to cert
        }

        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048, SecureRandom())
        val pair = kpg.generateKeyPair()
        val certBytes = buildSelfSignedX509Der(
            cn = "GameForge Local Test Signer",
            publicKeyEncoded = pair.public.encoded,
            privateKey = pair.private
        )
        keyFile.writeBytes(pair.private.encoded)
        certFile.writeBytes(certBytes)
        val cert = CertificateFactory.getInstance("X.509")
            .generateCertificate(ByteArrayInputStream(certBytes)) as X509Certificate
        return pair.private to cert
    }

    /**
     * Copies an input APK safely (stripping old META-INF signatures), optionally applies text/binary
     * patches to specified entries, signs with official Android apksig (v1 + v2 + v3), and verifies.
     */
    fun patchAndSignApk(
        inputApk: File,
        outputApk: File,
        keysDir: File,
        patches: Map<String, ByteArray> = emptyMap()
    ): RepackSignResult {
        val hashBefore = HashUtils.sha256(inputApk)
        val unsignedTemp = File(outputApk.parentFile, "${outputApk.nameWithoutExtension}_unsigned.tmp")
        var modifiedCount = 0

        try {
            val appliedKeys = mutableSetOf<String>()
            ZipFile(inputApk).use { zip ->
                ZipOutputStream(FileOutputStream(unsignedTemp)).use { zos ->
                    val entries = zip.entries()
                    var count = 0
                    while (entries.hasMoreElements()) {
                        val entry = entries.nextElement()
                        count++
                        if (count > ZipApkAnalyzer.MAX_ENTRIES) {
                            throw IllegalStateException("APK excede limite de segurança de entradas.")
                        }
                        val name = entry.name
                        if (!ZipApkAnalyzer.isSafeEntryName(name)) continue
                        // Strip previous signature blocks before re-signing
                        val upper = name.uppercase(Locale.US)
                        if (upper.startsWith("META-INF/") &&
                            (upper.endsWith(".RSA") || upper.endsWith(".DSA") || upper.endsWith(".EC") ||
                                upper.endsWith(".SF") || upper == "META-INF/MANIFEST.MF")
                        ) {
                            continue
                        }

                        val patchData = patches[name]
                        val newEntry = ZipEntry(name).apply {
                            if (patchData != null) {
                                method = ZipEntry.DEFLATED
                            } else if (entry.method == ZipEntry.STORED) {
                                method = ZipEntry.STORED
                                size = entry.size
                                compressedSize = entry.compressedSize
                                crc = entry.crc
                            } else {
                                method = ZipEntry.DEFLATED
                            }
                        }
                        zos.putNextEntry(newEntry)
                        if (patchData != null) {
                            zos.write(patchData)
                            appliedKeys.add(name)
                            modifiedCount++
                        } else if (!entry.isDirectory) {
                            zip.getInputStream(entry).use { it.copyTo(zos) }
                        }
                        zos.closeEntry()
                    }
                    // Add any new patch entries that weren't already in the APK
                    for ((patchName, bytes) in patches) {
                        if (patchName !in appliedKeys && ZipApkAnalyzer.isSafeEntryName(patchName)) {
                            zos.putNextEntry(ZipEntry(patchName))
                            zos.write(bytes)
                            zos.closeEntry()
                            modifiedCount++
                        }
                    }
                }
            }

            val (privateKey, cert) = loadOrCreateSigningIdentity(keysDir)
            val signerConfig = ApkSigner.SignerConfig.Builder(
                "GAMEFORGE_LOCAL",
                com.android.apksig.KeyConfig.Jca(privateKey),
                listOf(cert)
            ).build()

            ApkSigner.Builder(listOf(signerConfig))
                .setInputApk(unsignedTemp)
                .setOutputApk(outputApk)
                .setV1SigningEnabled(true)
                .setV2SigningEnabled(true)
                .setV3SigningEnabled(true)
                .setMinSdkVersion(24)
                .build()
                .sign()

            val verify = verifyApk(outputApk)
            return RepackSignResult(
                outputFile = outputApk,
                sha256Before = hashBefore,
                sha256After = verify.sha256,
                verification = verify,
                entriesModified = modifiedCount
            )
        } finally {
            unsignedTemp.delete()
        }
    }

    // --- Minimal Pure-Kotlin ASN.1 DER X.509 v3 Certificate Generator ---

    private fun buildSelfSignedX509Der(
        cn: String,
        publicKeyEncoded: ByteArray,
        privateKey: PrivateKey
    ): ByteArray {
        val sha256WithRsaOid = derOid(byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x0B))
        val sigAlgId = derSeq(sha256WithRsaOid, derNull())
        val commonNameOid = derOid(byteArrayOf(0x55, 0x04, 0x03))
        val cnVal = derTag(0x0C, cn.toByteArray(StandardCharsets.UTF_8)) // UTF8String
        val nameSeq = derSeq(derSet(derSeq(commonNameOid, cnVal)))

        val now = System.currentTimeMillis()
        val notBefore = Date(now - 24L * 3600_000L)
        val notAfter = Date(now + 10L * 365L * 24L * 3600_000L)
        val validity = derSeq(derUtcTime(notBefore), derUtcTime(notAfter))

        val serialBytes = ByteArray(8).also { SecureRandom().nextBytes(it) }
        val serial = derInteger(BigInteger(1, serialBytes).add(BigInteger.ONE))
        val version = derTag(0xA0, derInteger(BigInteger.valueOf(2))) // v3

        val tbsCert = derSeq(
            version,
            serial,
            sigAlgId,
            nameSeq,
            validity,
            nameSeq,
            publicKeyEncoded
        )

        val sig = Signature.getInstance("SHA256withRSA").apply {
            initSign(privateKey)
            update(tbsCert)
        }.sign()

        val sigBitString = derBitString(sig)
        return derSeq(tbsCert, sigAlgId, sigBitString)
    }

    private fun derSeq(vararg items: ByteArray): ByteArray = derTag(0x30, concat(*items))
    private fun derSet(vararg items: ByteArray): ByteArray = derTag(0x31, concat(*items))
    private fun derOid(content: ByteArray): ByteArray = derTag(0x06, content)
    private fun derNull(): ByteArray = byteArrayOf(0x05, 0x00)
    private fun derInteger(value: BigInteger): ByteArray = derTag(0x02, value.toByteArray())
    private fun derBitString(bytes: ByteArray): ByteArray = derTag(0x03, byteArrayOf(0x00) + bytes)

    private fun derUtcTime(date: Date): ByteArray {
        val fmt = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return derTag(0x17, fmt.format(date).toByteArray(StandardCharsets.US_ASCII))
    }

    private fun derTag(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        val len = content.size
        when {
            len < 0x80 -> out.write(len)
            len <= 0xFF -> {
                out.write(0x81)
                out.write(len)
            }
            len <= 0xFFFF -> {
                out.write(0x82)
                out.write((len shr 8) and 0xFF)
                out.write(len and 0xFF)
            }
            else -> {
                out.write(0x83)
                out.write((len shr 16) and 0xFF)
                out.write((len shr 8) and 0xFF)
                out.write(len and 0xFF)
            }
        }
        out.write(content)
        return out.toByteArray()
    }

    private fun concat(vararg arrays: ByteArray): ByteArray {
        val total = arrays.sumOf { it.size }
        val res = ByteArray(total)
        var pos = 0
        for (a in arrays) {
            System.arraycopy(a, 0, res, pos, a.size)
            pos += a.size
        }
        return res
    }
}

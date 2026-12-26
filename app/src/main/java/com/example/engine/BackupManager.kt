package com.example.engine

import com.example.core.HashUtils
import java.io.File

data class BackupFileResult(
    val backupFile: File,
    val sizeBytes: Long,
    val sha256: String
)

class BackupManager(private val backupsDir: File) {

    init {
        backupsDir.mkdirs()
    }

    fun createBackup(originalName: String, bytes: ByteArray): BackupFileResult {
        backupsDir.mkdirs()
        val safeName = originalName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val ts = System.currentTimeMillis()
        val outFile = File(backupsDir, "${ts}_$safeName.bak")
        outFile.writeBytes(bytes)
        val sha = HashUtils.sha256(outFile)
        return BackupFileResult(outFile, outFile.length(), sha)
    }

    fun verifyBackupIntegrity(path: String, expectedSha256: String): Boolean {
        val f = File(path)
        if (!f.exists() || !f.canRead()) return false
        return HashUtils.sha256(f).equals(expectedSha256, ignoreCase = true)
    }

    fun readBackupBytes(path: String): ByteArray? {
        val f = File(path)
        if (!f.exists() || !f.canRead()) return null
        return f.readBytes()
    }

    fun deleteBackupFile(path: String): Boolean {
        val f = File(path)
        return !f.exists() || f.delete()
    }
}

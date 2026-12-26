package com.example.engine

import android.content.Context
import android.content.pm.PackageManager
import rikka.shizuku.Shizuku

data class ShizukuCapability(
    val name: String,
    val available: Boolean,
    val reason: String
)

data class ShizukuStatusSnapshot(
    val isPackageInstalled: Boolean,
    val isBinderRunning: Boolean,
    val hasPermission: Boolean,
    val shizukuVersion: Int?,
    val shizukuUid: Int?,
    val modeLabel: String,
    val statusText: String,
    val capabilities: List<ShizukuCapability>,
    val logs: List<String>
)

class ShizukuManager(private val context: Context) {

    private val logs = mutableListOf<String>()
    private var binderReceivedListener: Shizuku.OnBinderReceivedListener? = null
    private var binderDeadListener: Shizuku.OnBinderDeadListener? = null
    private var permissionListener: Shizuku.OnRequestPermissionResultListener? = null

    fun registerListeners(onChanged: () -> Unit) {
        if (binderReceivedListener != null) return
        val received = Shizuku.OnBinderReceivedListener {
            addLog("Binder Shizuku recebido (serviço ativo).")
            onChanged()
        }
        val dead = Shizuku.OnBinderDeadListener {
            addLog("Binder Shizuku desconectado.")
            onChanged()
        }
        val perm = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            val granted = grantResult == PackageManager.PERMISSION_GRANTED
            addLog("Resposta permissão Shizuku (req=$requestCode): ${if (granted) "Concedida" else "Negada"}.")
            onChanged()
        }
        binderReceivedListener = received
        binderDeadListener = dead
        permissionListener = perm
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(received)
            Shizuku.addBinderDeadListener(dead)
            Shizuku.addRequestPermissionResultListener(perm)
        }.onFailure {
            addLog("Erro ao registrar listeners Shizuku: ${it.message}")
        }
    }

    fun unregisterListeners() {
        runCatching {
            binderReceivedListener?.let { Shizuku.removeBinderReceivedListener(it) }
            binderDeadListener?.let { Shizuku.removeBinderDeadListener(it) }
            permissionListener?.let { Shizuku.removeRequestPermissionResultListener(it) }
        }
        binderReceivedListener = null
        binderDeadListener = null
        permissionListener = null
    }

    fun inspectStatus(): ShizukuStatusSnapshot {
        val installed = isShizukuInstalled()
        val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val hasPerm = if (binderAlive) {
            runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
        } else false
        val version = if (binderAlive) runCatching { Shizuku.getVersion() }.getOrNull() else null
        val uid = if (binderAlive) runCatching { Shizuku.getUid() }.getOrNull() else null

        val modeLabel = when {
            !binderAlive -> "Offline"
            uid == 0 -> "Root (UID 0)"
            uid == 2000 -> "ADB Shell (UID 2000 — não é root)"
            else -> "UID $uid"
        }

        val statusText = when {
            !installed -> "Shizuku não instalado neste dispositivo."
            !binderAlive -> "Shizuku instalado, mas o serviço não está iniciado (ative via Depuração sem fio)."
            !hasPerm -> "Shizuku ativo, aguardando autorização do usuário."
            else -> "Shizuku conectado e autorizado ($modeLabel)."
        }

        val capabilities = listOf(
            ShizukuCapability(
                name = "Consulta de pacotes e metadados",
                available = true,
                reason = "Disponível via PackageManager (launcher query)."
            ),
            ShizukuCapability(
                name = "Binder Shizuku API",
                available = binderAlive && hasPerm,
                reason = if (binderAlive && hasPerm) "Conectado (v${version ?: "?"})." else "Requer serviço ativo e permissão concedida."
            ),
            ShizukuCapability(
                name = "Leitura de diretórios privados de jogos",
                available = uid == 0 && hasPerm,
                reason = if (uid == 0 && hasPerm) "Acesso root reportado pelo binder." else "Shizuku via ADB/sem fio NÃO é root; /data/data/<jogo> permanece inacessível."
            ),
            ShizukuCapability(
                name = "Inspeção de APKs e configs via SAF",
                available = true,
                reason = "Sempre disponível por importação manual segura."
            ),
            ShizukuCapability(
                name = "Bypass de DRM / anticheat",
                available = false,
                reason = "Bloqueado por política de segurança e integridade."
            )
        )

        return ShizukuStatusSnapshot(
            isPackageInstalled = installed,
            isBinderRunning = binderAlive,
            hasPermission = hasPerm,
            shizukuVersion = version,
            shizukuUid = uid,
            modeLabel = modeLabel,
            statusText = statusText,
            capabilities = capabilities,
            logs = logs.toList().reversed()
        )
    }

    fun requestPermission(requestCode: Int = 2027) {
        try {
            if (!Shizuku.pingBinder()) {
                addLog("Solicitação ignorada: Shizuku não está em execução.")
                return
            }
            if (Shizuku.isPreV11()) {
                addLog("Versão antiga do Shizuku (< v11) não suportada.")
                return
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                addLog("Permissão Shizuku já concedida.")
                return
            }
            if (Shizuku.shouldShowRequestPermissionRationale()) {
                addLog("Permissão negada anteriormente; autorize dentro do app Shizuku.")
            }
            Shizuku.requestPermission(requestCode)
            addLog("Diálogo de permissão Shizuku solicitado.")
        } catch (e: Exception) {
            addLog("Falha ao solicitar permissão Shizuku: ${e.message}")
        }
    }

    fun addLog(message: String) {
        val ts = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date())
        logs.add("[$ts] $message")
        if (logs.size > 40) logs.removeAt(0)
    }

    private fun isShizukuInstalled(): Boolean = runCatching {
        context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
        true
    }.getOrDefault(false)
}

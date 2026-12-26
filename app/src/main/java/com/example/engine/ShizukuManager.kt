package com.example.engine

import android.content.Context
import android.content.pm.PackageManager
import rikka.shizuku.Shizuku
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ShizukuState(val labelPt: String) {
    NOT_INSTALLED("Não instalado"),
    STOPPED("Serviço offline"),
    UNSUPPORTED_VERSION("Versão não suportada"),
    PERMISSION_REQUIRED("Aguardando permissão"),
    PERMISSION_DENIED("Permissão negada"),
    CONNECTED_SHELL("Conectado (ADB Shell)"),
    CONNECTED_ROOT("Conectado (Root)"),
    CONNECTED_OTHER("Conectado (Outro UID)"),
    DISCONNECTED("Conexão perdida")
}

data class ShizukuCapability(
    val name: String,
    val available: Boolean,
    val reason: String
)

data class ShizukuStatusSnapshot(
    val state: ShizukuState,
    val isPackageInstalled: Boolean,
    val isBinderRunning: Boolean,
    val hasPermission: Boolean,
    val shizukuVersion: Int?,
    val shizukuUid: Int?,
    val modeLabel: String,
    val statusText: String,
    val recoveryHint: String,
    val lastError: String?,
    val capabilities: List<ShizukuCapability>,
    val logs: List<String>,
    val checkedAtMs: Long = System.currentTimeMillis()
)

interface ShizukuEnvironmentProbe {
    fun isPackageInstalled(): Boolean
    fun isBinderAlive(): Boolean
    fun isPreV11(): Boolean
    fun getVersion(): Int?
    fun getUid(): Int?
    fun hasPermission(): Boolean
    fun shouldShowRationale(): Boolean
    fun requestPermission(requestCode: Int)
}

private class RealShizukuProbe(private val context: Context) : ShizukuEnvironmentProbe {
    override fun isPackageInstalled(): Boolean = runCatching {
        context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
        true
    }.getOrDefault(false)

    override fun isBinderAlive(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
    override fun isPreV11(): Boolean = runCatching { Shizuku.isPreV11() }.getOrDefault(false)
    override fun getVersion(): Int? = runCatching { Shizuku.getVersion() }.getOrNull()
    override fun getUid(): Int? = runCatching { Shizuku.getUid() }.getOrNull()
    override fun hasPermission(): Boolean = runCatching {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    override fun shouldShowRationale(): Boolean = runCatching {
        Shizuku.shouldShowRequestPermissionRationale()
    }.getOrDefault(false)

    override fun requestPermission(requestCode: Int) {
        Shizuku.requestPermission(requestCode)
    }
}

class ShizukuManager(
    context: Context,
    private val probe: ShizukuEnvironmentProbe = RealShizukuProbe(context)
) {

    private val logs = mutableListOf<String>()
    private var binderReceivedListener: Shizuku.OnBinderReceivedListener? = null
    private var binderDeadListener: Shizuku.OnBinderDeadListener? = null
    private var permissionListener: Shizuku.OnRequestPermissionResultListener? = null

    private var everConnected = false
    private var lastPermissionDenied = false
    private var lastError: String? = null

    fun registerListeners(onChanged: () -> Unit) {
        if (binderReceivedListener != null) return
        val received = Shizuku.OnBinderReceivedListener {
            everConnected = true
            lastError = null
            addLog("Binder Shizuku recebido (serviço ativo).")
            onChanged()
        }
        val dead = Shizuku.OnBinderDeadListener {
            lastError = "A conexão com o serviço Shizuku foi encerrada pelo sistema ou usuário."
            addLog("Binder Shizuku desconectado — reinicie o serviço no app Shizuku.")
            onChanged()
        }
        val perm = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            val granted = grantResult == PackageManager.PERMISSION_GRANTED
            lastPermissionDenied = !granted
            if (!granted) {
                lastError = "Permissão Shizuku negada pelo usuário."
            } else {
                lastError = null
            }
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
            lastError = "Erro ao registrar listeners Shizuku: ${it.message}"
            addLog(lastError!!)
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
        val installed = probe.isPackageInstalled()
        val binderAlive = probe.isBinderAlive()
        val preV11 = if (binderAlive) probe.isPreV11() else false
        val version = if (binderAlive && !preV11) probe.getVersion() else null
        val uid = if (binderAlive && !preV11) probe.getUid() else null
        val hasPerm = if (binderAlive && !preV11) probe.hasPermission() else false

        if (binderAlive && !preV11) {
            everConnected = true
            if (hasPerm) {
                lastPermissionDenied = false
                lastError = null
            }
        }

        val state = when {
            !installed -> ShizukuState.NOT_INSTALLED
            !binderAlive && everConnected -> ShizukuState.DISCONNECTED
            !binderAlive -> ShizukuState.STOPPED
            preV11 -> ShizukuState.UNSUPPORTED_VERSION
            !hasPerm && (lastPermissionDenied || probe.shouldShowRationale()) -> ShizukuState.PERMISSION_DENIED
            !hasPerm -> ShizukuState.PERMISSION_REQUIRED
            uid == 0 -> ShizukuState.CONNECTED_ROOT
            uid == 2000 -> ShizukuState.CONNECTED_SHELL
            else -> ShizukuState.CONNECTED_OTHER
        }

        val modeLabel = when (state) {
            ShizukuState.CONNECTED_ROOT -> "Root (UID 0)"
            ShizukuState.CONNECTED_SHELL -> "ADB Shell (UID 2000 — não é root)"
            ShizukuState.CONNECTED_OTHER -> "UID ${uid ?: "?"}"
            ShizukuState.DISCONNECTED -> "Desconectado"
            ShizukuState.PERMISSION_DENIED -> "Negado"
            ShizukuState.PERMISSION_REQUIRED -> "Sem permissão"
            ShizukuState.UNSUPPORTED_VERSION -> "API < v11"
            else -> "Offline"
        }

        val statusText = when (state) {
            ShizukuState.NOT_INSTALLED -> "Shizuku não está instalado neste dispositivo."
            ShizukuState.STOPPED -> "Shizuku instalado, mas o serviço não está iniciado (ex.: ative via Depuração sem fio)."
            ShizukuState.DISCONNECTED -> "A conexão com o Binder do Shizuku foi perdida durante a sessão."
            ShizukuState.UNSUPPORTED_VERSION -> "Versão antiga do Shizuku (< v11) detectada; atualize o aplicativo Shizuku."
            ShizukuState.PERMISSION_REQUIRED -> "Serviço Shizuku ativo (v${version ?: "?"}), aguardando autorização do usuário."
            ShizukuState.PERMISSION_DENIED -> "Permissão negada ao GameForge. Conceda acesso manualmente dentro do app Shizuku."
            ShizukuState.CONNECTED_SHELL -> "Conectado via ADB Shell (UID 2000). Recursos root permanecem indisponíveis."
            ShizukuState.CONNECTED_ROOT -> "Conectado com privilégio root reportado pelo Binder (UID 0)."
            ShizukuState.CONNECTED_OTHER -> "Conectado ao Binder Shizuku com UID $uid."
        }

        val recoveryHint = when (state) {
            ShizukuState.NOT_INSTALLED -> "Instale o Shizuku oficial pela Google Play ou GitHub oficial se precisar de APIs shell."
            ShizukuState.STOPPED, ShizukuState.DISCONNECTED -> "Em Opções do desenvolvedor, ative 'Depuração sem fio' e inicie o serviço dentro do app Shizuku."
            ShizukuState.UNSUPPORTED_VERSION -> "Atualize o app Shizuku para v11+ (recomendado v13.5+)."
            ShizukuState.PERMISSION_REQUIRED -> "Toque em 'Solicitar permissão' e aprove o diálogo exibido pelo Shizuku."
            ShizukuState.PERMISSION_DENIED -> "Abra o app Shizuku → Aplicativos autorizados → habilite este aplicativo."
            ShizukuState.CONNECTED_SHELL -> "Operações limitadas ao escopo ADB Shell (UID 2000). Não há acesso a /data/user/0 de outros apps."
            ShizukuState.CONNECTED_ROOT -> "Verifique políticas locais antes de qualquer leitura privilegiada."
            ShizukuState.CONNECTED_OTHER -> "Verifique as permissões atribuídas ao UID $uid."
        }

        val isReady = state == ShizukuState.CONNECTED_SHELL ||
            state == ShizukuState.CONNECTED_ROOT ||
            state == ShizukuState.CONNECTED_OTHER

        val capabilities = listOf(
            ShizukuCapability(
                name = "Consulta de pacotes visíveis",
                available = true,
                reason = "Disponível via PackageManager (<queries> LAUNCHER + LEANBACK_LAUNCHER)."
            ),
            ShizukuCapability(
                name = "Binder Shizuku API",
                available = isReady,
                reason = if (isReady) "Conectado (v${version ?: "?"}, $modeLabel)." else statusText
            ),
            ShizukuCapability(
                name = "Escopo ADB Shell (UID 2000)",
                available = state == ShizukuState.CONNECTED_SHELL || state == ShizukuState.CONNECTED_ROOT,
                reason = if (state == ShizukuState.CONNECTED_SHELL) "Ativo sem root. Permite APIs de sistema autorizadas ao shell, mas não contorna SELinux."
                else if (state == ShizukuState.CONNECTED_ROOT) "Superado por UID 0 (root)."
                else "Requer Shizuku iniciado via depuração sem fio ou ADB."
            ),
            ShizukuCapability(
                name = "Acesso a dados privados (/data/user/0/<jogo>)",
                available = state == ShizukuState.CONNECTED_ROOT,
                reason = if (state == ShizukuState.CONNECTED_ROOT) "Acesso root reportado pelo Binder (UID 0)."
                else "Indisponível sem root: Shizuku via depuração sem fio (UID 2000) NÃO é root."
            ),
            ShizukuCapability(
                name = "Telemetria externa (/proc/<pid> e GPU)",
                available = state == ShizukuState.CONNECTED_ROOT,
                reason = if (state == ShizukuState.CONNECTED_ROOT) "Pode depender das políticas SELinux do fabricante."
                else "Restrito pelo Android/SELinux sem root; o FPS Lab não inventa medições externas."
            ),
            ShizukuCapability(
                name = "Inspeção e backup via SAF",
                available = true,
                reason = "Sempre disponível por seleção explícita do usuário."
            ),
            ShizukuCapability(
                name = "Bypass de DRM / anticheat",
                available = false,
                reason = "Proibido por integridade e segurança."
            )
        )

        return ShizukuStatusSnapshot(
            state = state,
            isPackageInstalled = installed,
            isBinderRunning = binderAlive,
            hasPermission = hasPerm,
            shizukuVersion = version,
            shizukuUid = uid,
            modeLabel = modeLabel,
            statusText = statusText,
            recoveryHint = recoveryHint,
            lastError = lastError,
            capabilities = capabilities,
            logs = logs.toList().reversed()
        )
    }

    fun requestPermission(requestCode: Int = 2027) {
        try {
            if (!probe.isBinderAlive()) {
                lastError = "Solicitação ignorada: o serviço Shizuku não está em execução."
                addLog(lastError!!)
                return
            }
            if (probe.isPreV11()) {
                lastError = "Versão antiga do Shizuku (< v11) não suportada."
                addLog(lastError!!)
                return
            }
            if (probe.hasPermission()) {
                lastPermissionDenied = false
                lastError = null
                addLog("Permissão Shizuku já concedida.")
                return
            }
            if (probe.shouldShowRationale()) {
                lastPermissionDenied = true
                lastError = "Permissão negada anteriormente; autorize dentro do app Shizuku."
                addLog(lastError!!)
                return
            }
            probe.requestPermission(requestCode)
            addLog("Diálogo de permissão Shizuku solicitado.")
        } catch (e: Exception) {
            lastError = "Falha ao solicitar permissão Shizuku: ${e.message ?: e.javaClass.simpleName}"
            addLog(lastError!!)
        }
    }

    fun addLog(message: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        logs.add("[$ts] $message")
        if (logs.size > 40) logs.removeAt(0)
    }
}

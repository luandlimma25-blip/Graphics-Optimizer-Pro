package com.example.engine

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.view.Choreographer
import android.view.Display
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

data class HardwareTelemetrySnapshot(
    val manufacturer: String,
    val model: String,
    val socLabel: String,
    val hardwareBoard: String,
    val gpuLabel: String,
    val isReferenceProfileMatch: Boolean,
    val apiLevel: Int,
    val androidRelease: String,
    val cpuCores: Int,
    val supportedAbis: List<String>,
    val totalRamMb: Long,
    val availRamMb: Long,
    val isLowMemory: Boolean,
    val resolutionPx: String,
    val activeRefreshHz: Float,
    val supportedRefreshHz: List<Int>,
    val batteryPercent: Int?,
    val batteryTempC: Float?,
    val batteryVoltageMv: Int?,
    val isCharging: Boolean?,
    val thermalStatusLabel: String,
    val referenceProfileNote: String,
    val cpuUsageEstimateNote: String,
    val limitations: List<String>,
    val timestampMs: Long = System.currentTimeMillis()
)

data class UiFrameStats(
    val isRunning: Boolean = false,
    val uiFps: Float? = null,
    val avgFrameTimeMs: Float? = null,
    val maxFrameTimeMs: Float? = null,
    val droppedFrames: Int = 0,
    val sampleCount: Int = 0,
    val scopeNote: String = "Mede EXCLUSIVAMENTE a taxa de quadros da interface do próprio app (Choreographer). NÃO mede FPS de jogos externos."
)

/**
 * Real Choreographer callback monitor for measuring ONLY this app's UI frame rate.
 * Clearly scoped so users never mistake UI FPS for external game FPS.
 */
class UiChoreographerMonitor(
    private val onStatsUpdate: (UiFrameStats) -> Unit
) : Choreographer.FrameCallback {

    private var running = false
    private var lastFrameNanos = 0L
    private var windowStartNanos = 0L
    private var windowFrames = 0
    private var totalDropped = 0
    private var frameTimeSumMs = 0.0
    private var maxFrameMs = 0f
    private var sampleCount = 0

    fun start() {
        if (running) return
        running = true
        lastFrameNanos = 0L
        windowStartNanos = 0L
        windowFrames = 0
        totalDropped = 0
        frameTimeSumMs = 0.0
        maxFrameMs = 0f
        sampleCount = 0
        onStatsUpdate(UiFrameStats(isRunning = true))
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun stop() {
        running = false
        runCatching { Choreographer.getInstance().removeFrameCallback(this) }
        onStatsUpdate(
            UiFrameStats(
                isRunning = false,
                uiFps = null,
                avgFrameTimeMs = if (sampleCount > 0) (frameTimeSumMs / sampleCount).toFloat() else null,
                maxFrameTimeMs = if (sampleCount > 0) maxFrameMs else null,
                droppedFrames = totalDropped,
                sampleCount = sampleCount
            )
        )
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        if (windowStartNanos == 0L) {
            windowStartNanos = frameTimeNanos
            lastFrameNanos = frameTimeNanos
        } else {
            val dtMs = (frameTimeNanos - lastFrameNanos) / 1_000_000f
            lastFrameNanos = frameTimeNanos
            if (dtMs in 0.5f..500f) {
                frameTimeSumMs += dtMs
                sampleCount++
                if (dtMs > maxFrameMs) maxFrameMs = dtMs
                if (dtMs > 33.4f) totalDropped++
            }
            windowFrames++
            val elapsedNs = frameTimeNanos - windowStartNanos
            if (elapsedNs >= 500_000_000L) {
                val fps = (windowFrames * 1_000_000_000.0 / elapsedNs).toFloat()
                onStatsUpdate(
                    UiFrameStats(
                        isRunning = true,
                        uiFps = fps,
                        avgFrameTimeMs = if (sampleCount > 0) (frameTimeSumMs / sampleCount).toFloat() else null,
                        maxFrameTimeMs = if (sampleCount > 0) maxFrameMs else null,
                        droppedFrames = totalDropped,
                        sampleCount = sampleCount
                    )
                )
                windowStartNanos = frameTimeNanos
                windowFrames = 0
            }
        }
        Choreographer.getInstance().postFrameCallback(this)
    }
}

object PerformanceTelemetry {

    fun mapThermalStatus(status: Int): String = when (status) {
        PowerManager.THERMAL_STATUS_NONE -> "Normal (sem throttling)"
        PowerManager.THERMAL_STATUS_LIGHT -> "Leve"
        PowerManager.THERMAL_STATUS_MODERATE -> "Moderado"
        PowerManager.THERMAL_STATUS_SEVERE -> "Severo"
        PowerManager.THERMAL_STATUS_CRITICAL -> "Crítico"
        PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergência"
        PowerManager.THERMAL_STATUS_SHUTDOWN -> "Desligamento iminente"
        else -> "Indisponível"
    }

    fun captureSnapshot(context: Context): HardwareTelemetrySnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val dm = context.getSystemService(DisplayManager::class.java)
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
        val mode = display?.mode
        val resolution = if (mode != null) "${mode.physicalWidth} × ${mode.physicalHeight}" else "Indisponível"
        val activeHz = mode?.refreshRate ?: 0f
        val supportedHz = display?.supportedModes
            ?.map { it.refreshRate.roundToInt() }
            ?.distinct()
            ?.sorted()
            ?: emptyList()

        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) (level * 100f / scale).roundToInt() else null
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
        val tempC = if (tempTenths > 0) tempTenths / 10f else null
        val voltageMv = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)?.takeIf { it > 0 }
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = if (status > 0) {
            status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        } else null

        val socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL.takeIf { it.isNotBlank() && it != Build.UNKNOWN }
        } else null
        val cpuHardwareFromProc = readCpuInfoHardware()
        val socLabel = socModel ?: cpuHardwareFromProc ?: Build.HARDWARE

        val thermalLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            mapThermalStatus(pm.currentThermalStatus)
        } else {
            "Indisponível (requer Android 10+)"
        }

        val fullId = "${Build.MANUFACTURER} ${Build.MODEL} $socLabel".lowercase(Locale.US)
        val isRefDevice = "edge 60 fusion" in fullId || "mt6878" in fullId
        val refNote = if (isRefDevice) {
            "Identificador compatível com o perfil de referência Motorola Edge 60 Fusion. Especificações da GPU e SoC só são confirmadas via leitura direta do driver/Vulkan."
        } else {
            "Dispositivo detectado pelo sistema (${Build.MANUFACTURER} ${Build.MODEL}). Diferente do perfil de referência Motorola Edge 60 Fusion."
        }

        // Strict honesty: never declare GPU confirmed solely from a device model string.
        val gpuLabel = if (isRefDevice) {
            "Não confirmada pelo SO (referência Edge 60 Fusion: Mali-G615)"
        } else {
            "Indisponível sem contexto GL/Vulkan"
        }

        return HardwareTelemetrySnapshot(
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            socLabel = socLabel,
            hardwareBoard = Build.BOARD,
            gpuLabel = gpuLabel,
            isReferenceProfileMatch = isRefDevice,
            apiLevel = Build.VERSION.SDK_INT,
            androidRelease = Build.VERSION.RELEASE,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            supportedAbis = Build.SUPPORTED_ABIS.toList(),
            totalRamMb = memInfo.totalMem / (1024L * 1024L),
            availRamMb = memInfo.availMem / (1024L * 1024L),
            isLowMemory = memInfo.lowMemory,
            resolutionPx = resolution,
            activeRefreshHz = activeHz,
            supportedRefreshHz = supportedHz,
            batteryPercent = pct,
            batteryTempC = tempC,
            batteryVoltageMv = voltageMv,
            isCharging = isCharging,
            thermalStatusLabel = thermalLabel,
            referenceProfileNote = refNote,
            cpuUsageEstimateNote = "Uso global de CPU/GPU por processo é restrito pelo SELinux no Android 8+ sem root.",
            limitations = listOf(
                "Sem root, o Android bloqueia /proc/stat global e temperatura interna do SoC/GPU.",
                "A temperatura exibida é da bateria (BatteryManager), não da CPU/GPU.",
                "Shizuku via depuração sem fio (UID 2000) não substitui root para telemetria privilegiada de jogos.",
                "O monitor Choreographer do FPS Lab mede apenas a taxa de quadros desta própria interface."
            )
        )
    }

    private fun readCpuInfoHardware(): String? = runCatching {
        val file = File("/proc/cpuinfo")
        if (!file.canRead()) return null
        file.useLines { lines ->
            lines.firstOrNull { it.startsWith("Hardware", true) || it.startsWith("model name", true) }
                ?.substringAfter(':')
                ?.trim()
                ?.takeIf { it.isNotBlank() }
        }
    }.getOrNull()
}

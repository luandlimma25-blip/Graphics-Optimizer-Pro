package com.example.engine

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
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

object PerformanceTelemetry {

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
            when (pm.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "Normal (sem throttling)"
                PowerManager.THERMAL_STATUS_LIGHT -> "Leve"
                PowerManager.THERMAL_STATUS_MODERATE -> "Moderado"
                PowerManager.THERMAL_STATUS_SEVERE -> "Severo"
                PowerManager.THERMAL_STATUS_CRITICAL -> "Crítico"
                PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergência"
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "Desligamento iminente"
                else -> "Indisponível"
            }
        } else {
            "Indisponível (requer Android 10+)"
        }

        val fullId = "${Build.MANUFACTURER} ${Build.MODEL} $socLabel".lowercase(Locale.US)
        val isRefDevice = "edge 60 fusion" in fullId || "7300" in fullId || "mt6878" in fullId
        val refNote = if (isRefDevice) {
            "Hardware compatível com o perfil de referência Motorola Edge 60 Fusion (Dimensity 7300 / Mali-G615)."
        } else {
            "Dispositivo detectado automaticamente (${Build.MANUFACTURER} ${Build.MODEL}). Diferente do perfil de referência Edge 60 Fusion."
        }

        return HardwareTelemetrySnapshot(
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            socLabel = socLabel,
            hardwareBoard = Build.BOARD,
            gpuLabel = if (isRefDevice) "Mali-G615 (perfil de referência — confirme via Vulkan/GLES)" else "Indisponível sem contexto GL/Vulkan",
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
            cpuUsageEstimateNote = "Uso de CPU global por processo é restrito pelo SELinux no Android 8+ sem root.",
            limitations = listOf(
                "Sem root, o Android bloqueia /proc/stat global e temperatura interna do SoC/GPU.",
                "A temperatura exibida é a da bateria (BatteryManager), não da GPU.",
                "O FPS em tempo real do Performance Lab mede a taxa de quadros desta própria interface (Choreographer), não de jogos em segundo plano."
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

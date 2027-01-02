package org.lineageos.pcdiagnostics

import android.os.StatFs
import android.os.SystemClock
import java.io.File
import org.lineageos.pcdiagnostics.core.BatteryInfo
import org.lineageos.pcdiagnostics.core.CpuIdleSample
import org.lineageos.pcdiagnostics.core.CpuModel
import org.lineageos.pcdiagnostics.core.CpuSpeed
import org.lineageos.pcdiagnostics.core.CpuTimes
import org.lineageos.pcdiagnostics.core.GpuDriver
import org.lineageos.pcdiagnostics.core.GpuFiles
import org.lineageos.pcdiagnostics.core.GpuSample
import org.lineageos.pcdiagnostics.core.MemorySummary
import org.lineageos.pcdiagnostics.core.SensorReading
import org.lineageos.pcdiagnostics.core.StorageSpace
import org.lineageos.pcdiagnostics.core.Temperature

/** Reads the machine from /proc and /sys; the parsing is in core. */
class SystemSource(private val dataDir: File) {
    private val cpuDir = Regex("cpu\\d+")
    private val gpuCard = Regex("card\\d+")
    private val rc6Counters = listOf("rc6_residency_ms", "rc6p_residency_ms", "rc6pp_residency_ms")

    fun readCpuTimes(): CpuTimes? = readText("/proc/stat")?.let(CpuTimes::parse)

    fun readCpuModel() = CpuModel.parse(readText("/proc/cpuinfo").orEmpty())

    fun readCpuSpeedKhz(): Long? = CpuSpeed.averageKhz(
        listDir("/sys/devices/system/cpu").filter { cpuDir.matches(it.name) }.mapNotNull { readText("${it.path}/cpufreq/scaling_cur_freq") },
    )

    fun readCpuMilliCelsius(): Int? = Temperature.pickCpuMilliCelsius(
        listDir("/sys/class/thermal").filter { it.name.startsWith("thermal_zone") }.mapNotNull { readSensor(it, "type", "temp") } +
            listDir("/sys/class/hwmon").mapNotNull { readSensor(it, "name", "temp1_input") },
    )

    fun readMemory() = MemorySummary.parse(readText("/proc/meminfo").orEmpty())

    fun readStorage(): StorageSpace = StatFs(dataDir.path).let { StorageSpace(it.totalBytes, it.availableBytes) }

    /** The first power supply that is a battery; PCs on mains power have none. */
    fun readBattery(): BatteryInfo? =
        listDir("/sys/class/power_supply").firstNotNullOfOrNull { supply -> readText("${supply.path}/uevent")?.let(BatteryInfo::parse) }

    /** Every GPU with a driver the overview knows (i915, xe, amdgpu), read through that driver's files. */
    fun readGpus(): List<GpuSample> = listDir("/sys/class/drm").filter { gpuCard.matches(it.name) }.mapNotNull { card ->
        val device = "${card.path}/device"
        val driver = GpuDriver.fromName(File("$device/driver").canonicalFile.name) ?: return@mapNotNull null
        val base = GpuSample(
            card = card.name,
            driver = driver,
            pciId = listOf("vendor", "device").joinToString(":") { readText("$device/$it")?.trim()?.removePrefix("0x").orEmpty() },
            isSuspended = readText("$device/power/runtime_status")?.trim() == "suspended",
            timeMs = SystemClock.elapsedRealtime(),
        )
        if (base.isSuspended) base else gpuReaders.getValue(driver)(device, card.path, base)
    }

    private val gpuReaders: Map<GpuDriver, (device: String, card: String, base: GpuSample) -> GpuSample> = mapOf(
        GpuDriver.I915 to { _, card, base ->
            base.copy(
                freqMhz = readInt("$card/gt_act_freq_mhz") ?: readInt("$card/gt_cur_freq_mhz"),
                maxFreqMhz = readInt("$card/gt_max_freq_mhz"),
                idleResidencyMs = readRc6Ms("$card/gt/gt0") ?: readRc6Ms("$card/power"),
            )
        },
        GpuDriver.XE to { device, _, base ->
            val gt = "$device/tile0/gt0"
            base.copy(
                freqMhz = readInt("$gt/freq0/act_freq"),
                maxFreqMhz = readInt("$gt/freq0/max_freq"),
                idleResidencyMs = readLong("$gt/gtidle/idle_residency_ms"),
            )
        },
        GpuDriver.AMDGPU to { device, _, base ->
            val levels = readText("$device/pp_dpm_sclk").orEmpty()
            val hwmon = listDir("$device/hwmon").firstOrNull()?.path
            base.copy(
                busyPercent = readInt("$device/gpu_busy_percent"),
                freqMhz = GpuFiles.parseCurrentClock(levels),
                maxFreqMhz = GpuFiles.parseMaxClock(levels),
                milliCelsius = hwmon?.let { readInt("$it/temp1_input") },
                microwatts = hwmon?.let { readLong("$it/power1_average") ?: readLong("$it/power1_input") },
            )
        },
    )

    /** Time in each idle state (C-state), summed over the CPUs by the state's name. */
    fun readCpuIdle(): CpuIdleSample {
        val cpus = listDir("/sys/devices/system/cpu").filter { cpuDir.matches(it.name) && File(it, "cpuidle").isDirectory }
        val micros = mutableMapOf<String, Long>()
        cpus.forEach { cpu ->
            listDir("${cpu.path}/cpuidle").filter { it.name.startsWith("state") }.forEach { state ->
                val name = readText("${state.path}/name")?.trim() ?: return@forEach
                val time = readLong("${state.path}/time") ?: return@forEach
                micros[name] = (micros[name] ?: 0) + time
            }
        }
        return CpuIdleSample(micros, cpus.size, SystemClock.elapsedRealtime())
    }

    /**
     * i915's idle time in [folder]: RC6 plus the deeper RC6p and RC6pp, whichever exist. Ivy Bridge moves a sleeping GPU
     * into RC6p, so its rc6 counter alone stays flat while the GPU sleeps (#800). gt/gt0 and the legacy power folder
     * repeat the same counters, so only one folder is summed.
     */
    private fun readRc6Ms(folder: String): Long? =
        rc6Counters.mapNotNull { readLong("$folder/$it") }.takeIf { it.isNotEmpty() }?.sum()

    private fun readInt(path: String): Int? = readText(path)?.trim()?.toIntOrNull()

    private fun readLong(path: String): Long? = readText(path)?.trim()?.toLongOrNull()

    private fun readSensor(dir: File, nameFile: String, tempFile: String): SensorReading? {
        val name = readText("${dir.path}/$nameFile")?.trim() ?: return null
        val milliCelsius = readText("${dir.path}/$tempFile")?.trim()?.toIntOrNull() ?: return null
        return SensorReading(name, milliCelsius)
    }

    private fun listDir(path: String): List<File> = File(path).listFiles().orEmpty().sortedBy { it.name }

    private fun readText(path: String): String? = runCatching { File(path).readText() }.getOrNull()
}

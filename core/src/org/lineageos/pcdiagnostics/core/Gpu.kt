package org.lineageos.pcdiagnostics.core

/** Graphics drivers whose readings the overview knows: Intel's two and AMD's. */
enum class GpuDriver(val vendor: GpuVendor) {
    I915(GpuVendor.INTEL),
    XE(GpuVendor.INTEL),
    AMDGPU(GpuVendor.AMD),
    ;

    companion object {
        private val BY_NAME = mapOf("i915" to I915, "xe" to XE, "amdgpu" to AMDGPU)

        fun fromName(name: String): GpuDriver? = BY_NAME[name]
    }
}

enum class GpuVendor { INTEL, AMD }

/**
 * One GPU's values as read at [timeMs]: what its driver reports, null where it reports nothing. A
 * suspended GPU is not read further (reading amdgpu's files would wake it up).
 */
data class GpuSample(
    val card: String,
    val driver: GpuDriver,
    val pciId: String,
    val isSuspended: Boolean,
    val busyPercent: Int? = null,
    val freqMhz: Int? = null,
    val maxFreqMhz: Int? = null,
    /** Milliseconds spent in the power saving state so far (i915's RC6, xe's gtidle). */
    val idleResidencyMs: Long? = null,
    val milliCelsius: Int? = null,
    val microwatts: Long? = null,
    val timeMs: Long = 0,
)

data class GpuReading(
    val card: String,
    val vendor: GpuVendor,
    val driver: GpuDriver,
    val pciId: String,
    val isSuspended: Boolean,
    val busyPercent: Int?,
    val freqMhz: Int?,
    val maxFreqMhz: Int?,
    /** Share of the time since the previous sample spent in the power saving state. */
    val idlePercent: Int?,
    val celsius: Double?,
    val watts: Double?,
)

/** Readings between successive samples of each GPU: the power saving state's share needs two. */
class GpuMonitor {
    private val previous = mutableMapOf<String, GpuSample>()

    fun onSample(samples: List<GpuSample>): List<GpuReading> = samples.map { sample ->
        val before = previous[sample.card]
        previous[sample.card] = sample
        GpuReading(
            card = sample.card,
            vendor = sample.driver.vendor,
            driver = sample.driver,
            pciId = sample.pciId,
            isSuspended = sample.isSuspended,
            busyPercent = sample.busyPercent,
            freqMhz = sample.freqMhz,
            maxFreqMhz = sample.maxFreqMhz,
            idlePercent = idleShare(before, sample),
            celsius = sample.milliCelsius?.let { it / 1000.0 },
            watts = sample.microwatts?.let { it / 1_000_000.0 },
        )
    }

    private fun idleShare(before: GpuSample?, now: GpuSample): Int? {
        // Suspended the whole time: the GPU was off, which saves more than any idle state.
        if (now.isSuspended) return 100
        val idleBefore = before?.idleResidencyMs ?: return null
        val idleNow = now.idleResidencyMs ?: return null
        val elapsed = now.timeMs - before.timeMs
        if (elapsed <= 0) return null
        return ((idleNow - idleBefore) * 100 / elapsed).toInt().coerceIn(0, 100)
    }
}

object GpuFiles {
    /** amdgpu's pp_dpm_sclk lists the clock levels ("1: 1800Mhz *"), the current one marked with a star. */
    fun parseCurrentClock(levels: String): Int? =
        levels.lineSequence().firstOrNull { it.trim().endsWith("*") }?.let(::parseClock)

    fun parseMaxClock(levels: String): Int? = levels.lineSequence().mapNotNull(::parseClock).maxOrNull()

    private fun parseClock(line: String): Int? =
        Regex("(\\d+)\\s*[Mm][Hh]z").find(line)?.groupValues?.get(1)?.toIntOrNull()
}

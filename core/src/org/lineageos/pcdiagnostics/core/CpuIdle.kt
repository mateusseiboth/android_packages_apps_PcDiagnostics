package org.lineageos.pcdiagnostics.core

/** Microseconds every CPU spent in each idle state (C-state) so far, summed by state name, at [timeMs]. */
data class CpuIdleSample(val microsByState: Map<String, Long>, val cpus: Int, val timeMs: Long)

/** One idle state's share of the CPUs' time since the previous sample. */
data class IdleShare(val state: String, val percent: Int)

/** C-state residency between successive samples, deepest states first as the kernel numbers them. */
class CpuIdleMonitor {
    private var previous: CpuIdleSample? = null

    fun onSample(sample: CpuIdleSample): List<IdleShare> {
        val before = previous
        previous = sample
        if (before == null || sample.cpus <= 0) return emptyList()
        val elapsedMicros = (sample.timeMs - before.timeMs) * 1000 * sample.cpus
        if (elapsedMicros <= 0) return emptyList()
        return sample.microsByState.mapNotNull { (state, micros) ->
            val spent = micros - (before.microsByState[state] ?: return@mapNotNull null)
            IdleShare(state, (spent * 100 / elapsedMicros).toInt().coerceIn(0, 100))
        }.filter { it.state != POLLING }
    }

    private companion object {
        // State 0 is the CPU spinning, not sleeping.
        const val POLLING = "POLL"
    }
}

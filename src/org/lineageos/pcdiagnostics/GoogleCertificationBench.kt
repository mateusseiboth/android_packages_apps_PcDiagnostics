package org.lineageos.pcdiagnostics

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The Google certification page's state: the IDs, read each time the page opens and kept only in memory. */
class GoogleCertificationBench(application: Application, private val scope: CoroutineScope) {
    private val reader = GoogleCertificationReader(application)
    private val dataReset = GoogleDataReset(application)

    /** Whether the page is in the menu: only the Google apps edition has it. */
    val isAvailable: Boolean = reader.isGoogleEdition()

    private val _ids = MutableStateFlow<GoogleIds?>(null)
    val ids: StateFlow<GoogleIds?> = _ids.asStateFlow()

    /** True while the IDs are being read again and again (Play services starting, or the check-in after a reset). */
    private val _reading = MutableStateFlow(false)
    val reading: StateFlow<Boolean> = _reading.asStateFlow()

    private val _reset = MutableStateFlow(ResetState.IDLE)
    val reset: StateFlow<ResetState> = _reset.asStateFlow()

    private var job: Job? = null

    /**
     * Reads the IDs, and again every few seconds while one is missing: a Play services that was not running, or is
     * busy, often misses the first read. A reset in progress is left alone; it reads by itself when it ends.
     */
    fun refresh() {
        if (_reset.value == ResetState.RUNNING) return
        launchReading { readUntilComplete(PAGE_READS) }
    }

    /**
     * Clears Google's data, then reads the ID until it shows again. Play services restores the same ID from its own
     * copy (see [GoogleDataReset]), which needs it to start and, without that copy, the network.
     */
    fun resetData() {
        if (_reset.value == ResetState.RUNNING) return
        _reset.value = ResetState.RUNNING
        launchReading {
            _reset.value = ResetState.DONE.takeIf { dataReset.reset() } ?: ResetState.FAILED
            readUntilComplete(RESET_READS)
        }
    }

    /** One reading at a time: the one before is cancelled and finished before this one starts. */
    private fun launchReading(block: suspend () -> Unit) {
        val previous = job
        job = scope.launch(Dispatchers.IO) {
            previous?.cancelAndJoin()
            _reading.value = true
            try {
                block()
            } finally {
                _reading.value = false
            }
        }
    }

    private suspend fun readUntilComplete(times: Int) {
        repeat(times) { attempt ->
            if (attempt > 0) delay(WAIT_MILLIS)
            val read = reader.readIds()
            _ids.value = read.keepAnsweredFrom(_ids.value)
            if (read.isComplete()) return
        }
    }

    private companion object {
        const val WAIT_MILLIS = 3_000L
        const val PAGE_READS = 20
        const val RESET_READS = 40
    }
}

/** The data reset: not started, working, done (the ID shows again), or not cleared. */
enum class ResetState { IDLE, RUNNING, DONE, FAILED }

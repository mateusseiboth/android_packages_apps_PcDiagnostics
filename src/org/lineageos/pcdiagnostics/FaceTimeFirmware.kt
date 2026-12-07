package org.lineageos.pcdiagnostics

import android.os.SystemProperties
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow

/**
 * The FaceTime HD camera of MacBooks needs Apple's firmware, which cannot be shipped: the system downloads it from
 * Apple on request (rootdir/pc-facetimehd-firmware.sh in device/pc/pc_x86_64). init serves the state
 * (unset without this camera, then missing, downloading, installed or failed); ctl.start runs the download.
 */
object FaceTimeFirmware {
    const val STATE_MISSING = "missing"
    const val STATE_DOWNLOADING = "downloading"
    const val STATE_INSTALLED = "installed"
    const val STATE_FAILED = "failed"

    private const val STATE = "vendor.pc.facetimehd.state"
    private const val REASON = "vendor.pc.facetimehd.reason"
    private const val SERVICE = "pc-facetimehd-fw"

    /**
     * The state now and whenever it changes; empty on a PC without the camera. A failure reads "failed:" and the reason
     * the download script gave (network, clock, apple, damaged, storage or tools).
     */
    fun watchState(): Flow<String> = flow {
        while (true) {
            emit(readState())
            delay(1.seconds)
        }
    }.distinctUntilChanged()

    private fun readState(): String {
        val state = SystemProperties.get(STATE, "")
        val reason = SystemProperties.get(REASON, "")
        return if (state == STATE_FAILED && reason.isNotEmpty()) "$state:$reason" else state
    }

    /** The state without the reason. */
    fun stateOf(key: String): String = key.substringBefore(':')

    fun requestDownload() = SystemProperties.set("ctl.start", SERVICE)
}

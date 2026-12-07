package org.lineageos.pcdiagnostics

import android.os.SystemProperties
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow

/**
 * The FaceTime HD camera of MacBooks needs Apple's firmware, which cannot be shipped: the system downloads it from
 * Apple on request (rootdir/pc-facetimehd-firmware.sh in device/pc/pc_x86_64). init serves two properties: the state
 * (unset without this camera, then missing, downloading, installed or failed) and the request.
 */
object FaceTimeFirmware {
    const val STATE_MISSING = "missing"
    const val STATE_DOWNLOADING = "downloading"
    const val STATE_INSTALLED = "installed"
    const val STATE_FAILED = "failed"

    private const val STATE = "vendor.pc.facetimehd.state"
    private const val INSTALL = "vendor.pc.facetimehd.install"

    /** The state now and whenever it changes; empty on a PC without the camera. */
    fun watchState(): Flow<String> = flow {
        while (true) {
            emit(SystemProperties.get(STATE, ""))
            delay(1.seconds)
        }
    }.distinctUntilChanged()

    fun requestDownload() = SystemProperties.set(INSTALL, "1")
}

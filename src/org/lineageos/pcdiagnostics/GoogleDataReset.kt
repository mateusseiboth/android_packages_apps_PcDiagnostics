package org.lineageos.pcdiagnostics

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.IPackageDataObserver
import android.net.Uri
import android.util.Log
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Clears the data of Google's apps for the person using the PC, so Play services and the Play Store register and
 * fetch the certification again. Platform signature: CLEAR_APP_USER_DATA is granted to this app, and the data of the
 * current user (the person's, user 10 on a headless system user) is the one cleared. Nothing here logs, stores or
 * sends the ID.
 *
 * It does not give a new device ID (GSF). Play services keeps a copy of its check-in ID outside its app data, in
 * /data/misc_ce/<user>/checkin/checkin_id_token (vold makes that folder for gmscore only, and sepolicy forbids every
 * other domain to touch it), and right after the clear it restores the same ID from that copy: its log says
 * "AID GSERVICES:0,...,CHECKIN_ID_TOKEN:<id>" then "setAndroidIdGservices". The page says the ID stays the same.
 */
class GoogleDataReset(private val context: Context) {
    /** True when every package was cleared. The check-in is asked for either way. */
    suspend fun reset(): Boolean {
        val cleared = PACKAGES.map { clear(it) }.all { it }
        requestCheckin()
        return cleared
    }

    private suspend fun clear(packageName: String): Boolean = suspendCancellableCoroutine { done ->
        val observer = object : IPackageDataObserver.Stub() {
            override fun onRemoveCompleted(name: String?, succeeded: Boolean) {
                if (!succeeded) Log.w(TAG, "clear: $packageName was not cleared")
                done.resume(succeeded)
            }
        }
        val started = runCatching {
            context.getSystemService(ActivityManager::class.java).clearApplicationUserData(packageName, observer)
        }.onFailure { Log.w(TAG, "clear: $packageName: ${it.javaClass.name}: ${it.message}") }.getOrDefault(false)
        if (!started) done.resume(false)
    }

    /**
     * A cleared Play services checks in again by itself when it starts: the query starts it for this user, and the
     * broadcast is the check-in request Google's apps listen for.
     */
    private fun requestCheckin() {
        runCatching { context.contentResolver.query(GSERVICES, null, null, arrayOf(ANDROID_ID), null)?.close() }
            .onFailure { Log.w(TAG, "provider: ${it.javaClass.name}: ${it.message}") }
        CHECKIN_RECEIVERS.forEach { receiver ->
            runCatching { context.sendBroadcast(Intent(CHECKIN_ACTION).setPackage(receiver)) }
                .onFailure { Log.w(TAG, "check-in: $receiver: ${it.javaClass.name}: ${it.message}") }
        }
    }

    private companion object {
        const val TAG = "PcDiagnostics"
        const val ANDROID_ID = "android_id"
        const val CHECKIN_ACTION = "android.server.checkin.CHECKIN"
        val CHECKIN_RECEIVERS = listOf("com.google.android.gms", "com.google.android.gsf")
        val GSERVICES: Uri = Uri.parse("content://com.google.android.gsf.gservices")

        /** The data that holds the ID and the registration: Play services, the Play Store, the Services Framework. */
        val PACKAGES = listOf("com.google.android.gms", "com.android.vending", "com.google.android.gsf")
    }
}

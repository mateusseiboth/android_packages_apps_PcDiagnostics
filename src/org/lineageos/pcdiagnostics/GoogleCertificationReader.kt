package org.lineageos.pcdiagnostics

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.os.UserHandle
import android.util.Log
import java.math.BigInteger

/** One user's device ID (GSF), already in the form Google's registration page takes. */
data class GsfId(val value: String?)

/** The IDs the page shows: the current person's first, the system user's when it is another user. */
data class GoogleIds(val own: GsfId, val system: GsfId?)

/**
 * Reads the device ID (GSF) from Google's own GServices provider. Nothing here logs, stores or sends the ID:
 * it is personal data and only the page shows it.
 */
class GoogleCertificationReader(private val context: Context) {
    /**
     * True only on the Google apps edition. Google's GmsCore, the Play Store and the Services Framework must
     * all be installed, and the GmsCore must not be microG. microG installs its own `com.google.android.gms`
     * (signed by the microG builder, not by Google) and always declares permissions and metadata under
     * `org.microg.`; Google's GmsCore never does. The signature is not compared with a pinned certificate
     * because Google's APEX build can be re-signed, while the `org.microg.` namespace is stable.
     */
    fun isGoogleEdition(): Boolean {
        val packages = context.packageManager
        val gms = findPackage(packages, GMS) ?: return false
        return findPackage(packages, VENDING) != null && findPackage(packages, GSF) != null && !isMicroG(gms)
    }

    /** A user whose ID cannot be read comes back as a [GsfId] without a value. */
    fun readIds(): GoogleIds {
        val self = Process.myUserHandle()
        val own = readId(self)
        val system = UserHandle.SYSTEM.takeIf { it != self }?.let(::readId)
        return GoogleIds(own, system)
    }

    private fun readId(user: UserHandle): GsfId =
        GsfId(
            runCatching { queryAndroidId(user) }
                .onFailure { Log.w(TAG, "user ${user.identifier}: ${it.javaClass.name}: ${it.message}") }
                .getOrNull()
                ?.let(::formatForGoogle)
        )

    /**
     * The provider (Play services' GservicesProvider under the Services Framework's authority) takes the key
     * in selectionArgs and ignores projection, selection and order; the row has two unnamed columns, the
     * key and the value, so the value is read by index. Another user's provider needs a context of that
     * user, which takes INTERACT_ACROSS_USERS(_FULL) (platform certificate and privapp allowlist). The log
     * says what went wrong, never the ID.
     */
    private fun queryAndroidId(user: UserHandle): String? {
        val resolver = context.createContextAsUser(user, 0).contentResolver
        val client = resolver.acquireUnstableContentProviderClient(GSERVICES)
        if (client == null) {
            Log.w(TAG, "user ${user.identifier}: no GServices provider")
            return null
        }
        return client.use {
            val cursor = it.query(GSERVICES, null, null, arrayOf(ANDROID_ID), null)
            if (cursor == null) {
                Log.w(TAG, "user ${user.identifier}: the provider answered null")
                return null
            }
            cursor.use { rows ->
                when {
                    !rows.moveToFirst() -> null.also { Log.w(TAG, "user ${user.identifier}: no row") }
                    rows.columnCount < 2 ->
                        null.also { Log.w(TAG, "user ${user.identifier}: ${rows.columnCount} column(s)") }
                    else -> rows.getString(1).also {
                        if (it.isNullOrBlank()) Log.w(TAG, "user ${user.identifier}: empty value")
                    }
                }
            }
        }
    }

    private fun isMicroG(gms: android.content.pm.PackageInfo): Boolean {
        val declared = gms.permissions.orEmpty().any { it.name.startsWith(MICROG_PREFIX) }
        val metaData = gms.applicationInfo?.metaData?.keySet().orEmpty().any { it.startsWith(MICROG_PREFIX) }
        return declared || metaData
    }

    private fun findPackage(packages: PackageManager, name: String) =
        runCatching { packages.getPackageInfo(name, PackageManager.GET_PERMISSIONS or PackageManager.GET_META_DATA) }.getOrNull()

    private companion object {
        const val TAG = "PcDiagnostics"
        const val GMS = "com.google.android.gms"
        const val VENDING = "com.android.vending"
        const val GSF = "com.google.android.gsf"
        const val MICROG_PREFIX = "org.microg."
        const val ANDROID_ID = "android_id"
        val GSERVICES: Uri = Uri.parse("content://com.google.android.gsf.gservices")

        /**
         * The provider returns the ID as a signed decimal number. Google's page (google.com/android/uncertified)
         * asks for the Google Services Framework Android ID in hexadecimal, the way device ID apps show it,
         * 16 digits without a prefix: the unsigned hex of the same 64 bits.
         */
        fun formatForGoogle(decimal: String): String? {
            // 64 bits as decimal text, signed or past Long.MAX_VALUE: BigInteger takes both.
            val number = decimal.trim().toBigIntegerOrNull() ?: return null.also { Log.w(TAG, "value is not a number") }
            val unsigned = if (number.signum() < 0) number + BigInteger.ONE.shiftLeft(64) else number
            return unsigned.toString(16).padStart(16, '0')
        }
    }
}

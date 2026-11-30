package org.lineageos.pcdiagnostics

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.util.Log
import java.io.ByteArrayOutputStream
import org.lineageos.pcdiagnostics.core.ProcessCommandRunner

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
        val self = Process.myUserHandle().identifier
        val ids = readDumpedIds().takeIf { self in it } ?: run {
            // The provider shows in the dump once Play services loaded it for that user: load it and look
            // again, once.
            touchProvider()
            readDumpedIds()
        }
        val own = GsfId(ids[self])
        val system = if (self != USER_SYSTEM) GsfId(ids[USER_SYSTEM]) else null
        return GoogleIds(own, system)
    }

    /**
     * Play services hides android_id from other apps behind its GServices provider (the row comes back
     * with a null value), but the provider's dump, which this app may read (DUMP), shows each user's ID:
     * a "PROVIDER ... uN com.google.android.gms/..." line, then "AndroidId: <hex>". The log says what went
     * wrong, never the ID, and the logs zip does not run this dump.
     */
    private fun readDumpedIds(): Map<Int, String> {
        val dump = ByteArrayOutputStream()
        runCatching { ProcessCommandRunner.run(listOf("dumpsys", "activity", "provider", PROVIDER), dump) }
            .onFailure { Log.w(TAG, "dumpsys: ${it.javaClass.name}: ${it.message}") }
        val ids = mutableMapOf<Int, String>()
        var user: Int? = null
        for (line in dump.toString(Charsets.UTF_8).lineSequence()) {
            PROVIDER_LINE.find(line)?.let { user = it.groupValues[1].toInt() }
            val hex = ANDROID_ID_LINE.find(line)?.groupValues?.get(1) ?: continue
            val owner = user ?: continue
            formatForGoogle(hex)?.let { ids[owner] = it }
        }
        if (ids.isEmpty()) Log.w(TAG, "no AndroidId in the provider dump")
        return ids
    }

    /** Any query starts Play services' provider for this user; the answer itself is not used. */
    private fun touchProvider() {
        runCatching {
            context.contentResolver.query(GSERVICES, null, null, arrayOf(ANDROID_ID), null)?.close()
        }.onFailure { Log.w(TAG, "provider: ${it.javaClass.name}: ${it.message}") }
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
        const val PROVIDER = "com.google.android.gms/.gservices.provider.GservicesProvider"
        const val USER_SYSTEM = 0
        val PROVIDER_LINE = Regex("""PROVIDER ContentProviderRecord\{\S+ u(\d+) com\.google\.android\.gms/""")
        val ANDROID_ID_LINE = Regex("""^\s*AndroidId:\s*([0-9a-fA-F]{1,16})\s*$""")

        /**
         * The dump shows the ID as up to 16 hex digits; Google's page (google.com/android/uncertified) takes it
         * as an unsigned decimal number, the form the owner registered successfully.
         */
        fun formatForGoogle(hex: String): String? =
            runCatching { java.lang.Long.toUnsignedString(java.lang.Long.parseUnsignedLong(hex, 16)) }.getOrNull()
    }
}

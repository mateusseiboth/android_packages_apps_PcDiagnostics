package org.lineageos.pcdiagnostics

import android.content.ContentProviderClient
import android.content.Context
import android.content.pm.PackageManager
import android.os.Process
import android.os.UserHandle
import android.util.Log
import java.io.ByteArrayOutputStream
import org.lineageos.pcdiagnostics.core.DumpedId
import org.lineageos.pcdiagnostics.core.GservicesDump
import org.lineageos.pcdiagnostics.core.ProcessCommandRunner

/** Whether a user's device ID (GSF) was read, Play services has none yet, or its provider did not answer. */
enum class GsfState { READ, NOT_ASSIGNED, NO_ANSWER }

/** One user's device ID (GSF), already in the form Google's registration page takes; a value only when [state] is READ. */
data class GsfId(val value: String?, val state: GsfState) {
    companion object {
        val NO_ANSWER = GsfId(null, GsfState.NO_ANSWER)
        val NOT_ASSIGNED = GsfId(null, GsfState.NOT_ASSIGNED)
    }
}

/** The IDs the page shows: the current person's first, the system user's when it is another user. */
data class GoogleIds(val own: GsfId, val system: GsfId?) {
    /** Every ID was read: nothing left to wait for. */
    fun isComplete(): Boolean = listOfNotNull(own, system).all { it.state == GsfState.READ }

    /** A user that did not answer this time keeps the ID read before: the ID only changes with a wipe. */
    fun keepAnsweredFrom(previous: GoogleIds?): GoogleIds =
        GoogleIds(keepAnswered(own, previous?.own), system?.let { keepAnswered(it, previous?.system) })

    private fun keepAnswered(now: GsfId, before: GsfId?): GsfId =
        before?.takeIf { now.state == GsfState.NO_ANSWER && it.state == GsfState.READ } ?: now
}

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

    /**
     * One read of the IDs. A user missing from the dump has no running Play services or it did not answer in time:
     * its provider is started and held while the dump runs again, once. A provider that was just started may still
     * miss the framework's 2 s, so the caller reads again a few seconds later.
     */
    fun readIds(): GoogleIds {
        val self = Process.myUserHandle().identifier
        val users = listOfNotNull(self, USER_SYSTEM.takeIf { self != USER_SYSTEM })
        val first = readDumpedIds()
        val missing = users.filterNot { it in first }
        val ids = if (missing.isEmpty()) first else readHolding(missing, first)
        val own = toGsfId(ids[self])
        val system = if (self != USER_SYSTEM) toGsfId(ids[USER_SYSTEM]) else null
        return GoogleIds(own, system)
    }

    private fun readHolding(users: List<Int>, first: Map<Int, DumpedId>): Map<Int, DumpedId> {
        val clients = users.mapNotNull(::acquireProvider)
        try {
            return first + readDumpedIds()
        } finally {
            clients.forEach { it.close() }
        }
    }

    private fun toGsfId(dumped: DumpedId?): GsfId = when (dumped) {
        is DumpedId.Read -> GsfId(dumped.value, GsfState.READ)
        DumpedId.NotAssigned -> GsfId.NOT_ASSIGNED
        null -> GsfId.NO_ANSWER
    }

    /**
     * Play services hides android_id from other apps behind its GServices provider (the row comes back with a
     * null value), but the provider's dump, which this app may read (DUMP), shows each user's ID (see
     * [GservicesDump]). The log says what went wrong, never the ID, and the logs zip does not run this dump.
     */
    private fun readDumpedIds(): Map<Int, DumpedId> {
        val dump = ByteArrayOutputStream()
        runCatching { ProcessCommandRunner.run(listOf("dumpsys", "activity", "provider", PROVIDER), dump) }
            .onFailure { Log.w(TAG, "dumpsys: ${it.javaClass.name}: ${it.message}") }
        val ids = GservicesDump.parse(dump.toString(Charsets.UTF_8))
        if (ids.isEmpty()) Log.w(TAG, "no AndroidId in the provider dump")
        return ids
    }

    /**
     * Starts Play services' provider for [user] and keeps its process up while the client is open, so the dump finds
     * it running. The system user's needs INTERACT_ACROSS_USERS_FULL, which the system uid has.
     */
    private fun acquireProvider(user: Int): ContentProviderClient? = runCatching {
        context.createContextAsUser(UserHandle.of(user), 0).contentResolver.acquireUnstableContentProviderClient(AUTHORITY)
    }.onFailure { Log.w(TAG, "provider u$user: ${it.javaClass.name}: ${it.message}") }.getOrNull()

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
        const val AUTHORITY = "com.google.android.gsf.gservices"
        const val PROVIDER = "com.google.android.gms/.gservices.provider.GservicesProvider"
        const val USER_SYSTEM = 0
    }
}

package org.lineageos.pcdiagnostics.core

/** What one user's GServices provider answered in its dump. */
sealed interface DumpedId {
    /** The device ID (GSF) in the form Google's registration page takes (unsigned decimal). */
    data class Read(val value: String) : DumpedId

    /** The provider answered but Play services has no ID for that user yet (it has not checked in). */
    data object NotAssigned : DumpedId
}

/**
 * Parses `dumpsys activity provider com.google.android.gms/.gservices.provider.GservicesProvider`. The framework
 * prints one block per user ("PROVIDER ContentProviderRecord{hash uN component} pid=P"), then, only when that
 * user's Play services answered within the framework's 2 s, the provider's own lines: "AndroidId: <hex>", or
 * "AndroidId not found." before the first check-in. A user whose provider is not running, or did not answer in
 * time, has a block without those lines (or no block) and is missing from the result.
 */
object GservicesDump {
    private val PROVIDER_LINE = Regex("""^PROVIDER ContentProviderRecord\{\S+ u(\d+) com\.google\.android\.gms/""")
    private val ANDROID_ID_LINE = Regex("""^\s*AndroidId:\s*([0-9a-fA-F]{1,16})\s*$""")
    private val NOT_FOUND_LINE = Regex("""^\s*AndroidId not found\.?\s*$""")

    fun parse(dump: String): Map<Int, DumpedId> {
        val ids = mutableMapOf<Int, DumpedId>()
        var user: Int? = null
        for (line in dump.lineSequence()) {
            // Every block starts the owner again: a block whose header does not parse owns nothing, so its lines are
            // never credited to the user of the block before it.
            if (line.startsWith("PROVIDER ")) user = PROVIDER_LINE.find(line)?.groupValues?.get(1)?.toIntOrNull()
            val owner = user ?: continue
            readLine(line)?.let { ids[owner] = it }
        }
        return ids
    }

    private fun readLine(line: String): DumpedId? {
        ANDROID_ID_LINE.find(line)?.let { return formatForGoogle(it.groupValues[1]) }
        return DumpedId.NotAssigned.takeIf { NOT_FOUND_LINE.matches(line) }
    }

    /**
     * The dump shows the ID as up to 16 hex digits; Google's page (google.com/android/uncertified) takes it as an
     * unsigned decimal number. Zero is Play services' "no ID yet".
     */
    fun formatForGoogle(hex: String): DumpedId? {
        val id = runCatching { java.lang.Long.parseUnsignedLong(hex, 16) }.getOrNull() ?: return null
        if (id == 0L) return DumpedId.NotAssigned
        return DumpedId.Read(java.lang.Long.toUnsignedString(id))
    }
}

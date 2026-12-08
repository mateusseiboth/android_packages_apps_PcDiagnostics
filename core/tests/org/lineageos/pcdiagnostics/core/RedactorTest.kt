package org.lineageos.pcdiagnostics.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RedactorTest {
    private val redactor = Redactor(ByteArray(8))

    private fun assertHidden(line: String, vararg secrets: String) {
        val out = redactor.redact(line)
        secrets.forEach { assertFalse("\"$it\" is still in: $out", out.contains(it, ignoreCase = true)) }
    }

    @Test
    fun maskQuotedAndPlainSsid() = assertHidden("""WifiService: ssid="CasaDaMaria" bssid=aa:bb:cc:dd:ee:ff""", "CasaDaMaria", "aa:bb:cc:dd:ee:ff")

    @Test
    fun maskSsidInRssiAndSignalPollLines() {
        assertHidden("wificond: RSSI poll for SSID: CasaDaMaria rssi=-52 linkspeed=866", "CasaDaMaria")
        assertHidden("WifiHealthMonitor: SIGNAL_POLL ssid_str=CasaDaMaria rssi=-52", "CasaDaMaria")
        assertHidden("wpa_supplicant: SIGNAL_POLL for SSID 'Casa Da Maria' RSSI=-52", "Casa Da Maria")
        assertHidden("""WifiInfo: {"ssid":"CasaDaMaria","rssi":-52}""", "CasaDaMaria")
        assertHidden("WifiInfo: mWifiSsid=CasaDaMaria, rssi=-52", "CasaDaMaria")
    }

    @Test
    fun maskNeighborNamesAndMacsInLowSignalLines() {
        assertHidden(
            "WifiNetworkSelector: \"VizinhoRico\"[aa:bb:cc:11:22:33] filtered out due to low signal strength -85",
            "VizinhoRico", "aa:bb:cc:11:22:33",
        )
        assertHidden("filtered out due to low signal strength: Vizinho5G(aa:bb:cc:11:22:34) -88", "Vizinho5G", "aa:bb:cc:11:22:34")
        assertHidden("filtered out due to low signal strength: aa:bb:cc:11:22:35: -90 5180", "aa:bb:cc:11:22:35")
        assertHidden("bssid=AA-BB-CC-11-22-36;level=-77", "AA-BB-CC-11-22-36")
    }

    @Test
    fun maskEveryMacLookingToken() {
        assertHidden("dev-aa:bb:cc:11:22:37.0 x", "aa:bb:cc:11:22:37")
        assertHidden("addr aabb.cc11.2238 up", "aabb.cc11.2238")
        assertHidden("BSSID=aabbcc112239 ok", "aabbcc112239")
    }

    @Test
    fun sameNameGetsTheSameCodeInsideOneZip() {
        val code = Regex("""\[ssid-[0-9a-f]+]""")
        val first = code.find(redactor.redact("ssid=CasaDaMaria"))?.value
        assertTrue(first != null)
        assertEquals(first, code.find(redactor.redact("""SSID: "CasaDaMaria""""))?.value)
    }

    @Test
    fun keepWhatIsNotPersonal() {
        assertEquals("ssid=<unknown ssid> rssi=-60", redactor.redact("ssid=<unknown ssid> rssi=-60"))
        assertEquals("fe80::1 and 10.0.0.2", redactor.redact("fe80::1 and 10.0.0.2"))
    }
}

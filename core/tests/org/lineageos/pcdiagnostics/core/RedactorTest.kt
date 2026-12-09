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
    fun maskQuotedAndPlainSsid() {
        assertHidden("""WifiService: ssid="CasaDaMaria" bssid=aa:bb:cc:dd:ee:ff""", "CasaDaMaria", "aa:bb:cc:dd:ee:ff")
        assertHidden(
            """WifiConfigManager: Updating scan detail cache freq=2437 BSSID=aa:bb:cc:dd:ee:01 RSSI=-60 for "CasaDaMaria"WPA_PSK""",
            "CasaDaMaria", "aa:bb:cc:dd:ee:01",
        )
        assertHidden("""ClientModeImpl: CMD_START_CONNECT targetConfigKey="Casa Da Maria"SAE BSSID=any""", "Casa Da Maria")
        assertHidden(
            """WifiConfigManager: getSavedNetworkFromScanResult Found "Casa Da Maria"WPA_PSK for Casa Da Maria[[WPA2-PSK-CCMP-128][RSN-PSK-CCMP-128][ESS][WPS]]""",
            "Casa Da Maria",
        )
        assertHidden("WifiPickerTracker: Entry 1/3: [StandardWifiEntry][Casa Da Maria][][Level:4][WPA/WPA2][Connected]", "Casa Da Maria")
        assertHidden("PasspointManager: No service provider found for Casa Da Maria", "Casa Da Maria")
        assertHidden("PasspointManager: ANQP entry not found for: aa:bb:cc:dd:ee:02:<Casa Da Maria>", "Casa Da Maria", "aa:bb:cc:dd:ee:02")
        assertHidden("""  ID: 0 SSID: "CasaDaMaria" PROVIDER-NAME: null BSSID: null FQDN: null PRIO: 0 HIDDEN: false""", "CasaDaMaria")
        assertHidden("""WifiApConfigStore config: ssid = "CasaDaMaria" """, "CasaDaMaria")
        assertHidden(" HiddenSsid = CasaDaMaria", "CasaDaMaria")
        assertHidden("InternetPreferenceRepo: displayInfoFlow: DisplayInfo(summary=Casa Da Maria, iconResId=2131231234)", "Casa Da Maria")
        assertHidden(
            "  aa:bb:cc:dd:ee:03       2412        -56            12.345    Casa Da Maria                     [WPA2-PSK-CCMP][ESS]",
            "Casa Da Maria", "aa:bb:cc:dd:ee:03",
        )
    }

    @Test
    fun maskSsidInRssiAndSignalPollLines() {
        assertHidden("wificond: RSSI poll for SSID: CasaDaMaria rssi=-52 linkspeed=866", "CasaDaMaria")
        assertHidden("WifiHealthMonitor: SIGNAL_POLL ssid_str=CasaDaMaria rssi=-52", "CasaDaMaria")
        assertHidden("wpa_supplicant: SIGNAL_POLL for SSID 'Casa Da Maria' RSSI=-52", "Casa Da Maria")
        assertHidden("""WifiInfo: {"ssid":"CasaDaMaria","rssi":-52}""", "CasaDaMaria")
        assertHidden("WifiInfo: mWifiSsid=CasaDaMaria, rssi=-52", "CasaDaMaria")
        assertHidden(
            "WifiScoreCard: BSSID update SIGNAL_POLL ID: 1300128986 SSID: \"Casa Da Maria\", BSSID: aa:bb:cc:dd:ee:04, MAC: <none>, " +
                "IP: /192.168.1.10, Security type: 2, Supplicant state: COMPLETED, Wi-Fi standard: 11ac, RSSI: -52, Link speed: 866Mbps",
            "Casa Da Maria", "aa:bb:cc:dd:ee:04",
        )
        assertHidden("""ClientModeImpl: L2ConnectedState screen=on 0 0 "CasaDaMaria" aa:bb:cc:dd:ee:05 rssi=-52 f=5180""", "CasaDaMaria", "aa:bb:cc:dd:ee:05")
        assertHidden("""WifiScoreCard: network update SIGNAL_POLL "Casa Da Maria" ID: 1300128986 RSSI -52 txSpeed 866""", "Casa Da Maria")
        assertHidden(
            """WifiInfo: Provider friendly name: <none>, Requesting package name: <none>"Casa Da Maria"wpa2-pskMLO Information: ,""",
            "Casa Da Maria",
        )
        assertHidden("wpa_supplicant: wlan0: BSS: Add new id 12 BSSID aa:bb:cc:dd:ee:06 SSID 'Casa Da Maria' freq 2412", "Casa Da Maria", "aa:bb:cc:dd:ee:06")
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
        assertHidden(
            "WifiNetworkSelector: Networks filtered out due to low signal strength: Vizinho Rico:aa:bb:cc:11:22:40(2.4GHz)-85 / " +
                "NET_2E4A:aa:bb:cc:11:22:41(5GHz)-88 / ",
            "Vizinho Rico", "NET_2E4A", "aa:bb:cc:11:22:40", "aa:bb:cc:11:22:41",
        )
        assertHidden("Networks filtered out due to blocklist: VizinhoAB:aa:bb:cc:11:22:42 / ", "VizinhoAB", "aa:bb:cc:11:22:42")
        assertHidden("Networks filtered out due to invalid SSID: aa:bb:cc:11:22:43 / aa:bb:cc:11:22:44 / ", "aa:bb:cc:11:22:43", "aa:bb:cc:11:22:44")
        assertHidden(
            "MdnsDiscoveryManag: onServiceFound: Name: Sala da Maria, type: _googlecast._tcp.local, subtypes: , " +
                "textEntries: [md=Chromecast, fn=TV da Maria, bs=FA8FCA112245, nf=1]",
            "Sala da Maria", "TV da Maria", "FA8FCA112245",
        )
        assertHidden("MdnsDiscoveryManag: Handling response from service: Sala da Maria, newInCache: false", "Sala da Maria")
    }

    @Test
    fun maskEveryMacLookingToken() {
        assertHidden("dev-aa:bb:cc:11:22:37.0 x", "aa:bb:cc:11:22:37")
        assertHidden("addr aabb.cc11.2238 up", "aabb.cc11.2238")
        assertHidden("BSSID=aabbcc112239 ok", "aabbcc112239")
        assertHidden("seen Vizinho_AB:aa:bb:cc:11:22:46 now", "aa:bb:cc:11:22:46")
        assertHidden("""{"bssid":"aabbcc112247"}""", "aabbcc112247")
        assertHidden("bdaddr=AABBCC112248", "AABBCC112248")
        assertHidden("peer [AA:BB:CC:11:22:49] up", "AA:BB:CC:11:22:49")
    }

    @Test
    fun sameNameGetsTheSameCodeInsideOneZip() {
        val code = Regex("""\[ssid-[0-9a-f]+]""")
        val first = code.find(redactor.redact("ssid=CasaDaMaria"))?.value
        assertTrue(first != null)
        assertEquals(first, code.find(redactor.redact("""SSID: "CasaDaMaria""""))?.value)
        listOf(
            """for "CasaDaMaria"WPA_PSK""",
            "[StandardWifiEntry][CasaDaMaria][][Level:4]",
            "due to low signal strength: CasaDaMaria:aa:bb:cc:11:22:53(5GHz)-70 / ",
            "SSID 'CasaDaMaria' freq",
        ).forEach { assertEquals(it, first, code.find(redactor.redact(it))?.value) }
        val mac = Regex("""\[mac-[0-9a-f]+]""")
        val macCodes = listOf("aa:bb:cc:11:22:50", "AA-BB-CC-11-22-50", "BSSID=aabbcc112250", "aabb.cc11.2250", "[AA:BB:CC:11:22:50]")
            .map { mac.find(redactor.redact(it))?.value }
        assertTrue(macCodes.first() != null)
        assertEquals(macCodes.toString(), 1, macCodes.distinct().size)
    }

    @Test
    fun keepWhatIsNotPersonal() {
        assertEquals("ssid=<unknown ssid> rssi=-60", redactor.redact("ssid=<unknown ssid> rssi=-60"))
        assertEquals("fe80::1 and 10.0.0.2", redactor.redact("fe80::1 and 10.0.0.2"))
        listOf(
            "mTotalSsidsInScanHistogram:{1=0, 2=3}",
            "allowed_group_ciphers=15 hidden_ssid=false",
            "mWifiLogProto.numBssidFilteredDueToMboAssocDisallowInd=0",
            "mMaxNumAllowlistSsid: 0",
            "ALC256: picked fixup  for PCI SSID 103c:c1ff",
        ).forEach { assertEquals(it, redactor.redact(it)) }
        assertTrue(Regex("""BSSID: \[mac-[0-9a-f]{4}], MAC""").containsMatchIn(redactor.redact("BSSID: aa:bb:cc:11:22:51, MAC: <none>")))
        val invalid = redactor.redact("filtered out due to invalid SSID: aa:bb:cc:11:22:52 / ")
        assertTrue(invalid, Regex("""SSID: \[mac-[0-9a-f]{4}] / ${'$'}""").containsMatchIn(invalid))
    }
}

package com.example

import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HotspotScannerTest {

    @Test
    fun `hotspot interface classification identifies Pixel and Android tether interfaces`() {
        assertTrue(isHotspotInterfaceName("ap0"))
        assertTrue(isHotspotInterfaceName("ap_br_wlan2"))
        assertTrue(isHotspotInterfaceName("wlan1"))
        assertTrue(isHotspotInterfaceName("wlan2"))
        assertTrue(isHotspotInterfaceName("swlan0"))
        assertTrue(isHotspotInterfaceName("softap0"))
        assertTrue(isHotspotInterfaceName("rndis0"))
        assertTrue(isHotspotInterfaceName("sap0"))

        assertFalse(isHotspotInterfaceName("wlan0"))
        assertFalse(isHotspotInterfaceName("rmnet_data0"))
        assertFalse(isHotspotInterfaceName("tun0"))
        assertFalse(isHotspotInterfaceName("p2p-wlan0-0"))
        assertFalse(isHotspotInterfaceName("lo"))
    }

    @Test
    fun `excluded interface filter skips cellular VPN and loopback interfaces`() {
        assertTrue(isExcludedNetworkInterface("rmnet_data0"))
        assertTrue(isExcludedNetworkInterface("v4-rmnet_data2"))
        assertTrue(isExcludedNetworkInterface("tun0"))
        assertTrue(isExcludedNetworkInterface("wg0"))
        assertTrue(isExcludedNetworkInterface("p2p-wlan0-0"))
        assertTrue(isExcludedNetworkInterface("lo"))

        assertFalse(isExcludedNetworkInterface("ap_br_wlan2"))
        assertFalse(isExcludedNetworkInterface("wlan0"))
    }

    @Test
    fun `private IPv4 check validates RFC1918 ranges`() {
        assertTrue(isPrivateIpv4("192.168.187.145"))
        assertTrue(isPrivateIpv4("10.0.0.1"))
        assertTrue(isPrivateIpv4("172.16.0.1"))
        assertTrue(isPrivateIpv4("172.31.255.254"))

        assertFalse(isPrivateIpv4("172.15.0.1"))
        assertFalse(isPrivateIpv4("172.32.0.1"))
        assertFalse(isPrivateIpv4("8.8.8.8"))
        assertFalse(isPrivateIpv4("100.64.0.1"))
        assertFalse(isPrivateIpv4("invalid"))
    }

    @Test
    fun `parseArpLines excludes phone local IP wrong interface and incomplete entries`() {
        val lines = listOf(
            "192.168.187.145  0x1  0x2  aa:bb:cc:dd:ee:01  *  ap_br_wlan2",
            "192.168.187.21   0x1  0x2  3c:5a:37:11:22:33  *  ap_br_wlan2",
            "192.168.187.22   0x1  0x0  00:00:00:00:00:00  *  ap_br_wlan2",
            "192.168.187.23   0x1  0x2  aa:bb:cc:dd:ee:99  *  wlan0",
            "192.168.1.50     0x1  0x2  aa:bb:cc:dd:ee:50  *  wlan0"
        )
        val parsed = parseArpLines(
            lines = lines,
            subnetPrefix = "192.168.187.",
            interfaceName = "ap_br_wlan2",
            excludedLocalIps = setOf("192.168.187.145")
        )

        assertEquals(1, parsed.size)
        assertTrue(parsed.containsKey("192.168.187.21"))
        assertEquals("3c:5a:37:11:22:33", parsed["192.168.187.21"]?.mac)
        assertFalse(parsed["192.168.187.21"]!!.isConfirmedReachable)
    }

    @Test
    fun `parseIpNeighLines excludes failed incomplete wrong interface and local IP`() {
        val lines = listOf(
            "192.168.187.145 dev ap_br_wlan2 lladdr aa:bb:cc:dd:ee:01 REACHABLE",
            "192.168.187.21 dev ap_br_wlan2 lladdr 3c:5a:37:11:22:33 REACHABLE",
            "192.168.187.22 dev ap_br_wlan2 lladdr 60:ee:f2:44:55:66 STALE",
            "192.168.187.23 dev ap_br_wlan2 FAILED",
            "192.168.187.24 dev ap_br_wlan2 INCOMPLETE",
            "192.168.187.25 dev wlan0 lladdr 00:23:45:11:22:33 REACHABLE"
        )
        val parsed = parseIpNeighLines(
            lines = lines,
            subnetPrefix = "192.168.187.",
            interfaceName = "ap_br_wlan2",
            excludedLocalIps = setOf("192.168.187.145")
        )

        assertEquals(2, parsed.size)
        assertTrue(parsed["192.168.187.21"]!!.isConfirmedReachable)
        assertFalse(parsed["192.168.187.22"]!!.isConfirmedReachable)
    }

    @Test
    fun `isLiveHostTcpException only accepts connection refused or reset`() {
        assertTrue(isLiveHostTcpException(ConnectException("failed to connect: ECONNREFUSED (Connection refused)")))
        assertTrue(isLiveHostTcpException(ConnectException("Connection reset by peer (ECONNRESET)")))

        assertFalse(isLiveHostTcpException(ConnectException("failed to connect: EHOSTUNREACH (No route to host)")))
        assertFalse(isLiveHostTcpException(NoRouteToHostException("ENETUNREACH (Network is unreachable)")))
        assertFalse(isLiveHostTcpException(SocketTimeoutException("failed to connect after 100ms (ETIMEDOUT)")))
    }

    @Test
    fun `deduplicateClients merges duplicate MAC entries keeping lowest latency`() {
        val clients = listOf(
            HotspotClient(ip = "192.168.187.40", hostname = "Pixel-Laptop", isReachable = true, mac = "3c:5a:37:11:22:33", pingMs = 18),
            HotspotClient(ip = "192.168.187.12", hostname = "Pixel-Laptop", isReachable = true, mac = "3C:5A:37:11:22:33", pingMs = 4),
            HotspotClient(ip = "192.168.187.30", hostname = "iPad", isReachable = true, mac = null, pingMs = 7)
        )
        val deduped = deduplicateClients(clients)
        assertEquals(2, deduped.size)
        assertEquals("192.168.187.12", deduped[0].ip)
        assertEquals("192.168.187.30", deduped[1].ip)
    }

    @Test
    fun `lookupManufacturer returns known vendor or null for unknown MAC`() {
        assertEquals("Google Pixel", lookupManufacturer("3c:5a:37:aa:bb:cc"))
        assertEquals("Xiaomi", lookupManufacturer("60:ee:f2:11:22:33"))
        assertNull(lookupManufacturer("ff:ff:ff:11:22:33"))
        assertNull(lookupManufacturer("00:00:00:00:00:00"))
        assertNull(lookupManufacturer(null))
    }
}

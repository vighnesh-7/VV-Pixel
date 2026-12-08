package com.example

import android.content.Context
import android.content.SharedPreferences
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import java.io.BufferedReader
import java.io.FileReader
import java.io.InputStreamReader
import java.net.ConnectException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class HotspotClient(
    val ip: String,
    val hostname: String?,
    val isReachable: Boolean,
    val nickname: String? = null,
    val mac: String? = null,
    val manufacturer: String? = null,
    val pingMs: Long? = null
)

data class HotspotNetworkInterface(
    val name: String,
    val localIp: String,
    val subnetPrefix: String,
    val isHotspot: Boolean
) {
    val displayLabel: String
        get() = if (isHotspot) "Hotspot • ${subnetPrefix}x" else "Wi-Fi • ${subnetPrefix}x"
}

data class NeighborEntry(
    val ip: String,
    val mac: String?,
    val interfaceName: String?,
    val isConfirmedReachable: Boolean
)

val MAC_OUI_MAP = mapOf(
    "00:00:0c" to "Cisco",
    "00:03:7f" to "Atheros",
    "00:05:5d" to "D-Link",
    "00:0d:4b" to "Roku",
    "00:10:e0" to "Intel",
    "00:11:22" to "Sony",
    "00:14:22" to "Dell",
    "00:16:3e" to "Xen",
    "00:1c:c0" to "HP",
    "00:1e:c9" to "Dell",
    "00:21:70" to "Dell",
    "00:23:45" to "Apple",
    "00:25:00" to "Apple / Airport",
    "00:26:bb" to "Apple",
    "24:a0:74" to "Apple iDevice",
    "28:cf:da" to "Apple iPhone",
    "38:ca:da" to "Apple MacBook",
    "3c:15:c2" to "Apple iPad",
    "40:4d:7f" to "Apple",
    "48:d7:05" to "Apple",
    "50:bc:96" to "Apple",
    "54:26:96" to "Apple",
    "5c:ad:cf" to "Apple",
    "60:03:08" to "Apple",
    "64:20:0c" to "Apple",
    "64:b9:e8" to "Apple",
    "68:5b:35" to "Apple",
    "6c:40:08" to "Apple",
    "70:11:24" to "Apple",
    "70:56:81" to "Apple",
    "74:e1:b6" to "Apple",
    "78:31:c1" to "Apple",
    "7c:04:d0" to "Apple",
    "7c:c5:37" to "Apple",
    "80:49:71" to "Apple",
    "80:ea:96" to "Apple",
    "84:38:35" to "Sony",
    "84:8e:0c" to "Apple",
    "8c:2d:aa" to "Apple",
    "8c:fe:57" to "Apple",
    "90:27:e4" to "Apple",
    "90:72:40" to "Apple",
    "94:94:26" to "Apple",
    "9c:04:eb" to "Apple",
    "a4:77:33" to "Apple",
    "a8:5b:78" to "Apple",
    "a8:fa:d8" to "Apple",
    "b8:09:8a" to "Apple",
    "b8:17:c2" to "Apple",
    "b8:27:eb" to "Raspberry Pi",
    "b8:e8:56" to "Apple",
    "c0:1a:da" to "Apple",
    "c0:cc:f8" to "Apple",
    "c8:1e:e7" to "Apple",
    "c8:6e:31" to "Apple",
    "c8:85:50" to "Apple",
    "c8:b5:b7" to "Apple",
    "cc:25:ef" to "Apple",
    "cc:29:f5" to "Apple",
    "d0:03:4b" to "Apple",
    "d0:25:98" to "Apple",
    "d0:a6:37" to "Apple",
    "d4:dc:cd" to "Apple",
    "d8:1c:79" to "Apple",
    "d8:30:62" to "Apple",
    "d8:a2:5e" to "Apple",
    "d8:bb:2c" to "Apple",
    "dc:2b:61" to "Apple",
    "dc:41:5f" to "Apple",
    "e0:b9:ba" to "Apple",
    "e0:c9:7a" to "Apple",
    "e0:db:55" to "Apple",
    "e4:25:e9" to "Apple",
    "e4:e4:ab" to "Apple",
    "ec:2c:e2" to "Apple",
    "ec:35:86" to "Apple",
    "ec:ad:b8" to "Apple",
    "f0:18:98" to "Apple",
    "f0:79:60" to "Apple",
    "f0:99:bf" to "Apple",
    "f0:c1:f1" to "Apple",
    "f4:0f:24" to "Apple",
    "f4:1b:a1" to "Apple",
    "f4:37:b7" to "Apple",
    "f4:f9:51" to "Apple",
    "fc:fc:48" to "Apple",
    "00:1a:11" to "Google",
    "3c:5a:37" to "Google Pixel",
    "3c:5c:c4" to "Google",
    "d8:eb:97" to "Google",
    "f4:f5:d8" to "Google Nest",
    "ec:1a:59" to "Samsung",
    "1c:5a:3e" to "Samsung",
    "dc:e5:35" to "Samsung",
    "d0:37:42" to "Samsung",
    "38:2d:c8" to "Samsung Galaxy",
    "cc:3a:61" to "Samsung",
    "00:23:76" to "HTC",
    "00:0e:35" to "Intel",
    "00:1b:21" to "Intel",
    "00:21:5a" to "Intel Desktop/Laptop",
    "10:4a:7d" to "Intel",
    "a4:17:31" to "Intel",
    "2c:56:dc" to "Intel Centrino",
    "e4:a7:a0" to "Intel",
    "fc:77:74" to "Intel WiFi Card",
    "e8:4e:06" to "Intel",
    "30:52:cb" to "Intel",
    "e0:d5:5e" to "Intel",
    "14:91:82" to "Intel Wireless",
    "4c:34:88" to "Intel",
    "70:cd:0d" to "Intel",
    "7c:d3:0a" to "Intel",
    "80:c5:f2" to "Intel Core",
    "a0:c5:89" to "Intel",
    "00:14:d1" to "TRENDnet",
    "00:1d:73" to "Arista",
    "34:57:60" to "Xiaomi",
    "60:ee:f2" to "Xiaomi",
    "9c:99:a0" to "Xiaomi Redmi",
    "ac:c1:ee" to "Xiaomi Poco",
    "d4:97:0b" to "Xiaomi",
    "fc:64:3a" to "Xiaomi Smart Home",
    "24:df:6a" to "Xiaomi",
    "64:9a:12" to "Xiaomi",
    "b0:3c:e5" to "Xiaomi",
    "c0:2a:4d" to "Xiaomi",
    "d8:15:0d" to "Xiaomi",
    "e4:46:da" to "Xiaomi",
    "00:1e:e5" to "Espressif IoT",
    "24:0a:c4" to "Espressif ESP32",
    "30:ae:a4" to "Espressif ESP8266",
    "4c:11:ae" to "Espressif Systems",
    "54:5a:a6" to "Espressif",
    "68:c6:3a" to "Espressif",
    "70:03:9f" to "Espressif",
    "74:ec:b2" to "Espressif Systems",
    "80:7d:3a" to "Espressif",
    "84:0d:8e" to "Espressif",
    "84:f3:eb" to "Espressif Systems",
    "90:97:d5" to "Espressif ESP32-S3",
    "a0:20:a6" to "Espressif",
    "a4:7b:2c" to "Espressif Systems",
    "ac:0b:fb" to "Espressif Systems",
    "ac:d0:74" to "Espressif",
    "b4:e6:2d" to "Espressif",
    "c4:4f:33" to "Espressif Systems",
    "c8:2b:96" to "Espressif",
    "d8:a0:1d" to "Espressif Systems",
    "e0:5a:1b" to "Espressif Systems",
    "e8:68:e7" to "Espressif IoT"
)

fun lookupManufacturer(mac: String?): String? {
    if (mac.isNullOrBlank() || mac == "00:00:00:00:00:00") return null
    val cleanMac = mac.replace(":", "").replace("-", "").lowercase()
    if (cleanMac.length >= 6) {
        val prefix = cleanMac.substring(0, 6)
        val formattedPrefix = "${prefix.substring(0, 2)}:${prefix.substring(2, 4)}:${prefix.substring(4, 6)}"
        return MAC_OUI_MAP[formattedPrefix]
    }
    return null
}

internal fun isPrivateIpv4(ip: String): Boolean {
    val parts = ip.split(".")
    if (parts.size != 4) return false
    val a = parts[0].toIntOrNull() ?: return false
    val b = parts[1].toIntOrNull() ?: return false
    val c = parts[2].toIntOrNull() ?: return false
    val d = parts[3].toIntOrNull() ?: return false
    if (a !in 0..255 || b !in 0..255 || c !in 0..255 || d !in 0..255) return false
    return a == 10 ||
        (a == 192 && b == 168) ||
        (a == 172 && b in 16..31)
}

internal fun isExcludedNetworkInterface(name: String): Boolean {
    val lower = name.lowercase()
    val excludedPrefixes = listOf(
        "lo", "rmnet", "v4-rmnet", "r_rmnet", "ccmni", "pdp", "clat",
        "seth", "wwan", "epdg", "tun", "tap", "wg", "ppp", "ipsec",
        "dummy", "sit", "gre", "xfrm", "p2p"
    )
    return excludedPrefixes.any { lower == it || lower.startsWith(it) }
}

internal fun isHotspotInterfaceName(name: String): Boolean {
    val lower = name.lowercase()
    if (isExcludedNetworkInterface(lower)) return false
    if (lower == "wlan0") return false
    return lower.startsWith("ap") ||
        lower.startsWith("sap") ||
        lower.contains("softap") ||
        lower.startsWith("swlan") ||
        lower.startsWith("tether") ||
        lower.startsWith("rndis") ||
        lower.startsWith("ncm") ||
        lower.startsWith("usb") ||
        lower.startsWith("bt-pan") ||
        Regex("^wlan[1-9]\\d*$").matches(lower)
}

fun getLocalIpv4Addresses(): Set<String> {
    val localIps = mutableSetOf<String>()
    try {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptySet()
        for (iface in Collections.list(interfaces)) {
            for (addr in Collections.list(iface.inetAddresses)) {
                if (addr is Inet4Address) {
                    addr.hostAddress?.let { localIps.add(it) }
                }
            }
        }
    } catch (_: Exception) {
    }
    return localIps
}

fun getActiveNetworkInterfaces(): List<HotspotNetworkInterface> {
    val candidates = mutableListOf<HotspotNetworkInterface>()
    try {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
        for (iface in Collections.list(interfaces)) {
            val name = iface.name ?: continue
            if (iface.isLoopback || !iface.isUp || isExcludedNetworkInterface(name)) continue
            for (addr in Collections.list(iface.inetAddresses)) {
                if (addr.isLoopbackAddress || addr !is Inet4Address) continue
                val ip = addr.hostAddress ?: continue
                if (!isPrivateIpv4(ip)) continue
                val prefix = ip.substringBeforeLast('.') + '.'
                candidates.add(
                    HotspotNetworkInterface(
                        name = name,
                        localIp = ip,
                        subnetPrefix = prefix,
                        isHotspot = isHotspotInterfaceName(name)
                    )
                )
            }
        }
    } catch (_: Exception) {
    }

    // Prioritize hotspot interfaces first, then deduplicate by subnet keeping hotspot preference
    val sorted = candidates.sortedWith(
        compareByDescending<HotspotNetworkInterface> { it.isHotspot }
            .thenBy { it.name }
    )
    val seenSubnets = mutableSetOf<String>()
    return sorted.filter { seenSubnets.add(it.subnetPrefix) }
}

fun ipToNumericValue(ip: String): Long {
    return try {
        val p = ip.split(".")
        if (p.size == 4)
            (p[0].toLong() shl 24) + (p[1].toLong() shl 16) + (p[2].toLong() shl 8) + p[3].toLong()
        else 0L
    } catch (_: Exception) { 0L }
}

internal fun parseArpLines(
    lines: List<String>,
    subnetPrefix: String,
    interfaceName: String?,
    excludedLocalIps: Set<String>
): Map<String, NeighborEntry> {
    val result = mutableMapOf<String, NeighborEntry>()
    val ipv4Regex = Regex("\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}")
    for (line in lines) {
        val parts = line.trim().split(Regex("\\s+"))
        if (parts.size < 4) continue
        val ip = parts[0]
        val flags = parts[2] // "0x2" = complete, "0x0" = incomplete
        val mac = parts[3]
        val dev = parts.getOrNull(5)

        if (ip in excludedLocalIps) continue
        if (subnetPrefix.isNotEmpty() && !ip.startsWith(subnetPrefix)) continue
        if (!ipv4Regex.matches(ip)) continue
        if (flags == "0x0" || mac == "00:00:00:00:00:00") continue
        if (interfaceName != null && dev != null && dev != interfaceName) continue

        val cleanMac = mac.takeIf { it.length >= 17 }?.lowercase()
        result[ip] = NeighborEntry(
            ip = ip,
            mac = cleanMac,
            interfaceName = dev,
            isConfirmedReachable = false // /proc/net/arp 0x2 includes STALE entries; must verify
        )
    }
    return result
}

internal fun parseIpNeighLines(
    lines: List<String>,
    subnetPrefix: String,
    interfaceName: String?,
    excludedLocalIps: Set<String>
): Map<String, NeighborEntry> {
    val result = mutableMapOf<String, NeighborEntry>()
    val ipv4Regex = Regex("\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}")
    for (line in lines) {
        val parts = line.trim().split(Regex("\\s+"))
        if (parts.isEmpty()) continue
        val ip = parts[0]
        if (ip in excludedLocalIps) continue
        if (subnetPrefix.isNotEmpty() && !ip.startsWith(subnetPrefix)) continue
        if (!ipv4Regex.matches(ip)) continue

        val devIdx = parts.indexOf("dev")
        val dev = if (devIdx >= 0) parts.getOrNull(devIdx + 1) else null
        if (interfaceName != null && dev != null && dev != interfaceName) continue

        val lladdrIdx = parts.indexOf("lladdr")
        val mac = if (lladdrIdx >= 0) parts.getOrNull(lladdrIdx + 1)?.lowercase() else null
        val state = parts.lastOrNull()?.uppercase() ?: ""
        if (state == "FAILED" || state == "INCOMPLETE" || state == "NONE") continue
        if (mac == "00:00:00:00:00:00") continue

        val confirmedReachable = state == "REACHABLE"
        result[ip] = NeighborEntry(
            ip = ip,
            mac = mac?.takeIf { it.length >= 17 },
            interfaceName = dev,
            isConfirmedReachable = confirmedReachable
        )
    }
    return result
}

private fun readNeighborTable(
    subnetPrefix: String,
    interfaceName: String?,
    excludedLocalIps: Set<String>
): Map<String, NeighborEntry> {
    val merged = mutableMapOf<String, NeighborEntry>()

    // 1. Try /proc/net/arp (may be restricted on Android 10+ SELinux, fails silently)
    try {
        BufferedReader(FileReader("/proc/net/arp")).use { br ->
            val lines = br.readLines().drop(1)
            merged.putAll(parseArpLines(lines, subnetPrefix, interfaceName, excludedLocalIps))
        }
    } catch (_: Exception) {
    }

    // 2. Try `ip neigh show` (provides live REACHABLE vs STALE/FAILED states when available)
    try {
        val cmd = if (interfaceName != null) {
            arrayOf("ip", "neigh", "show", "dev", interfaceName)
        } else {
            arrayOf("ip", "neigh", "show")
        }
        val proc = Runtime.getRuntime().exec(cmd)
        val lines = BufferedReader(InputStreamReader(proc.inputStream)).use { it.readLines() }
        proc.waitFor()
        val parsed = parseIpNeighLines(lines, subnetPrefix, interfaceName, excludedLocalIps)
        for ((ip, entry) in parsed) {
            val existing = merged[ip]
            merged[ip] = NeighborEntry(
                ip = ip,
                mac = entry.mac ?: existing?.mac,
                interfaceName = entry.interfaceName ?: existing?.interfaceName,
                isConfirmedReachable = entry.isConfirmedReachable
            )
        }
    } catch (_: Exception) {
    }

    return merged
}

internal fun isLiveHostTcpException(error: Throwable): Boolean {
    val msg = buildString {
        append(error.message ?: "")
        error.cause?.message?.let {
            append(" ")
            append(it)
        }
    }.lowercase()

    if (msg.contains("unreachable") ||
        msg.contains("enetunreach") ||
        msg.contains("ehostunreach") ||
        msg.contains("timed out") ||
        msg.contains("etimedout")
    ) {
        return false
    }

    return msg.contains("refused") ||
        msg.contains("econnrefused") ||
        msg.contains("reset") ||
        msg.contains("econnreset")
}

internal fun isUnreachableTcpException(error: Throwable): Boolean {
    val msg = buildString {
        append(error.message ?: "")
        error.cause?.message?.let {
            append(" ")
            append(it)
        }
    }.lowercase()
    return msg.contains("unreachable") ||
        msg.contains("enetunreach") ||
        msg.contains("ehostunreach")
}

suspend fun probeCommonPorts(ip: String): Boolean = withContext(Dispatchers.IO) {
    val ports = intArrayOf(80, 443, 62078, 445, 5353, 8080, 22, 7000)
    for (port in ports) {
        var socket: Socket? = null
        try {
            socket = Socket()
            socket.connect(InetSocketAddress(ip, port), 100)
            return@withContext true
        } catch (e: ConnectException) {
            if (isLiveHostTcpException(e)) return@withContext true
            if (isUnreachableTcpException(e)) return@withContext false
        } catch (e: Exception) {
            if (isLiveHostTcpException(e)) return@withContext true
            if (isUnreachableTcpException(e)) return@withContext false
        } finally {
            try { socket?.close() } catch (_: Exception) {}
        }
    }
    false
}

suspend fun measurePingMs(ip: String, timeoutSec: Int = 1): Long? = withContext(Dispatchers.IO) {
    return@withContext try {
        withTimeoutOrNull((timeoutSec * 1000L) + 500L) {
            val start = System.currentTimeMillis()
            val proc = Runtime.getRuntime().exec(arrayOf("ping", "-c", "1", "-W", timeoutSec.toString(), ip))
            val exit = proc.waitFor()
            if (exit == 0) (System.currentTimeMillis() - start).coerceAtLeast(1) else null
        }
    } catch (_: Exception) { null }
}

suspend fun resolveHostname(ip: String): String? = withContext(Dispatchers.IO) {
    return@withContext try {
        withTimeoutOrNull(800L) {
            val addr = InetAddress.getByName(ip)
            val hostname = addr.hostName
            if (hostname.isNullOrEmpty() || hostname == ip) null else hostname
        }
    } catch (_: Exception) { null }
}

class MdnsNameCollector(context: Context) {
    val names: ConcurrentHashMap<String, String> = ConcurrentHashMap()
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val listeners = Collections.synchronizedList(mutableListOf<NsdManager.DiscoveryListener>())

    private val serviceTypes = listOf(
        "_http._tcp.",
        "_device-info._tcp.",
        "_airplay._tcp.",
        "_raop._tcp.",
        "_googlecast._tcp.",
        "_ipp._tcp.",
        "_printer._tcp.",
        "_smb._tcp.",
        "_sftp-ssh._tcp.",
        "_workstation._tcp."
    )

    fun startDiscovery() {
        val manager = nsdManager ?: return
        for (type in serviceTypes) {
            val listener = object : NsdManager.DiscoveryListener {
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
                override fun onDiscoveryStarted(serviceType: String) {}
                override fun onDiscoveryStopped(serviceType: String) {}
                override fun onServiceLost(info: NsdServiceInfo) {}

                override fun onServiceFound(info: NsdServiceInfo) {
                    try {
                        @Suppress("DEPRECATION")
                        manager.resolveService(info, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(si: NsdServiceInfo, errorCode: Int) {}
                            override fun onServiceResolved(si: NsdServiceInfo) {
                                @Suppress("DEPRECATION")
                                val host = si.host ?: return
                                val ip = host.hostAddress ?: return
                                val name = si.serviceName
                                    ?.replace(Regex("\\s*\\(\\d+\\)$"), "")
                                    ?.takeIf { it.isNotBlank() && it != ip }
                                    ?: host.hostName?.takeIf { it != ip }
                                    ?: return
                                names[ip] = name
                            }
                        })
                    } catch (_: Exception) {
                    }
                }
            }
            try {
                manager.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
                listeners.add(listener)
            } catch (_: Exception) {
            }
        }
    }

    fun stopDiscovery() {
        val manager = nsdManager ?: return
        val copy = synchronized(listeners) { listeners.toList().also { listeners.clear() } }
        for (l in copy) {
            try { manager.stopServiceDiscovery(l) } catch (_: Exception) {}
        }
    }
}

internal fun deduplicateClients(clients: List<HotspotClient>): List<HotspotClient> {
    val byIp = LinkedHashMap<String, HotspotClient>()
    for (c in clients) {
        byIp[c.ip] = c
    }
    val macBest = LinkedHashMap<String, HotspotClient>()
    val result = mutableListOf<HotspotClient>()
    for (client in byIp.values) {
        val mac = client.mac?.lowercase()
        if (mac.isNullOrBlank()) {
            result.add(client)
        } else {
            val prev = macBest[mac]
            if (prev == null) {
                macBest[mac] = client
            } else {
                // Keep whichever IP responded faster / has valid ping
                val prevPing = prev.pingMs ?: Long.MAX_VALUE
                val currPing = client.pingMs ?: Long.MAX_VALUE
                if (currPing < prevPing) {
                    macBest[mac] = client
                }
            }
        }
    }
    result.addAll(macBest.values)
    return result.sortedBy { ipToNumericValue(it.ip) }
}

suspend fun scanHotspotSubnet(
    context: Context,
    targetInterface: HotspotNetworkInterface,
    onProgress: (Int, Int) -> Unit,
    sharedPrefs: SharedPreferences
): List<HotspotClient> = withContext(Dispatchers.IO) {
    val subnetPrefix = targetInterface.subnetPrefix
    val excludedLocalIps = getLocalIpv4Addresses() + targetInterface.localIp

    val mdns = MdnsNameCollector(context)
    mdns.startDiscovery()

    try {
        val initialNeighbors = readNeighborTable(
            subnetPrefix = subnetPrefix,
            interfaceName = targetInterface.name,
            excludedLocalIps = excludedLocalIps
        )

        val candidateOctets = (1..254).filter { octet ->
            "$subnetPrefix$octet" !in excludedLocalIps
        }
        val totalIps = candidateOctets.size.coerceAtLeast(1)
        var completed = 0
        val lock = Any()
        val semaphore = Semaphore(16)

        val active = coroutineScope {
            candidateOctets.map { lastOctet ->
                async {
                    semaphore.withPermit {
                        val ip = "$subnetPrefix$lastOctet"
                        val neighbor = initialNeighbors[ip]

                        var pingMs: Long? = null
                        var alive = false

                        val start = System.currentTimeMillis()
                        val reachable = withTimeoutOrNull(450L) {
                            InetAddress.getByName(ip).isReachable(380)
                        } ?: false
                        if (reachable) {
                            alive = true
                            pingMs = (System.currentTimeMillis() - start).coerceAtLeast(1)
                        }

                        if (!alive) {
                            alive = probeCommonPorts(ip)
                        }

                        // If present in neighbor table (possibly sleeping device), verify with one ICMP ping
                        if (!alive && neighbor != null) {
                            pingMs = measurePingMs(ip, timeoutSec = 1)
                            alive = pingMs != null
                        }

                        synchronized(lock) {
                            completed++
                            onProgress(completed, totalIps)
                        }

                        if (!alive) return@withPermit null

                        if (pingMs == null) {
                            pingMs = measurePingMs(ip, timeoutSec = 1)
                        }

                        val mdnsName = mdns.names[ip]
                        val hostname = mdnsName ?: resolveHostname(ip)
                        val savedNick = sharedPrefs.getString("device_nickname_$ip", null)
                            ?.takeIf { it.isNotBlank() }

                        HotspotClient(
                            ip = ip,
                            hostname = hostname,
                            isReachable = true,
                            nickname = savedNick,
                            mac = neighbor?.mac,
                            manufacturer = lookupManufacturer(neighbor?.mac),
                            pingMs = pingMs
                        )
                    }
                }
            }.awaitAll().filterNotNull()
        }

        delay(500L)

        // Refresh neighbor table once after probing so newly resolved MACs are enriched
        val refreshedNeighbors = readNeighborTable(
            subnetPrefix = subnetPrefix,
            interfaceName = targetInterface.name,
            excludedLocalIps = excludedLocalIps
        )

        val enriched = active.map { client ->
            val lateMdns = mdns.names[client.ip]
            val finalHostname = client.hostname ?: lateMdns
            val finalMac = client.mac ?: refreshedNeighbors[client.ip]?.mac
            val finalManufacturer = client.manufacturer ?: lookupManufacturer(finalMac)
            client.copy(
                hostname = finalHostname,
                mac = finalMac,
                manufacturer = finalManufacturer
            )
        }

        deduplicateClients(enriched)
    } finally {
        mdns.stopDiscovery()
    }
}

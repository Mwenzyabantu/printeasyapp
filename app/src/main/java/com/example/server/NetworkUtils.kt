package com.example.server

import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Collections

object NetworkUtils {

    /**
     * Returns all active, non-loopback IPv4 addresses sorted so Wi-Fi and
     * hotspot interfaces appear first. Works completely offline.
     */
    fun getLocalIpv4Addresses(): List<NetworkAddress> {
        return try {
            val result = mutableListOf<NetworkAddress>()
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (networkInterface in interfaces) {
                if (!networkInterface.isUp || networkInterface.isLoopback || networkInterface.isVirtual) {
                    continue
                }
                val name = networkInterface.name ?: continue
                val addresses = Collections.list(networkInterface.inetAddresses)
                for (address in addresses) {
                    if (address !is Inet4Address || address.isLoopbackAddress || address.isLinkLocalAddress) {
                        continue
                    }
                    val ip = address.hostAddress ?: continue
                    val (label, priority) = classifyInterface(name, ip)
                    result.add(
                        NetworkAddress(
                            ip = ip,
                            interfaceName = name,
                            label = label,
                            priority = priority,
                        )
                    )
                }
            }
            result.sortedWith(compareBy<NetworkAddress> { it.priority }.thenBy { it.ip })
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun classifyInterface(name: String, ip: String): Pair<String, Int> {
        val lower = name.lowercase()
        return when {
            lower.startsWith("ap") || lower.startsWith("swlan") || lower.contains("softap") ->
                "Hotspot" to 0
            lower.startsWith("wlan") || lower.startsWith("wifi") ->
                if (ip.startsWith("192.168.43.") || ip.startsWith("192.168.137.")) {
                    "Hotspot" to 0
                } else {
                    "Wi-Fi" to 1
                }
            lower.startsWith("rndis") || lower.startsWith("usb") ->
                "USB Tethering" to 2
            lower.startsWith("eth") ->
                "Ethernet" to 2
            lower.startsWith("bt-pan") || lower.startsWith("bnep") ->
                "Bluetooth PAN" to 3
            lower.startsWith("tun") || lower.startsWith("ppp") ->
                "VPN / Tunnel" to 4
            lower.startsWith("rmnet") || lower.startsWith("ccmni") || lower.startsWith("pdp") ->
                "Mobile Data" to 5
            else -> name to 4
        }
    }

    /**
     * Picks the best LAN address (Wi-Fi / Hotspot / Ethernet / USB), avoiding
     * carrier cellular interfaces that other local devices cannot reach.
     */
    fun getPrimaryLanAddress(addresses: List<NetworkAddress>): NetworkAddress? {
        return addresses.firstOrNull { it.priority <= 3 }
    }
}

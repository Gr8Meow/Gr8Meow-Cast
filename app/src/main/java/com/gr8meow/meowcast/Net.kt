package com.gr8meow.meowcast

import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Collections

object Net {
    /** The phone's Wi-Fi (or hotspot) IPv4 address, or null if not on a local network. */
    fun localIp(): String? {
        return try {
            val all = Collections.list(NetworkInterface.getNetworkInterfaces() ?: return null)
            val okPrefixes = listOf("wlan", "swlan", "ap", "eth")
            val cands = all.filter { ni ->
                ni.isUp && !ni.isLoopback && okPrefixes.any { ni.name.startsWith(it) }
            }.sortedBy { if (it.name.startsWith("wlan")) 0 else 1 }
            for (ni in cands) {
                for (a in Collections.list(ni.inetAddresses)) {
                    if (a is Inet4Address && !a.isLoopbackAddress && a.isSiteLocalAddress) {
                        return a.hostAddress
                    }
                }
            }
            null
        } catch (e: Exception) {
            null
        }
    }
}

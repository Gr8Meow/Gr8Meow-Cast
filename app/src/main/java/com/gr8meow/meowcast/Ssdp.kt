package com.gr8meow.meowcast

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.net.URL
import javax.xml.parsers.DocumentBuilderFactory

/** Finds DLNA / UPnP media renderers (most smart TVs) on the local Wi-Fi. */
object Ssdp {

    suspend fun discover(context: Context, timeoutMs: Int = 4500): List<CastDevice> =
        withContext(Dispatchers.IO) {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val lock = wifi.createMulticastLock("meowcast")
            lock.setReferenceCounted(false)
            lock.acquire()

            val locations = LinkedHashSet<String>()
            val sock = DatagramSocket(null as java.net.SocketAddress?)
            try {
                sock.reuseAddress = true
                sock.bind(InetSocketAddress(0))
                sock.soTimeout = 700
                val group = InetAddress.getByName("239.255.255.250")
                val targets = listOf(
                    "urn:schemas-upnp-org:device:MediaRenderer:1",
                    "urn:schemas-upnp-org:service:AVTransport:1",
                    "upnp:rootdevice"
                )

                fun send() {
                    for (st in targets) {
                        val msg = "M-SEARCH * HTTP/1.1\r\n" +
                            "HOST: 239.255.255.250:1900\r\n" +
                            "MAN: \"ssdp:discover\"\r\n" +
                            "MX: 2\r\n" +
                            "ST: $st\r\n\r\n"
                        val b = msg.toByteArray()
                        try {
                            sock.send(DatagramPacket(b, b.size, group, 1900))
                        } catch (_: Exception) {
                        }
                    }
                }

                send()
                val start = System.currentTimeMillis()
                val end = start + timeoutMs
                var resent = false
                val buf = ByteArray(4096)
                while (System.currentTimeMillis() < end) {
                    if (!resent && System.currentTimeMillis() - start > timeoutMs / 2) {
                        send()
                        resent = true
                    }
                    try {
                        val p = DatagramPacket(buf, buf.size)
                        sock.receive(p)
                        val text = String(p.data, 0, p.length)
                        for (line in text.split("\r\n")) {
                            if (line.startsWith("location:", ignoreCase = true)) {
                                val v = line.substring(9).trim()
                                if (v.startsWith("http")) locations.add(v)
                            }
                        }
                    } catch (_: SocketTimeoutException) {
                    }
                }
            } finally {
                try { sock.close() } catch (_: Exception) {}
                try { lock.release() } catch (_: Exception) {}
            }

            coroutineScope {
                locations.map { loc -> async { describe(loc) } }.awaitAll()
            }.filterNotNull().distinctBy { it.usn }
        }

    private fun httpGet(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 2500
        c.readTimeout = 3000
        try {
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun describe(location: String): CastDevice? {
        return try {
            val xml = httpGet(location).trim()
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(InputSource(StringReader(xml)))
            val name = doc.getElementsByTagName("friendlyName").item(0)?.textContent?.trim()
                ?: "Unknown TV"
            val udn = doc.getElementsByTagName("UDN").item(0)?.textContent?.trim() ?: location
            val urlBase = doc.getElementsByTagName("URLBase").item(0)?.textContent?.trim()
            val base = URL(if (!urlBase.isNullOrEmpty()) urlBase else location)

            var avCtl: String? = null
            var avSvc: String? = null
            var rcCtl: String? = null
            var rcSvc: String? = null

            val services = doc.getElementsByTagName("service")
            for (i in 0 until services.length) {
                val s = services.item(i) as? Element ?: continue
                val type = s.getElementsByTagName("serviceType").item(0)?.textContent?.trim() ?: continue
                val ctl = s.getElementsByTagName("controlURL").item(0)?.textContent?.trim() ?: continue
                val abs = URL(base, ctl).toString()
                if (type.contains(":AVTransport:")) {
                    avCtl = abs; avSvc = type
                } else if (type.contains(":RenderingControl:")) {
                    rcCtl = abs; rcSvc = type
                }
            }
            if (avCtl == null || avSvc == null) null
            else CastDevice(name, location, udn, avCtl, avSvc, rcCtl, rcSvc)
        } catch (e: Exception) {
            null
        }
    }
}

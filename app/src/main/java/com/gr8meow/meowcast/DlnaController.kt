package com.gr8meow.meowcast

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Sends UPnP AVTransport / RenderingControl commands to a TV. All calls block: use on IO. */
class DlnaController(val device: CastDevice) {

    private fun esc(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun soap(control: String, service: String, action: String, args: String): String {
        val body = "<?xml version=\"1.0\" encoding=\"utf-8\"?>" +
            "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" " +
            "s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">" +
            "<s:Body><u:$action xmlns:u=\"$service\">$args</u:$action></s:Body></s:Envelope>"
        val c = URL(control).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 3000
            c.readTimeout = 7000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
            c.setRequestProperty("SOAPACTION", "\"$service#$action\"")
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw IOException("TV answered $code")
            return text
        } finally {
            c.disconnect()
        }
    }

    private fun av(action: String, args: String) =
        soap(device.avControl, device.avService, action, "<InstanceID>0</InstanceID>$args")

    private fun tag(xml: String, name: String): String? =
        Regex("<$name>(.*?)</$name>", RegexOption.DOT_MATCHES_ALL).find(xml)?.groupValues?.get(1)?.trim()

    private fun parseTime(s: String?): Int {
        if (s == null) return 0
        val p = s.trim().substringBefore('.').split(":")
        if (p.size != 3) return 0
        return try {
            p[0].toInt() * 3600 + p[1].toInt() * 60 + p[2].toInt()
        } catch (e: Exception) {
            0
        }
    }

    private fun fmt(sec: Int): String =
        String.format("%02d:%02d:%02d", sec / 3600, (sec % 3600) / 60, sec % 60)

    fun setUri(url: String, title: String, mime: String, kind: Kind) {
        val cls = when (kind) {
            Kind.VIDEO -> "object.item.videoItem"
            Kind.AUDIO -> "object.item.audioItem.musicTrack"
            Kind.IMAGE -> "object.item.imageItem.photo"
        }
        val didl = "<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" " +
            "xmlns:dc=\"http://purl.org/dc/elements/1.1/\" " +
            "xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\">" +
            "<item id=\"0\" parentID=\"-1\" restricted=\"1\">" +
            "<dc:title>${esc(title)}</dc:title>" +
            "<upnp:class>$cls</upnp:class>" +
            "<res protocolInfo=\"http-get:*:$mime:*\">${esc(url)}</res>" +
            "</item></DIDL-Lite>"
        av(
            "SetAVTransportURI",
            "<CurrentURI>${esc(url)}</CurrentURI><CurrentURIMetaData>${esc(didl)}</CurrentURIMetaData>"
        )
    }

    fun play() { av("Play", "<Speed>1</Speed>") }
    fun pause() { av("Pause", "") }
    fun stop() { av("Stop", "") }
    fun seek(sec: Int) { av("Seek", "<Unit>REL_TIME</Unit><Target>${fmt(sec)}</Target>") }

    /** Returns e.g. PLAYING, PAUSED_PLAYBACK, STOPPED, TRANSITIONING, NO_MEDIA_PRESENT */
    fun state(): String {
        val r = av("GetTransportInfo", "")
        return tag(r, "CurrentTransportState") ?: ""
    }

    /** Returns (position seconds, duration seconds). */
    fun position(): Pair<Int, Int> {
        val r = av("GetPositionInfo", "")
        return Pair(parseTime(tag(r, "RelTime")), parseTime(tag(r, "TrackDuration")))
    }

    fun setVolume(v: Int) {
        val ctl = device.rcControl ?: return
        val svc = device.rcService ?: return
        soap(
            ctl, svc, "SetVolume",
            "<InstanceID>0</InstanceID><Channel>Master</Channel><DesiredVolume>${v.coerceIn(0, 100)}</DesiredVolume>"
        )
    }

    fun getVolume(): Int? {
        val ctl = device.rcControl ?: return null
        val svc = device.rcService ?: return null
        val r = soap(ctl, svc, "GetVolume", "<InstanceID>0</InstanceID><Channel>Master</Channel>")
        return tag(r, "CurrentVolume")?.toIntOrNull()
    }
}

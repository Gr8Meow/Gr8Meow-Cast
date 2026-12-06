package com.gr8meow.meowcast

import android.content.ContentResolver
import android.os.ParcelFileDescriptor
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoHTTPD.IHTTPSession
import fi.iki.elonen.NanoHTTPD.Response
import fi.iki.elonen.NanoHTTPD.Response.Status
import java.io.FileInputStream
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap

/** Tiny HTTP server that lets the TV pull the phone's files (with Range support for seeking). */
class MediaServer(
    private val resolver: ContentResolver,
    port: Int,
    private val registry: ConcurrentHashMap<Int, MediaEntry>
) : NanoHTTPD(port) {

    private class RangeStream(
        private val inp: FileInputStream,
        private val pfd: ParcelFileDescriptor,
        private var remaining: Long
    ) : InputStream() {
        override fun read(): Int {
            if (remaining <= 0) return -1
            val r = inp.read()
            if (r >= 0) remaining--
            return r
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (remaining <= 0) return -1
            val n = inp.read(b, off, minOf(len.toLong(), remaining).toInt())
            if (n > 0) remaining -= n
            return n
        }

        override fun close() {
            try { inp.close() } catch (_: Exception) {}
            try { pfd.close() } catch (_: Exception) {}
        }
    }

    private fun notFound(): Response =
        NanoHTTPD.newFixedLengthResponse(Status.NOT_FOUND, NanoHTTPD.MIME_PLAINTEXT, "Not found")

    private fun cors(r: Response): Response {
        r.addHeader("Access-Control-Allow-Origin", "*")
        r.addHeader("Access-Control-Allow-Headers", "Range, Content-Type")
        r.addHeader("Access-Control-Allow-Methods", "GET, HEAD, OPTIONS")
        r.addHeader("Access-Control-Expose-Headers", "Content-Range, Accept-Ranges, Content-Length")
        return r
    }

    override fun serve(session: IHTTPSession): Response = cors(serveInner(session))

    private fun serveInner(session: IHTTPSession): Response {
        if (session.method == NanoHTTPD.Method.OPTIONS) {
            return NanoHTTPD.newFixedLengthResponse(Status.OK, NanoHTTPD.MIME_PLAINTEXT, "")
        }
        val parts = session.uri.split("/").filter { it.isNotEmpty() }
        if (parts.size < 2 || parts[0] != "m") return notFound()
        val entry = parts[1].toIntOrNull()?.let { registry[it] } ?: return notFound()

        val pfd = try {
            resolver.openFileDescriptor(entry.uri, "r")
        } catch (e: Exception) {
            null
        } ?: return notFound()

        var total = pfd.statSize
        if (total < 0) total = entry.size
        if (total <= 0) {
            // Size unknown: stream it without range support.
            val s = FileInputStream(pfd.fileDescriptor)
            val r = NanoHTTPD.newChunkedResponse(Status.OK, entry.mime, object : InputStream() {
                override fun read(): Int = s.read()
                override fun read(b: ByteArray, off: Int, len: Int): Int = s.read(b, off, len)
                override fun close() {
                    try { s.close() } catch (_: Exception) {}
                    try { pfd.close() } catch (_: Exception) {}
                }
            })
            return r
        }

        var start = 0L
        var end = total - 1
        var partial = false
        val range = session.headers["range"]
        if (range != null && range.startsWith("bytes=")) {
            val spec = range.substring(6).split(",")[0].trim()
            val dash = spec.indexOf('-')
            if (dash >= 0) {
                val a = spec.substring(0, dash)
                val b = spec.substring(dash + 1)
                if (a.isEmpty()) {
                    val n = b.toLongOrNull() ?: 0L
                    start = maxOf(0L, total - n)
                } else {
                    start = a.toLongOrNull() ?: 0L
                    if (b.isNotEmpty()) end = minOf(b.toLongOrNull() ?: end, total - 1)
                }
                partial = true
            }
        }
        if (start >= total || end < start) {
            try { pfd.close() } catch (_: Exception) {}
            val r = NanoHTTPD.newFixedLengthResponse(Status.RANGE_NOT_SATISFIABLE, NanoHTTPD.MIME_PLAINTEXT, "")
            r.addHeader("Content-Range", "bytes */$total")
            return r
        }

        val fis = FileInputStream(pfd.fileDescriptor)
        try {
            fis.channel.position(start)
        } catch (e: Exception) {
            try { fis.skip(start) } catch (_: Exception) {}
        }
        val len = end - start + 1
        val resp = NanoHTTPD.newFixedLengthResponse(
            if (partial) Status.PARTIAL_CONTENT else Status.OK,
            entry.mime,
            RangeStream(fis, pfd, len),
            len
        )
        resp.addHeader("Accept-Ranges", "bytes")
        if (partial) resp.addHeader("Content-Range", "bytes $start-$end/$total")
        resp.addHeader("transferMode.dlna.org", if (entry.kind == Kind.IMAGE) "Interactive" else "Streaming")
        resp.addHeader(
            "contentFeatures.dlna.org",
            "DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000"
        )
        return resp
    }
}

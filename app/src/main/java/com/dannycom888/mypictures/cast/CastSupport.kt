package com.dannycom888.mypictures.cast

import android.content.Context
import android.net.Uri
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionProvider
import java.io.BufferedInputStream
import java.io.FileInputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import kotlin.concurrent.thread

/** Cast options: Default Media Receiver, no custom receiver app needed. */
class CastOptionsProvider : OptionsProvider {
    override fun getCastOptions(context: Context): CastOptions =
        CastOptions.Builder()
            .setReceiverApplicationId(
                CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID
            )
            .build()

    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider>? = null
}

/**
 * Tiny local HTTP server that serves exactly ONE media item at a time —
 * the item the user is currently viewing — so the TV's Default Media
 * Receiver can pull it over the home WiFi. Supports HTTP Range so
 * video seeking works. Binds on the LAN only in practice (the phone's
 * WiFi address), serves nothing else, and stops with the viewer.
 */
class CastHttpServer(private val context: Context) {
    @Volatile private var currentUri: Uri? = null
    @Volatile private var currentMime: String = "application/octet-stream"
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var running = false

    val port: Int get() = serverSocket?.localPort ?: -1

    fun serve(itemUri: Uri, mime: String) {
        currentUri = itemUri
        currentMime = mime
        if (running) return
        running = true
        thread(name = "cast-http", isDaemon = true) {
            try {
                val socket = ServerSocket(0)
                serverSocket = socket
                while (running) {
                    val client = try { socket.accept() } catch (e: Exception) { break }
                    thread(isDaemon = true) { handle(client) }
                }
            } catch (e: Exception) {
                // Port/bind failure: casting load will fail visibly, no fake success.
            }
        }
        // Give the socket a moment to bind before the caller builds the URL.
        var waited = 0
        while (serverSocket == null && waited < 1000) { Thread.sleep(20); waited += 20 }
    }

    private fun handle(client: java.net.Socket) {
        client.use { sock ->
            val input = BufferedInputStream(sock.getInputStream())
            val requestLine = readLine(input) ?: return
            var rangeHeader: String? = null
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                if (line.startsWith("Range:", ignoreCase = true)) {
                    rangeHeader = line.substringAfter(':').trim()
                }
            }
            if (!requestLine.startsWith("GET")) return
            val uri = currentUri ?: run {
                writeStatus(sock.getOutputStream(), 404, "Not Found", 0, currentMime, null)
                return
            }
            val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            if (pfd == null) {
                writeStatus(sock.getOutputStream(), 404, "Not Found", 0, currentMime, null)
                return
            }
            pfd.use {
                val total = it.statSize
                var start = 0L
                var end = total - 1
                var partial = false
                if (rangeHeader != null && total > 0) {
                    val m = Regex("bytes=(\\d*)-(\\d*)").find(rangeHeader)
                    if (m != null) {
                        val s = m.groupValues[1]
                        val e = m.groupValues[2]
                        if (s.isNotEmpty()) start = s.toLong()
                        if (e.isNotEmpty()) end = minOf(e.toLong(), total - 1)
                        partial = true
                    }
                }
                val length = if (total > 0) (end - start + 1) else -1
                val out = sock.getOutputStream()
                val rangeValue = if (partial && total > 0) "bytes $start-$end/$total" else null
                writeStatus(
                    out,
                    if (partial) 206 else 200,
                    if (partial) "Partial Content" else "OK",
                    length, currentMime, rangeValue,
                )
                FileInputStream(it.fileDescriptor).use { fis ->
                    fis.channel.position(start)
                    val buffer = ByteArray(64 * 1024)
                    var remaining = if (length >= 0) length else Long.MAX_VALUE
                    while (remaining > 0) {
                        val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                        val read = fis.read(buffer, 0, toRead)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        remaining -= read
                    }
                    out.flush()
                }
            }
        }
    }

    private fun writeStatus(
        out: OutputStream, code: Int, text: String,
        length: Long, mime: String, range: String?,
    ) {
        val sb = StringBuilder()
        sb.append("HTTP/1.1 $code $text\r\n")
        sb.append("Content-Type: $mime\r\n")
        if (length >= 0) sb.append("Content-Length: $length\r\n")
        sb.append("Accept-Ranges: bytes\r\n")
        if (range != null) sb.append("Content-Range: $range\r\n")
        sb.append("Connection: close\r\n\r\n")
        out.write(sb.toString().toByteArray(Charsets.US_ASCII))
    }

    private fun readLine(input: BufferedInputStream): String? {
        val sb = StringBuilder()
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) return if (sb.isEmpty()) null else sb.toString()
            if (prev == '\r'.code && b == '\n'.code) {
                return sb.substring(0, sb.length - 1)
            }
            sb.append(b.toChar())
            prev = b
        }
    }

    fun stop() {
        running = false
        try { serverSocket?.close() } catch (e: Exception) { /* already closed */ }
        serverSocket = null
    }

    companion object {
        /** First non-loopback IPv4 address (the WiFi LAN address), or null. */
        fun lanIpAddress(): String? {
            try {
                for (iface in NetworkInterface.getNetworkInterfaces()) {
                    if (!iface.isUp || iface.isLoopback) continue
                    for (addr in iface.inetAddresses) {
                        if (addr is Inet4Address && !addr.isLoopbackAddress) {
                            return addr.hostAddress
                        }
                    }
                }
            } catch (e: Exception) { /* no network */ }
            return null
        }
    }
}

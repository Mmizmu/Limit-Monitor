package com.personal.limitmonitor

import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore

// Temporary loopback bridge to Android DNS. The official client performs TLS.
class Resolver : Closeable {
    private val server = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
    private val threads = Executors.newCachedThreadPool()
    private val slots = Semaphore(8)
    private val clients = ConcurrentHashMap.newKeySet<Socket>()
    val url = "http://127.0.0.1:" + server.localPort

    init {
        threads.execute {
            while (!server.isClosed) {
                val socket = try { server.accept() } catch (_: IOException) { break }
                if (!slots.tryAcquire()) {
                    socket.close()
                    continue
                }
                clients.add(socket)
                try {
                    threads.execute {
                        try { socket.use { forward(it) } }
                        catch (_: IOException) { /* peer disconnected */ }
                        finally { clients.remove(socket); slots.release() }
                    }
                } catch (_: java.util.concurrent.RejectedExecutionException) {
                    socket.close()
                    break
                }
            }
        }
    }

    private fun forward(local: Socket) {
        local.soTimeout = 5000
        val input = local.getInputStream()
        val header = StringBuilder()
        while (!header.endsWith("\r\n\r\n")) {
            if (header.length >= 4096) return
            val n = input.read()
            if (n < 0) return
            header.append(n.toChar())
        }
        val line = header.toString().substringBefore("\r\n")
        val host = connectHost(line) ?: return
        local.soTimeout = 30000
        val upstream = InetAddress.getAllByName(host).firstNotNullOfOrNull { ip ->
            val s = Socket()
            try { s.connect(InetSocketAddress(ip, 443), 4000); s }
            catch (_: IOException) { s.close(); null }
        } ?: return
        upstream.use { remote ->
            clients.add(remote)
            try {
                if (server.isClosed) return
                remote.soTimeout = 30000
                local.getOutputStream().write("HTTP/1.1 200 Connection established\r\n\r\n".toByteArray())
                threads.execute {
                    runCatching { input.copyTo(remote.getOutputStream()); remote.shutdownOutput() }
                }
                remote.getInputStream().copyTo(local.getOutputStream())
            } catch (_: java.util.concurrent.RejectedExecutionException) {
                // Shutdown raced the connection.
            } finally { clients.remove(remote) }
        }
    }

    override fun close() {
        server.close()
        threads.shutdownNow()
        clients.forEach { runCatching { it.close() } }
    }
}

internal fun connectHost(line: String): String? = when (line) {
    "CONNECT auth.openai.com:443 HTTP/1.1", "CONNECT auth.openai.com:443 HTTP/1.0" -> "auth.openai.com"
    "CONNECT chatgpt.com:443 HTTP/1.1", "CONNECT chatgpt.com:443 HTTP/1.0" -> "chatgpt.com"
    else -> null
}

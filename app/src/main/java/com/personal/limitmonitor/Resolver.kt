package com.personal.limitmonitor

import java.net.*
import java.io.*
import java.util.concurrent.Executors

// The Linux client cannot use Android's system resolver. Forward only TLS bytes
// for the two official hosts, without decrypting or recording their traffic.
class Resolver : Closeable {
    private val server = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
    private val threads = Executors.newCachedThreadPool()
    val url = "http://127.0.0.1:"+server.localPort
    init {
        threads.execute {
            while(!server.isClosed) {
                val socket = try { server.accept() } catch(_:IOException) { break }
                threads.execute { runCatching { forward(socket) } }
            }
        }
    }
    private fun forward(socket:Socket) = socket.use { local ->
        local.soTimeout=30000
        val input = local.getInputStream()
        val header=StringBuilder()
        while(!header.endsWith("\r\n\r\n") && header.length<4096) {
            val n=input.read()
            if(n<0) return@use
            header.append(n.toChar())
        }
        val host=header.toString().substringBefore("\r\n").substringAfter("CONNECT ").substringBefore(":443 ")
        require(host in setOf("auth.openai.com","chatgpt.com"))
        val upstream = InetAddress.getAllByName(host).firstNotNullOfOrNull { ip ->
            val s = Socket()
            try { s.connect(InetSocketAddress(ip,443),4000); s } catch(_:IOException) { s.close(); null }
        } ?: throw IOException()
        upstream.use { remote ->
            remote.soTimeout=30000
            local.getOutputStream().write("HTTP/1.1 200 Connection established\r\n\r\n".toByteArray())
            threads.execute { runCatching { input.copyTo(remote.getOutputStream()); remote.shutdownOutput() } }
            remote.getInputStream().copyTo(local.getOutputStream())
        }
    }
    override fun close() { server.close(); threads.shutdownNow() }
}

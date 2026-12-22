package com.personal.limitmonitor

import org.junit.Assert.*
import org.junit.Test

class ResolverTest {
    @Test fun permitsOfficialTlsDestinations() {
        for (host in listOf("auth.openai.com", "chatgpt.com")) {
            assertEquals(host, connectHost("CONNECT $host:443 HTTP/1.1"))
        }
    }

    @Test fun rejectsOtherHostsPortsAndMethods() {
        for (line in listOf("CONNECT example.org:443 HTTP/1.1", "CONNECT chatgpt.com:80 HTTP/1.1",
            "GET auth.openai.com:443 HTTP/1.1", "CONNECT chatgpt.com.example.org:443 HTTP/1.1")) {
            assertNull(connectHost(line))
        }
    }
}

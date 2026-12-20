package com.v2ray.ang.handler

import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

class ExitIpServicesTest {
    /** A service in the "Russian sites directly" list answers with the real address through any server. */
    @Test
    fun exitServicesAreNotInDirectDefaults() {
        NetProbe.EXIT_IP_SERVICES.forEach { url ->
            val host = URI(url).host
            val hit = DirectSites.DEFAULTS.firstOrNull { host == it || host.endsWith(".$it") }
            assertTrue("$host is routed directly by $hit", hit == null)
            assertTrue("$host is a Russian zone", !host.endsWith(".ru"))
        }
    }

    @Test
    fun exitServicesExist() {
        assertTrue(NetProbe.EXIT_IP_SERVICES.size >= 2)
    }
}

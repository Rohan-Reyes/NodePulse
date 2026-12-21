package site.atensystems.m700hub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import site.atensystems.m700hub.data.STOP_BLOCKED_UNITS
import site.atensystems.m700hub.data.ServiceLink
import site.atensystems.m700hub.data.resolveUrl

class HubModelsTest {
    @Test
    fun stopBlockedUnitsContainCriticalServices() {
        assertTrue("ssh" in STOP_BLOCKED_UNITS)
        assertTrue("tailscaled" in STOP_BLOCKED_UNITS)
        assertTrue("nginx" in STOP_BLOCKED_UNITS)
        assertTrue("pi-hub-status" in STOP_BLOCKED_UNITS)
    }

    @Test
    fun resolveUrlPrefersTunnelPublicWhenOnTunnel() {
        val link = ServiceLink(port = 8085, public = "https://nas.aten-systems.site")
        assertEquals("https://nas.aten-systems.site", link.resolveUrl("https://hub.example", isTunnel = true))
        assertEquals("http://192.168.100.22:8085/", link.resolveUrl("http://192.168.100.22", isTunnel = false))
    }

    @Test
    fun resolveUrlHandlesRelativePath() {
        val link = ServiceLink(path = "/speedtest/")
        assertEquals("http://192.168.100.22/speedtest/", link.resolveUrl("http://192.168.100.22", isTunnel = false))
    }
}

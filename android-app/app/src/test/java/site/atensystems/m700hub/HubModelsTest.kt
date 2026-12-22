package site.atensystems.m700hub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import site.atensystems.m700hub.data.HubSnapshot
import site.atensystems.m700hub.data.LanAlarmState
import site.atensystems.m700hub.data.STOP_BLOCKED_UNITS
import site.atensystems.m700hub.data.monitorState
import site.atensystems.m700hub.data.ServiceItem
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

    @Test
    fun monitorStateCoversLinkAndInternetFaults() {
        fun state(a: LanAlarmState?) = HubSnapshot(lanAlarm = a).monitorState()
        assertEquals("up", state(null))
        assertEquals("up", state(LanAlarmState(internet = true)))
        assertEquals("up", state(LanAlarmState(internet = null)))
        assertEquals("offline", state(LanAlarmState(internet = false)))
        assertEquals("slow", state(LanAlarmState(state = "slow", internet = true)))
        assertEquals("slow", state(LanAlarmState(state = "down", internet = false)))
    }

    @Test
    fun standbyServicesAreNotFaults() {
        assertEquals(false, ServiceItem(active = "inactive", standby = true).isFault)
        assertEquals(true, ServiceItem(active = "inactive").isFault)
        assertEquals(true, ServiceItem(active = "failed").isFault)
        assertEquals(false, ServiceItem(active = "active").isFault)
    }
}

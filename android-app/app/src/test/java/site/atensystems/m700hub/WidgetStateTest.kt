package site.atensystems.m700hub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import site.atensystems.m700hub.data.*
import site.atensystems.m700hub.widget.*

class WidgetStateTest {
    private val up = ServiceItem(name = "NAS", active = "active")
    private val down = ServiceItem(name = "VERS", active = "failed")
    private val tv = ServiceItem(name = "TV", active = "inactive", standby = true)
    private fun state(alarm: LanAlarmState? = LanAlarmState(), vararg s: ServiceItem, route: RouteKind = RouteKind.LAN) =
        HubSnapshot(lanAlarm = alarm, services = s.toList()).toWidgetState(route, 1000L)

    @Test fun standbyIsNotAFault() {
        val s = state(LanAlarmState(), up, tv)
        assertEquals(Health.OK, s.health)
        assertEquals("All healthy", s.headline)
        assertEquals(1, s.servicesTotal)
        assertEquals(1, s.standby)
    }

    @Test fun faultsAreNamedOrCounted() {
        assertEquals("VERS down", state(LanAlarmState(), up, down).headline)
        assertEquals("2 services down", state(LanAlarmState(), down, down.copy(name = "X")).headline)
        assertEquals(Health.WARN, state(LanAlarmState(), down).health)
    }

    @Test fun networkFaults() {
        assertEquals("LAN down", state(LanAlarmState(state = "down")).headline)
        assertEquals(Health.DOWN, state(LanAlarmState(state = "down")).health)
        assertEquals("LAN slow", state(LanAlarmState(state = "slow")).headline)
        assertEquals("No internet", state(LanAlarmState(internet = false)).headline)
    }

    @Test fun outageKeepsLastReadingButBlocksControls() {
        val s = state(LanAlarmState(), up).unreachable(5000L)
        assertEquals("Unreachable", s.headline)
        assertEquals(1000L, s.readAt)
        assertEquals(5000L, s.checkedAt)
        assertFalse(s.canControl)
    }

    @Test fun readOnlyRouteBlocksControls() {
        assertTrue(state(LanAlarmState()).canControl)
        assertFalse(state(LanAlarmState(), route = RouteKind.TUNNEL).canControl)
    }

    @Test fun missingReadingsStayUnknown() {
        val s = state(alarm = null)
        assertNull(s.alarmOn)
        assertNull(s.piholeOn)
        assertNull(s.memPct)
        assertEquals(Health.UNKNOWN, WidgetState().health)
    }
}

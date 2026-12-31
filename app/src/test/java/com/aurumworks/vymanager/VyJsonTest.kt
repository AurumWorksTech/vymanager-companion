package com.aurumworks.vymanager

import com.aurumworks.vymanager.data.VyApi
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VyJsonTest {
    @Test
    fun normalizesUrl() {
        assertEquals("https://vymanager.example.com", VyApi.normalizeBaseUrl("vymanager.example.com/"))
        assertEquals("http://10.0.0.5:3000", VyApi.normalizeBaseUrl(" http://10.0.0.5:3000/ "))
        assertEquals("https://a.example", VyApi.normalizeBaseUrl("https://a.example"))
    }

    @Test
    fun parsesSitesAndInstances() {
        val sites = VyApi.parseSites(
            JSONArray("""[{"id":"s1","name":"Home","description":"lab","role":"ADMIN"}]""")
        )
        assertEquals(1, sites.size)
        assertEquals("Home", sites[0].name)
        assertEquals("ADMIN", sites[0].role)

        val instances = VyApi.parseInstances(
            JSONArray(
                """[{"id":"i1","site_id":"s1","name":"edge","host":"10.0.0.1","port":443,"protocol":"https","vyos_version":"1.5","is_active":true}]"""
            )
        )
        assertEquals(1, instances.size)
        assertEquals("edge", instances[0].name)
        assertEquals(443, instances[0].port)
        assertTrue(instances[0].active)
    }

    @Test
    fun parsesSystemInfo() {
        val info = VyApi.parseSystemInfo(
            JSONObject(
                """{"instance_id":"i1","instance_name":"edge","site_name":"Home","vyos_version":"1.5","connection_host":"10.0.0.1","connected":true}"""
            )
        )
        assertTrue(info.connected)
        assertEquals("1.5", info.vyosVersion)
        assertEquals("edge", info.instanceName)
    }

    @Test
    fun parsesInterfacesAndCounters() {
        val interfaces = VyApi.parseInterfaces(
            JSONObject(
                """{"interfaces":[{"name":"eth0","type":"ethernet","description":"WAN"}],"total":1}"""
            )
        )
        assertEquals(1, interfaces.interfaces.size)
        assertEquals("WAN", interfaces.interfaces[0].description)

        val counters = VyApi.parseCounters(
            JSONObject(
                """{"interfaces":[{"interface":"eth0","rx_packets":10,"rx_bytes":1024,"tx_packets":4,"tx_bytes":2048,"rx_dropped":0,"tx_dropped":0,"rx_errors":0,"tx_errors":0}],"total":1}"""
            )
        )
        assertEquals(1, counters.size)
        assertEquals(1024L, counters[0].rxBytes)
        assertEquals(2048L, counters[0].txBytes)
    }

    @Test
    fun parsesSensorsAndPower() {
        val sensors = VyApi.parseSensors(
            JSONObject(
                """{"sensors":[{"name":"CPU","value":"52.0C","status":"ok","high":"80","critical":"100"}],"error":null}"""
            )
        )
        assertEquals(1, sensors.sensors.size)
        assertEquals("52.0C", sensors.sensors[0].value)
        assertEquals("100", sensors.sensors[0].critical)

        val power = VyApi.parsePower(
            JSONObject(
                """{"scheduled":true,"action_type":"reboot","scheduled_time":"2026-12-31T20:00:00Z","scheduled_by_name":"cameron","cancelled":false}"""
            )
        )
        assertTrue(power.scheduled)
        assertEquals("reboot", power.actionType)
        assertFalse(power.cancelled)
    }
}

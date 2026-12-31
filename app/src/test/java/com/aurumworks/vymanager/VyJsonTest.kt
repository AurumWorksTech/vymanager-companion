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

    @Test
    fun parsesHealthPayload() {
        val health = VyApi.parseHealth(
            JSONObject(
                """{"memory":{"total":"11.4 GB","used":"1.0 GB","free":"10.4 GB"},"version":{"version":"2026.11","hardware_vendor":"Tianbei","hardware_model":"N1 PRO","release_train":"scutum"},"disk":[{"filesystem":"/dev/sda3","size":"234 GB","used":"43 GB","available":"191 GB","use_percent":"20%"}],"load":{"uptime":"2w 4d","load_1min":8.0,"load_5min":6.5,"load_15min":3.2}}"""
            )
        )
        assertEquals("2026.11", health.version)
        assertEquals("Tianbei N1 PRO", "${health.hardwareVendor} ${health.hardwareModel}")
        assertEquals(8.0, health.load1!!, 0.01)
        assertEquals("11.4 GB", health.memoryTotal)
        assertEquals(1, health.disks.size)
        assertEquals("20%", health.disks[0].usePercent)
    }

    @Test
    fun parsesWireGuardConfigAndStatus() {
        val interfaces = VyApi.parseWireGuard(
            JSONObject(
                """{"interfaces":[{"name":"wg0","description":"WG","addresses":["10.0.0.1/24"],"port":"51820","disabled":false,"peer_count":1,"peers":[{"name":"laptop","public_key":"abc","allowed_ips":["10.0.0.2/32"],"address":"203.0.113.5","port":"51820","disabled":false}]}],"total":1}"""
            )
        )
        assertEquals(1, interfaces.size)
        assertEquals("wg0", interfaces[0].name)
        assertEquals("203.0.113.5:51820", interfaces[0].peers[0].endpoint)
        assertEquals("10.0.0.2/32", interfaces[0].peers[0].allowedIps[0])

        val status = VyApi.parseWireGuardStatus(
            JSONObject(
                """{"success":true,"data":{"interface":"wg0","peers":{"abc":{"public_key":"abc","latest_handshake":"2 minutes ago","latest_handshake_seconds":120,"transfer_rx":"1.2 MiB","transfer_tx":"3.4 MiB","endpoint":"203.0.113.5:51820"}}}}"""
            )
        )
        assertEquals(1, status.size)
        assertEquals(120L, status["abc"]!!.handshakeSeconds)
        assertEquals("3.4 MiB", status["abc"]!!.transferTx)
    }

    @Test
    fun parsesDhcpAndFirewall() {
        val leases = VyApi.parseDhcp(
            JSONObject(
                """{"leases":[{"ip_address":"10.0.0.50","mac_address":"aa:bb:cc:dd:ee:ff","state":"active","lease_start":"x","lease_expiration":"y","remaining":"1h","pool":"LAN","hostname":"phone","origin":"local"}],"total":1}"""
            )
        )
        assertEquals(1, leases.size)
        assertEquals("phone", leases[0].hostname)
        assertEquals("LAN", leases[0].pool)

        val rules = VyApi.parseFirewall(
            JSONObject(
                """{"rules":[{"family":"ipv4","chain":"forward","custom":false,"rule":"10","action":"accept","packets":1234,"bytes":5678}]}"""
            )
        )
        assertEquals(1, rules.size)
        assertEquals(1234L, rules[0].packets)
        assertEquals("forward", rules[0].chain)
    }
}

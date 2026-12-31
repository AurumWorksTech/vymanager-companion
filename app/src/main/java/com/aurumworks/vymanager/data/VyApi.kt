package com.aurumworks.vymanager.data

import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class VyApiException(val code: Int, message: String) : IOException(message)

data class Site(
    val id: String,
    val name: String,
    val description: String? = null,
    val role: String? = null,
)

data class VyInstance(
    val id: String,
    val siteId: String,
    val name: String,
    val description: String? = null,
    val host: String? = null,
    val port: Int? = null,
    val protocol: String? = null,
    val vyosVersion: String? = null,
    val active: Boolean = true,
)

data class SystemInfo(
    val instanceId: String,
    val instanceName: String,
    val siteName: String,
    val vyosVersion: String,
    val connectionHost: String,
    val connected: Boolean,
)

data class VyInterface(
    val name: String,
    val type: String,
    val description: String? = null,
)

data class InterfaceCounter(
    val interfaceName: String,
    val rxPackets: Long,
    val rxBytes: Long,
    val txPackets: Long,
    val txBytes: Long,
    val rxDropped: Long,
    val txDropped: Long,
    val rxErrors: Long,
    val txErrors: Long,
)

data class HardwareSensor(
    val name: String,
    val value: String,
    val status: String = "ok",
    val high: String? = null,
    val critical: String? = null,
)

data class SensorReading(
    val sensors: List<HardwareSensor>,
    val error: String? = null,
)

data class PowerStatus(
    val scheduled: Boolean = false,
    val actionType: String? = null,
    val scheduledTime: String? = null,
    val scheduledBy: String? = null,
    val cancelled: Boolean = false,
)

data class InterfacesPayload(
    val interfaces: List<VyInterface>,
    val total: Int,
)

data class DiskUsage(
    val filesystem: String,
    val size: String?,
    val used: String?,
    val available: String?,
    val usePercent: String?,
)

data class SystemHealth(
    val version: String? = null,
    val hardwareVendor: String? = null,
    val hardwareModel: String? = null,
    val releaseTrain: String? = null,
    val uptime: String? = null,
    val load1: Double? = null,
    val load5: Double? = null,
    val load15: Double? = null,
    val memoryTotal: String? = null,
    val memoryUsed: String? = null,
    val memoryFree: String? = null,
    val disks: List<DiskUsage> = emptyList(),
)

data class WireGuardPeer(
    val name: String,
    val publicKey: String? = null,
    val allowedIps: List<String> = emptyList(),
    val endpoint: String? = null,
    val description: String? = null,
    val disabled: Boolean = false,
    val persistentKeepalive: String? = null,
)

data class WireGuardPeerStatus(
    val publicKey: String? = null,
    val latestHandshake: String? = null,
    val handshakeSeconds: Long? = null,
    val transferRx: String? = null,
    val transferTx: String? = null,
    val endpoint: String? = null,
)

data class WireGuardInterface(
    val name: String,
    val description: String? = null,
    val addresses: List<String> = emptyList(),
    val port: String? = null,
    val disabled: Boolean = false,
    val peerCount: Int = 0,
    val peers: List<WireGuardPeer> = emptyList(),
    val livePeers: Map<String, WireGuardPeerStatus> = emptyMap(),
    val statusError: String? = null,
)

data class DhcpLease(
    val ipAddress: String,
    val macAddress: String,
    val state: String,
    val leaseStart: String? = null,
    val leaseExpiration: String? = null,
    val remaining: String? = null,
    val pool: String? = null,
    val hostname: String? = null,
    val origin: String? = null,
)

data class FirewallRuleCounter(
    val family: String,
    val chain: String,
    val custom: Boolean,
    val rule: String,
    val action: String,
    val packets: Long,
    val bytes: Long,
)

class VyApi(
    rawBaseUrl: String,
    private val token: String,
    private val client: OkHttpClient = defaultClient,
) {
    val baseUrl: String = normalizeBaseUrl(rawBaseUrl)

    private var apiBase: String = baseUrl

    fun sites(): List<Site> {
        return try {
            parseSites(getArray("/session/sites"))
        } catch (e: VyApiException) {
            // A reverse-proxied VyManager serves the API under /api; the
            // backend port (8000) serves it at the root. The frontend can also
            // answer an unknown path with its HTML shell (HTTP 200), which
            // surfaces here as "not JSON" rather than 404, so probe once on
            // both 404 and a non-JSON response.
            if ((e.code == 404 || e.code == 0) && !apiBase.endsWith("/api")) {
                apiBase = "$baseUrl/api"
                parseSites(getArray("/session/sites"))
            } else {
                throw e
            }
        }
    }

    fun instances(siteId: String): List<VyInstance> =
        parseInstances(getArray("/session/sites/${encode(siteId)}/instances"))

    fun systemInfo(instanceId: String): SystemInfo =
        parseSystemInfo(getObject("/vyos/system/info", instanceId))

    fun interfaces(instanceId: String): InterfacesPayload =
        parseInterfaces(getObject("/vyos/show/all-interfaces", instanceId))

    fun interfaceCounters(instanceId: String): List<InterfaceCounter> =
        parseCounters(getObject("/vyos/show/interface-counters", instanceId))

    fun sensors(instanceId: String): SensorReading =
        parseSensors(getObject("/vyos/show/hardware-sensors", instanceId))

    fun powerStatus(instanceId: String): PowerStatus =
        parsePower(getObject("/vyos/power/status", instanceId))

    fun wireGuard(instanceId: String): List<WireGuardInterface> {
        val raw = parseWireGuard(getObject("/vyos/vpn/wireguard/config", instanceId))
        return raw.map { iface ->
            val result = runCatching {
                parseWireGuardStatus(
                    getObject("/vyos/vpn/wireguard/interface/${encode(iface.name)}/status", instanceId)
                )
            }
            val live = result.getOrDefault(emptyMap())
            iface.copy(
                livePeers = live,
                statusError = result.exceptionOrNull()?.message,
            )
        }
    }

    fun dhcpLeases(instanceId: String): List<DhcpLease> =
        parseDhcp(getObject("/vyos/dhcp-server/leases", instanceId))

    fun firewallStatistics(instanceId: String): List<FirewallRuleCounter> =
        parseFirewall(getObject("/vyos/show/firewall-statistics", instanceId))

    fun healthStream(instanceId: String): Call {
        val req = Request.Builder()
            .url("$apiBase/vyos/show/stream?interest=system-info")
            .header("Authorization", "Bearer $token")
            .header("Accept", "text/event-stream")
            .header("X-VyOS-Instance-Id", instanceId)
            .build()
        return streamClient.newCall(req)
    }

    private fun getArray(path: String): JSONArray {
        val body = request(path, null)
        return try {
            JSONArray(body)
        } catch (_: org.json.JSONException) {
            throw VyApiException(
                0,
                "Server returned HTML instead of JSON. Check that this is the VyManager URL and that /api reaches the API (or use the backend on port 8000).",
            )
        }
    }

    private fun getObject(path: String, instanceId: String): JSONObject {
        val body = request(path, instanceId)
        return JSONObject(body)
    }

    private fun request(path: String, instanceId: String?): String {
        if (token.isBlank()) throw VyApiException(401, "No API token configured")
        val builder = Request.Builder()
            .url(apiBase + path)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
        if (!instanceId.isNullOrBlank()) builder.header("X-VyOS-Instance-Id", instanceId)
        val response = try {
            client.newCall(builder.build()).execute()
        } catch (e: IOException) {
            throw VyApiException(0, "Network error: ${e.message ?: "unknown"}")
        }
        response.use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) {
                val detail = try {
                    JSONObject(text).optString("detail")
                } catch (_: Exception) {
                    ""
                }
                val msg = when (r.code) {
                    401 -> "API token invalid or expired"
                    403 -> "Token lacks permission for this view"
                    404 -> "Not found"
                    502, 503, 504 -> "VyManager or the router is unavailable"
                    else -> detail.ifBlank { "HTTP ${r.code}" }
                }
                throw VyApiException(r.code, msg)
            }
            return text
        }
    }

    private fun encode(value: String): String = java.net.URLEncoder.encode(value, "UTF-8")

    companion object {
        private val defaultClient: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()

        private val streamClient: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build()

        fun normalizeBaseUrl(raw: String): String {
            var url = raw.trim()
            if (url.isBlank()) return url
            if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
                url = "https://$url"
            }
            return url.trimEnd('/')
        }

        fun parseSites(array: JSONArray): List<Site> {
            val result = ArrayList<Site>(array.length())
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isBlank()) continue
                result.add(
                    Site(
                        id = id,
                        name = o.optString("name").ifBlank { id },
                        description = o.stringOrNull("description"),
                        role = o.stringOrNull("role"),
                    )
                )
            }
            return result
        }

        fun parseInstances(array: JSONArray): List<VyInstance> {
            val result = ArrayList<VyInstance>(array.length())
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isBlank()) continue
                result.add(
                    VyInstance(
                        id = id,
                        siteId = o.optString("site_id"),
                        name = o.optString("name").ifBlank { id },
                        description = o.stringOrNull("description"),
                        host = o.stringOrNull("host"),
                        port = o.optInt("port", 0).takeIf { it > 0 },
                        protocol = o.stringOrNull("protocol"),
                        vyosVersion = o.stringOrNull("vyos_version"),
                        active = o.optBoolean("is_active", true),
                    )
                )
            }
            return result
        }

        fun parseSystemInfo(o: JSONObject): SystemInfo = SystemInfo(
            instanceId = o.optString("instance_id"),
            instanceName = o.optString("instance_name"),
            siteName = o.optString("site_name"),
            vyosVersion = o.optString("vyos_version"),
            connectionHost = o.optString("connection_host"),
            connected = o.optBoolean("connected", false),
        )

        fun parseInterfaces(o: JSONObject): InterfacesPayload {
            val array = o.optJSONArray("interfaces") ?: JSONArray()
            val result = ArrayList<VyInterface>(array.length())
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val name = item.optString("name")
                if (name.isBlank()) continue
                result.add(
                    VyInterface(
                        name = name,
                        type = item.optString("type").ifBlank { "interface" },
                        description = item.stringOrNull("description"),
                    )
                )
            }
            return InterfacesPayload(result, o.optInt("total", result.size))
        }

        fun parseCounters(o: JSONObject): List<InterfaceCounter> {
            val array = o.optJSONArray("interfaces") ?: JSONArray()
            val result = ArrayList<InterfaceCounter>(array.length())
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val name = item.optString("interface")
                if (name.isBlank()) continue
                result.add(
                    InterfaceCounter(
                        interfaceName = name,
                        rxPackets = item.optLong("rx_packets"),
                        rxBytes = item.optLong("rx_bytes"),
                        txPackets = item.optLong("tx_packets"),
                        txBytes = item.optLong("tx_bytes"),
                        rxDropped = item.optLong("rx_dropped"),
                        txDropped = item.optLong("tx_dropped"),
                        rxErrors = item.optLong("rx_errors"),
                        txErrors = item.optLong("tx_errors"),
                    )
                )
            }
            return result
        }

        fun parseSensors(o: JSONObject): SensorReading {
            val array = o.optJSONArray("sensors") ?: JSONArray()
            val result = ArrayList<HardwareSensor>(array.length())
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val name = item.optString("name")
                if (name.isBlank()) continue
                result.add(
                    HardwareSensor(
                        name = name,
                        value = item.optString("value"),
                        status = item.optString("status").ifBlank { "ok" },
                        high = item.stringOrNull("high"),
                        critical = item.stringOrNull("critical"),
                    )
                )
            }
            return SensorReading(result, o.stringOrNull("error"))
        }

        fun parsePower(o: JSONObject): PowerStatus = PowerStatus(
            scheduled = o.optBoolean("scheduled", false),
            actionType = o.stringOrNull("action_type"),
            scheduledTime = o.stringOrNull("scheduled_time"),
            scheduledBy = o.stringOrNull("scheduled_by_name") ?: o.stringOrNull("scheduled_by"),
            cancelled = o.optBoolean("cancelled", false),
        )

        fun parseHealth(o: JSONObject): SystemHealth {
            val memory = o.optJSONObject("memory") ?: JSONObject()
            val version = o.optJSONObject("version") ?: JSONObject()
            val load = o.optJSONObject("load") ?: JSONObject()
            val diskArray = o.optJSONArray("disk") ?: JSONArray()
            val disks = ArrayList<DiskUsage>(diskArray.length())
            for (i in 0 until diskArray.length()) {
                val item = diskArray.optJSONObject(i) ?: continue
                val fs = item.optString("filesystem")
                if (fs.isBlank()) continue
                disks.add(
                    DiskUsage(
                        filesystem = fs,
                        size = item.stringOrNull("size"),
                        used = item.stringOrNull("used"),
                        available = item.stringOrNull("available"),
                        usePercent = item.stringOrNull("use_percent"),
                    )
                )
            }
            return SystemHealth(
                version = version.stringOrNull("version"),
                hardwareVendor = version.stringOrNull("hardware_vendor"),
                hardwareModel = version.stringOrNull("hardware_model"),
                releaseTrain = version.stringOrNull("release_train"),
                uptime = load.stringOrNull("uptime"),
                load1 = load.doubleOrNull("load_1min"),
                load5 = load.doubleOrNull("load_5min"),
                load15 = load.doubleOrNull("load_15min"),
                memoryTotal = memory.stringOrNull("total"),
                memoryUsed = memory.stringOrNull("used"),
                memoryFree = memory.stringOrNull("free"),
                disks = disks,
            )
        }

        fun parseWireGuard(o: JSONObject): List<WireGuardInterface> {
            val root = o.optJSONObject("data") ?: o
            val array = root.optJSONArray("interfaces") ?: JSONArray()
            val result = ArrayList<WireGuardInterface>(array.length())
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val name = item.optString("name")
                if (name.isBlank()) continue
                val peersArray = item.optJSONArray("peers") ?: JSONArray()
                val peers = ArrayList<WireGuardPeer>(peersArray.length())
                for (j in 0 until peersArray.length()) {
                    val p = peersArray.optJSONObject(j) ?: continue
                    val allowed = ArrayList<String>()
                    val allowedArray = p.optJSONArray("allowed_ips") ?: JSONArray()
                    for (k in 0 until allowedArray.length()) {
                        allowedArray.optString(k).takeIf { it.isNotBlank() }?.let { allowed.add(it) }
                    }
                    val address = p.stringOrNull("address")
                    val port = p.stringOrNull("port")
                    val endpoint = when {
                        address == null -> null
                        port == null -> address
                        else -> "$address:$port"
                    }
                    peers.add(
                        WireGuardPeer(
                            name = p.optString("name").ifBlank { "peer-${j + 1}" },
                            publicKey = p.stringOrNull("public_key"),
                            allowedIps = allowed,
                            endpoint = endpoint,
                            description = p.stringOrNull("description"),
                            disabled = p.optBoolean("disabled", false),
                            persistentKeepalive = p.stringOrNull("persistent_keepalive"),
                        )
                    )
                }
                val addresses = ArrayList<String>()
                val addrArray = item.optJSONArray("addresses") ?: JSONArray()
                for (k in 0 until addrArray.length()) {
                    addrArray.optString(k).takeIf { it.isNotBlank() }?.let { addresses.add(it) }
                }
                result.add(
                    WireGuardInterface(
                        name = name,
                        description = item.stringOrNull("description"),
                        addresses = addresses,
                        port = item.stringOrNull("port"),
                        disabled = item.optBoolean("disabled", false),
                        peerCount = item.optInt("peer_count", peers.size),
                        peers = peers,
                    )
                )
            }
            return result
        }

        fun parseWireGuardStatus(o: JSONObject): Map<String, WireGuardPeerStatus> {
            val root = o.optJSONObject("data") ?: o
            val peers = root.optJSONObject("peers") ?: JSONObject()
            val result = HashMap<String, WireGuardPeerStatus>()
            val keys = peers.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val item = peers.optJSONObject(key) ?: continue
                val handshakeSeconds = item.opt("latest_handshake_seconds")?.let {
                    when (it) {
                        is Number -> it.toLong()
                        is String -> it.toLongOrNull()
                        else -> null
                    }
                }
                result[key] = WireGuardPeerStatus(
                    publicKey = item.stringOrNull("public_key") ?: key,
                    latestHandshake = item.stringOrNull("latest_handshake"),
                    handshakeSeconds = handshakeSeconds,
                    transferRx = item.stringOrNull("transfer_rx"),
                    transferTx = item.stringOrNull("transfer_tx"),
                    endpoint = item.stringOrNull("endpoint"),
                )
            }
            return result
        }

        fun parseDhcp(o: JSONObject): List<DhcpLease> {
            val array = o.optJSONArray("leases") ?: JSONArray()
            val result = ArrayList<DhcpLease>(array.length())
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val ip = item.optString("ip_address")
                if (ip.isBlank()) continue
                result.add(
                    DhcpLease(
                        ipAddress = ip,
                        macAddress = item.optString("mac_address"),
                        state = item.optString("state"),
                        leaseStart = item.stringOrNull("lease_start"),
                        leaseExpiration = item.stringOrNull("lease_expiration"),
                        remaining = item.stringOrNull("remaining"),
                        pool = item.stringOrNull("pool"),
                        hostname = item.stringOrNull("hostname"),
                        origin = item.stringOrNull("origin"),
                    )
                )
            }
            return result
        }

        fun parseFirewall(o: JSONObject): List<FirewallRuleCounter> {
            val array = o.optJSONArray("rules") ?: JSONArray()
            val result = ArrayList<FirewallRuleCounter>(array.length())
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                result.add(
                    FirewallRuleCounter(
                        family = item.optString("family"),
                        chain = item.optString("chain"),
                        custom = item.optBoolean("custom", false),
                        rule = item.optString("rule"),
                        action = item.optString("action"),
                        packets = item.optLong("packets"),
                        bytes = item.optLong("bytes"),
                    )
                )
            }
            return result
        }

        private fun JSONObject.doubleOrNull(key: String): Double? {
            if (!has(key) || isNull(key)) return null
            return optDouble(key).takeIf { !it.isNaN() }
        }

        private fun JSONObject.stringOrNull(key: String): String? {
            if (!has(key) || isNull(key)) return null
            return optString(key).takeIf { it.isNotBlank() }
        }
    }
}

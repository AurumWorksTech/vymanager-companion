package com.aurumworks.vymanager.data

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

        private fun JSONObject.stringOrNull(key: String): String? {
            if (!has(key) || isNull(key)) return null
            return optString(key).takeIf { it.isNotBlank() }
        }
    }
}

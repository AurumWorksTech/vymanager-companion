package com.aurumworks.vymanager

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aurumworks.vymanager.data.DhcpLease
import com.aurumworks.vymanager.data.FirewallRuleCounter
import com.aurumworks.vymanager.data.HardwareSensor
import com.aurumworks.vymanager.data.InterfaceCounter
import com.aurumworks.vymanager.data.PowerStatus
import com.aurumworks.vymanager.data.SensorReading
import com.aurumworks.vymanager.data.Site
import com.aurumworks.vymanager.data.SystemHealth
import com.aurumworks.vymanager.data.SystemInfo
import com.aurumworks.vymanager.data.VyApi
import com.aurumworks.vymanager.data.VyApiException
import com.aurumworks.vymanager.data.VyInstance
import com.aurumworks.vymanager.data.VyInterface
import com.aurumworks.vymanager.data.WireGuardInterface
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import org.json.JSONObject

data class VyUiState(
    val configured: Boolean = false,
    val serverUrl: String = "",
    val tokenPresent: Boolean = false,
    val sites: List<Site> = emptyList(),
    val selectedSite: Site? = null,
    val instances: List<VyInstance> = emptyList(),
    val selectedInstance: VyInstance? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val systemInfo: SystemInfo? = null,
    val interfaces: List<VyInterface> = emptyList(),
    val counters: Map<String, InterfaceCounter> = emptyMap(),
    val sensors: SensorReading? = null,
    val power: PowerStatus? = null,
    val health: SystemHealth? = null,
    val healthError: String? = null,
    val wireGuard: List<WireGuardInterface> = emptyList(),
    val wireGuardError: String? = null,
    val dhcpLeases: List<DhcpLease> = emptyList(),
    val dhcpError: String? = null,
    val firewallRules: List<FirewallRuleCounter> = emptyList(),
    val firewallError: String? = null,
    val cleartextWarning: Boolean = false,
)

class VyViewModel(application: Application) : AndroidViewModel(application) {
    private val store = SecretStore(application)
    private val _state = MutableStateFlow(VyUiState())
    val state: StateFlow<VyUiState> = _state.asStateFlow()

    private var api: VyApi? = null
    private var loadJob: Job? = null
    private var healthJob: Job? = null
    private var healthCall: Call? = null
    private var healthInstanceId: String? = null

    init {
        val url = store.serverUrl
        val token = store.readToken()
        if (url.isNotBlank() && token.isNotBlank()) {
            _state.update {
                it.copy(
                    configured = true,
                    serverUrl = url,
                    tokenPresent = true,
                    cleartextWarning = url.startsWith("http://", true),
                )
            }
            api = VyApi(url, token)
            restore()
        }
    }

    fun connect(rawUrl: String, rawToken: String, onSuccess: () -> Unit = {}) {
        val url = VyApi.normalizeBaseUrl(rawUrl)
        val token = rawToken.trim()
        if (url.isBlank()) {
            _state.update { it.copy(error = "Enter the VyManager URL") }
            return
        }
        if (token.isBlank()) {
            _state.update { it.copy(error = "Enter a VyManager API token") }
            return
        }
        _state.update {
            it.copy(loading = true, error = null, serverUrl = url, tokenPresent = true)
        }
        viewModelScope.launch {
            try {
                val newApi = VyApi(url, token)
                val sites = withContext(Dispatchers.IO) { newApi.sites() }
                api = newApi
                store.serverUrl = url
                store.saveToken(token)
                _state.update {
                    it.copy(
                        configured = true,
                        sites = sites,
                        selectedSite = sites.firstOrNull(),
                        loading = true,
                        error = null,
                        cleartextWarning = url.startsWith("http://", true),
                    )
                }
                onSuccess()
                if (sites.isNotEmpty()) loadInstances(sites.first()) else _state.update {
                    it.copy(loading = false, error = "No sites are visible to this token")
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(loading = false, error = friendly(e), configured = false)
                }
            }
        }
    }

    private fun restore() {
        val currentApi = api ?: return
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val sites = withContext(Dispatchers.IO) { currentApi.sites() }
                _state.update {
                    it.copy(sites = sites, selectedSite = sites.firstOrNull(), loading = true)
                }
                if (sites.isNotEmpty()) loadInstances(sites.first()) else _state.update {
                    it.copy(loading = false, error = "No sites are visible to this token")
                }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = friendly(e)) }
            }
        }
    }

    fun selectSite(site: Site) {
        if (_state.value.selectedSite?.id == site.id && _state.value.instances.isNotEmpty()) return
        _state.update {
            it.copy(
                selectedSite = site,
                instances = emptyList(),
                selectedInstance = null,
                systemInfo = null,
                interfaces = emptyList(),
                counters = emptyMap(),
                sensors = null,
                power = null,
                health = null,
                healthError = null,
                wireGuard = emptyList(),
                wireGuardError = null,
                dhcpLeases = emptyList(),
                dhcpError = null,
                firewallRules = emptyList(),
                firewallError = null,
                error = null,
            )
        }
        cancelHealth()
        loadInstances(site)
    }

    private fun loadInstances(site: Site) {
        val currentApi = api ?: return
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val instances = withContext(Dispatchers.IO) { currentApi.instances(site.id) }
                _state.update {
                    it.copy(
                        instances = instances,
                        selectedInstance = instances.firstOrNull(),
                    )
                }
                val first = instances.firstOrNull()
                if (first != null) loadDashboard(first) else _state.update { it.copy(loading = false) }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = friendly(e)) }
            }
        }
    }

    fun selectInstance(instance: VyInstance) {
        if (_state.value.selectedInstance?.id == instance.id && _state.value.systemInfo != null) return
        _state.update {
            it.copy(
                selectedInstance = instance,
                systemInfo = null,
                interfaces = emptyList(),
                counters = emptyMap(),
                sensors = null,
                power = null,
                health = null,
                healthError = null,
                wireGuard = emptyList(),
                wireGuardError = null,
                dhcpLeases = emptyList(),
                dhcpError = null,
                firewallRules = emptyList(),
                firewallError = null,
                error = null,
            )
        }
        cancelHealth()
        loadDashboard(instance)
    }

    fun refresh() {
        val instance = _state.value.selectedInstance ?: return
        loadDashboard(instance)
    }

    private fun loadDashboard(instance: VyInstance) {
        val currentApi = api ?: return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val data = withContext(Dispatchers.IO) {
                    coroutineScope {
                        val info = async { runCatching { currentApi.systemInfo(instance.id) } }
                        val ifaces = async { runCatching { currentApi.interfaces(instance.id) } }
                        val counters = async { runCatching { currentApi.interfaceCounters(instance.id) } }
                        val sensors = async { runCatching { currentApi.sensors(instance.id) } }
                        val power = async { runCatching { currentApi.powerStatus(instance.id) } }
                        val wg = async { runCatching { currentApi.wireGuard(instance.id) } }
                        val dhcp = async { runCatching { currentApi.dhcpLeases(instance.id) } }
                        val firewall = async { runCatching { currentApi.firewallStatistics(instance.id) } }
                        DashboardData(
                            info = info.await(),
                            interfaces = ifaces.await(),
                            counters = counters.await(),
                            sensors = sensors.await(),
                            power = power.await(),
                            wireGuard = wg.await(),
                            dhcp = dhcp.await(),
                            firewall = firewall.await(),
                        )
                    }
                }
                val info = data.info.getOrNull()
                val sensorResult = data.sensors.getOrNull()
                _state.update {
                    it.copy(
                        loading = false,
                        systemInfo = info,
                        error = data.info.exceptionOrNull()?.let(::friendly),
                        interfaces = data.interfaces.getOrNull()?.interfaces ?: emptyList(),
                        counters = (data.counters.getOrNull() ?: emptyList())
                            .associateBy { counter -> counter.interfaceName },
                        sensors = sensorResult ?: SensorReading(
                            sensors = emptyList(),
                            error = data.sensors.exceptionOrNull()?.let(::friendly),
                        ),
                        power = data.power.getOrNull(),
                        wireGuard = data.wireGuard.getOrNull() ?: emptyList(),
                        wireGuardError = data.wireGuard.exceptionOrNull()?.let(::friendly),
                        dhcpLeases = data.dhcp.getOrNull() ?: emptyList(),
                        dhcpError = data.dhcp.exceptionOrNull()?.let(::friendly),
                        firewallRules = data.firewall.getOrNull() ?: emptyList(),
                        firewallError = data.firewall.exceptionOrNull()?.let(::friendly),
                    )
                }
                startHealthStream(instance.id)
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = friendly(e)) }
            }
        }
    }

    private fun cancelHealth() {
        healthCall?.cancel()
        healthCall = null
        healthJob?.cancel()
        healthJob = null
        healthInstanceId = null
    }

    private fun startHealthStream(instanceId: String) {
        if (healthInstanceId == instanceId && healthJob?.isActive == true) return
        healthCall?.cancel()
        healthJob?.cancel()
        val currentApi = api ?: return
        healthInstanceId = instanceId
        healthJob = viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(healthError = null) }
            try {
                val call = currentApi.healthStream(instanceId)
                healthCall = call
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        _state.update { it.copy(healthError = "Health stream unavailable (HTTP ${response.code})") }
                        return@launch
                    }
                    val source = response.body?.source() ?: return@launch
                    var event = ""
                    val data = StringBuilder()
                    while (isActive) {
                        val line = source.readUtf8Line() ?: break
                        when {
                            line.startsWith("event:") -> event = line.removePrefix("event:").trim()
                            line.startsWith("data:") -> {
                                val part = line.removePrefix("data:").trim()
                                if (data.isNotEmpty()) data.append('\n')
                                data.append(part)
                            }
                            line.isBlank() -> {
                                if (data.isNotEmpty()) {
                                    val payload = data.toString()
                                    if (event == "system-info") {
                                        runCatching { VyApi.parseHealth(JSONObject(payload)) }
                                            .onSuccess { health ->
                                                _state.update { it.copy(health = health, healthError = null) }
                                            }
                                    }
                                    data.clear()
                                    event = ""
                                }
                            }
                        }
                    }
                    if (isActive) {
                        _state.update { it.copy(healthError = "Health stream disconnected") }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isActive) {
                    _state.update { it.copy(healthError = friendly(e)) }
                }
            }
        }
    }

    fun disconnect() {
        store.clear()
        api = null
        loadJob?.cancel()
        cancelHealth()
        _state.value = VyUiState()
    }

    private fun friendly(e: Throwable): String = when (e) {
        is VyApiException -> e.message ?: "Request failed"
        else -> e.message ?: "Something went wrong"
    }

    private data class DashboardData(
        val info: Result<SystemInfo>,
        val interfaces: Result<com.aurumworks.vymanager.data.InterfacesPayload>,
        val counters: Result<List<InterfaceCounter>>,
        val sensors: Result<SensorReading>,
        val power: Result<PowerStatus>,
        val wireGuard: Result<List<WireGuardInterface>>,
        val dhcp: Result<List<DhcpLease>>,
        val firewall: Result<List<FirewallRuleCounter>>,
    )
}

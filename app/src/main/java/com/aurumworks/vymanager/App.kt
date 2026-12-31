package com.aurumworks.vymanager

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aurumworks.vymanager.data.InterfaceCounter
import com.aurumworks.vymanager.data.PowerStatus
import com.aurumworks.vymanager.data.SensorReading
import com.aurumworks.vymanager.data.Site
import com.aurumworks.vymanager.data.SystemHealth
import com.aurumworks.vymanager.data.SystemInfo
import com.aurumworks.vymanager.data.VyInstance
import com.aurumworks.vymanager.data.VyInterface
import com.aurumworks.vymanager.data.WireGuardInterface
import java.util.Locale

@Composable
fun VyApp(viewModel: VyViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.error) {
        state.error?.let { snackbar.showSnackbar(it) }
    }
    if (!state.configured) {
        SetupScreen(state, snackbar, viewModel)
    } else {
        MainScreen(state, snackbar, viewModel)
    }
}

@Composable
private fun SetupScreen(
    state: VyUiState,
    snackbar: SnackbarHostState,
    viewModel: VyViewModel,
) {
    var url by rememberSaveable { mutableStateOf(state.serverUrl.ifBlank { "https://" }) }
    var token by rememberSaveable { mutableStateOf("") }
    val cleartext = url.trim().startsWith("http://", ignoreCase = true)
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(Modifier.height(18.dp))
            Text(
                "VyManager",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "A read-only companion for your VyOS routers.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("VyManager URL") },
                placeholder = { Text("https://vymanager.example.com") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                label = { Text("API token") },
                supportingText = { Text("Site Manager → API Tokens. A read-only token is enough.") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            if (cleartext) {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF332A18))) {
                    Text(
                        "This URL uses unencrypted HTTP. Use HTTPS unless it is on a trusted LAN/VPN.",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
            if (state.error != null) {
                Text(
                    state.error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Button(
                onClick = { viewModel.connect(url, token) },
                enabled = !state.loading && url.isNotBlank() && token.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (state.loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.size(8.dp))
                }
                Text(if (state.loading) "Connecting…" else "Connect")
            }
            Text(
                "Read-only: this app does not change router configuration. " +
                    "The token is stored encrypted with Android Keystore and is never logged.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScreen(
    state: VyUiState,
    snackbar: SnackbarHostState,
    viewModel: VyViewModel,
) {
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val instance = state.selectedInstance
    val subtitle = when {
        instance != null && state.selectedSite != null -> "${instance.name} · ${state.selectedSite.name}"
        state.selectedSite != null -> state.selectedSite.name
        else -> "No site selected"
    }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                title = {
                    Column {
                        Text("VyManager", fontWeight = FontWeight.Bold)
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refresh() }, enabled = instance != null) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Open VyManager") },
                                onClick = {
                                    menuOpen = false
                                    openBrowser(context, state.serverUrl)
                                },
                                enabled = state.serverUrl.isNotBlank(),
                            )
                            DropdownMenuItem(
                                text = { Text("Disconnect") },
                                onClick = {
                                    menuOpen = false
                                    viewModel.disconnect()
                                },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (state.cleartextWarning) {
                Text(
                    "HTTP — unencrypted connection",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SitePicker(state, viewModel, Modifier.weight(1f))
                InstancePicker(state, viewModel, Modifier.weight(1f))
            }
            if (state.loading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else {
                Spacer(Modifier.height(4.dp))
            }
            if (instance == null) {
                NoInstance(state)
            } else {
                ScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Overview") })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Health") })
                    Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Interfaces") })
                    Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text("WireGuard") })
                    Tab(selected = tab == 4, onClick = { tab = 4 }, text = { Text("DHCP") })
                    Tab(selected = tab == 5, onClick = { tab = 5 }, text = { Text("Firewall") })
                    Tab(selected = tab == 6, onClick = { tab = 6 }, text = { Text("Sensors") })
                }
                Box(modifier = Modifier.weight(1f)) {
                    when (tab) {
                        0 -> OverviewTab(state)
                        1 -> HealthTab(state)
                        2 -> InterfacesTab(state)
                        3 -> WireGuardTab(state)
                        4 -> DhcpTab(state)
                        5 -> FirewallTab(state)
                        else -> SensorsTab(state)
                    }
                }
            }
        }
    }
}

@Composable
private fun SitePicker(state: VyUiState, viewModel: VyViewModel, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        TextButton(onClick = { expanded = true }, enabled = state.sites.isNotEmpty()) {
            Text(
                state.selectedSite?.name ?: "Select site",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            state.sites.forEach { site ->
                DropdownMenuItem(
                    text = { Text(site.name) },
                    onClick = {
                        expanded = false
                        viewModel.selectSite(site)
                    },
                )
            }
        }
    }
}

@Composable
private fun InstancePicker(state: VyUiState, viewModel: VyViewModel, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        TextButton(onClick = { expanded = true }, enabled = state.instances.isNotEmpty()) {
            Text(
                state.selectedInstance?.name ?: "Select instance",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            state.instances.forEach { item ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(item.name)
                            if (!item.active) {
                                Text("inactive", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    },
                    onClick = {
                        expanded = false
                        viewModel.selectInstance(item)
                    },
                )
            }
        }
    }
}

@Composable
private fun NoInstance(state: VyUiState) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("No router selected", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            if (state.sites.isEmpty()) {
                "This token cannot see any sites. Check its site/instance restrictions."
            } else {
                "Choose a site and instance above."
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun OverviewTab(state: VyUiState) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ConnectionCard(state.systemInfo, state.error) }
        item { PowerCard(state.power) }
        item { SummaryCard(state) }
    }
}

@Composable
private fun ConnectionCard(info: SystemInfo?, error: String?) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Connection", style = MaterialTheme.typography.titleMedium)
                if (info != null) {
                    StatusChip(
                        text = if (info.connected) "Connected" else "Disconnected",
                        ok = info.connected,
                    )
                }
            }
            if (info != null) {
                InfoRow("Instance", info.instanceName)
                InfoRow("Site", info.siteName)
                InfoRow("VyOS", info.vyosVersion.ifBlank { "—" })
                InfoRow("Host", info.connectionHost.ifBlank { "—" })
            } else if (error != null) {
                Text(error, color = MaterialTheme.colorScheme.error)
            } else {
                Text("Loading…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PowerCard(power: PowerStatus?) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Scheduled power", style = MaterialTheme.typography.titleMedium)
            if (power?.scheduled == true) {
                InfoRow("Action", power.actionType ?: "scheduled")
                InfoRow("When", formatTime(power.scheduledTime))
                power.scheduledBy?.let { InfoRow("By", it) }
            } else {
                Text(
                    "No reboot or poweroff is scheduled.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SummaryCard(state: VyUiState) {
    val sensors = state.sensors?.sensors.orEmpty()
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("At a glance", style = MaterialTheme.typography.titleMedium)
            InfoRow("Interfaces", state.interfaces.size.toString())
            InfoRow("Sensor readings", sensors.size.toString())
            sensors.firstOrNull()?.let { InfoRow(it.name, it.value) }
        }
    }
}

@Composable
private fun HealthTab(state: VyUiState) {
    val health = state.health
    if (health == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (state.healthError != null) {
                Text("Health stream unavailable", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    state.healthError,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text(
                    "Waiting for live health data…",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("System", style = MaterialTheme.typography.titleMedium)
                    InfoRow("Version", health.version ?: "—")
                    if (!health.hardwareVendor.isNullOrBlank() || !health.hardwareModel.isNullOrBlank()) {
                        InfoRow(
                            "Hardware",
                            listOfNotNull(health.hardwareVendor, health.hardwareModel).joinToString(" "),
                        )
                    }
                    health.releaseTrain?.let { InfoRow("Release train", it) }
                    health.uptime?.let { InfoRow("Uptime", it) }
                }
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Load average", style = MaterialTheme.typography.titleMedium)
                    LoadBar("1 min", health.load1)
                    LoadBar("5 min", health.load5)
                    LoadBar("15 min", health.load15)
                }
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Memory", style = MaterialTheme.typography.titleMedium)
                    InfoRow("Used", health.memoryUsed ?: "—")
                    InfoRow("Free", health.memoryFree ?: "—")
                    InfoRow("Total", health.memoryTotal ?: "—")
                }
            }
        }
        if (health.disks.isNotEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Disk", style = MaterialTheme.typography.titleMedium)
                        health.disks.forEach { disk ->
                            Text(
                                disk.filesystem,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                            )
                            LinearProgressIndicator(
                                progress = { parsePercent(disk.usePercent) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp),
                            )
                            InfoRow(
                                "Used",
                                listOfNotNull(disk.used, disk.size, disk.usePercent).joinToString(" / "),
                            )
                            disk.available?.let { InfoRow("Available", it) }
                        }
                    }
                }
            }
        }
        if (state.healthError != null) {
            item {
                Text(
                    state.healthError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun LoadBar(label: String, value: Double?) {
    if (value == null) {
        InfoRow(label, "—")
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        InfoRow(label, String.format(Locale.US, "%.1f%%", value))
        LinearProgressIndicator(
            progress = { (value / 100.0).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp),
        )
    }
}

@Composable
private fun WireGuardTab(state: VyUiState) {
    if (state.wireGuardError != null) {
        EmptyState(state.wireGuardError)
        return
    }
    if (state.wireGuard.isEmpty()) {
        EmptyState("No WireGuard interfaces configured.")
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(state.wireGuard, key = { it.name }) { iface -> WireGuardCard(iface) }
    }
}

@Composable
private fun WireGuardCard(iface: WireGuardInterface) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    iface.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = FontFamily.Monospace,
                )
                StatusChip(if (iface.disabled) "Disabled" else "${iface.peerCount} peers", !iface.disabled)
            }
            iface.description?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            if (iface.addresses.isNotEmpty()) {
                InfoRow("Addresses", iface.addresses.joinToString(", "))
            }
            iface.port?.let { InfoRow("Listen port", it) }
            if (iface.statusError != null) {
                Text(
                    "Live peer status unavailable: ${iface.statusError}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (iface.peers.isEmpty()) {
                Text("No peers configured.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            iface.peers.forEach { peer ->
                val live = peer.publicKey?.let { iface.livePeers[it] }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(peer.name, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
                        val seconds = live?.handshakeSeconds
                        when {
                            peer.disabled -> StatusChip("Disabled", false)
                            seconds != null && seconds <= 180 -> StatusChip("Online", true)
                            live != null -> StatusChip("Stale", false)
                        }
                    }
                    peer.description?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    if (peer.allowedIps.isNotEmpty()) {
                        InfoRow("Allowed IPs", peer.allowedIps.joinToString(", "))
                    }
                    (live?.endpoint ?: peer.endpoint)?.let { InfoRow("Endpoint", it) }
                    live?.latestHandshake?.let { InfoRow("Handshake", it) }
                    live?.transferRx?.let { InfoRow("RX", it) }
                    live?.transferTx?.let { InfoRow("TX", it) }
                }
            }
        }
    }
}

@Composable
private fun DhcpTab(state: VyUiState) {
    if (state.dhcpError != null) {
        EmptyState(state.dhcpError)
        return
    }
    if (state.dhcpLeases.isEmpty()) {
        EmptyState("No active DHCP leases.")
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(state.dhcpLeases, key = { it.ipAddress }) { lease -> DhcpLeaseCard(lease) }
    }
}

@Composable
private fun DhcpLeaseCard(lease: com.aurumworks.vymanager.data.DhcpLease) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    lease.hostname ?: lease.ipAddress,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (lease.state.isNotBlank()) {
                    StatusChip(lease.state, lease.state.equals("active", ignoreCase = true))
                }
            }
            if (lease.hostname != null) InfoRow("IP", lease.ipAddress)
            InfoRow("MAC", lease.macAddress.ifBlank { "—" })
            lease.pool?.let { InfoRow("Pool", it) }
            lease.remaining?.let { InfoRow("Remaining", it) }
            lease.leaseExpiration?.let { InfoRow("Expires", it) }
        }
    }
}

@Composable
private fun FirewallTab(state: VyUiState) {
    if (state.firewallError != null) {
        EmptyState(state.firewallError)
        return
    }
    val rules = remember(state.firewallRules) {
        state.firewallRules.sortedByDescending { it.packets }.take(50)
    }
    if (rules.isEmpty()) {
        EmptyState("No firewall counters returned.")
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(rules, key = { "${it.family}-${it.chain}-${it.rule}-${it.action}" }) { rule ->
            FirewallRuleCard(rule)
        }
    }
}

@Composable
private fun FirewallRuleCard(rule: com.aurumworks.vymanager.data.FirewallRuleCounter) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${rule.family} ${rule.chain}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (rule.action.isNotBlank()) StatusChip(rule.action, rule.action.equals("accept", true))
            }
            Text("Rule ${rule.rule}", fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
            InfoRow("Packets", formatCount(rule.packets))
            InfoRow("Bytes", formatBytes(rule.bytes))
        }
    }
}

@Composable
private fun InterfacesTab(state: VyUiState) {
    val rows = remember(state.interfaces, state.counters) {
        state.interfaces.map { iface ->
            InterfaceRow(iface, state.counters[iface.name])
        }
    }
    if (rows.isEmpty()) {
        EmptyState("No interface data yet.")
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(rows, key = { it.iface.name }) { row -> InterfaceCard(row) }
    }
}

@Composable
private fun InterfaceCard(row: InterfaceRow) {
    val counter = row.counter
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(row.iface.name, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
                Text(
                    row.iface.type,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            row.iface.description?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            if (counter != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                InfoRow("RX", formatBytes(counter.rxBytes))
                InfoRow("TX", formatBytes(counter.txBytes))
                if (counter.rxDropped + counter.txDropped + counter.rxErrors + counter.txErrors > 0) {
                    InfoRow(
                        "Errors / drops",
                        "${counter.rxErrors}/${counter.txErrors} err · ${counter.rxDropped}/${counter.txDropped} drop",
                    )
                }
            } else {
                Text(
                    "No counters",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SensorsTab(state: VyUiState) {
    val reading = state.sensors
    if (reading == null) {
        EmptyState("Loading sensor data…")
        return
    }
    if (reading.error != null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Sensors unavailable", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                reading.error,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        return
    }
    if (reading.sensors.isEmpty()) {
        EmptyState("The router returned no sensor readings.")
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(reading.sensors, key = { it.name }) { sensor ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(sensor.name, fontWeight = FontWeight.SemiBold)
                        if (sensor.high != null || sensor.critical != null) {
                            Text(
                                "high ${sensor.high ?: "—"} · crit ${sensor.critical ?: "—"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        sensor.value,
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyState(message: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StatusChip(text: String, ok: Boolean) {
    Surface(
        color = if (ok) Color(0xFF233B2D) else Color(0xFF3A1F27),
        shape = RoundedCornerShape(50),
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = if (ok) Color(0xFF9ECE6A) else MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

private data class InterfaceRow(
    val iface: VyInterface,
    val counter: InterfaceCounter?,
)

private fun openBrowser(context: android.content.Context, rawUrl: String) {
    if (rawUrl.isBlank()) return
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rawUrl)))
    } catch (_: Exception) {
        // No browser installed; nothing else to do.
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var index = -1
    while (value >= 1024 && index < units.lastIndex) {
        value /= 1024.0
        index++
    }
    return String.format(Locale.US, "%.1f %s", value, units[index])
}

private fun formatCount(value: Long): String = String.format(Locale.US, "%,d", value)

private fun parsePercent(value: String?): Float {
    val number = value?.removeSuffix("%")?.trim()?.toFloatOrNull() ?: return 0f
    return (number / 100f).coerceIn(0f, 1f)
}

private fun formatTime(value: String?): String {
    if (value.isNullOrBlank()) return "—"
    return value.replace("T", " ").substringBefore(".").removeSuffix("Z")
}

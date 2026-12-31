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
import com.aurumworks.vymanager.data.SystemInfo
import com.aurumworks.vymanager.data.VyInstance
import com.aurumworks.vymanager.data.VyInterface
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
                TabRow(selectedTabIndex = tab) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Overview") })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Interfaces") })
                    Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Sensors") })
                }
                Box(modifier = Modifier.weight(1f)) {
                    when (tab) {
                        0 -> OverviewTab(state)
                        1 -> InterfacesTab(state)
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

private fun formatTime(value: String?): String {
    if (value.isNullOrBlank()) return "—"
    return value.replace("T", " ").substringBefore(".").removeSuffix("Z")
}

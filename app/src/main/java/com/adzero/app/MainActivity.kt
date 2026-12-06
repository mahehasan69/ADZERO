package com.adzero.app

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.content.Context
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Switch
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Night = Color(0xFF080B12)
private val Panel = Color(0xFF111824)
private val PanelAlt = Color(0xFF172231)
private val Cyan = Color(0xFF54E5D2)
private val Muted = Color(0xFF91A0B4)
private val White = Color(0xFFF4F7FB)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            var permissionGranted by remember {
                mutableStateOf(VpnService.prepare(this@MainActivity) == null)
            }

            val vpnPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) { result ->
                permissionGranted =
                    result.resultCode == Activity.RESULT_OK &&
                    VpnService.prepare(this@MainActivity) == null
            }

            ADZEROTheme {
                AccountGate { onLogout ->
                    DashboardScreen(
                    permissionGranted = permissionGranted,
                    onLogout = onLogout,
                    onStartProtection = {
                        ContextCompat.startForegroundService(
                            this@MainActivity,
                            Intent(this@MainActivity, AdzeroVpnService::class.java).setAction(AdzeroVpnService.ACTION_START)
                        )
                    },
                    onStopProtection = {
                        startService(Intent(this@MainActivity, AdzeroVpnService::class.java).setAction(AdzeroVpnService.ACTION_STOP))
                    },
                    onRequestPermission = {
                        val permissionIntent: Intent? = VpnService.prepare(this@MainActivity)
                        if (permissionIntent == null) {
                            permissionGranted = true
                        } else {
                            vpnPermissionLauncher.launch(permissionIntent)
                        }
                    }
                    )
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun ADZEROTheme(content: @androidx.compose.runtime.Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Cyan,
            onPrimary = Night,
            background = Night,
            surface = Panel,
            onSurface = White,
            secondary = Muted
        ),
        content = content
    )
}

private enum class DashboardTab { HOME, PROTECTION, ACTIVITY, SETTINGS }

@androidx.compose.runtime.Composable
private fun DashboardScreen(
    permissionGranted: Boolean,
    onLogout: () -> Unit,
    onRequestPermission: () -> Unit,
    onStartProtection: () -> Unit,
    onStopProtection: () -> Unit
) {
    val context = LocalContext.current
    val enginePrefs = remember { context.getSharedPreferences("adzero_engine", Context.MODE_PRIVATE) }
    var engineState by remember { mutableStateOf(enginePrefs.getString("state", "STOPPED") ?: "STOPPED") }
    var engineDetail by remember { mutableStateOf(enginePrefs.getString("detail", "Protection is off") ?: "Protection is off") }
    var blockedCount by remember { mutableStateOf(enginePrefs.getLong("blocked_count", 0L)) }
    LaunchedEffect(Unit) {
        while (true) {
            engineState = enginePrefs.getString("state", "STOPPED") ?: "STOPPED"
            engineDetail = enginePrefs.getString("detail", "Protection is off") ?: "Protection is off"
            blockedCount = enginePrefs.getLong("blocked_count", 0L)
            delay(700)
        }
    }
    val clipboard = LocalClipboardManager.current
    val prefs = remember { context.getSharedPreferences("adzero_preferences", Context.MODE_PRIVATE) }
    var tab by remember { mutableStateOf(DashboardTab.HOME) }
    var adsTracking by remember { mutableStateOf(prefs.getBoolean("ads_tracking", true)) }
    var diagnostics by remember { mutableStateOf(prefs.getBoolean("diagnostics", false)) }
    var showEngineInfo by remember { mutableStateOf(false) }

    if (showEngineInfo) AlertDialog(
        onDismissRequest = { showEngineInfo = false },
        title = { Text("ADZERO engine status") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("State: $engineState", color = Cyan, fontWeight = FontWeight.Bold)
                Text(engineDetail, color = White)
                Text("DNS-only IPv4/UDP relay. Ads-and-trackers filtering is active only when a valid DNS filter list is loaded and enabled.", color = Muted)
            }
        },
        confirmButton = {
            if (permissionGranted && engineState != "RUNNING" && engineState != "STARTING" && engineState != "STOPPING") {
                Button(onClick = { showEngineInfo = false; onStartProtection() }) { Text("Retry start") }
            } else {
                Button(onClick = { showEngineInfo = false }) { Text("Close") }
            }
        },
        dismissButton = {
            Button(onClick = { showEngineInfo = false }) { Text("Dismiss") }
        },
        containerColor = Panel, titleContentColor = White, textContentColor = Muted
    )

    Surface(modifier = Modifier.fillMaxSize(), color = Night) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("ADZERO", color = White, fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                    Text("YOUR SPACE. YOUR CONTROL.", color = Muted, fontSize = 10.sp, letterSpacing = 1.6.sp)
                }
                IconButton(onClick = { tab = DashboardTab.SETTINGS }) {
                    Icon(Icons.Outlined.Tune, contentDescription = "Open settings", tint = Cyan)
                }
            }

            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 22.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                when (tab) {
                    DashboardTab.HOME -> {
                        Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(166.dp).background(PanelAlt, CircleShape), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.Security, contentDescription = "Protection inactive", tint = Cyan, modifier = Modifier.size(66.dp))
                            }
                            Text(
                                when (engineState) { "RUNNING" -> "DNS RELAY ACTIVE"; "STARTING" -> "STARTING"; "STOPPING" -> "STOPPING"; "ERROR" -> "ENGINE ERROR"; else -> "ENGINE NOT ACTIVE" },
                                color = White, fontSize = 19.sp, fontWeight = FontWeight.Bold
                            )
                            Text(
                                engineDetail,
                                color = Muted
                            )
                            Button(
                                onClick = {
                                    when (engineState) {
                                        "RUNNING" -> onStopProtection()
                                        "STARTING", "STOPPING" -> Unit
                                        else -> if (permissionGranted) onStartProtection() else onRequestPermission()
                                    }
                                },
                                enabled = engineState != "STARTING" && engineState != "STOPPING",
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    when (engineState) {
                                        "RUNNING" -> "Stop DNS relay"
                                        "STARTING" -> "Starting DNS relay…"
                                        "STOPPING" -> "Stopping DNS relay…"
                                        "ERROR" -> "Retry DNS relay"
                                        else -> if (permissionGranted) "Start DNS relay" else "Grant VPN permission"
                                    }
                                )
                            }
                            Button(onClick = { showEngineInfo = true }) { Text("What does ADZERO protect now?") }
                        }
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = Cyan)
                                    Text("  VPN permission", color = White, fontWeight = FontWeight.SemiBold)
                                }
                                Text(if (permissionGranted) "Permission granted. This does not mean filtering is running." else "Grant permission to allow Android local VPN use.", color = Muted)
                                Text(
                                    if (permissionGranted) "Permission granted — use the main Start button to launch the DNS relay."
                                    else "VPN permission is required before the relay can start.",
                                    color = if (permissionGranted) Cyan else Muted,
                                    fontSize = 13.sp
                                )
                                if (!permissionGranted) {
                                    Button(onClick = onRequestPermission, modifier = Modifier.fillMaxWidth()) {
                                        Text("Grant VPN permission")
                                    }
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            InfoTile(Modifier.weight(1f), "BLOCKED", blockedCount.toString(), "DNS block responses sent")
                            InfoTile(Modifier.weight(1f), "FILTER RULES", enginePrefs.getInt("filter_domain_count", 0).toString(), "Last loaded DNS rules")
                        }
                        Button(onClick = { tab = DashboardTab.PROTECTION }, modifier = Modifier.fillMaxWidth()) { Text("Configure protection") }
                    }
                    DashboardTab.PROTECTION -> {
                        Text("Protection", color = White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                        Text("The current AdGuard DNS filter combines advertising and tracking rules. Changes take effect the next time you start the DNS relay.", color = Muted)
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                PreferenceSwitch("Ads & trackers", "Community-maintained DNS filter", adsTracking) {
                                    adsTracking = it
                                    prefs.edit().putBoolean("ads_tracking", it).apply()
                                }
                                HorizontalDivider(color = PanelAlt)
                                Text("Malware and phishing lists are not integrated yet. These protections are not active.", color = Muted, fontSize = 13.sp)
                                Text("Filter source: AdGuard DNS filter", color = Cyan, fontSize = 12.sp)
                            }
                        }
                        Button(onClick = { showEngineInfo = true }, modifier = Modifier.fillMaxWidth()) { Text("Engine status") }
                    }
                    DashboardTab.ACTIVITY -> {
                        Text("Activity & diagnostics", color = White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("$blockedCount DNS requests blocked", color = White, fontWeight = FontWeight.Bold)
                                Text("Only actual blocked DNS responses are counted. Broader request and traffic statistics are not implemented yet.", color = Muted)
                                Text("Diagnostics sharing: ${if (diagnostics) "Enabled" else "Disabled"}", color = Cyan)
                                Button(onClick = {
                                    clipboard.setText(AnnotatedString("ADZERO diagnostics\nVersion: 0.4.0\nVPN permission: ${if (permissionGranted) "granted" else "not granted"}\nEngine: ${engineState}\nEngine detail: ${engineDetail}\nDNS filter rules: ${enginePrefs.getInt("filter_domain_count", 0)}\nDiagnostics sharing: ${if (diagnostics) "enabled" else "disabled"}"))
                                    Toast.makeText(context, "Diagnostic summary copied", Toast.LENGTH_SHORT).show()
                                }, modifier = Modifier.fillMaxWidth()) { Text("Copy diagnostic summary") }
                            }
                        }
                        MissedAdIntelligencePanel()
                    }
                    DashboardTab.SETTINGS -> {
                        Text("Settings", color = White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                PreferenceSwitch("Diagnostics sharing", "Local copy only; nothing is uploaded", diagnostics) { diagnostics = it; prefs.edit().putBoolean("diagnostics", it).apply() }
                                HorizontalDivider(color = PanelAlt)
                                Text("Privacy", color = White, fontWeight = FontWeight.SemiBold)
                                Text("Account and local-only mode. DNS protection stays on this device and does not require a sign-in.", color = Muted)
                                Button(onClick = onLogout, modifier = Modifier.fillMaxWidth()) { Text("Sign out") }
                                Text("VPN mode", color = White, fontWeight = FontWeight.SemiBold)
                                Text("On-device DNS-only IPv4/UDP VPN relay. Ordinary app traffic is not routed through the tunnel.", color = Muted)
                                Text("Version 0.4.0 • Early access", color = Muted)
                            }
                        }
                        Button(onClick = { showEngineInfo = true }, modifier = Modifier.fillMaxWidth()) { Text("Engine lifecycle status") }
                    }
                }
                Text("ADZERO  •  EARLY ACCESS  •  v0.4.0", color = Muted, fontSize = 10.sp, letterSpacing = 1.sp)
            }

            NavigationBar(containerColor = Panel) {
                val tabs = listOf(DashboardTab.HOME, DashboardTab.PROTECTION, DashboardTab.ACTIVITY, DashboardTab.SETTINGS)
                val icons = listOf(Icons.Outlined.Home, Icons.Outlined.Security, Icons.Outlined.BugReport, Icons.Outlined.Settings)
                tabs.forEachIndexed { index, item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { tab = item },
                        icon = { Icon(icons[index], contentDescription = item.name) },
                        label = { Text(item.name.lowercase().replaceFirstChar { it.uppercase() }) }
                    )
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun PreferenceSwitch(title: String, description: String, checked: Boolean, onChanged: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = White, fontWeight = FontWeight.SemiBold)
            Text(description, color = Muted, fontSize = 12.sp)
        }
        androidx.compose.material3.Switch(checked = checked, onCheckedChange = onChanged)
    }
}


@androidx.compose.runtime.Composable
private fun InfoTile(modifier: Modifier = Modifier, title: String, value: String, note: String) {
    Card(modifier, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = Muted, fontSize = 10.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
            Text(value, color = White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
            Text(note, color = Muted, fontSize = 11.sp)
        }
    }
}

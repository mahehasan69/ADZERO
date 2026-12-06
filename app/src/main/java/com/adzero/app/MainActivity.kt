package com.adzero.app

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
                DashboardScreen(
                    permissionGranted = permissionGranted,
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

@androidx.compose.runtime.Composable
private fun DashboardScreen(
    permissionGranted: Boolean,
    onRequestPermission: () -> Unit
) {
    var showSettings by remember { mutableStateOf(false) }
    var showPermissionInfo by remember { mutableStateOf(false) }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("ADZERO settings") },
            text = {
                Text("Protection is not available yet. DNS filtering, filter lists, and VPN controls are still under development. No traffic is being filtered.")
            },
            confirmButton = {
                Button(onClick = { showSettings = false }) { Text("Close") }
            },
            containerColor = Panel,
            titleContentColor = White,
            textContentColor = Muted
        )
    }

    if (showPermissionInfo) {
        AlertDialog(
            onDismissRequest = { showPermissionInfo = false },
            title = { Text("VPN permission granted") },
            text = {
                Text("Android permission is ready, but ADZERO's traffic-filtering engine is not implemented. Your device is not protected by ADZERO yet.")
            },
            confirmButton = {
                Button(onClick = { showPermissionInfo = false }) { Text("Got it") }
            },
            containerColor = Panel,
            titleContentColor = White,
            textContentColor = Muted
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Night
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "ADZERO",
                        color = White,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp
                    )
                    Text(
                        text = "YOUR SPACE. YOUR CONTROL.",
                        color = Muted,
                        fontSize = 10.sp,
                        letterSpacing = 1.6.sp
                    )
                }
                IconButton(
                    onClick = { showSettings = true },
                    modifier = Modifier
                        .size(44.dp)
                        .background(PanelAlt, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = "Open settings",
                        tint = Cyan
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(174.dp)
                        .background(PanelAlt, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(142.dp)
                            .background(Panel, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Security,
                            contentDescription = "ADZERO shield",
                            tint = Cyan,
                            modifier = Modifier.size(66.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "ENGINE NOT ACTIVE",
                    color = White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "Your device is not being filtered yet.",
                    color = Muted,
                    fontSize = 13.sp
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Panel)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = Cyan
                        )
                        Text(
                            text = "  VPN permission",
                            color = White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = if (permissionGranted) {
                            "Permission granted. Traffic filtering is not implemented yet."
                        } else {
                            "ADZERO will use Android's local VPN API for on-device filtering. No remote VPN server is planned."
                        },
                        color = Muted,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                    Button(
                        onClick = {
                            if (permissionGranted) showPermissionInfo = true
                            else onRequestPermission()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Cyan,
                            contentColor = Night
                        ),
                        shape = RoundedCornerShape(13.dp)
                    ) {
                        Text(
                            text = if (permissionGranted) {
                                "View permission status"
                            } else {
                                "Review VPN permission"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                InfoTile(
                    modifier = Modifier.weight(1f),
                    title = "BLOCKED",
                    value = "—",
                    note = "Engine pending"
                )
                InfoTile(
                    modifier = Modifier.weight(1f),
                    title = "FILTER LISTS",
                    value = "0",
                    note = "Not installed"
                )
            }

            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "ADZERO  •  EARLY ACCESS  •  v0.1.0",
                modifier = Modifier.fillMaxWidth(),
                color = Muted,
                fontSize = 10.sp,
                letterSpacing = 1.sp
            )
        }
    }
}

@androidx.compose.runtime.Composable
private fun InfoTile(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    note: String
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                color = Muted,
                fontSize = 10.sp,
                letterSpacing = 1.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = value,
                color = White,
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = note,
                color = Muted,
                fontSize = 11.sp
            )
        }
    }
}

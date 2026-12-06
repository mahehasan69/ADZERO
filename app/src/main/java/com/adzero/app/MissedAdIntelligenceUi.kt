package com.adzero.app

import android.widget.Toast
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val IntelligencePanel = Color(0xFF111824)
private val IntelligenceText = Color(0xFFF4F7FB)
private val IntelligenceMuted = Color(0xFF91A0B4)
private val IntelligenceCyan = Color(0xFF54E5D2)

/** User-reviewed intelligence. Nothing is uploaded and reports never auto-block. */
@Composable
fun MissedAdIntelligencePanel() {
    val context = LocalContext.current
    var evidenceEnabled by remember { mutableStateOf(MissedAdIntelligence.isEvidenceEnabled(context)) }
    var candidates by remember { mutableStateOf(MissedAdIntelligence.recentCandidates(context)) }
    var reports by remember { mutableStateOf(MissedAdIntelligence.reports(context)) }
    var showReport by remember { mutableStateOf(false) }
    var appName by remember { mutableStateOf("") }
    var domain by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var screenshotUri by remember { mutableStateOf<Uri?>(null) }
    val screenshotPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { screenshotUri = it }

    fun refresh() {
        candidates = MissedAdIntelligence.recentCandidates(context)
        reports = MissedAdIntelligence.reports(context)
    }

    LaunchedEffect(evidenceEnabled) {
        while (true) {
            refresh()
            kotlinx.coroutines.delay(3000)
        }
    }

    if (showReport) {
        AlertDialog(
            onDismissRequest = { showReport = false },
            title = { Text("Report a missed ad") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = appName, onValueChange = { appName = it }, label = { Text("App or website") }, singleLine = true)
                    OutlinedTextField(value = domain, onValueChange = { domain = it }, label = { Text("Ad domain (optional)") }, singleLine = true)
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("What did you see?") }, minLines = 2)
                    Button(onClick = { screenshotPicker.launch("image/*") }) { Text(if (screenshotUri == null) "Attach screenshot (optional)" else "Screenshot attached") }
                    Text("Screenshot stays on this device. Choose a recent DNS domain only if it looks related to the ad; a nearby request is not proof.", color = IntelligenceMuted, fontSize = 12.sp)
                    candidates.take(8).forEach { candidate ->
                        TextButton(onClick = { domain = candidate.hostname }) {
                            Text(candidate.hostname, color = IntelligenceCyan)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    try {
                        MissedAdIntelligence.submitReport(context, appName, domain, notes, screenshotUri)
                        appName = ""; domain = ""; notes = ""; screenshotUri = null
                        showReport = false
                        refresh()
                        Toast.makeText(context, "Report saved locally for review", Toast.LENGTH_SHORT).show()
                    } catch (error: Exception) {
                        Toast.makeText(context, error.message ?: "Could not save report", Toast.LENGTH_LONG).show()
                    }
                }) { Text("Save report") }
            },
            dismissButton = { TextButton(onClick = { showReport = false }) { Text("Cancel") } }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Missed Ad Intelligence", color = IntelligenceText, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Card(colors = CardDefaults.cardColors(containerColor = IntelligencePanel)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("Short DNS evidence buffer", color = IntelligenceText, fontWeight = FontWeight.SemiBold)
                        Text("Opt-in • on-device • 10-minute expiry", color = IntelligenceMuted, fontSize = 12.sp)
                    }
                    Switch(checked = evidenceEnabled, onCheckedChange = {
                        evidenceEnabled = it
                        MissedAdIntelligence.setEvidenceEnabled(context, it)
                        refresh()
                    })
                }
                Text(
                    if (evidenceEnabled) "ADZERO temporarily stores DNS hostnames only to help correlate a report. It does not capture screen contents, page text or passwords."
                    else "Off by default. Turn this on only if you want recent DNS hostnames available when reporting a missed ad.",
                    color = IntelligenceMuted,
                    fontSize = 12.sp
                )
            }
        }

        Button(onClick = { showReport = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Report a missed ad")
        }

        Card(colors = CardDefaults.cardColors(containerColor = IntelligencePanel)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Recent DNS candidates", color = IntelligenceText, fontWeight = FontWeight.SemiBold)
                Text("These are domains contacted recently, not confirmed ads.", color = IntelligenceMuted, fontSize = 12.sp)
                if (candidates.isEmpty()) {
                    Text("No recent evidence. Enable the buffer and use ADZERO before reporting.", color = IntelligenceMuted)
                } else {
                    candidates.take(10).forEach { item ->
                        Text(item.hostname, color = IntelligenceCyan, fontSize = 13.sp)
                    }
                }
            }
        }

        Text("Reports awaiting your review", color = IntelligenceText, fontWeight = FontWeight.Bold)
        if (reports.none { it.status == "PENDING" }) {
            Text("No pending reports.", color = IntelligenceMuted)
        }
        reports.filter { it.status == "PENDING" }.forEach { report ->
            Card(colors = CardDefaults.cardColors(containerColor = IntelligencePanel)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(report.appName.ifBlank { "Unspecified app" }, color = IntelligenceText, fontWeight = FontWeight.SemiBold)
                    Text(report.domain.ifBlank { "No domain supplied" }, color = IntelligenceCyan)
                    if (report.notes.isNotBlank()) Text(report.notes, color = IntelligenceMuted)
                    if (report.screenshotFile != null) Text("Screenshot saved on this device", color = IntelligenceCyan, fontSize = 11.sp)
                    Text("A report is not proof that this domain serves ads. Verify before approving.", color = IntelligenceMuted, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            if (report.domain.isBlank()) {
                                Toast.makeText(context, "Add a valid domain before approving", Toast.LENGTH_SHORT).show()
                            } else {
                                MissedAdIntelligence.approve(context, report.id)
                                refresh()
                            }
                        }) { Text("I verified — block") }
                        TextButton(onClick = { MissedAdIntelligence.reject(context, report.id); refresh() }) { Text("Reject") }
                    }
                }
            }
        }

        Text("Approved custom rules", color = IntelligenceText, fontWeight = FontWeight.Bold)
        reports.filter { it.status == "APPROVED" }.forEach { report ->
            Card(colors = CardDefaults.cardColors(containerColor = IntelligencePanel)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(report.domain, color = IntelligenceText)
                        Text("Active after restarting DNS relay", color = IntelligenceMuted, fontSize = 11.sp)
                    }
                    TextButton(onClick = { MissedAdIntelligence.undoApproval(context, report.id); refresh() }) { Text("Undo") }
                }
            }
        }
    }
}

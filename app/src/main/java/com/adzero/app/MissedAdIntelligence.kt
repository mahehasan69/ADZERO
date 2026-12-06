package com.adzero.app

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class DnsEvidence(val hostname: String, val timestamp: Long)
data class MissedAdReport(
    val id: String,
    val appName: String,
    val domain: String,
    val notes: String,
    val timestamp: Long,
    val status: String,
    val screenshotFile: String?
)

/**
 * Local-only ad-miss evidence. DNS metadata is opt-in, expires after ten minutes,
 * and is capped. It is not a browsing-history recorder and is never uploaded.
 */
object MissedAdIntelligence {
    private const val PREFS = "adzero_intelligence"
    private const val KEY_EVIDENCE = "recent_dns_evidence"
    private const val KEY_REPORTS = "missed_ad_reports"
    private const val KEY_APPROVED = "approved_custom_domains"
    private const val WINDOW_MS = 10 * 60 * 1000L
    private const val MAX_EVIDENCE = 120
    private const val MAX_REPORTS = 100
    private const val MAX_SCREENSHOT_BYTES = 5 * 1024 * 1024

    fun isEvidenceEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean("dns_evidence_enabled", false)

    fun setEvidenceEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putBoolean("dns_evidence_enabled", enabled)
            .putString(KEY_EVIDENCE, "[]").apply()
    }

    fun recordDnsLookup(context: Context, hostname: String, now: Long = System.currentTimeMillis()) {
        if (!isEvidenceEnabled(context)) return
        val host = normalizeDomain(hostname) ?: return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val items = JSONArray(prefs.getString(KEY_EVIDENCE, "[]") ?: "[]")
        val kept = JSONArray()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val timestamp = item.optLong("timestamp", 0L)
            if (now - timestamp in 0L..WINDOW_MS) kept.put(item)
        }
        kept.put(JSONObject().put("hostname", host).put("timestamp", now))
        val trimmed = JSONArray()
        val start = (kept.length() - MAX_EVIDENCE).coerceAtLeast(0)
        for (i in start until kept.length()) trimmed.put(kept.getJSONObject(i))
        prefs.edit().putString(KEY_EVIDENCE, trimmed.toString()).apply()
    }

    fun recentCandidates(context: Context, now: Long = System.currentTimeMillis()): List<DnsEvidence> {
        if (!isEvidenceEnabled(context)) return emptyList()
        val items = JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_EVIDENCE, "[]") ?: "[]")
        val latest = LinkedHashMap<String, Long>()
        val fresh = JSONArray()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val host = normalizeDomain(item.optString("hostname")) ?: continue
            val timestamp = item.optLong("timestamp", 0L)
            if (now - timestamp in 0L..WINDOW_MS) {
                fresh.put(item)
                latest[host] = maxOf(latest[host] ?: 0L, timestamp)
            }
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_EVIDENCE, fresh.toString()).apply()
        return latest.map { DnsEvidence(it.key, it.value) }.sortedByDescending { it.timestamp }
    }

    fun submitReport(
        context: Context,
        appName: String,
        domain: String,
        notes: String,
        screenshotUri: Uri? = null
    ): String {
        val normalized = if (domain.isBlank()) "" else
            normalizeDomain(domain) ?: throw IllegalArgumentException("Enter a valid domain name")
        val screenshot = screenshotUri?.let { copyScreenshot(context, it) }
        val id = UUID.randomUUID().toString()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val items = JSONArray(prefs.getString(KEY_REPORTS, "[]") ?: "[]")
        val report = JSONObject()
            .put("id", id)
            .put("appName", appName.trim().take(80))
            .put("domain", normalized)
            .put("notes", notes.trim().take(500))
            .put("timestamp", System.currentTimeMillis())
            .put("status", "PENDING")
            .put("screenshotFile", screenshot ?: JSONObject.NULL)
        items.put(report)
        val trimmed = JSONArray()
        val start = (items.length() - MAX_REPORTS).coerceAtLeast(0)
        for (i in start until items.length()) trimmed.put(items.getJSONObject(i))
        prefs.edit().putString(KEY_REPORTS, trimmed.toString()).apply()
        return id
    }

    fun reports(context: Context): List<MissedAdReport> {
        val items = JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_REPORTS, "[]") ?: "[]")
        return (0 until items.length()).mapNotNull { index ->
            val item = items.optJSONObject(index) ?: return@mapNotNull null
            MissedAdReport(
                id = item.optString("id"),
                appName = item.optString("appName"),
                domain = item.optString("domain"),
                notes = item.optString("notes"),
                timestamp = item.optLong("timestamp"),
                status = item.optString("status", "PENDING"),
                screenshotFile = item.optString("screenshotFile").takeIf { it.isNotBlank() && it != "null" }
            )
        }.sortedByDescending { it.timestamp }
    }

    fun approve(context: Context, reportId: String) {
        updateStatus(context, reportId, "APPROVED")
        rebuildApprovedDomains(context)
    }

    fun reject(context: Context, reportId: String) {
        updateStatus(context, reportId, "REJECTED")
        rebuildApprovedDomains(context)
    }

    fun undoApproval(context: Context, reportId: String) {
        updateStatus(context, reportId, "REVERTED")
        rebuildApprovedDomains(context)
    }

    fun approvedDomains(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_APPROVED, emptySet())?.toSet() ?: emptySet()

    private fun updateStatus(context: Context, reportId: String, status: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = JSONArray(prefs.getString(KEY_REPORTS, "[]") ?: "[]")
        val updated = JSONArray()
        for (i in 0 until old.length()) {
            val item = old.getJSONObject(i)
            if (item.optString("id") == reportId) item.put("status", status)
            updated.put(item)
        }
        prefs.edit().putString(KEY_REPORTS, updated.toString()).apply()
    }

    private fun rebuildApprovedDomains(context: Context) {
        val domains = reports(context).filter { it.status == "APPROVED" }
            .mapNotNull { report -> if (report.domain.isBlank()) null else normalizeDomain(report.domain) }.toSet()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet(KEY_APPROVED, domains).apply()
    }

    private fun copyScreenshot(context: Context, uri: Uri): String {
        val file = File(context.filesDir, "missed-ad-${UUID.randomUUID()}.image")
        val temp = File(file.parentFile, file.name + ".tmp")
        try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: error("Could not open the selected screenshot")
            stream.use { input ->
                FileOutputStream(temp).use { output ->
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= MAX_SCREENSHOT_BYTES) { "Screenshot exceeds 5 MB" }
                        output.write(buffer, 0, count)
                    }
                }
            }
            if (!temp.renameTo(file)) error("Could not save screenshot")
            return file.name
        } catch (error: Exception) {
            temp.delete()
            file.delete()
            throw error
        }
    }

    internal fun normalizeDomain(value: String): String? {
        val host = value.trim().trimEnd('.').lowercase()
        if (host.length !in 3..253 || host.contains("://") || host.any {
                it.isWhitespace() || it == '/' || it == ':' || it == '@'
            }) return null
        val labels = host.split('.')
        if (labels.size < 2 || labels.any { label ->
                label.length !in 1..63 || !label.first().isLetterOrDigit() ||
                    !label.last().isLetterOrDigit() ||
                    label.any { !(it.isLetterOrDigit() || it == '-') }
            }) return null
        return host
    }
}

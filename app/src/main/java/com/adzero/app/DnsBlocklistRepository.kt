package com.adzero.app

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class DnsBlocklistLoadResult(
    val domains: Set<String>,
    val allowedDomains: Set<String>,
    val source: String,
    val updated: Boolean,
    val warning: String? = null
)

/** Downloads a public DNS-compatible list and keeps the last known-good copy locally. */
object DnsBlocklistRepository {
    const val SOURCE_URL = "https://adguardteam.github.io/AdGuardSDNSFilter/Filters/filter.txt"
    private const val CACHE_FILE = "adzero-adguard-dns-filter.txt"
    private const val MAX_BYTES = 8 * 1024 * 1024
    private const val MIN_VALID_DOMAINS = 100
    private const val MAX_AGE_MS = 24L * 60L * 60L * 1000L

    fun load(context: Context): DnsBlocklistLoadResult {
        val cache = File(context.filesDir, CACHE_FILE)
        val backup = File(context.filesDir, "$CACHE_FILE.bak")
        val temporary = File(context.filesDir, "$CACHE_FILE.tmp")
        if (!cache.exists() && backup.exists()) backup.renameTo(cache)
        if (temporary.exists()) temporary.delete()
        if (cache.exists() && System.currentTimeMillis() - cache.lastModified() < MAX_AGE_MS) {
            val cached = parseCached(cache)
            if (cached != null) return DnsBlocklistLoadResult(cached.blockedDomains, cached.allowedDomains, "AdGuard DNS filter (cached)", false)
        }

        return try {
            val text = download()
            val parsed = DnsBlocklistParser.parse(text)
            require(parsed.blockedDomains.size >= MIN_VALID_DOMAINS) {
                "Downloaded list contained too few valid blocking rules"
            }
            val temporary = File(context.filesDir, "$CACHE_FILE.tmp")
            val backup = File(context.filesDir, "$CACHE_FILE.bak")
            temporary.writeText(text, Charsets.UTF_8)
            // Preserve the last known-good cache until the replacement is safely installed.
            if (backup.exists() && !backup.delete()) error("Could not clear old blocklist backup")
            val hadCache = cache.exists()
            if (hadCache && !cache.renameTo(backup)) error("Could not preserve the previous blocklist cache")
            if (!temporary.renameTo(cache)) {
                if (hadCache) backup.renameTo(cache)
                error("Could not save the new blocklist cache")
            }
            if (backup.exists()) backup.delete()
            DnsBlocklistLoadResult(parsed.blockedDomains, parsed.allowedDomains, "AdGuard DNS filter", true)
        } catch (error: Exception) {
            val cached = if (cache.exists()) parseCached(cache) else if (backup.exists()) parseCached(backup) else null
            if (cached != null) {
                DnsBlocklistLoadResult(cached.blockedDomains, cached.allowedDomains, "AdGuard DNS filter (last known-good cache)", false,
                    "Update failed; using the previously downloaded list")
            } else {
                DnsBlocklistLoadResult(emptySet(), emptySet(), "No filter list loaded", false,
                    "Blocklist download failed: ${error.message ?: error.javaClass.simpleName}")
            }
        }
    }

    private fun parseCached(file: File): ParsedDnsBlocklist? = try {
        val parsed = DnsBlocklistParser.parse(file.readText(Charsets.UTF_8))
        parsed.takeIf { it.blockedDomains.size >= MIN_VALID_DOMAINS }
    } catch (_: Exception) {
        null
    }

    private fun download(): String {
        val connection = (URL(SOURCE_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 12_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "ADZERO-Android/0.3")
            setRequestProperty("Accept", "text/plain")
        }
        try {
            val code = connection.responseCode
            require(code == HttpURLConnection.HTTP_OK) { "Blocklist server returned HTTP $code" }
            val declaredLength = connection.contentLengthLong
            require(declaredLength <= MAX_BYTES || declaredLength == -1L) { "Blocklist is larger than 8 MB" }
            val output = java.io.ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    require(output.size().toLong() + count <= MAX_BYTES) { "Blocklist exceeded the 8 MB limit" }
                    output.write(buffer, 0, count)
                }
            }
            return output.toString(Charsets.UTF_8.name())
        } finally {
            connection.disconnect()
        }
    }
}

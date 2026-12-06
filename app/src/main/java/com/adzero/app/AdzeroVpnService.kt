package com.adzero.app

import android.app.NotificationChannel
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import android.app.PendingIntent
import java.util.concurrent.atomic.AtomicBoolean

/**
 * DNS-only local VPN relay. Only 10.111.0.1/32 is routed into the TUN;
 * ordinary IPv4 traffic keeps using Android's normal network route.
 * This milestone relays DNS only and applies supported rules from the locally cached AdGuard DNS filter.
 */
class AdzeroVpnService : VpnService() {
    companion object {
        const val ACTION_START = "com.adzero.app.action.START"
        const val ACTION_STOP = "com.adzero.app.action.STOP"
        private const val CHANNEL_ID = "adzero_protection"
        private const val NOTIFICATION_ID = 4101
        private const val PREFS = "adzero_engine"
        private const val DNS_IP = "10.111.0.1"
        private const val CLIENT_IP = "10.111.0.2"
        private const val UPSTREAM_DNS = "1.1.1.1"
    }

    private val stopping = AtomicBoolean(false)
    @Volatile private var tun: ParcelFileDescriptor? = null
    @Volatile private var worker: Thread? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopEngine()
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (worker?.isAlive == true) return START_NOT_STICKY
        if (VpnService.prepare(this) != null) {
            saveState("ERROR", "VPN permission is not granted")
            stopSelf(startId)
            return START_NOT_STICKY
        }
        stopping.set(false)
        try {
            startInForeground()
        } catch (t: Throwable) {
            saveState("ERROR", "Could not start foreground VPN service: ${t.message ?: t.javaClass.simpleName}")
            stopSelf(startId)
            return START_NOT_STICKY
        }
        saveState("STARTING", "Preparing local DNS relay")
        worker = Thread({ runTunnel() }, "ADZERO-DNS-Relay").also { it.start() }
        return START_NOT_STICKY
    }

    private fun runTunnel() {
        try {
            val blocklist = DnsBlocklistRepository.load(this)
            val filterPrefs = getSharedPreferences("adzero_preferences", MODE_PRIVATE)
            val enabledCategories = if (filterPrefs.getBoolean("ads_tracking", true)) {
                setOf(FilterCategory.ADVERTISING)
            } else emptySet()
            val userApprovedDomains = MissedAdIntelligence.approvedDomains(this)
            val activeDomainCount = blocklist.domains.size + userApprovedDomains.size
            val policy = DomainPolicy(
                blockedDomains = mapOf(FilterCategory.ADVERTISING to (blocklist.domains + userApprovedDomains)),
                allowedDomains = blocklist.allowedDomains
            )
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putInt("filter_domain_count", activeDomainCount)
                .putString("filter_source", blocklist.source)
                .putBoolean("filter_enabled", enabledCategories.isNotEmpty() && activeDomainCount > 0)
                .apply()

            val dnsAddress = InetAddress.getByName(DNS_IP)
            val descriptor = Builder()
                .setSession("ADZERO DNS protection")
                .setMtu(1500)
                .addAddress(CLIENT_IP, 32)
                .addDnsServer(dnsAddress)
                .addRoute(dnsAddress, 32)
                .establish() ?: error("Android did not create the VPN interface")
            tun = descriptor
            val input = FileInputStream(descriptor.fileDescriptor)
            val output = FileOutputStream(descriptor.fileDescriptor)
            val dnsIpBytes = dnsAddress.address
            val engine = DnsFilterEngine(policy, enabledCategories)
            val buffer = ByteArray(32767)

            val detail = if (activeDomainCount > 0 && enabledCategories.isNotEmpty()) {
                "DNS relay active; $activeDomainCount ads-and-trackers rules active (including user-approved rules)"
            } else if (blocklist.warning != null) {
                "DNS relay active without filtering: ${blocklist.warning}"
            } else {
                "DNS relay active; ads-and-trackers filtering is disabled"
            }
            saveState("RUNNING", detail)
            updateRunningNotification(detail)
            while (!stopping.get() && !Thread.currentThread().isInterrupted) {
                val length = input.read(buffer)
                if (length < 0) {
                    if (!stopping.get()) error("VPN interface closed unexpectedly")
                    break
                }
                if (length == 0) continue
                val request = Ipv4UdpPacket.parse(buffer.copyOf(length), dnsIpBytes) ?: continue
                val observedQuestion = DnsWire.parseQuery(request.payload)
                if (observedQuestion != null) {
                    MissedAdIntelligence.recordDnsLookup(this, observedQuestion.hostname)
                }
                val dnsReply = when (val decision = engine.process(request.payload)) {
                    is DnsFilterResult.Respond -> {
                        val stats = getSharedPreferences(PREFS, MODE_PRIVATE)
                        val nextCount = stats.getLong("blocked_count", 0L) + 1L
                        stats.edit().putLong("blocked_count", nextCount).apply()
                        decision.packet
                    }
                    is DnsFilterResult.Forward -> forwardDns(decision.question)
                        ?: DnsWire.serverFailure(decision.question)
                    DnsFilterResult.Drop -> continue
                }
                val responsePacket = Ipv4UdpPacket.response(request, dnsReply, dnsIpBytes) ?: continue
                output.write(responsePacket)
            }
        } catch (t: Exception) {
            if (!stopping.get()) saveState("ERROR", (t.message ?: t.javaClass.simpleName).take(220))
        } finally {
            try { tun?.close() } catch (_: Exception) {}
            tun = null
            if (stopping.get()) saveState("STOPPED", "Protection is off")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun forwardDns(question: DnsQuestion): ByteArray? {
        val resolver = InetSocketAddress(InetAddress.getByName(UPSTREAM_DNS), 53)
        val udpResult = DnsUpstreamClient(
            resolver = resolver,
            timeoutMillis = 4500,
            protectSocket = { socket -> protect(socket) }
        ).resolve(question)
        if (udpResult is DnsUpstreamResult.Success) return udpResult.packet

        // UDP DNS can fail or be truncated on some networks. Retry over a
        // protected TCP socket instead of immediately returning SERVFAIL.
        return when (
            val tcpResult = DnsTcpUpstreamClient(
                resolver = resolver,
                timeoutMillis = 4500,
                protectSocket = { socket -> protect(socket) }
            ).resolve(question)
        ) {
            is DnsUpstreamResult.Success -> tcpResult.packet
            is DnsUpstreamResult.Failure -> null
        }
    }

    private fun updateRunningNotification(detail: String) {
        val stopIntent = Intent(this, AdzeroVpnService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(
            this,
            4102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("ADZERO DNS relay")
            .setContentText(detail.take(110))
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopPendingIntent)
            .build()
        getSystemService(android.app.NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
    }

    private fun stopEngine() {
        stopping.set(true)
        try { tun?.close() } catch (_: Exception) {}
        worker?.interrupt()
        saveState("STOPPED", "Protection is off")
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onRevoke() {
        stopEngine()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopping.set(true)
        try { tun?.close() } catch (_: Exception) {}
        worker?.interrupt()
        val currentState = getSharedPreferences(PREFS, MODE_PRIVATE).getString("state", "STOPPED")
        if (currentState != "ERROR" && currentState != "STOPPED") {
            saveState("STOPPED", "VPN service stopped; start protection again if needed")
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun saveState(state: String, detail: String) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putString("state", state).putString("detail", detail).apply()
    }

    private fun startInForeground() {
        val manager = getSystemService(android.app.NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "ADZERO protection", android.app.NotificationManager.IMPORTANCE_LOW)
            )
        }
        val stopIntent = Intent(this, AdzeroVpnService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(
            this,
            4102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("ADZERO DNS relay")
            .setContentText("Starting DNS relay and loading the DNS filter list.")
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopPendingIntent)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }
}
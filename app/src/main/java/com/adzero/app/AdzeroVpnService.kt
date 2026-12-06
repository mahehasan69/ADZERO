package com.adzero.app

import android.net.VpnService
import android.content.Intent

/**
 * Android VPN entry point.
 *
 * Intentionally does not establish a TUN interface yet: doing so without a
 * complete packet-forwarding loop would interrupt the device's connectivity.
 * The service will only be activated after the DNS transport is implemented
 * and tested in isolation.
 */
class AdzeroVpnService : VpnService() {
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        stopSelf(startId)
        return START_NOT_STICKY
    }
}

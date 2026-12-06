package com.adzero.app

enum class ProtectionEngineState { STOPPED, STARTING, RUNNING, STOPPING, ERROR }

/**
 * Lifecycle guard for the future VPN engine. RUNNING may only be set after
 * TUN creation and bidirectional packet forwarding have both succeeded.
 */
class ProtectionEngineLifecycle {
    var state: ProtectionEngineState = ProtectionEngineState.STOPPED
        private set
    var errorMessage: String? = null
        private set

    fun beginStart() {
        check(state == ProtectionEngineState.STOPPED || state == ProtectionEngineState.ERROR)
        errorMessage = null
        state = ProtectionEngineState.STARTING
    }

    fun markRunning() {
        check(state == ProtectionEngineState.STARTING)
        state = ProtectionEngineState.RUNNING
    }

    fun beginStop() {
        if (state == ProtectionEngineState.STOPPED) return
        check(state == ProtectionEngineState.STARTING || state == ProtectionEngineState.RUNNING || state == ProtectionEngineState.ERROR)
        state = ProtectionEngineState.STOPPING
    }

    fun markStopped() {
        check(state == ProtectionEngineState.STOPPING)
        state = ProtectionEngineState.STOPPED
        errorMessage = null
    }

    fun fail(message: String) {
        errorMessage = message.take(240).ifBlank { "Unknown engine error" }
        state = ProtectionEngineState.ERROR
    }
}

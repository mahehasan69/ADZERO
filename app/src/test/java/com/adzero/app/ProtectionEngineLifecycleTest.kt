package com.adzero.app

import org.junit.Assert.assertEquals
import org.junit.Test

class ProtectionEngineLifecycleTest {
    @Test fun followsStartRunStopSequence() {
        val lifecycle = ProtectionEngineLifecycle()
        lifecycle.beginStart()
        assertEquals(ProtectionEngineState.STARTING, lifecycle.state)
        lifecycle.markRunning()
        assertEquals(ProtectionEngineState.RUNNING, lifecycle.state)
        lifecycle.beginStop()
        lifecycle.markStopped()
        assertEquals(ProtectionEngineState.STOPPED, lifecycle.state)
    }

    @Test fun recordsFailureAndAllowsRetry() {
        val lifecycle = ProtectionEngineLifecycle()
        lifecycle.fail("Packet forwarding is not configured")
        assertEquals(ProtectionEngineState.ERROR, lifecycle.state)
        assertEquals("Packet forwarding is not configured", lifecycle.errorMessage)
        lifecycle.beginStart()
        assertEquals(ProtectionEngineState.STARTING, lifecycle.state)
        assertEquals(null, lifecycle.errorMessage)
    }

    @Test(expected = IllegalStateException::class)
    fun cannotReportRunningWithoutStarting() {
        ProtectionEngineLifecycle().markRunning()
    }
}

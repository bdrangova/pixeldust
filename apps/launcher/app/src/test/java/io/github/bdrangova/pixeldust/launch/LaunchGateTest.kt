package io.github.bdrangova.pixeldust.launch

import org.junit.Assert.*
import org.junit.Test

class LaunchGateTest {
    @Test fun rapidPlayCannotOpenTwoTargets() {
        val gate = LaunchGate()
        assertTrue(gate.begin("first"))
        assertFalse(gate.begin("first"))
        assertFalse(gate.begin("second"))
        assertNull(gate.returned())
        gate.paused()
        assertFalse(gate.begin("second"))
        assertEquals("first", gate.returned())
        assertNull(gate.returned())
        assertTrue(gate.begin("second"))
    }

    @Test fun failedLaunchAllowsImmediateRetryAndNoFalseReturn() {
        val gate = LaunchGate()
        gate.begin("missing")
        gate.reset()
        gate.paused()
        assertNull(gate.returned())
        assertTrue(gate.begin("missing"))
    }

    @Test fun unrelatedPauseOrRestartDoesNotCreateHandoff() {
        val gate = LaunchGate()
        gate.paused()
        assertNull(gate.returned())
        gate.begin("target")
        gate.paused()
        assertNull(LaunchGate().returned())
    }

    @Test fun leavingWhileCheckingAccessCannotRecordAnOpen() {
        val gate = LaunchGate()
        assertTrue(gate.begin("copy", preparing = true))
        gate.paused()
        assertNull(gate.returned())
        assertFalse(gate.begin("another"))
        gate.dispatched()
        gate.paused()
        assertEquals("copy", gate.returned())
    }
}

package com.qingyu.weather.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StepSyncClientTest {
    @Test
    fun normalizeHostAddsDefaultPortAndStripsSchemeAndPath() {
        assertEquals("192.168.0.14:8765", StepSyncClient.normalizeHost("192.168.0.14"))
        assertEquals("192.168.0.14:8765", StepSyncClient.normalizeHost("http://192.168.0.14:8765/steps"))
        assertEquals("192.168.0.14:9000", StepSyncClient.normalizeHost("192.168.0.14:9000"))
    }

    @Test
    fun endpointBuildsStepsUrlAndRejectsBlank() {
        assertEquals("http://192.168.0.14:8765/steps", StepSyncClient.endpoint("192.168.0.14"))
        assertNull(StepSyncClient.normalizeHost("  "))
        assertNull(StepSyncClient.endpoint(""))
    }
}
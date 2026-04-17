package com.example.sdkcollectorlab

import com.example.sdkcollectorlab.sdk.FakeSdkCollector
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeSdkCollectorTest {
    @Test
    fun collect_requiresInitialization() = runTest {
        val collector = FakeSdkCollector()

        val result = runCatching { collector.collectBasicInfo() }

        assertTrue(result.isFailure)
        assertFalse(collector.isInitialized.value)
    }

    @Test
    fun initialize_updatesState() = runTest {
        val collector = FakeSdkCollector()

        val response = collector.initialize()

        assertTrue(collector.isInitialized.value)
        assertEquals("initialize", response.action)
    }
}

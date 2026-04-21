package com.example.sdkcollectorlab

import com.example.sdkcollectorlab.sdk.FakeSdkCollector
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeSdkCollectorTest {
    @Test
    fun collectAll_exposesTopLevelAliasesForUniqueFields() = runTest {
        val collector = FakeSdkCollector()
        collector.initialize()

        val result = collector.collectAll()

        assertTrue(result.data.containsKey("brand"))
        assertTrue(result.data.containsKey("model"))
        assertTrue(result.data.containsKey("collectDeviceInfo.brand"))
        assertTrue(result.data.containsKey("collectDeviceInfo.model"))
    }
}

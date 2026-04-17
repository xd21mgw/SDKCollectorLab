package com.example.sdkcollectorlab

import com.example.sdkcollectorlab.data.CollectorAction
import com.example.sdkcollectorlab.data.ScheduleConfig
import com.example.sdkcollectorlab.data.SdkCallResult
import com.example.sdkcollectorlab.data.SdkCollectorRepository
import com.example.sdkcollectorlab.logging.InMemoryTimelineLogger
import com.example.sdkcollectorlab.sdk.SdkCollector
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SdkCollectorRepositoryTest {
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun execute_respectsRepeatCount() = runTest {
        val initialized = MutableStateFlow(true)
        val collector = object : SdkCollector {
            override val isInitialized: StateFlow<Boolean> = initialized

            override suspend fun initialize(): SdkCallResult = SdkCallResult("initialize", emptyMap())
            override suspend fun collectBasicInfo(): SdkCallResult = SdkCallResult("basic", mapOf("k" to "v"))
            override suspend fun collectDeviceInfo(): SdkCallResult = SdkCallResult("device", emptyMap())
            override suspend fun collectNetworkInfo(): SdkCallResult = SdkCallResult("network", emptyMap())
            override suspend fun collectRiskInfo(): SdkCallResult = SdkCallResult("risk", emptyMap())
            override suspend fun collectAll(): SdkCallResult = SdkCallResult("all", emptyMap())
        }

        val repository = SdkCollectorRepository(
            sdkCollector = collector,
            logger = InMemoryTimelineLogger(nowMillis = { currentTime }),
            nowMillis = { currentTime },
            traceIdProvider = { "trace-$currentTime" },
        )

        val records = repository.execute(
            action = CollectorAction.COLLECT_BASIC_INFO,
            config = ScheduleConfig(delaySeconds = 1, repeatCount = 3, intervalSeconds = 2),
        )

        assertEquals(3, records.size)
        assertTrue(records.all { it.success })
        assertEquals(3, repository.records.value.size)
    }
}

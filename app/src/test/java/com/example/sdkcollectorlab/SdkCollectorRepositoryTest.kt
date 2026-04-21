package com.example.sdkcollectorlab

import com.example.sdkcollectorlab.data.ActionTypes
import com.example.sdkcollectorlab.data.ContextSpec
import com.example.sdkcollectorlab.data.EdgeRiskScorer
import com.example.sdkcollectorlab.data.ExperimentSpec
import com.example.sdkcollectorlab.data.FieldCollectionResult
import com.example.sdkcollectorlab.data.FieldCollector
import com.example.sdkcollectorlab.data.FieldResult
import com.example.sdkcollectorlab.data.FieldValueStatus
import com.example.sdkcollectorlab.data.SdkCallResult
import com.example.sdkcollectorlab.data.SdkCollectorRepository
import com.example.sdkcollectorlab.data.TriggerSpec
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
            fieldCollector = object : FieldCollector {
                override suspend fun collect(spec: ExperimentSpec): FieldCollectionResult {
                    return FieldCollectionResult(
                        fieldResults = listOf(
                            FieldResult(
                                key = "device.brand",
                                displayName = "设备品牌",
                                categoryId = "device_system",
                                categoryTitle = "设备与系统",
                                status = FieldValueStatus.VALUE,
                                value = "Pixel",
                            ),
                        ),
                        summaryMessage = "ok",
                    )
                }
            },
            edgeRiskScorer = EdgeRiskScorer(),
            logger = InMemoryTimelineLogger(nowMillis = { currentTime }),
            nowMillis = { currentTime },
            traceIdProvider = { "trace-$currentTime" },
        )

        val results = repository.execute(
            spec = ExperimentSpec(
                experimentName = "repeat-check",
                recordAsFormalResult = true,
                trigger = TriggerSpec(
                    actionType = ActionTypes.COLLECT_BASIC_INFO,
                    delaySeconds = 1,
                    repeatCount = 3,
                    intervalSeconds = 2,
                ),
                context = ContextSpec(inputText = "hello"),
            ),
        )

        assertEquals(3, results.size)
        assertTrue(results.all { it.success })
        assertEquals(3, repository.results.value.size)
    }
}

package com.example.sdkcollectorlab.sdk

import android.os.Build
import com.example.sdkcollectorlab.data.SdkCallResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlin.random.Random

class FakeSdkCollector(
    private val random: Random = Random(20260416),
) : SdkCollector {
    private val _isInitialized = MutableStateFlow(false)
    override val isInitialized: StateFlow<Boolean> = _isInitialized.asStateFlow()

    override suspend fun initialize(): SdkCallResult {
        delay(300)
        _isInitialized.value = true
        return SdkCallResult(
            action = "initialize",
            data = mapOf(
                "sdkVersion" to "fake-1.0.0",
                "initThread" to Thread.currentThread().name,
                "initializedAt" to System.currentTimeMillis().toString(),
            ),
        )
    }

    override suspend fun collectBasicInfo(): SdkCallResult {
        ensureInitialized()
        delay(180)
        return SdkCallResult(
            action = "collectBasicInfo",
            data = mapOf(
                "appId" to "lab.fake.collector",
                "sessionId" to random.nextLong().toString(),
                "locale" to Locale.getDefault().toLanguageTag(),
            ),
        )
    }

    override suspend fun collectDeviceInfo(): SdkCallResult {
        ensureInitialized()
        delay(220)
        return SdkCallResult(
            action = "collectDeviceInfo",
            data = mapOf(
                "brand" to Build.BRAND,
                "model" to Build.MODEL,
                "sdkInt" to Build.VERSION.SDK_INT.toString(),
                "device" to Build.DEVICE,
            ),
        )
    }

    override suspend fun collectNetworkInfo(): SdkCallResult {
        ensureInitialized()
        delay(160)
        return SdkCallResult(
            action = "collectNetworkInfo",
            data = mapOf(
                "carrier" to "FakeCarrier",
                "networkType" to listOf("wifi", "cellular", "unknown")[random.nextInt(3)],
                "ipSample" to "10.0.${random.nextInt(0, 255)}.${random.nextInt(2, 254)}",
            ),
        )
    }

    override suspend fun collectRiskInfo(): SdkCallResult {
        ensureInitialized()
        delay(260)
        return SdkCallResult(
            action = "collectRiskInfo",
            data = mapOf(
                "riskScore" to random.nextInt(1, 100).toString(),
                "simulatorSuspected" to random.nextBoolean().toString(),
                "rootSuspected" to false.toString(),
            ),
        )
    }

    override suspend fun collectAll(): SdkCallResult {
        ensureInitialized()
        delay(120)
        val sections = listOf(
            collectBasicInfo(),
            collectDeviceInfo(),
            collectNetworkInfo(),
            collectRiskInfo(),
        )
        val entries = sections.flatMap { section ->
            section.data.map { Triple(section.action, it.key, it.value) }
        }
        val prefixed = entries.associate { (action, key, value) ->
            "$action.$key" to value
        }
        val uniqueLeafAliases = entries
            .groupBy { it.second }
            .filterValues { it.size == 1 }
            .mapValues { (_, values) -> values.first().third }
        return SdkCallResult(
            action = "collectAll",
            data = prefixed + uniqueLeafAliases,
        )
    }

    private fun ensureInitialized() {
        check(_isInitialized.value) { "SDK not initialized. Call initialize() first." }
    }
}

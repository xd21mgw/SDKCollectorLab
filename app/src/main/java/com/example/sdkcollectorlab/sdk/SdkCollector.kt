package com.example.sdkcollectorlab.sdk

import com.example.sdkcollectorlab.data.SdkCallResult
import kotlinx.coroutines.flow.StateFlow

interface SdkCollector {
    val isInitialized: StateFlow<Boolean>

    suspend fun initialize(): SdkCallResult

    suspend fun collectBasicInfo(): SdkCallResult

    suspend fun collectDeviceInfo(): SdkCallResult

    suspend fun collectNetworkInfo(): SdkCallResult

    suspend fun collectRiskInfo(): SdkCallResult

    suspend fun collectAll(): SdkCallResult
}

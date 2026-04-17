package com.example.sdkcollectorlab.data

import kotlinx.serialization.Serializable

object ActionTypes {
    const val INITIALIZE = "initialize"
    const val COLLECT_BASIC_INFO = "collectBasicInfo"
    const val COLLECT_DEVICE_INFO = "collectDeviceInfo"
    const val COLLECT_NETWORK_INFO = "collectNetworkInfo"
    const val COLLECT_RISK_INFO = "collectRiskInfo"
    const val COLLECT_ALL = "collectAll"

    val supported = listOf(
        INITIALIZE,
        COLLECT_BASIC_INFO,
        COLLECT_DEVICE_INFO,
        COLLECT_NETWORK_INFO,
        COLLECT_RISK_INFO,
        COLLECT_ALL,
    )
}

@Serializable
data class KeyValueParam(
    val key: String = "",
    val value: String = "",
)

@Serializable
data class TriggerSpec(
    val actionType: String = ActionTypes.COLLECT_ALL,
    val delaySeconds: Int = 0,
    val repeatCount: Int = 1,
    val intervalSeconds: Int = 0,
) {
    fun normalized(): TriggerSpec = copy(
        delaySeconds = delaySeconds.coerceAtLeast(0),
        repeatCount = repeatCount.coerceAtLeast(1),
        intervalSeconds = intervalSeconds.coerceAtLeast(0),
    )
}

@Serializable
data class ContextSpec(
    val inputText: String = "",
    val inputMode: String = "",
    val source: String = "",
    val scene: String = "",
    val clickX: String = "",
    val clickY: String = "",
    val gyroscopeEnabled: Boolean = false,
)

@Serializable
data class ExperimentSpec(
    val experimentName: String = "New Experiment",
    val trigger: TriggerSpec = TriggerSpec(),
    val context: ContextSpec = ContextSpec(),
    val extras: List<KeyValueParam> = emptyList(),
    val watchFields: List<String> = emptyList(),
)

@Serializable
data class SdkCallResult(
    val action: String,
    val data: Map<String, String>,
)

@Serializable
enum class WatchedFieldStatus {
    PRESENT,
    MISSING,
    NULL_VALUE,
    EMPTY,
}

@Serializable
data class WatchedFieldResult(
    val fieldName: String,
    val status: WatchedFieldStatus,
    val value: String? = null,
)

@Serializable
data class ExperimentResult(
    val traceId: String,
    val experimentName: String,
    val actionType: String,
    val inputText: String,
    val inputMode: String,
    val source: String,
    val scene: String,
    val clickX: String,
    val clickY: String,
    val gyroscopeEnabled: Boolean,
    val extras: List<KeyValueParam>,
    val triggerTime: Long,
    val startTime: Long,
    val endTime: Long,
    val durationMs: Long,
    val success: Boolean,
    val resultMessage: String,
    val rawPayload: String,
    val watchedFieldResults: List<WatchedFieldResult>,
    val exceptionStack: String? = null,
)

@Serializable
data class ExperimentPreset(
    val id: String,
    val savedAtMillis: Long,
    val name: String,
    val spec: ExperimentSpec,
)

@Serializable
data class ExportRecord(
    val exportedAtMillis: Long,
    val fileName: String,
    val filePath: String,
    val format: ExportFormat,
)

@Serializable
data class TimelineEvent(
    val timestampMillis: Long,
    val level: LogLevel,
    val category: String,
    val message: String,
    val traceId: String? = null,
)

@Serializable
enum class LogLevel {
    INFO,
    ERROR,
}

data class PermissionStatus(
    val permission: String,
    val granted: Boolean,
)

data class NetworkStatus(
    val connected: Boolean,
    val transport: String,
)

enum class ExportFormat {
    JSON,
    TXT,
}

enum class AppPage(val title: String) {
    DASHBOARD("首页"),
    TIMELINE("事件日志"),
    RESULT("最近结果"),
}

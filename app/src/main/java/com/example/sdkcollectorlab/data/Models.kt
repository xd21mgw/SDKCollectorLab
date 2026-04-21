package com.example.sdkcollectorlab.data

import kotlinx.serialization.Serializable

object ActionTypes {
    const val INITIALIZE = "initialize"
    const val COLLECT_SELECTED_FIELDS = "collectSelectedFields"
    const val COLLECT_BASIC_INFO = "collectBasicInfo"
    const val COLLECT_DEVICE_INFO = "collectDeviceInfo"
    const val COLLECT_NETWORK_INFO = "collectNetworkInfo"
    const val COLLECT_RISK_INFO = "collectRiskInfo"
    const val COLLECT_ALL = "collectAll"

    val supported = listOf(
        INITIALIZE,
        COLLECT_SELECTED_FIELDS,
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
    val actionType: String = ActionTypes.COLLECT_SELECTED_FIELDS,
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
    val selectedFieldKeys: List<String> = emptyList(),
    val extras: List<KeyValueParam> = emptyList(),
    val watchFields: List<String> = emptyList(),
    val recordAsFormalResult: Boolean = false,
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
    ERROR,
    PERMISSION_REQUIRED,
    UNAVAILABLE,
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
    val selectedFieldKeys: List<String> = emptyList(),
    val watchFields: List<String> = emptyList(),
    val triggerTime: Long,
    val startTime: Long,
    val endTime: Long,
    val durationMs: Long,
    val success: Boolean,
    val resultMessage: String,
    val fieldResults: List<FieldResult> = emptyList(),
    val edgeRisk: EdgeRiskResult? = null,
    val debugTrace: InteractionDebugTrace? = null,
    val rawPayload: String,
    val watchedFieldResults: List<WatchedFieldResult>,
    val exceptionStack: String? = null,
)

@Serializable
data class InteractionDebugTrace(
    val recorderCounters: Map<String, String> = emptyMap(),
    val snapshotValues: Map<String, String> = emptyMap(),
    val resultValues: Map<String, String> = emptyMap(),
    val payloadValues: Map<String, String> = emptyMap(),
)

@Serializable
data class EdgeRiskResult(
    val score: Int,
    val probability: Double,
    val riskLevel: String,
    val reasons: List<String>,
    val signalDetails: Map<String, String>,
    val integrityScore: Int,
    val causeScore: Int,
    val inputScore: Int,
    val automationScore: Int,
    val costScore: Int,
    val dominantSubScore: String,
    val subScoreBreakdowns: List<SubScoreBreakdown> = emptyList(),
    val topSignals: List<SignalContribution> = emptyList(),
    val ignoredSignals: List<IgnoredSignal> = emptyList(),
    val reasonSignalMap: Map<String, List<String>> = emptyMap(),
)

@Serializable
data class SubScoreBreakdown(
    val name: String,
    val score: Int,
    val weightedContribution: Double,
)

@Serializable
data class SignalContribution(
    val key: String,
    val label: String,
    val subScore: String,
    val points: Int,
    val signalValue: String,
)

@Serializable
data class IgnoredSignal(
    val key: String,
    val reason: String,
)

@Serializable
data class CapabilityCategory(
    val id: String,
    val title: String,
    val description: String,
)

@Serializable
data class FieldDescriptor(
    val key: String,
    val rawKey: String = key,
    val normalizedKey: String = key,
    val displayName: String,
    val categoryId: String,
    val categoryTitle: String,
    val description: String,
    val conditionSummary: String = "无特殊条件",
    val collectionMode: String = "静态快照",
    val aggregationType: String? = null,
    val subjectSummary: String? = null,
    val timingSummary: String? = null,
    val statisticsWindow: String? = null,
    val valueType: String,
    val requiresForeground: Boolean = false,
    val requiredPermission: String? = null,
    val minSdk: Int? = null,
    val implemented: Boolean = true,
    val keywords: List<String> = emptyList(),
)

@Serializable
enum class FieldValueStatus {
    VALUE,
    MISSING,
    EMPTY,
    ERROR,
    UNAVAILABLE,
    PERMISSION_REQUIRED,
}

@Serializable
data class FieldResult(
    val key: String,
    val displayName: String,
    val categoryId: String,
    val categoryTitle: String,
    val status: FieldValueStatus,
    val value: String? = null,
    val detail: String? = null,
    val valueType: String = "string",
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

enum class ExportStatus {
    IDLE,
    EXPORTING,
    SUCCESS,
    FAILURE,
}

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
    DASHBOARD("测试配置"),
    INTERACTION("交互实验"),
    RESULT("测试结果"),
}

enum class SdkInitState {
    NOT_INITIALIZED,
    INITIALIZING,
    INITIALIZED,
    FAILED,
}

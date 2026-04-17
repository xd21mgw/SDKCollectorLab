package com.example.sdkcollectorlab.data

import com.example.sdkcollectorlab.logging.TimelineLogger
import com.example.sdkcollectorlab.sdk.SdkCollector
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.PrintWriter
import java.io.StringWriter
import java.util.UUID

class SdkCollectorRepository(
    private val sdkCollector: SdkCollector,
    private val logger: TimelineLogger,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val traceIdProvider: () -> String = { UUID.randomUUID().toString() },
) {
    private val _results = MutableStateFlow<List<ExperimentResult>>(emptyList())
    val results: StateFlow<List<ExperimentResult>> = _results.asStateFlow()

    val sdkInitialized: StateFlow<Boolean> = sdkCollector.isInitialized

    suspend fun execute(spec: ExperimentSpec): List<ExperimentResult> {
        val trigger = spec.trigger.normalized()
        logger.log(
            category = "scheduler",
            message = "Schedule ${spec.experimentName}/${trigger.actionType}: delay=${trigger.delaySeconds}s repeat=${trigger.repeatCount} interval=${trigger.intervalSeconds}s",
        )
        val scheduledAt = nowMillis()
        return buildList {
            repeat(trigger.repeatCount) { index ->
                val traceId = traceIdProvider()
                val triggerAt = scheduledAt +
                    trigger.delaySeconds * 1_000L +
                    index * trigger.intervalSeconds * 1_000L
                logger.log(
                    category = "call",
                    traceId = traceId,
                    message = "Scheduled ${spec.experimentName}/${trigger.actionType} #${index + 1}",
                )

                val waitMillis = (triggerAt - nowMillis()).coerceAtLeast(0)
                if (waitMillis > 0) {
                    delay(waitMillis)
                }

                val actualStart = nowMillis()
                logger.log(
                    category = "call",
                    traceId = traceId,
                    message = "Started ${spec.experimentName}/${trigger.actionType} #${index + 1}",
                )

                val result = runCatching {
                    val sdkResult = performAction(trigger.actionType)
                    val end = nowMillis()
                    buildExperimentResult(
                        traceId = traceId,
                        spec = spec.copy(trigger = trigger),
                        triggerTime = triggerAt,
                        startTime = actualStart,
                        endTime = end,
                        success = true,
                        resultMessage = "Collected ${sdkResult.data.size} fields",
                        sdkCallResult = sdkResult,
                    )
                }.getOrElse { throwable ->
                    val end = nowMillis()
                    buildExperimentResult(
                        traceId = traceId,
                        spec = spec.copy(trigger = trigger),
                        triggerTime = triggerAt,
                        startTime = actualStart,
                        endTime = end,
                        success = false,
                        resultMessage = throwable.message ?: "Execution failed",
                        sdkCallResult = null,
                        exceptionStack = throwable.stackTraceToStringSafe(),
                    )
                }

                _results.value = listOf(result) + _results.value
                logger.log(
                    category = "call",
                    traceId = traceId,
                    level = if (result.success) LogLevel.INFO else LogLevel.ERROR,
                    message = "Finished ${spec.experimentName}/${trigger.actionType} in ${result.durationMs}ms",
                )
                add(result)
            }
        }
    }

    private suspend fun performAction(actionType: String): SdkCallResult {
        return when (actionType) {
            ActionTypes.INITIALIZE -> sdkCollector.initialize()
            ActionTypes.COLLECT_BASIC_INFO -> sdkCollector.collectBasicInfo()
            ActionTypes.COLLECT_DEVICE_INFO -> sdkCollector.collectDeviceInfo()
            ActionTypes.COLLECT_NETWORK_INFO -> sdkCollector.collectNetworkInfo()
            ActionTypes.COLLECT_RISK_INFO -> sdkCollector.collectRiskInfo()
            ActionTypes.COLLECT_ALL -> sdkCollector.collectAll()
            else -> error("Unsupported actionType: $actionType")
        }
    }
}

private fun Throwable.stackTraceToStringSafe(): String {
    val writer = StringWriter()
    printStackTrace(PrintWriter(writer))
    return writer.toString()
}

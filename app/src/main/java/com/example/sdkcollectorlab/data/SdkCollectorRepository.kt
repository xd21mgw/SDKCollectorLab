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
    private val fieldCollector: FieldCollector,
    private val edgeRiskScorer: EdgeRiskScorer,
    private val logger: TimelineLogger,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val traceIdProvider: () -> String = { UUID.randomUUID().toString() },
) {
    private val _results = MutableStateFlow<List<ExperimentResult>>(emptyList())
    val results: StateFlow<List<ExperimentResult>> = _results.asStateFlow()

    val sdkInitialized: StateFlow<Boolean> = sdkCollector.isInitialized

    suspend fun execute(spec: ExperimentSpec): List<ExperimentResult> {
        val trigger = spec.trigger.normalized()
        val scheduledAt = nowMillis()
        return buildList {
            repeat(trigger.repeatCount) { index ->
                val traceId = traceIdProvider()
                val triggerAt = scheduledAt +
                    trigger.delaySeconds * 1_000L +
                    index * trigger.intervalSeconds * 1_000L

                val waitMillis = (triggerAt - nowMillis()).coerceAtLeast(0)
                if (waitMillis > 0) {
                    delay(waitMillis)
                }

                val actualStart = nowMillis()

                val result = runCatching {
                    val (sdkResult, fieldResults, summaryMessage, debugTrace) = performAction(trigger.actionType, spec)
                    val edgeRisk = if (fieldResults.isNotEmpty()) edgeRiskScorer.score(fieldResults) else null
                    val end = nowMillis()
                    buildExperimentResult(
                        traceId = traceId,
                        spec = spec.copy(trigger = trigger),
                        triggerTime = triggerAt,
                        startTime = actualStart,
                        endTime = end,
                        success = true,
                        resultMessage = summaryMessage,
                        sdkCallResult = sdkResult,
                        fieldResults = fieldResults,
                        edgeRisk = edgeRisk,
                        debugTrace = debugTrace,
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
                        fieldResults = emptyList(),
                        exceptionStack = throwable.stackTraceToStringSafe(),
                    )
                }

                if (spec.recordAsFormalResult) {
                    _results.value = listOf(result) + _results.value
                    logger.log(
                        category = "call",
                        traceId = traceId,
                        level = if (result.success) LogLevel.INFO else LogLevel.ERROR,
                        message = "Finished ${spec.experimentName}/${trigger.actionType} in ${result.durationMs}ms",
                    )
                }
                add(result)
            }
        }
    }

    private suspend fun performAction(
        actionType: String,
        spec: ExperimentSpec,
    ): Quadruple<SdkCallResult?, List<FieldResult>, String, InteractionDebugTrace?> {
        return when (actionType) {
            ActionTypes.INITIALIZE -> {
                val result = sdkCollector.initialize()
                Quadruple(result, emptyList(), "Collected ${result.data.size} fields", null)
            }

            ActionTypes.COLLECT_SELECTED_FIELDS -> {
                val fieldCollection = fieldCollector.collect(spec)
                Quadruple(null, fieldCollection.fieldResults, fieldCollection.summaryMessage, fieldCollection.debugTrace)
            }

            ActionTypes.COLLECT_BASIC_INFO -> {
                val result = sdkCollector.collectBasicInfo()
                Quadruple(result, emptyList(), "Collected ${result.data.size} fields", null)
            }

            ActionTypes.COLLECT_DEVICE_INFO -> {
                val result = sdkCollector.collectDeviceInfo()
                Quadruple(result, emptyList(), "Collected ${result.data.size} fields", null)
            }

            ActionTypes.COLLECT_NETWORK_INFO -> {
                val result = sdkCollector.collectNetworkInfo()
                Quadruple(result, emptyList(), "Collected ${result.data.size} fields", null)
            }

            ActionTypes.COLLECT_RISK_INFO -> {
                val result = sdkCollector.collectRiskInfo()
                Quadruple(result, emptyList(), "Collected ${result.data.size} fields", null)
            }

            ActionTypes.COLLECT_ALL -> {
                val result = sdkCollector.collectAll()
                Quadruple(result, emptyList(), "Collected ${result.data.size} fields", null)
            }

            else -> error("Unsupported actionType: $actionType")
        }
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
)

private fun Throwable.stackTraceToStringSafe(): String {
    val writer = StringWriter()
    printStackTrace(PrintWriter(writer))
    return writer.toString()
}

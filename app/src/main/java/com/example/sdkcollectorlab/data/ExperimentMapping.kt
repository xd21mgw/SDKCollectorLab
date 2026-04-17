package com.example.sdkcollectorlab.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private val mappingJson = Json {
    prettyPrint = true
    encodeDefaults = true
    explicitNulls = true
}

fun buildExperimentResult(
    traceId: String,
    spec: ExperimentSpec,
    triggerTime: Long,
    startTime: Long,
    endTime: Long,
    success: Boolean,
    resultMessage: String,
    sdkCallResult: SdkCallResult?,
    exceptionStack: String? = null,
): ExperimentResult {
    val payloadJson = buildPayloadJson(
        traceId = traceId,
        spec = spec,
        success = success,
        resultMessage = resultMessage,
        sdkCallResult = sdkCallResult,
        exceptionStack = exceptionStack,
    )
    return ExperimentResult(
        traceId = traceId,
        experimentName = spec.experimentName,
        actionType = spec.trigger.actionType,
        inputText = spec.context.inputText,
        inputMode = spec.context.inputMode,
        source = spec.context.source,
        scene = spec.context.scene,
        clickX = spec.context.clickX,
        clickY = spec.context.clickY,
        gyroscopeEnabled = spec.context.gyroscopeEnabled,
        extras = spec.extras,
        triggerTime = triggerTime,
        startTime = startTime,
        endTime = endTime,
        durationMs = endTime - startTime,
        success = success,
        resultMessage = resultMessage,
        rawPayload = mappingJson.encodeToString(payloadJson),
        watchedFieldResults = resolveWatchedFieldResults(payloadJson, spec.watchFields),
        exceptionStack = exceptionStack,
    )
}

private fun buildPayloadJson(
    traceId: String,
    spec: ExperimentSpec,
    success: Boolean,
    resultMessage: String,
    sdkCallResult: SdkCallResult?,
    exceptionStack: String?,
): JsonObject {
    return JsonObject(
        mapOf(
            "traceId" to JsonPrimitive(traceId),
            "experimentName" to JsonPrimitive(spec.experimentName),
            "actionType" to JsonPrimitive(spec.trigger.actionType),
            "trigger" to mappingJson.encodeToJsonElement(spec.trigger),
            "context" to mappingJson.encodeToJsonElement(spec.context),
            "extras" to mappingJson.encodeToJsonElement(spec.extrasAsMap()),
            "success" to JsonPrimitive(success),
            "resultMessage" to JsonPrimitive(resultMessage),
            "sdkPayload" to mappingJson.encodeToJsonElement(sdkCallResult?.data ?: emptyMap<String, String>()),
            "exceptionStack" to if (exceptionStack == null) JsonNull else JsonPrimitive(exceptionStack),
        ),
    )
}

fun resolveWatchedFieldResults(
    payload: JsonObject,
    watchFields: List<String>,
): List<WatchedFieldResult> {
    return watchFields
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map { field ->
            val element = resolvePath(payload, field)
            when {
                element == null -> WatchedFieldResult(
                    fieldName = field,
                    status = WatchedFieldStatus.MISSING,
                    value = "missing",
                )

                element is JsonNull -> WatchedFieldResult(
                    fieldName = field,
                    status = WatchedFieldStatus.NULL_VALUE,
                    value = "null",
                )

                element is JsonPrimitive && element.isString && element.content.isEmpty() -> WatchedFieldResult(
                    fieldName = field,
                    status = WatchedFieldStatus.EMPTY,
                    value = "empty",
                )

                else -> WatchedFieldResult(
                    fieldName = field,
                    status = WatchedFieldStatus.PRESENT,
                    value = elementToDisplayString(element),
                )
            }
        }
}

private fun resolvePath(root: JsonObject, path: String): JsonElement? {
    val segments = path.split('.').filter { it.isNotBlank() }
    var current: JsonElement = root
    for (segment in segments) {
        current = (current as? JsonObject)?.get(segment) ?: return null
    }
    return current
}

private fun elementToDisplayString(element: JsonElement): String {
    return when (element) {
        is JsonNull -> "null"
        is JsonPrimitive -> element.content
        else -> mappingJson.encodeToString(element)
    }
}

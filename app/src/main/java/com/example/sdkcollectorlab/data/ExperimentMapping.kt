package com.example.sdkcollectorlab.data

import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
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
    fieldResults: List<FieldResult> = emptyList(),
    edgeRisk: EdgeRiskResult? = null,
    debugTrace: InteractionDebugTrace? = null,
    exceptionStack: String? = null,
): ExperimentResult {
    val payloadJson = buildPayloadJson(
        traceId = traceId,
        spec = spec,
        success = success,
        resultMessage = resultMessage,
        sdkCallResult = sdkCallResult,
        fieldResults = fieldResults,
        edgeRisk = edgeRisk,
        debugTrace = debugTrace,
        exceptionStack = exceptionStack,
    )
    val watchedFieldResults = if (fieldResults.isNotEmpty()) {
        resolveWatchedFieldResults(fieldResults, spec.watchFields)
    } else {
        resolveWatchedFieldResults(payloadJson, spec.watchFields)
    }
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
        selectedFieldKeys = spec.selectedFieldKeys,
        watchFields = spec.watchFields,
        triggerTime = triggerTime,
        startTime = startTime,
        endTime = endTime,
        durationMs = endTime - startTime,
        success = success,
        resultMessage = resultMessage,
        fieldResults = fieldResults,
        edgeRisk = edgeRisk,
        debugTrace = debugTrace,
        rawPayload = mappingJson.encodeToString(payloadJson),
        watchedFieldResults = watchedFieldResults,
        exceptionStack = exceptionStack,
    )
}

private fun buildPayloadJson(
    traceId: String,
    spec: ExperimentSpec,
    success: Boolean,
    resultMessage: String,
    sdkCallResult: SdkCallResult?,
    fieldResults: List<FieldResult>,
    edgeRisk: EdgeRiskResult?,
    debugTrace: InteractionDebugTrace?,
    exceptionStack: String?,
): JsonObject {
    return JsonObject(
        mapOf(
            "traceId" to JsonPrimitive(traceId),
            "experimentName" to JsonPrimitive(spec.experimentName),
            "actionType" to JsonPrimitive(spec.trigger.actionType),
            "trigger" to mappingJson.encodeToJsonElement(TriggerSpec.serializer(), spec.trigger),
            "context" to mappingJson.encodeToJsonElement(ContextSpec.serializer(), spec.context),
            "extras" to mappingJson.encodeToJsonElement(
                MapSerializer(String.serializer(), String.serializer()),
                spec.extrasAsMap(),
            ),
            "success" to JsonPrimitive(success),
            "resultMessage" to JsonPrimitive(resultMessage),
            "selectedFieldKeys" to mappingJson.encodeToJsonElement(
                ListSerializer(String.serializer()),
                spec.selectedFieldKeys,
            ),
            "fieldResults" to mappingJson.encodeToJsonElement(
                ListSerializer(FieldResult.serializer()),
                fieldResults,
            ),
            "debugTrace" to if (debugTrace == null) JsonNull else mappingJson.encodeToJsonElement(InteractionDebugTrace.serializer(), debugTrace),
            "edgeRisk" to if (edgeRisk == null) JsonNull else mappingJson.encodeToJsonElement(EdgeRiskResult.serializer(), edgeRisk),
            "sdkPayload" to mappingJson.encodeToJsonElement(
                MapSerializer(String.serializer(), String.serializer()),
                sdkCallResult?.data ?: emptyMap(),
            ),
            "exceptionStack" to if (exceptionStack == null) JsonNull else JsonPrimitive(exceptionStack),
        ),
    )
}

fun resolveWatchedFieldResults(
    fieldResults: List<FieldResult>,
    watchFields: List<String>,
): List<WatchedFieldResult> {
    val fieldMap = fieldResults.associateBy { it.key }
    return watchFields
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map { key ->
            val result = fieldMap[key]
            when (result?.status) {
                FieldValueStatus.VALUE -> WatchedFieldResult(key, WatchedFieldStatus.PRESENT, result.value)
                FieldValueStatus.EMPTY -> WatchedFieldResult(key, WatchedFieldStatus.EMPTY, "empty")
                FieldValueStatus.ERROR -> WatchedFieldResult(key, WatchedFieldStatus.ERROR, result.detail ?: "error")
                FieldValueStatus.PERMISSION_REQUIRED -> WatchedFieldResult(
                    key,
                    WatchedFieldStatus.PERMISSION_REQUIRED,
                    result.detail ?: "permission_required",
                )
                FieldValueStatus.UNAVAILABLE -> WatchedFieldResult(
                    key,
                    WatchedFieldStatus.UNAVAILABLE,
                    result.detail ?: "unavailable",
                )
                FieldValueStatus.MISSING, null -> WatchedFieldResult(key, WatchedFieldStatus.MISSING, "missing")
            }
        }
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

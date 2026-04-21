package com.example.sdkcollectorlab

import com.example.sdkcollectorlab.data.ActionTypes
import com.example.sdkcollectorlab.data.ContextSpec
import com.example.sdkcollectorlab.data.ExperimentSpec
import com.example.sdkcollectorlab.data.FieldResult
import com.example.sdkcollectorlab.data.FieldValueStatus
import com.example.sdkcollectorlab.data.KeyValueParam
import com.example.sdkcollectorlab.data.SdkCallResult
import com.example.sdkcollectorlab.data.TriggerSpec
import com.example.sdkcollectorlab.data.WatchedFieldStatus
import com.example.sdkcollectorlab.data.buildExperimentResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExperimentMappingTest {
    @Test
    fun buildExperimentResult_mapsExtrasAndWatchedFields() {
        val result = buildExperimentResult(
            traceId = "trace-1",
            spec = ExperimentSpec(
                experimentName = "observe-brand",
                trigger = TriggerSpec(actionType = ActionTypes.COLLECT_SELECTED_FIELDS),
                context = ContextSpec(inputText = "abc", inputMode = "paste"),
                selectedFieldKeys = listOf("device.brand", "extras.channel", "context.source", "device.error"),
                extras = listOf(KeyValueParam("channel", "wechat")),
                watchFields = listOf(
                    "device.brand",
                    "extras.channel",
                    "device.empty",
                    "device.error",
                    "device.permission",
                    "device.unavailable",
                ),
            ),
            triggerTime = 1_000L,
            startTime = 1_100L,
            endTime = 1_250L,
            success = true,
            resultMessage = "ok",
            sdkCallResult = SdkCallResult(
                action = "collectDeviceInfo",
                data = mapOf("brand" to "Pixel", "emptyValue" to ""),
            ),
            fieldResults = listOf(
                FieldResult("device.brand", "设备品牌", "device_system", "设备与系统", FieldValueStatus.VALUE, "Pixel"),
                FieldResult("device.empty", "空字段", "device_system", "设备与系统", FieldValueStatus.EMPTY, null),
                FieldResult("device.error", "异常字段", "device_system", "设备与系统", FieldValueStatus.ERROR, detail = "boom"),
                FieldResult("device.permission", "权限字段", "device_system", "设备与系统", FieldValueStatus.PERMISSION_REQUIRED, detail = "READ_PHONE_STATE"),
                FieldResult("device.unavailable", "不可用字段", "device_system", "设备与系统", FieldValueStatus.UNAVAILABLE, detail = "需要前台"),
            ),
        )

        assertEquals("observe-brand", result.experimentName)
        assertTrue(result.rawPayload.contains("\"extras\""))
        assertTrue(result.rawPayload.contains("\"fieldResults\""))
        assertTrue(result.rawPayload.contains("\"channel\""))
        assertEquals(6, result.watchedFieldResults.size)
        assertEquals(WatchedFieldStatus.PRESENT, result.watchedFieldResults[0].status)
        assertEquals("Pixel", result.watchedFieldResults[0].value)
        assertEquals(WatchedFieldStatus.MISSING, result.watchedFieldResults[1].status)
        assertEquals(WatchedFieldStatus.EMPTY, result.watchedFieldResults[2].status)
        assertEquals(WatchedFieldStatus.ERROR, result.watchedFieldResults[3].status)
        assertEquals(WatchedFieldStatus.PERMISSION_REQUIRED, result.watchedFieldResults[4].status)
        assertEquals(WatchedFieldStatus.UNAVAILABLE, result.watchedFieldResults[5].status)
    }
}

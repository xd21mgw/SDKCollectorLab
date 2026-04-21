package com.example.sdkcollectorlab

import com.example.sdkcollectorlab.data.ActionTypes
import com.example.sdkcollectorlab.data.ContextSpec
import com.example.sdkcollectorlab.data.ExperimentSpec
import com.example.sdkcollectorlab.data.ExportFormat
import com.example.sdkcollectorlab.data.ExportRecord
import com.example.sdkcollectorlab.data.InMemoryExperimentLabStore
import com.example.sdkcollectorlab.data.KeyValueParam
import com.example.sdkcollectorlab.data.TriggerSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ExperimentLabStoreTest {
    @Test
    fun store_savesLatestSpecPresetAndExportRecord() {
        var now = 100L
        val store = InMemoryExperimentLabStore(nowMillis = { ++now }, maxPresets = 3)
        val spec = ExperimentSpec(
            experimentName = "preset-1",
            trigger = TriggerSpec(actionType = ActionTypes.COLLECT_ALL),
            context = ContextSpec(source = "sms"),
            selectedFieldKeys = listOf("device.brand", "network.type"),
            extras = listOf(KeyValueParam("entry", "paste")),
            watchFields = listOf("device.brand"),
        )

        store.saveLatestSpec(spec)
        val presets = store.savePreset(spec)
        store.saveLastExportRecord(
            ExportRecord(
                exportedAtMillis = 999L,
                fileName = "demo.json",
                filePath = "/tmp/demo.json",
                format = ExportFormat.JSON,
            ),
        )

        assertEquals("preset-1", store.loadLatestSpec()?.experimentName)
        assertEquals(1, presets.size)
        assertEquals(2, presets.first().spec.selectedFieldKeys.size)
        assertEquals("paste", presets.first().spec.extras.first().value)
        assertEquals("device.brand", presets.first().spec.watchFields.first())
        assertNotNull(store.loadLastExportRecord())
        assertEquals("/tmp/demo.json", store.loadLastExportRecord()?.filePath)
    }
}

package com.example.sdkcollectorlab

import com.example.sdkcollectorlab.data.ExperimentSpec
import com.example.sdkcollectorlab.data.addExtraParam
import com.example.sdkcollectorlab.data.clearSelectedFields
import com.example.sdkcollectorlab.data.removeExtraParam
import com.example.sdkcollectorlab.data.selectFields
import com.example.sdkcollectorlab.data.toggleSelectedField
import com.example.sdkcollectorlab.data.toggleWatchFieldSelection
import com.example.sdkcollectorlab.data.updateExtraParamKey
import com.example.sdkcollectorlab.data.updateExtraParamValue
import org.junit.Assert.assertEquals
import org.junit.Test

class ExperimentEditorTest {
    @Test
    fun extraParams_supportAddEditRemove() {
        val spec = ExperimentSpec()
            .addExtraParam()
            .updateExtraParamKey(0, "channel")
            .updateExtraParamValue(0, "paste")

        assertEquals(1, spec.extras.size)
        assertEquals("channel", spec.extras[0].key)
        assertEquals("paste", spec.extras[0].value)

        val removed = spec.removeExtraParam(0)
        assertEquals(0, removed.extras.size)
    }

    @Test
    fun selectedFields_andWatchFields_supportToggleAndClear() {
        val spec = ExperimentSpec()
            .selectFields(listOf("device.brand", "network.type"))
            .toggleWatchFieldSelection("device.brand")
            .toggleSelectedField("network.type")

        assertEquals(listOf("device.brand"), spec.watchFields)
        assertEquals(listOf("device.brand"), spec.selectedFieldKeys)

        val cleared = spec.clearSelectedFields()
        assertEquals(emptyList<String>(), cleared.watchFields)
        assertEquals(emptyList<String>(), cleared.selectedFieldKeys)
    }
}

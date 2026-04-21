package com.example.sdkcollectorlab

import com.example.sdkcollectorlab.data.FieldCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldCatalogTest {
    @Test
    fun search_supportsChineseAndRawKeys() {
        val chineseResults = FieldCatalog.search("剪贴板", null).map { it.key }
        val rawKeyResults = FieldCatalog.search("brand", null).map { it.key }
        val normalizedResults = FieldCatalog.search("basic.appVersion", null).map { it.key }
        val accessibilityResults = FieldCatalog.search("无障碍", null).map { it.key }
        val timezoneResults = FieldCatalog.search("时区", null).map { it.key }
        val contextResults = FieldCatalog.search("任务状态", null).map { it.key }
        val clipboardTimeResults = FieldCatalog.search("copyTime", null).map { it.key }
        val autoClickResults = FieldCatalog.search("无触摸点击", null).map { it.key }
        val uiPathResults = FieldCatalog.search("UI路径", null).map { it.key }
        val overlayResults = FieldCatalog.search("悬浮窗", null).map { it.key }
        val rootResults = FieldCatalog.search("Root", null).map { it.key }
        val longOnlineResults = FieldCatalog.search("长在线", null).map { it.key }

        assertTrue(chineseResults.any { it.startsWith("clipboard.") })
        assertTrue(rawKeyResults.contains("device.brand"))
        assertTrue(normalizedResults.contains("app.versionName"))
        assertTrue(accessibilityResults.contains("automation.accessibilityEnabled"))
        assertTrue(timezoneResults.contains("time.timezoneId"))
        assertTrue(contextResults.contains("context.appTaskStateSummary"))
        assertTrue(clipboardTimeResults.contains("clipboard.copyTime"))
        assertTrue(autoClickResults.contains("causality.clickWithoutTouch"))
        assertTrue(uiPathResults.contains("causality.repeatedUiPathHash"))
        assertTrue(overlayResults.contains("overlay.systemAlertWindowGranted"))
        assertTrue(rootResults.contains("integrity.root.suExists"))
        assertTrue(longOnlineResults.contains("usage.longOnlineFlag"))
    }

    @Test
    fun eventFields_haveExpectedAggregationModes() {
        assertEquals("LAST", FieldCatalog.descriptor("touch.lastDownTs")?.aggregationType)
        assertEquals("ANY", FieldCatalog.descriptor("causality.clickWithoutTouch")?.aggregationType)
        assertEquals("COUNT", FieldCatalog.descriptor("input.setTextCount")?.aggregationType)
        assertEquals("STATS", FieldCatalog.descriptor("input.avgInterKeyGapMs")?.aggregationType)
    }
}

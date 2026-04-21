package com.example.sdkcollectorlab

import com.example.sdkcollectorlab.data.InteractionSnapshot
import com.example.sdkcollectorlab.data.PageSessionDefinition
import com.example.sdkcollectorlab.data.PageSessionRecorder
import com.example.sdkcollectorlab.data.SessionInteractionRecorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageSessionRecorderTest {
    @Test
    fun pageSession_beginCompleteAndReset_areTracked() {
        var now = 1_000L
        val interaction = FakeSessionInteractionRecorder()
        val recorder = PageSessionRecorder(interaction, nowMillis = { now })

        recorder.beginSession(PageSessionDefinition(pageName = "login", entrySource = "route_login", submitActionTag = "login.submit"))
        recorder.addSceneTag("paste")
        recorder.markActiveZone("输入区")
        val started = recorder.snapshot()
        assertEquals("login", started.pageName)
        assertEquals("route_login", started.entrySource)
        assertEquals(1_000L, started.sessionStartTs)
        assertEquals(listOf("paste"), started.sceneTags)
        assertEquals("输入区", started.activeZone)

        interaction.snapshotValue = interaction.snapshotValue.copy(lastClickTs = 1_450L, hasTouchBeforeClick = true)
        now = 1_500L
        recorder.completeSession()
        val completed = recorder.snapshot()
        assertEquals(1_500L, completed.submitTs)
        assertEquals(500L, completed.sessionDurationMs)
        assertEquals(1_450L, completed.submitButtonClickTs)
        assertFalse(completed.submitTriggeredWithoutTouch ?: true)
        assertEquals("login.submit", interaction.lastControlClickTag)

        now = 2_000L
        recorder.resetSession()
        val reset = recorder.snapshot()
        assertEquals(2_000L, reset.sessionStartTs)
        assertEquals(0, reset.activeInputCount)
        assertTrue(interaction.resetCalled)
    }
}

private class FakeSessionInteractionRecorder : SessionInteractionRecorder {
    var snapshotValue = emptyInteractionSnapshot()
    var lastControlClickTag: String? = null
    var resetCalled: Boolean = false

    override fun recordMotionEvent(event: android.view.MotionEvent) = Unit
    override fun recordKeyEvent(event: android.view.KeyEvent) = Unit
    override fun recordUiClick(tag: String) = Unit
    override fun recordControlClick(tag: String) {
        lastControlClickTag = tag
    }
    override fun recordSyntheticTap(tag: String, x: Float, y: Float, withTouch: Boolean) = Unit
    override fun recordSyntheticSwipe(tag: String, points: List<Pair<Float, Float>>, durationMs: Long) = Unit
    override fun markNextInputSource(source: String) = Unit
    override fun recordFocusChange(tag: String, focused: Boolean) = Unit
    override fun recordTextChange(tag: String, previous: String, current: String) = Unit
    override fun snapshot(): InteractionSnapshot = snapshotValue
    override fun resetWindow() {
        resetCalled = true
        snapshotValue = emptyInteractionSnapshot()
    }
}

private fun emptyInteractionSnapshot(): InteractionSnapshot {
    return InteractionSnapshot(
        windowStartedAtMs = 0L,
        lastTouchDownTs = null,
        lastTouchUpTs = null,
        downUpDurationMs = null,
        touchCount = 0,
        pathPointCount = 0,
        pathLength = 0.0,
        velocitySummary = null,
        lastClickTs = null,
        clickCount = 0,
        hasTouchBeforeClick = false,
        touchToClickGapMs = null,
        lastFocusChangeTs = null,
        currentFocusTag = null,
        focusChangeBeforeInput = false,
        inputAfterFocusGapMs = null,
        touchFocusInputClickChainComplete = false,
        clickWithoutTouch = false,
        inputWithoutTouch = false,
        sameCoordClickRate = null,
        repeatedUiPathHash = null,
        uiPathStabilitySummary = null,
        sourceType = null,
        lastSourceType = null,
        sourceTypeSummary = null,
        keyEventCount = 0,
        commitTextCount = 0,
        pasteCount = 0,
        setTextCount = 0,
        batchInsertCount = 0,
        inputEventCount = 0,
        textLengthDelta = 0,
        selectionJumpCount = null,
        avgInterKeyGapMs = null,
        minInterKeyGapMs = null,
        maxInterKeyGapMs = null,
        rhythmVariance = null,
        fullReplaceWrite = false,
        clipboardRelatedWrite = false,
        accessibilityActionCount = 0,
        accessibilityFocusJumpCount = 0,
        accessibilityWriteCount = 0,
        obscuredTouchFlagHit = false,
        obscuredTouchCount = 0,
    )
}

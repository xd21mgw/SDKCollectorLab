package com.example.sdkcollectorlab.data

import android.view.KeyEvent
import android.view.MotionEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PageSessionSnapshot(
    val pageName: String?,
    val sessionStartTs: Long?,
    val submitTs: Long?,
    val sessionDurationMs: Long?,
    val entrySource: String?,
    val sceneTags: List<String>,
    val activeZone: String?,
    val activeZoneUpdatedTs: Long?,
    val submitButtonClickTs: Long?,
    val submitTriggeredWithoutTouch: Boolean?,
    val activeInputCount: Int,
    val interaction: InteractionSnapshot,
)

data class PageSessionDefinition(
    val pageName: String,
    val entrySource: String = "direct",
    val submitActionTag: String = "submit",
)

class PageSessionRecorder(
    private val interactionRecorder: SessionInteractionRecorder,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
) {
    private val _snapshot = MutableStateFlow(emptySnapshot())
    val snapshotFlow: StateFlow<PageSessionSnapshot> = _snapshot.asStateFlow()

    private var activePageName: String? = null
    private var sessionStartTs: Long? = null
    private var submitTs: Long? = null
    private var entrySource: String? = null
    private var submitActionTag: String = "submit"
    private val sceneTags = linkedSetOf<String>()
    private var activeZone: String? = null
    private var activeZoneUpdatedTs: Long? = null
    private var submitButtonClickTs: Long? = null
    private var submitTriggeredWithoutTouch: Boolean? = null
    private var activeInputTags = linkedSetOf<String>()

    fun beginSession(pageName: String, entrySource: String = "direct") {
        beginSession(PageSessionDefinition(pageName = pageName, entrySource = entrySource))
    }

    fun beginSession(definition: PageSessionDefinition) {
        activePageName = definition.pageName
        sessionStartTs = nowMillis()
        submitTs = null
        submitButtonClickTs = null
        submitTriggeredWithoutTouch = null
        this.entrySource = definition.entrySource
        this.submitActionTag = definition.submitActionTag
        sceneTags.clear()
        activeZone = null
        activeZoneUpdatedTs = null
        activeInputTags.clear()
        interactionRecorder.resetWindow()
        publish()
    }

    fun completeSession(submitTag: String = submitActionTag) {
        val snapshot = interactionRecorder.snapshot()
        submitTs = nowMillis()
        submitButtonClickTs = snapshot.lastClickTs
        submitTriggeredWithoutTouch = snapshot.lastClickTs != null && !snapshot.hasTouchBeforeClick
        interactionRecorder.recordControlClick(submitTag)
        publish()
    }

    fun resetSession() {
        submitTs = null
        submitButtonClickTs = null
        submitTriggeredWithoutTouch = null
        sceneTags.clear()
        activeZone = null
        activeZoneUpdatedTs = null
        activeInputTags.clear()
        interactionRecorder.resetWindow()
        sessionStartTs = nowMillis()
        publish()
    }

    fun addSceneTag(tag: String) {
        sceneTags += tag
        publish()
    }

    fun markActiveZone(zone: String) {
        activeZone = zone
        activeZoneUpdatedTs = nowMillis()
        publish()
    }

    fun recordMotionEvent(event: MotionEvent) {
        interactionRecorder.recordMotionEvent(event)
        publish()
    }

    fun recordKeyEvent(event: KeyEvent) {
        interactionRecorder.recordKeyEvent(event)
        publish()
    }

    fun recordUiClick(tag: String) {
        interactionRecorder.recordUiClick(tag)
        publish()
    }

    fun recordControlClick(tag: String) {
        interactionRecorder.recordControlClick(tag)
        publish()
    }

    fun recordSyntheticTap(tag: String, x: Float, y: Float, withTouch: Boolean = true) {
        interactionRecorder.recordSyntheticTap(tag, x, y, withTouch)
        publish()
    }

    fun recordSyntheticSwipe(tag: String, points: List<Pair<Float, Float>>, durationMs: Long) {
        interactionRecorder.recordSyntheticSwipe(tag, points, durationMs)
        publish()
    }

    fun recordFocusChange(tag: String, focused: Boolean) {
        if (focused) {
            activeInputTags += tag
        } else {
            activeInputTags -= tag
        }
        interactionRecorder.recordFocusChange(tag, focused)
        publish()
    }

    fun recordTextChange(tag: String, previous: String, current: String) {
        interactionRecorder.recordTextChange(tag, previous, current)
        activeInputTags += tag
        publish()
    }

    fun markNextInputSource(source: String) {
        interactionRecorder.markNextInputSource(source)
        publish()
    }

    fun snapshot(): PageSessionSnapshot {
        val interaction = interactionRecorder.snapshot()
        val start = sessionStartTs
        val submit = submitTs
        return PageSessionSnapshot(
            pageName = activePageName,
            sessionStartTs = start,
            submitTs = submit,
            sessionDurationMs = if (start != null) (submit ?: nowMillis()) - start else null,
            entrySource = entrySource,
            sceneTags = sceneTags.toList(),
            activeZone = activeZone,
            activeZoneUpdatedTs = activeZoneUpdatedTs,
            submitButtonClickTs = submitButtonClickTs,
            submitTriggeredWithoutTouch = submitTriggeredWithoutTouch,
            activeInputCount = activeInputTags.size,
            interaction = interaction,
        )
    }

    private fun publish() {
        _snapshot.value = snapshot()
    }

    private fun emptySnapshot(): PageSessionSnapshot {
        return PageSessionSnapshot(
            pageName = null,
            sessionStartTs = null,
            submitTs = null,
            sessionDurationMs = null,
            entrySource = null,
            sceneTags = emptyList(),
            activeZone = null,
            activeZoneUpdatedTs = null,
            submitButtonClickTs = null,
            submitTriggeredWithoutTouch = null,
            activeInputCount = 0,
            interaction = interactionRecorder.snapshot(),
        )
    }
}

package com.example.sdkcollectorlab.data

import android.content.ClipboardManager
import android.content.Context
import android.view.KeyEvent
import android.view.MotionEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

data class InteractionSnapshot(
    val windowStartedAtMs: Long,
    val lastTouchDownTs: Long?,
    val lastTouchUpTs: Long?,
    val downUpDurationMs: Long?,
    val touchCount: Int,
    val pathPointCount: Int,
    val pathLength: Double,
    val velocitySummary: String?,
    val lastClickTs: Long?,
    val clickCount: Int,
    val hasTouchBeforeClick: Boolean,
    val touchToClickGapMs: Long?,
    val lastFocusChangeTs: Long?,
    val currentFocusTag: String?,
    val focusChangeBeforeInput: Boolean,
    val inputAfterFocusGapMs: Long?,
    val touchFocusInputClickChainComplete: Boolean,
    val clickWithoutTouch: Boolean,
    val inputWithoutTouch: Boolean,
    val sameCoordClickRate: Double?,
    val repeatedUiPathHash: String?,
    val uiPathStabilitySummary: String?,
    val sourceType: String?,
    val lastSourceType: String?,
    val sourceTypeSummary: String?,
    val keyEventCount: Int,
    val commitTextCount: Int,
    val pasteCount: Int,
    val setTextCount: Int,
    val batchInsertCount: Int,
    val inputEventCount: Int,
    val textLengthDelta: Int,
    val selectionJumpCount: Int?,
    val avgInterKeyGapMs: Double?,
    val minInterKeyGapMs: Long?,
    val maxInterKeyGapMs: Long?,
    val rhythmVariance: Double?,
    val fullReplaceWrite: Boolean,
    val clipboardRelatedWrite: Boolean,
    val accessibilityActionCount: Int,
    val accessibilityFocusJumpCount: Int,
    val accessibilityWriteCount: Int,
    val obscuredTouchFlagHit: Boolean,
    val obscuredTouchCount: Int,
)

interface SessionInteractionRecorder {
    fun recordMotionEvent(event: MotionEvent)
    fun recordKeyEvent(event: KeyEvent)
    fun recordUiClick(tag: String)
    fun recordControlClick(tag: String)
    fun recordSyntheticTap(tag: String, x: Float, y: Float, withTouch: Boolean = true)
    fun recordSyntheticSwipe(tag: String, points: List<Pair<Float, Float>>, durationMs: Long)
    fun markNextInputSource(source: String)
    fun recordFocusChange(tag: String, focused: Boolean)
    fun recordTextChange(tag: String, previous: String, current: String)
    fun snapshot(): InteractionSnapshot
    fun resetWindow()
}

class InteractionSignalRecorder(
    private val appContext: Context,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
) : SessionInteractionRecorder {
    private val clipboardManager =
        appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    private val lock = Any()
    private val _snapshot = MutableStateFlow(emptySnapshot())
    val snapshotFlow: StateFlow<InteractionSnapshot> = _snapshot.asStateFlow()

    private var windowStartedAtMs = nowMillis()
    private var lastTouchDownTs: Long? = null
    private var lastTouchUpTs: Long? = null
    private var lastTouchX: Float? = null
    private var lastTouchY: Float? = null
    private var currentPathLength = 0.0
    private var currentPathPointCount = 0
    private val gestureHistory = mutableListOf<GestureSample>()

    private var lastClickTs: Long? = null
    private var clickCount = 0
    private var lastClickHadTouch = false
    private var lastTouchToClickGapMs: Long? = null
    private var clickWithoutTouchCount = 0
    private val clickCoords = mutableListOf<Pair<Float, Float>>()

    private var lastFocusChangeTs: Long? = null
    private var currentFocusTag: String? = null
    private var lastInputTs: Long? = null
    private var focusJumpWithoutTouchCount = 0

    private var keyEventCount = 0
    private var lastKeyDownTs: Long? = null
    private val keyGaps = mutableListOf<Long>()

    private var commitTextCount = 0
    private var pasteCount = 0
    private var setTextCount = 0
    private var batchInsertCount = 0
    private var textLengthDelta = 0
    private var fullReplaceWrite = false
    private var clipboardRelatedWrite = false
    private var inputWithoutTouchCount = 0
    private var noTouchWriteCount = 0
    private var lastSourceType: String? = null
    private var pendingSourceHint: String? = null
    private var pendingSourceHintAtMs: Long? = null
    private val sourceCounts = linkedMapOf(
        "typing" to 0,
        "paste" to 0,
        "setText" to 0,
        "accessibility_write" to 0,
        "unknown" to 0,
    )
    private val uiPathEvents = ArrayDeque<String>()
    private var lastSelectionJumpCount: Int? = null

    private var obscuredTouchFlagHit = false
    private var obscuredTouchCount = 0

    override fun recordMotionEvent(event: MotionEvent) {
        synchronized(lock) {
            val now = nowMillis()
            val obscured = event.flags and MotionEvent.FLAG_WINDOW_IS_OBSCURED != 0 ||
                event.flags and MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED != 0
            if (obscured) {
                obscuredTouchFlagHit = true
                obscuredTouchCount += 1
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastTouchDownTs = now
                    lastTouchX = event.x
                    lastTouchY = event.y
                    currentPathLength = 0.0
                    currentPathPointCount = 1
                    pushUiPath("touch.down")
                }

                MotionEvent.ACTION_MOVE -> {
                    val previousX = lastTouchX
                    val previousY = lastTouchY
                    if (previousX != null && previousY != null) {
                        currentPathLength += hypot(
                            (event.x - previousX).toDouble(),
                            (event.y - previousY).toDouble(),
                        )
                    }
                    currentPathPointCount += 1
                    lastTouchX = event.x
                    lastTouchY = event.y
                }

                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> {
                    val previousX = lastTouchX
                    val previousY = lastTouchY
                    if (previousX != null && previousY != null) {
                        currentPathLength += hypot(
                            (event.x - previousX).toDouble(),
                            (event.y - previousY).toDouble(),
                        )
                    }
                    currentPathPointCount += 1
                    lastTouchUpTs = now
                    lastTouchX = event.x
                    lastTouchY = event.y
                    val duration = lastTouchDownTs?.let { now - it }
                    gestureHistory += GestureSample(
                        downTs = lastTouchDownTs,
                        upTs = lastTouchUpTs,
                        durationMs = duration,
                        pathPointCount = currentPathPointCount,
                        pathLength = currentPathLength,
                        velocitySummary = buildVelocitySummary(currentPathLength, duration),
                    )
                    pushUiPath("touch.up")
                }
            }
            publishSnapshotLocked()
        }
    }

    override fun recordKeyEvent(event: KeyEvent) {
        if (event.action != KeyEvent.ACTION_DOWN) return
        synchronized(lock) {
            val now = nowMillis()
            keyEventCount += 1
            lastKeyDownTs?.let { previous ->
                keyGaps += (now - previous).coerceAtLeast(0)
            }
            lastKeyDownTs = now
            pushUiPath("key")
            publishSnapshotLocked()
        }
    }

    override fun recordUiClick(tag: String) {
        synchronized(lock) {
            val now = nowMillis()
            lastClickTs = now
            lastClickHadTouch = hasRecentTouch(now)
            lastTouchToClickGapMs = lastTouchUpTs?.let { now - it }?.takeIf { it >= 0 }
            if (!lastClickHadTouch) {
                clickWithoutTouchCount += 1
            } else {
                val x = lastTouchX
                val y = lastTouchY
                if (x != null && y != null) {
                    clickCoords += x to y
                }
            }
            pushUiPath("click:$tag")
            clickCount += 1
            publishSnapshotLocked()
        }
    }

    override fun recordControlClick(tag: String) {
        synchronized(lock) {
            val now = nowMillis()
            val recentGesture = gestureHistory.lastOrNull()
            if (recentGesture != null &&
                !recentGesture.excluded &&
                recentGesture.upTs != null &&
                now - recentGesture.upTs <= 800L &&
                recentGesture.pathLength <= 24.0 &&
                (recentGesture.durationMs ?: 0L) <= 600L
            ) {
                recentGesture.excluded = true
            }
            publishSnapshotLocked()
        }
    }

    override fun recordSyntheticTap(tag: String, x: Float, y: Float, withTouch: Boolean) {
        synchronized(lock) {
            val now = nowMillis()
            if (withTouch) {
                val downTs = now - 80L
                val upTs = now - 10L
                lastTouchDownTs = downTs
                lastTouchUpTs = upTs
                lastTouchX = x
                lastTouchY = y
                gestureHistory += GestureSample(
                    downTs = downTs,
                    upTs = upTs,
                    durationMs = upTs - downTs,
                    pathPointCount = 2,
                    pathLength = 0.0,
                    velocitySummary = buildVelocitySummary(0.0, upTs - downTs),
                )
                pushUiPath("touch.synthetic:$tag")
            }
            lastClickTs = now
            lastClickHadTouch = withTouch
            lastTouchToClickGapMs = if (withTouch) 10L else null
            if (!withTouch) {
                clickWithoutTouchCount += 1
            } else {
                clickCoords += x to y
            }
            pushUiPath("click:$tag")
            clickCount += 1
            publishSnapshotLocked()
        }
    }

    override fun recordSyntheticSwipe(tag: String, points: List<Pair<Float, Float>>, durationMs: Long) {
        if (points.size < 2) return
        synchronized(lock) {
            val now = nowMillis()
            val downTs = now - durationMs
            val upTs = now
            var length = 0.0
            points.zipWithNext().forEach { (from, to) ->
                length += hypot((to.first - from.first).toDouble(), (to.second - from.second).toDouble())
            }
            lastTouchDownTs = downTs
            lastTouchUpTs = upTs
            lastTouchX = points.last().first
            lastTouchY = points.last().second
            gestureHistory += GestureSample(
                downTs = downTs,
                upTs = upTs,
                durationMs = durationMs,
                pathPointCount = points.size,
                pathLength = length,
                velocitySummary = buildVelocitySummary(length, durationMs),
            )
            pushUiPath("touch.synthetic:$tag")
            publishSnapshotLocked()
        }
    }

    override fun markNextInputSource(source: String) {
        synchronized(lock) {
            pendingSourceHint = source
            pendingSourceHintAtMs = nowMillis()
            publishSnapshotLocked()
        }
    }

    override fun recordFocusChange(tag: String, focused: Boolean) {
        synchronized(lock) {
            val now = nowMillis()
            if (focused) {
                lastFocusChangeTs = now
                currentFocusTag = tag
                if (!hasRecentTouch(now)) {
                    focusJumpWithoutTouchCount += 1
                }
                pushUiPath("focus:$tag")
            } else if (currentFocusTag == tag) {
                currentFocusTag = null
            }
            publishSnapshotLocked()
        }
    }

    override fun recordTextChange(tag: String, previous: String, current: String) {
        if (previous == current) return
        synchronized(lock) {
            val now = nowMillis()
            lastInputTs = now
            pushUiPath("input:$tag")

            textLengthDelta += (current.length - previous.length)

            val recentTouch = hasRecentTouch(now)
            val recentKey = lastKeyDownTs?.let { now - it <= 1_500L } == true
            if (!recentTouch) {
                inputWithoutTouchCount += 1
                noTouchWriteCount += 1
            }

            val clipboardText = clipboardManager.primaryClip
                ?.getItemAt(0)
                ?.coerceToText(appContext)
                ?.toString()
                ?.takeIf { it.isNotBlank() }

            val source = classifyInputSource(
                tag = tag,
                previous = previous,
                current = current,
                recentKey = recentKey,
                recentTouch = recentTouch,
                clipboardText = clipboardText,
                now = now,
            )
            lastSourceType = source
            sourceCounts[source] = (sourceCounts[source] ?: 0) + 1

            when (source) {
                "typing" -> commitTextCount += 1
                "paste" -> {
                    pasteCount += 1
                    clipboardRelatedWrite = true
                }
                "setText" -> setTextCount += 1
                else -> batchInsertCount += 1
            }

            if (previous.isNotEmpty() && current.isNotEmpty() && previous != current && !recentKey) {
                fullReplaceWrite = true
            }
            publishSnapshotLocked()
        }
    }

    override fun snapshot(): InteractionSnapshot {
        synchronized(lock) {
            val avgGap = keyGaps.average().takeIf { !it.isNaN() }
            val variance = keyGaps.takeIf { it.isNotEmpty() }?.let { gaps ->
                val mean = gaps.average()
                gaps.map { gap -> (gap - mean) * (gap - mean) }.average()
            }
            val chainComplete = listOfNotNull(lastTouchUpTs, lastFocusChangeTs, lastInputTs, lastClickTs)
                .let { timestamps ->
                    timestamps.size == 4 && timestamps == timestamps.sorted()
                }
            val lastGesture = gestureHistory.lastOrNull { !it.excluded }
            return InteractionSnapshot(
                windowStartedAtMs = windowStartedAtMs,
                lastTouchDownTs = lastGesture?.downTs,
                lastTouchUpTs = lastGesture?.upTs,
                downUpDurationMs = lastGesture?.durationMs,
                touchCount = gestureHistory.count { !it.excluded },
                pathPointCount = lastGesture?.pathPointCount ?: 0,
                pathLength = lastGesture?.pathLength ?: 0.0,
                velocitySummary = lastGesture?.velocitySummary,
                lastClickTs = lastClickTs,
                clickCount = clickCount,
                hasTouchBeforeClick = lastClickHadTouch,
                touchToClickGapMs = lastTouchToClickGapMs,
                lastFocusChangeTs = lastFocusChangeTs,
                currentFocusTag = currentFocusTag,
                focusChangeBeforeInput = lastFocusChangeTs != null &&
                    lastInputTs != null &&
                    lastFocusChangeTs!! <= lastInputTs!!,
                inputAfterFocusGapMs = if (lastFocusChangeTs != null && lastInputTs != null && lastInputTs!! >= lastFocusChangeTs!!) {
                    lastInputTs!! - lastFocusChangeTs!!
                } else {
                    null
                },
                touchFocusInputClickChainComplete = chainComplete,
                clickWithoutTouch = clickWithoutTouchCount > 0,
                inputWithoutTouch = inputWithoutTouchCount > 0,
                sameCoordClickRate = sameCoordClickRate(),
                repeatedUiPathHash = repeatedUiPathHash(),
                uiPathStabilitySummary = uiPathStabilitySummary(),
                sourceType = lastSourceType,
                lastSourceType = lastSourceType,
                sourceTypeSummary = sourceTypeSummary(),
                keyEventCount = keyEventCount,
                commitTextCount = commitTextCount,
                pasteCount = pasteCount,
                setTextCount = setTextCount,
                batchInsertCount = batchInsertCount,
                inputEventCount = commitTextCount + pasteCount + setTextCount + batchInsertCount,
                textLengthDelta = textLengthDelta,
                selectionJumpCount = lastSelectionJumpCount,
                avgInterKeyGapMs = avgGap,
                minInterKeyGapMs = keyGaps.minOrNull(),
                maxInterKeyGapMs = keyGaps.maxOrNull(),
                rhythmVariance = variance,
                fullReplaceWrite = fullReplaceWrite,
                clipboardRelatedWrite = clipboardRelatedWrite,
                accessibilityActionCount = clickWithoutTouchCount,
                accessibilityFocusJumpCount = focusJumpWithoutTouchCount,
                accessibilityWriteCount = noTouchWriteCount,
                obscuredTouchFlagHit = obscuredTouchFlagHit,
                obscuredTouchCount = obscuredTouchCount,
            )
        }
    }

    override fun resetWindow() {
        synchronized(lock) {
            windowStartedAtMs = nowMillis()
            lastTouchDownTs = null
            lastTouchUpTs = null
            lastTouchX = null
            lastTouchY = null
            currentPathLength = 0.0
            currentPathPointCount = 0
            gestureHistory.clear()
            lastClickTs = null
            clickCount = 0
            lastClickHadTouch = false
            lastTouchToClickGapMs = null
            clickWithoutTouchCount = 0
            clickCoords.clear()
            lastFocusChangeTs = null
            currentFocusTag = null
            lastInputTs = null
            focusJumpWithoutTouchCount = 0
            keyEventCount = 0
            lastKeyDownTs = null
            keyGaps.clear()
            commitTextCount = 0
            pasteCount = 0
            setTextCount = 0
            batchInsertCount = 0
            textLengthDelta = 0
            fullReplaceWrite = false
            clipboardRelatedWrite = false
            inputWithoutTouchCount = 0
            noTouchWriteCount = 0
            lastSourceType = null
            pendingSourceHint = null
            pendingSourceHintAtMs = null
            sourceCounts.keys.forEach { key -> sourceCounts[key] = 0 }
            uiPathEvents.clear()
            lastSelectionJumpCount = null
            obscuredTouchFlagHit = false
            obscuredTouchCount = 0
            publishSnapshotLocked()
        }
    }

    private fun publishSnapshotLocked() {
        _snapshot.value = snapshot()
    }

    private fun emptySnapshot(): InteractionSnapshot {
        return InteractionSnapshot(
            windowStartedAtMs = nowMillis(),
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

    private fun classifyInputSource(
        tag: String,
        previous: String,
        current: String,
        recentKey: Boolean,
        recentTouch: Boolean,
        clipboardText: String?,
        now: Long,
    ): String {
        val delta = current.length - previous.length
        val sourceHint = pendingSourceHint.takeIf { hint ->
            pendingSourceHintAtMs?.let { now - it <= 1_500L } == true && !hint.isNullOrBlank()
        }
        if (sourceHint != null) {
            pendingSourceHint = null
            pendingSourceHintAtMs = null
            return sourceHint
        }
        return when {
            recentKey && abs(delta) <= 1 -> "typing"
            clipboardText != null && current.contains(clipboardText) && delta > 1 -> "paste"
            currentFocusTag == tag && clipboardText != null && current == clipboardText && delta > 1 -> "paste"
            currentFocusTag == tag && abs(delta) <= 2 -> "typing"
            recentTouch && abs(delta) <= 2 -> "typing"
            previous.isNotEmpty() && current.isNotEmpty() && previous != current && !recentKey -> "setText"
            delta > 1 -> "unknown"
            else -> "unknown"
        }
    }

    private fun hasRecentTouch(now: Long): Boolean {
        return lastTouchUpTs?.let { now - it in 0..1_500L } == true
    }

    private fun sameCoordClickRate(): Double? {
        if (clickCoords.size < 2) return null
        val repeated = clickCoords.zipWithNext().count { (first, second) ->
            abs(first.first - second.first) <= 4f && abs(first.second - second.second) <= 4f
        }
        return repeated.toDouble() / (clickCoords.size - 1)
    }

    private fun repeatedUiPathHash(): String? {
        if (uiPathEvents.isEmpty()) return null
        return uiPathEvents.joinToString(">").hashCode().toUInt().toString(16)
    }

    private fun uiPathStabilitySummary(): String? {
        if (uiPathEvents.isEmpty()) return null
        val unique = uiPathEvents.distinct().size
        return "events=${uiPathEvents.size} / unique=$unique / hash=${repeatedUiPathHash()}"
    }

    private fun dominantSourceType(): String? {
        val top = sourceCounts.maxByOrNull { it.value } ?: return null
        return if (top.value == 0) null else top.key
    }

    private fun sourceTypeSummary(): String? {
        return sourceCounts
            .filterValues { it > 0 }
            .entries
            .joinToString(" / ") { "${it.key}=${it.value}" }
            .ifBlank { null }
    }

    private fun pushUiPath(tag: String) {
        if (uiPathEvents.size >= 20) {
            uiPathEvents.removeFirst()
        }
        uiPathEvents.addLast(tag)
    }

    private fun buildVelocitySummary(pathLength: Double, durationMs: Long?): String? {
        if (durationMs == null || durationMs <= 0) return null
        val perSecond = pathLength / durationMs * 1_000.0
        return "${pathLength.roundToInt()}px / ${durationMs}ms / ${perSecond.roundToInt()}px/s"
    }

    private data class GestureSample(
        val downTs: Long?,
        val upTs: Long?,
        val durationMs: Long?,
        val pathPointCount: Int,
        val pathLength: Double,
        val velocitySummary: String?,
        var excluded: Boolean = false,
    )
}

package com.example.sdkcollectorlab.logging

import com.example.sdkcollectorlab.data.LogLevel
import com.example.sdkcollectorlab.data.TimelineEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class InMemoryTimelineLogger(
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
) : TimelineLogger {
    private val _events = MutableStateFlow<List<TimelineEvent>>(emptyList())
    override val events: StateFlow<List<TimelineEvent>> = _events.asStateFlow()

    override fun log(
        category: String,
        message: String,
        level: LogLevel,
        traceId: String?,
    ) {
        _events.value = _events.value + TimelineEvent(
            timestampMillis = nowMillis(),
            level = level,
            category = category,
            message = message,
            traceId = traceId,
        )
    }
}

package com.example.sdkcollectorlab.logging

import com.example.sdkcollectorlab.data.LogLevel
import com.example.sdkcollectorlab.data.TimelineEvent
import kotlinx.coroutines.flow.StateFlow

interface TimelineLogger {
    val events: StateFlow<List<TimelineEvent>>

    fun log(
        category: String,
        message: String,
        level: LogLevel = LogLevel.INFO,
        traceId: String? = null,
    )
}

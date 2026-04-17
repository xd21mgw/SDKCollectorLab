package com.example.sdkcollectorlab

import com.example.sdkcollectorlab.data.LogLevel
import com.example.sdkcollectorlab.logging.InMemoryTimelineLogger
import org.junit.Assert.assertEquals
import org.junit.Test

class InMemoryTimelineLoggerTest {
    @Test
    fun logger_appendsEventsInOrder() {
        var now = 1_000L
        val logger = InMemoryTimelineLogger(nowMillis = { now++ })

        logger.log(category = "test", message = "first")
        logger.log(category = "test", message = "second", level = LogLevel.ERROR)

        val events = logger.events.value
        assertEquals(2, events.size)
        assertEquals("first", events[0].message)
        assertEquals(LogLevel.ERROR, events[1].level)
    }
}

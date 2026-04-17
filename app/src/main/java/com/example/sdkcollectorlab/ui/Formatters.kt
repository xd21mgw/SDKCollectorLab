package com.example.sdkcollectorlab.ui

import com.example.sdkcollectorlab.data.ExperimentResult
import com.example.sdkcollectorlab.data.ExportRecord
import com.example.sdkcollectorlab.data.TimelineEvent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object UiFormatters {
    private val dateTimeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    fun formatMillis(timestamp: Long): String = dateTimeFormat.format(Date(timestamp))

    fun formatResultSummary(result: ExperimentResult): String {
        return buildString {
            appendLine("experimentName: ${result.experimentName}")
            appendLine("actionType: ${result.actionType}")
            appendLine("triggerTime: ${formatMillis(result.triggerTime)}")
            appendLine("startTime: ${formatMillis(result.startTime)}")
            appendLine("endTime: ${formatMillis(result.endTime)}")
            appendLine("durationMs: ${result.durationMs}")
            appendLine("success: ${result.success}")
            appendLine("resultMessage: ${result.resultMessage}")
        }
    }

    fun formatEvent(event: TimelineEvent): String {
        val trace = event.traceId?.let { " • $it" }.orEmpty()
        return "${formatMillis(event.timestampMillis)} • ${event.level} • ${event.category}$trace"
    }

    fun formatExportRecord(record: ExportRecord): String {
        return "${formatMillis(record.exportedAtMillis)} • ${record.fileName}\n${record.filePath}"
    }
}

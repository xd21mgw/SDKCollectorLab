package com.example.sdkcollectorlab.logging

import android.content.Context
import android.os.Environment
import com.example.sdkcollectorlab.data.ExperimentResult
import com.example.sdkcollectorlab.data.ExportFormat
import com.example.sdkcollectorlab.data.ExportRecord
import com.example.sdkcollectorlab.data.TimelineEvent
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LogExporter(private val context: Context) {
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    fun export(
        format: ExportFormat,
        results: List<ExperimentResult>,
        timeline: List<TimelineEvent>,
    ): Result<ExportRecord> = runCatching {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        if (!dir.exists()) {
            check(dir.mkdirs() || dir.exists()) { "无法创建导出目录: ${dir.absolutePath}" }
        }
        val timestamp = fileTimeFormat.format(Date())
        val file = File(
            dir,
            "sdk-collector-lab-$timestamp.${format.name.lowercase(Locale.US)}",
        )
        val content = when (format) {
            ExportFormat.JSON -> json.encodeToString(ExportBundle(results, timeline))
            ExportFormat.TXT -> buildTxt(results, timeline)
        }
        file.writeText(content)
        check(file.exists()) { "导出文件未成功写入: ${file.absolutePath}" }
        ExportRecord(
            exportedAtMillis = System.currentTimeMillis(),
            fileName = file.name,
            filePath = file.absolutePath,
            format = format,
        )
    }

    private fun buildTxt(
        results: List<ExperimentResult>,
        timeline: List<TimelineEvent>,
    ): String {
        return buildString {
            appendLine("SDK Collector Lab Export")
            appendLine("Generated: ${displayTimeFormat.format(Date())}")
            appendLine()
            appendLine("[Experiment Results]")
            results.forEach { result ->
                appendLine("${result.experimentName} | action=${result.actionType} | traceId=${result.traceId} | success=${result.success} | duration=${result.durationMs}ms")
                appendLine("trigger=${result.triggerTime} start=${result.startTime} end=${result.endTime}")
                appendLine("message=${result.resultMessage}")
                appendLine("watchFields=${json.encodeToString(result.watchedFieldResults)}")
                if (!result.exceptionStack.isNullOrBlank()) {
                    appendLine("exception=${result.exceptionStack}")
                }
                appendLine("rawPayload=${result.rawPayload}")
                appendLine()
            }
            appendLine("[Timeline]")
            timeline.forEach { event ->
                appendLine("${event.timestampMillis} [${event.level}] ${event.category} ${event.traceId.orEmpty()} ${event.message}")
            }
        }
    }

    @Serializable
    private data class ExportBundle(
        val results: List<ExperimentResult>,
        val timeline: List<TimelineEvent>,
    )

    companion object {
        private val fileTimeFormat = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
        private val displayTimeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    }
}

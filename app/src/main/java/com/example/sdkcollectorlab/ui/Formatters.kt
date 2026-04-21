package com.example.sdkcollectorlab.ui

import com.example.sdkcollectorlab.data.ExperimentResult
import com.example.sdkcollectorlab.data.ExportStatus
import com.example.sdkcollectorlab.data.ExportRecord
import com.example.sdkcollectorlab.data.FieldDescriptor
import com.example.sdkcollectorlab.data.FieldResult
import com.example.sdkcollectorlab.data.FieldValueStatus
import com.example.sdkcollectorlab.data.TimelineEvent
import com.example.sdkcollectorlab.data.WatchedFieldResult
import com.example.sdkcollectorlab.data.WatchedFieldStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object UiFormatters {
    private val dateTimeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    fun formatMillis(timestamp: Long): String = dateTimeFormat.format(Date(timestamp))

    fun formatResultSummary(result: ExperimentResult): String {
        val successFields = result.fieldResults.count {
            it.status == FieldValueStatus.VALUE || it.status == FieldValueStatus.EMPTY
        }
        val failedFields = result.fieldResults.size - successFields
        return buildString {
            appendLine("实验名称: ${result.experimentName}")
            appendLine("执行动作: ${result.actionType}")
            appendLine("触发时间: ${formatMillis(result.triggerTime)}")
            appendLine("开始时间: ${formatMillis(result.startTime)}")
            appendLine("结束时间: ${formatMillis(result.endTime)}")
            appendLine("耗时: ${result.durationMs} ms")
            appendLine("整体状态: ${if (result.success) "成功" else "失败"}")
            appendLine("测试配置字段数: ${result.selectedFieldKeys.size}")
            appendLine("实际返回字段数: ${result.fieldResults.size}")
            if (result.watchFields.isNotEmpty()) {
                appendLine("重点字段数: ${result.watchFields.size}")
            }
            appendLine("成功字段数: $successFields")
            appendLine("异常字段数: $failedFields")
            appendLine("结果摘要: ${result.resultMessage}")
            if (result.scene.isNotBlank()) {
                appendLine("sceneTag: ${result.scene}")
            }
            if (result.extras.isNotEmpty()) {
                appendLine("附加条件: ${result.extras.joinToString { "${it.key}=${it.value}" }}")
            }
        }
    }

    fun formatEvent(event: TimelineEvent): String {
        val trace = event.traceId?.let { " • $it" }.orEmpty()
        return "${formatMillis(event.timestampMillis)} • ${event.level} • ${event.category}$trace"
    }

    fun formatExportRecord(record: ExportRecord): String {
        return "${formatMillis(record.exportedAtMillis)} • ${record.fileName}\n${record.filePath}"
    }

    fun formatExportStatus(status: ExportStatus, message: String?): String {
        val label = when (status) {
            ExportStatus.IDLE -> "未导出"
            ExportStatus.EXPORTING -> "导出中"
            ExportStatus.SUCCESS -> "导出成功"
            ExportStatus.FAILURE -> "导出失败"
        }
        return listOfNotNull(label, message).joinToString("：")
    }

    fun formatHistorySummary(result: ExperimentResult): String {
        val successFields = result.fieldResults.count {
            it.status == FieldValueStatus.VALUE || it.status == FieldValueStatus.EMPTY
        }
        return buildString {
            appendLine("执行时间: ${formatMillis(result.endTime)}")
            appendLine("实验名称: ${result.experimentName}")
            if (result.scene.isNotBlank()) {
                appendLine("sceneTag: ${result.scene}")
            }
            result.edgeRisk?.let {
                appendLine("风险: ${it.riskLevel} / ${it.score}")
            }
            appendLine("测试配置字段数: ${result.selectedFieldKeys.size}")
            appendLine("实际返回字段数: ${result.fieldResults.size}")
            appendLine("成功字段数: $successFields")
            if (result.watchFields.isNotEmpty()) {
                appendLine("重点字段数: ${result.watchFields.size}")
            }
            if (result.watchedFieldResults.isEmpty()) {
                appendLine("结果摘要: ${result.resultMessage}")
            }
        }
    }

    fun watchedFieldSummary(item: WatchedFieldResult): String {
        val stateLabel = watchedFieldStateLabel(item)
        val value = when (item.status) {
            WatchedFieldStatus.PRESENT -> item.value ?: ""
            WatchedFieldStatus.MISSING -> "缺失"
            WatchedFieldStatus.NULL_VALUE -> "null"
            WatchedFieldStatus.EMPTY -> "空值"
            WatchedFieldStatus.ERROR -> "错误: ${item.value.orEmpty()}"
            WatchedFieldStatus.PERMISSION_REQUIRED -> "需要权限: ${item.value.orEmpty()}"
            WatchedFieldStatus.UNAVAILABLE -> "不可用: ${item.value.orEmpty()}"
        }
        return "[$stateLabel] ${item.fieldName} = $value"
    }

    fun fieldResultStateLabel(field: FieldResult): String {
        return when (field.status) {
            FieldValueStatus.VALUE,
            FieldValueStatus.EMPTY -> "已支持"
            FieldValueStatus.PERMISSION_REQUIRED -> "条件受限"
            FieldValueStatus.UNAVAILABLE -> when {
                field.detail == "未实现" -> "未实现"
                field.detail?.contains("平台限制") == true || field.detail?.contains("Android 受限") == true -> "平台限制"
                else -> "条件受限"
            }
            FieldValueStatus.ERROR -> "错误"
            FieldValueStatus.MISSING -> "缺失"
        }
    }

    fun fieldPrimarySummary(field: FieldResult, descriptor: FieldDescriptor?): String {
        if (field.status == FieldValueStatus.VALUE && descriptor?.collectionMode != "事件化采集" && descriptor?.collectionMode != "页面会话") {
            if (descriptor?.valueType == "boolean") {
                field.detail?.takeIf { it.isNotBlank() }?.let { return it }
                return when (field.value) {
                    "true" -> "检测结果：已命中 / 已开启"
                    "false" -> "检测结果：未命中 / 未开启"
                    else -> field.value.orEmpty()
                }
            }
        }
        return when (field.status) {
            FieldValueStatus.VALUE -> field.value.orEmpty()
            FieldValueStatus.EMPTY -> "空值"
            FieldValueStatus.MISSING -> "缺失"
            FieldValueStatus.ERROR -> "错误: ${field.detail.orEmpty()}"
            FieldValueStatus.UNAVAILABLE -> field.detail ?: "检测失败或不适用"
            FieldValueStatus.PERMISSION_REQUIRED -> "需要权限: ${field.detail.orEmpty()}"
        }
    }

    private fun watchedFieldStateLabel(item: WatchedFieldResult): String {
        return when (item.status) {
            WatchedFieldStatus.PRESENT,
            WatchedFieldStatus.EMPTY -> "已支持"
            WatchedFieldStatus.PERMISSION_REQUIRED,
            WatchedFieldStatus.UNAVAILABLE -> when {
                item.value == "未实现" -> "未实现"
                item.value?.contains("平台限制") == true || item.value?.contains("Android 受限") == true -> "平台限制"
                else -> "条件受限"
            }
            WatchedFieldStatus.ERROR -> "错误"
            WatchedFieldStatus.MISSING -> "缺失"
            WatchedFieldStatus.NULL_VALUE -> "空值"
        }
    }
}

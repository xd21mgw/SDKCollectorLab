package com.example.sdkcollectorlab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sdkcollectorlab.data.EdgeRiskResult
import com.example.sdkcollectorlab.data.ExperimentResult
import com.example.sdkcollectorlab.data.FieldCatalog
import com.example.sdkcollectorlab.data.FieldResult
import com.example.sdkcollectorlab.data.FieldValueStatus
import com.example.sdkcollectorlab.ui.UiFormatters

@Composable
fun ResultScreen(
    results: List<ExperimentResult>,
    timeline: List<com.example.sdkcollectorlab.data.TimelineEvent>,
) {
    val latestResult = results.firstOrNull()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (latestResult == null) {
            item {
                Text("暂无测试结果。请到“交互实验”页提交测试后，再回来查看这轮结论、打分维度和采集字段。")
            }
            return@LazyColumn
        }

        item {
            PageTitle("测试结果", "先看这轮结论，再看打分维度，最后按业务查看采集字段")
        }

        item {
            ConclusionCard(result = latestResult)
        }

        item {
            ScoreDimensionSection(latestResult)
        }

        item {
            FieldDetailSection(result = latestResult)
        }

        item {
            RawPayloadModule(result = latestResult, timeline = timeline.filter { it.traceId == latestResult.traceId }.takeLast(5))
        }
    }
}

@Composable
private fun ConclusionCard(
    result: ExperimentResult,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("本轮测试整体结果", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            result.edgeRisk?.let {
                Text("风险分：${it.score}    自动化概率：${it.probability}", fontWeight = FontWeight.SemiBold)
                Text("风险等级：${it.riskLevel}")
            }
            Text("实验名称：${result.experimentName}")
            if (result.scene.isNotBlank()) {
                Text("sceneTag：${result.scene}")
            }
            Text("测试时间：${UiFormatters.formatMillis(result.endTime)}")
            Text("最近一次输入来源：${result.fieldResults.find { it.key == "input.lastSourceType" }?.value ?: "暂无"}")
            Text("本轮输入分布：${result.fieldResults.find { it.key == "input.sourceTypeSummary" }?.value ?: "暂无"}")
            Text(
                "行为摘要：滑动${if (result.fieldResults.any { it.key == "touch.pathPointCount" && it.status == FieldValueStatus.VALUE }) "已记录" else "未记录"} / 点击${if (result.fieldResults.any { it.key == "click.clickTs" && it.status == FieldValueStatus.VALUE }) "已记录" else "未记录"} / 无触摸输入${result.fieldResults.find { it.key == "causality.inputWithoutTouch" }?.value ?: "暂无"}",
            )
            result.edgeRisk?.reasons?.take(5)?.takeIf { it.isNotEmpty() }?.let { reasons ->
                Text("主要原因", fontWeight = FontWeight.SemiBold)
                reasons.forEach { Text("• $it") }
            }
        }
    }
}

@Composable
private fun FieldDetailSection(
    result: ExperimentResult,
) {
    SectionCard("采集字段详情") {
        Text("按业务分组查看这轮实际采到的字段。默认收起，优先看有值和命中字段。", color = MaterialTheme.colorScheme.onSurfaceVariant)
        BusinessFieldGroups(result.fieldResults)
    }
}

@Composable
private fun RawPayloadModule(
    result: ExperimentResult,
    timeline: List<com.example.sdkcollectorlab.data.TimelineEvent>,
) {
    val clipboardManager = LocalClipboardManager.current
    var expanded by remember(result.traceId) { mutableStateOf(false) }
    val payloadJson = remember(result.traceId) { buildFieldValuePayload(result.fieldResults) }
    SectionCard("原始上报") {
        Text("这是最近一次交互实验提交对应的原始上报 JSON，仅包含本轮实际采集到的 key / value。", color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (timeline.isNotEmpty()) {
            Text(
                "关联日志：${timeline.last().message}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "收起原始上报" else "查看原始上报")
            }
            Button(onClick = { clipboardManager.setText(AnnotatedString(payloadJson)) }) {
                Text("复制原始上报")
            }
        }
        if (expanded) {
            RawPayloadPreview(payloadJson)
        }
    }
}

@Composable
private fun ScoreDimensionSection(
    result: ExperimentResult,
) {
    SectionCard("群控 / 自动化相关指标命中详情") {
        val edgeRisk = result.edgeRisk
        if (edgeRisk == null) {
            Text("当前结果没有风险评分。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@SectionCard
        }

        val resultMap = result.fieldResults.associateBy { it.key }
        val sections = listOf(
            "完整性 / 环境改造" to listOf("debug.", "integrity.", "overlay."),
            "交互因果链" to listOf("causality.", "click.", "focus.", "touch."),
            "输入行为" to listOf("input."),
            "辅助功能 / 自动化" to listOf("automation.", "accessibility."),
            "成本画像" to listOf("deviceSecurity.", "usage."),
            "组合加分" to emptyList(),
        )

        sections.forEach { (title, keyPrefixes) ->
            val breakdowns = edgeRisk.subScoreBreakdowns.filter { breakdown ->
                when (title) {
                    "完整性 / 环境改造" -> breakdown.name.contains("integrity", true)
                    "交互因果链" -> breakdown.name.contains("cause", true)
                    "输入行为" -> breakdown.name.contains("input", true)
                    "辅助功能 / 自动化" -> breakdown.name.contains("automation", true)
                    "成本画像" -> breakdown.name.contains("cost", true)
                    "组合加分" -> breakdown.name.contains("escalation", true) || breakdown.name.contains("boost", true)
                    else -> false
                }
            }
            val topSignals = edgeRisk.topSignals.filter { signal ->
                when (title) {
                    "完整性 / 环境改造" -> signal.subScore.contains("integrity", true)
                    "交互因果链" -> signal.subScore.contains("cause", true)
                    "输入行为" -> signal.subScore.contains("input", true)
                    "辅助功能 / 自动化" -> signal.subScore.contains("automation", true)
                    "成本画像" -> signal.subScore.contains("cost", true)
                    "组合加分" -> signal.subScore.contains("escalation", true) || signal.key.startsWith("boost.")
                    else -> false
                }
            }
            val dimensionFieldSignals = result.fieldResults
                .filter { field ->
                    when (title) {
                        "组合加分" -> false
                        else -> keyPrefixes.any { prefix -> field.key.startsWith(prefix) }
                    }
                }
                .filter { it.status == FieldValueStatus.VALUE || it.status == FieldValueStatus.EMPTY }
                .take(6)
            val ignoredSignals = edgeRisk.ignoredSignals.filter { ignored ->
                when (title) {
                    "完整性 / 环境改造" -> ignored.key.startsWith("debug.") || ignored.key.startsWith("integrity.") || ignored.key.startsWith("overlay.")
                    "交互因果链" -> ignored.key.startsWith("causality.") || ignored.key.startsWith("click.") || ignored.key.startsWith("touch.") || ignored.key.startsWith("focus.")
                    "输入行为" -> ignored.key.startsWith("input.")
                    "辅助功能 / 自动化" -> ignored.key.startsWith("automation.") || ignored.key.startsWith("accessibility.")
                    "成本画像" -> ignored.key.startsWith("deviceSecurity.") || ignored.key.startsWith("usage.")
                    "组合加分" -> ignored.key.startsWith("boost.")
                    else -> false
                }
            }
            var expanded by remember(title, edgeRisk.score) { mutableStateOf(false) }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = MaterialTheme.shapes.medium,
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val primaryHitSignals = (topSignals.map { it.key } + dimensionFieldSignals.map { it.key }).distinct().take(4)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val scoreText = if (breakdowns.isEmpty()) "子分：暂无" else "子分：${breakdowns.sumOf { it.score }}"
                            Text(scoreText, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                            Text(
                                "信号：${primaryHitSignals.map { toShortSignalLabel(it) }.joinToString().ifBlank { "暂无明显命中" }}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(onClick = { expanded = !expanded }) {
                            Text(if (expanded) "收起" else "展开")
                        }
                    }
                    if (expanded) {
                        if (breakdowns.isEmpty()) {
                            Text("该维度本轮没有单独子分明细。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            breakdowns.forEach { breakdown ->
                                Text(
                                    "子分：raw=${breakdown.score}, weighted=${breakdown.weightedContribution}",
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                        if (topSignals.isNotEmpty()) {
                            Text("主要贡献信号", fontWeight = FontWeight.Medium)
                            topSignals.take(4).forEach { signal ->
                                Text(
                                    "• ${signal.label.ifBlank { toShortSignalLabel(signal.key) }}（+${signal.points}）",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (dimensionFieldSignals.isNotEmpty()) {
                            Text("命中的关键信号", fontWeight = FontWeight.Medium)
                            dimensionFieldSignals.forEach { field ->
                                val descriptor = FieldCatalog.descriptor(field.key)
                                Text(
                                    "• ${descriptor?.displayName ?: field.displayName}: ${UiFormatters.fieldPrimarySummary(field, descriptor)}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (title == "组合加分" && breakdowns.isNotEmpty()) {
                            val boostSignals = edgeRisk.topSignals.filter { it.subScore.contains("Escalation", true) || it.key.startsWith("boost.") }
                            if (boostSignals.isNotEmpty()) {
                                Text("组合加分", fontWeight = FontWeight.Medium)
                                boostSignals.forEach { signal ->
                                    Text(
                                        "• ${signal.label}: +${signal.points}",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        if (ignoredSignals.isNotEmpty()) {
                            Text("未参与评分的重要信号", fontWeight = FontWeight.Medium)
                            ignoredSignals.take(4).forEach { ignored ->
                                Text(
                                    "• ${toShortSignalLabel(ignored.key)}：${toIgnoredReasonLabel(ignored.reason)}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BusinessFieldGroups(fieldResults: List<FieldResult>) {
    if (fieldResults.isEmpty()) {
        Text("当前结果没有字段级内容。")
        return
    }
    val grouped = groupFieldResultsByBusiness(fieldResults)
    grouped.forEach { (title, fields) ->
        GroupCard(title, fields)
    }
}

private fun groupFieldResultsByBusiness(fieldResults: List<FieldResult>): List<Pair<String, List<FieldResult>>> {
    val groups = linkedMapOf<String, (FieldResult) -> Boolean>(
        "群控关键字段" to { field ->
            field.key in setOf(
                "causality.inputWithoutTouch",
                "causality.clickWithoutTouch",
                "causality.sameCoordClickRate",
                "causality.uiPathStabilitySummary",
                "input.setTextCount",
                "input.lastSourceType",
                "input.sourceTypeSummary",
                "automation.accessibilityWriteCount",
            ) || field.key.startsWith("integrity.virtualization.") ||
                field.key.startsWith("integrity.hook.") ||
                field.key == "integrity.multiOpen.dualAppHit"
        },
        "输入行为字段" to { field ->
            field.key.startsWith("input.")
        },
        "交互链字段" to { field ->
            field.key.startsWith("click.") ||
                field.key.startsWith("touch.") ||
                field.key.startsWith("focus.") ||
                field.key.startsWith("causality.")
        },
        "自动化字段" to { field ->
            field.key.startsWith("automation.") ||
                field.key.startsWith("accessibility.")
        },
        "环境字段" to { field ->
            field.key.startsWith("debug.") ||
                field.key.startsWith("integrity.") ||
                field.key.startsWith("overlay.") ||
                field.key.startsWith("deviceSecurity.") ||
                field.key.startsWith("usage.") ||
                field.key.startsWith("page.")
        },
        "其他字段" to { true },
    )
    val assigned = linkedSetOf<String>()
    val output = mutableListOf<Pair<String, List<FieldResult>>>()
    groups.forEach { (title, matcher) ->
        val bucket = fieldResults.filter { it.key !in assigned && matcher(it) }
        bucket.forEach { assigned += it.key }
        if (bucket.isNotEmpty()) {
            output += title to bucket
        }
    }
    return output
}

@Composable
private fun RawPayloadPreview(rawPayload: String) {
    Text(
        text = rawPayload,
        modifier = Modifier.padding(top = 12.dp),
        fontFamily = FontFamily.Monospace,
    )
}

private fun buildFieldValuePayload(fieldResults: List<FieldResult>): String {
    val lines = fieldResults
        .filter { it.status == FieldValueStatus.VALUE || it.status == FieldValueStatus.EMPTY }
        .joinToString(",\n") { field ->
            val value = field.value ?: ""
            """  "${field.key}": "${value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")}""""
        }
    return "{\n$lines\n}"
}

private fun toShortSignalLabel(key: String): String {
    return when (key) {
        "debug.adbEnabled" -> "ADB 开启"
        "debug.isDebuggerConnected" -> "调试器连接"
        "integrity.root.suExists" -> "su 命中"
        "integrity.root.magiskPathHit" -> "Magisk 命中"
        "integrity.hook.xposedPkgHit" -> "Xposed 命中"
        "integrity.hook.fridaPkgHit" -> "Frida 命中"
        "integrity.multiOpen.dualAppHit" -> "双开命中"
        "integrity.virtualization.mountRisk" -> "虚拟化挂载风险"
        "integrity.virtualization.cgroupRisk" -> "cgroup 风险"
        "integrity.virtualization.cloudPhonePkgHit" -> "云手机包命中"
        "overlay.systemAlertWindowGranted" -> "悬浮窗权限"
        "overlay.hasObscuredTouch" -> "遮挡触摸"
        "causality.clickWithoutTouch" -> "无触摸点击"
        "causality.inputWithoutTouch" -> "无触摸输入"
        "click.touchToClickGapMs" -> "触摸到点击间隔"
        "causality.sameCoordClickRate" -> "同点点击率"
        "causality.uiPathStabilitySummary" -> "页面路径稳定性"
        "input.lastSourceType" -> "最近输入来源"
        "input.sourceTypeSummary" -> "输入来源分布"
        "input.setTextCount" -> "setText 次数"
        "input.pasteCount" -> "粘贴次数"
        "input.keyEventCount" -> "按键次数"
        "input.commitTextCount" -> "逐字输入次数"
        "input.fullReplaceWrite" -> "整段替换写入"
        "input.rhythmVariance" -> "输入节奏方差"
        "automation.accessibilityActionCount" -> "无触摸动作数"
        "automation.accessibilityFocusJumpCount" -> "焦点跳转数"
        "automation.accessibilityWriteCount" -> "无触摸写入数"
        "accessibility.enabled" -> "辅助功能开启"
        "accessibility.enabledServiceCount" -> "已启用无障碍服务数"
        "accessibility.hasGestureCapableService" -> "可发手势服务"
        "accessibility.hasOverlayLikeService" -> "类覆盖层服务"
        "deviceSecurity.hasLockScreen" -> "已设锁屏"
        "deviceSecurity.isKeyguardSecure" -> "锁屏安全"
        "deviceSecurity.biometricEnrolledSummary" -> "生物识别状态"
        "usage.foregroundSessionDurationMs" -> "前台停留时长"
        "usage.nightActiveRate" -> "夜间活跃"
        "usage.longOnlineFlag" -> "长在线"
        else -> FieldCatalog.descriptor(key)?.displayName ?: key
    }
}

private fun toIgnoredReasonLabel(reason: String): String {
    return when {
        reason.contains("unavailable", true) -> "平台限制"
        reason.contains("permission", true) -> "权限受限"
        reason.contains("sample", true) -> "样本不足"
        reason.contains("blank", true) -> "当前无值"
        else -> reason
    }
}

@Composable
private fun GroupCard(title: String, fieldResults: List<FieldResult>) {
    var expanded by remember(title) { mutableStateOf(false) }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${fieldResults.count { it.status == FieldValueStatus.VALUE || it.status == FieldValueStatus.EMPTY }} / ${fieldResults.size} 个字段有值",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "收起" else "展开")
                }
            }
            if (expanded) {
                fieldResults.forEach { field ->
                    val descriptor = FieldCatalog.descriptor(field.key)
                    val isEventField = descriptor?.collectionMode == "事件化采集" || descriptor?.collectionMode == "页面会话"
                    val summary = if (field.status == FieldValueStatus.UNAVAILABLE && isEventField) {
                        field.detail ?: "当前无事件样本"
                    } else {
                        UiFormatters.fieldPrimarySummary(field, descriptor)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("[${UiFormatters.fieldResultStateLabel(field)}] ${field.displayName}", fontWeight = FontWeight.Medium)
                        Text(field.key, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("字段类型：${if (isEventField) "事件字段" else "静态字段"}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(summary, color = MaterialTheme.colorScheme.onSurface)
                        if (isEventField) {
                            val explain = listOfNotNull(
                                descriptor?.subjectSummary?.let { "判定对象: $it" },
                                descriptor?.timingSummary?.let { "判定时机: $it" },
                                descriptor?.statisticsWindow?.let { "统计窗口: $it" },
                                descriptor?.aggregationType?.let { "汇总方式: $it" },
                                field.detail,
                            ).joinToString("\n")
                            if (explain.isNotBlank()) {
                                Text(
                                    explain,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else if (!field.detail.isNullOrBlank() && field.status != FieldValueStatus.ERROR) {
                            Text(
                                field.detail,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun PageTitle(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

package com.example.sdkcollectorlab.data

import kotlin.math.exp

class EdgeRiskScorer(
    private val config: EdgeRiskScoringConfig = EdgeRiskScoringConfig(),
) {
    fun score(fieldResults: List<FieldResult>): EdgeRiskResult {
        val values = FieldValueReader(fieldResults)

        val integrity = buildIntegrityScore(values)
        val cause = buildCauseScore(values)
        val input = buildInputScore(values)
        val automation = buildAutomationScore(values)
        val cost = buildCostScore(values)
        val escalation = buildEscalationBoost(values)

        val subScores = listOf(integrity, cause, input, automation, cost, escalation)
        val weightedTotal = (
            integrity.score * config.weights.integrity +
                cause.score * config.weights.causality +
                input.score * config.weights.input +
                automation.score * config.weights.automation +
                cost.score * config.weights.cost
            ).toInt()
        val total = (weightedTotal + escalation.score).coerceIn(0, 100)

        val probability = sigmoidProbability(total)
        val level = when {
            total >= config.thresholds.highMin -> "high"
            total >= config.thresholds.mediumMin -> "medium"
            else -> "low"
        }

        val topSignals = subScores
            .flatMap { it.contributions }
            .sortedByDescending { it.points }
            .take(6)
        val ignoredSignals = subScores.flatMap { it.ignoredSignals }
        val dominant = subScores.maxByOrNull { it.score }?.name ?: "none"

        val reasonMatches = buildReasons(values)

        return EdgeRiskResult(
            score = total,
            probability = probability,
            riskLevel = level,
            reasons = reasonMatches.map { it.label }.distinct().take(5),
            signalDetails = reasonMatches.associate { it.signalKey to it.signalValue },
            integrityScore = integrity.score,
            causeScore = cause.score,
            inputScore = input.score,
            automationScore = automation.score,
            costScore = cost.score,
            dominantSubScore = dominant,
            subScoreBreakdowns = listOf(
                integrity.toBreakdown(config.weights.integrity),
                cause.toBreakdown(config.weights.causality),
                input.toBreakdown(config.weights.input),
                automation.toBreakdown(config.weights.automation),
                cost.toBreakdown(config.weights.cost),
                escalation.toBreakdown(1.0),
            ),
            topSignals = topSignals,
            ignoredSignals = ignoredSignals,
            reasonSignalMap = reasonMatches.groupBy(
                keySelector = { it.label },
                valueTransform = { it.signalKey },
            ),
        )
    }

    private fun buildIntegrityScore(values: FieldValueReader): SubScoreResult {
        val collector = SubScoreCollector("IntegrityScore", values)
        collector.boolean("debug.adbEnabled", 6, "ADB 已开启")
        collector.boolean("debug.isDebuggerConnected", 12, "调试器已连接")
        collector.boolean("integrity.root.suExists", 16, "检测到 su")
        collector.boolean("integrity.root.magiskPathHit", 12, "检测到 Magisk 路径")
        collector.boolean("integrity.hook.xposedPkgHit", 14, "检测到 Xposed 包")
        collector.boolean("integrity.hook.fridaPkgHit", 16, "检测到 Frida 包")
        collector.contains("integrity.hook.mapsSuspiciousSo", 14, "可疑 SO 映射", "frida", "xposed")
        collector.boolean("integrity.multiOpen.dualAppHit", 8, "疑似多开")
        collector.boolean("integrity.virtualization.overlayFsHit", 8, "overlayfs 命中")
        collector.contains("integrity.virtualization.mountRisk", 8, "挂载风险", "overlayfs", "container")
        collector.contains("integrity.virtualization.cgroupRisk", 8, "cgroup 风险", "容器", "container")
        collector.boolean("integrity.virtualization.cloudPhonePkgHit", 14, "云手机包命中")
        collector.boolean("overlay.systemAlertWindowGranted", 4, "悬浮窗权限已授予")
        collector.boolean("overlay.hasObscuredTouch", 8, "存在遮挡触摸")
        return collector.build(cap = 35)
    }

    private fun buildCauseScore(values: FieldValueReader): SubScoreResult {
        val collector = SubScoreCollector("CauseScore", values)
        collector.boolean("causality.clickWithoutTouch", 22, "无触摸点击")
        collector.boolean("causality.inputWithoutTouch", 24, "无触摸输入")
        collector.longInRange("click.touchToClickGapMs", 14, "触摸到点击间隔过短", 0L..100L)
        collector.booleanFalseWithEvidence("causality.touchFocusInputClickChainComplete", 8, "因果链不完整")
        collector.doubleMin("causality.sameCoordClickRate", 14, "同坐标点击率高", 0.85)
        collector.contains("causality.uiPathStabilitySummary", 10, "UI 路径过稳", "unique=1", "unique=2")
        return collector.build(cap = 36)
    }

    private fun buildInputScore(values: FieldValueReader): SubScoreResult {
        val collector = SubScoreCollector("InputScore", values)
        when (values.stringValue("input.lastSourceType")) {
            "setText" -> collector.manualContribution("input.lastSourceType", "最近一次来源为 setText", 16, "setText")
            "paste" -> collector.manualContribution("input.lastSourceType", "最近一次来源为 paste", 6, "paste")
            "accessibility_write" -> collector.manualContribution("input.lastSourceType", "最近一次来源为 accessibility_write", 16, "accessibility_write")
        }
        if (values.textContains("input.sourceTypeSummary", "setText=", "accessibility_write=") &&
            !values.textContains("input.sourceTypeSummary", "typing=")
        ) {
            collector.manualContribution(
                "input.sourceTypeSummary",
                "输入来源以程序写入为主",
                14,
                values.stringValue("input.sourceTypeSummary").orEmpty(),
            )
        } else {
            collector.trackIgnored("input.sourceTypeSummary")
        }
        collector.intMin("input.setTextCount", 16, "setText 次数偏高", 2)
        collector.intMin("input.pasteCount", 6, "paste 次数偏高", 2)
        val keyCount = values.intValue("input.keyEventCount") ?: 0
        val commitCount = values.intValue("input.commitTextCount") ?: 0
        val writeCount = (values.intValue("input.setTextCount") ?: 0) + (values.intValue("input.pasteCount") ?: 0)
        if (keyCount == 0 && writeCount > 0) {
            collector.manualContribution(
                "input.keyEventCount",
                "存在程序写入但无按键样本",
                12,
                "keyEventCount=$keyCount, commitTextCount=$commitCount",
            )
        }
        if (commitCount == 0 && writeCount > 0) {
            collector.manualContribution(
                "input.commitTextCount",
                "存在程序写入但无逐字输入样本",
                10,
                "commitTextCount=$commitCount, writes=$writeCount",
            )
        }
        collector.boolean("input.fullReplaceWrite", 12, "整段替换写入")
        val variance = values.doubleValue("input.rhythmVariance")
        if (variance != null && variance < 25.0 && keyCount >= 6) {
            collector.manualContribution("input.rhythmVariance", "输入节奏过稳", 8, variance.toString())
        } else {
            collector.trackIgnored("input.rhythmVariance")
        }
        return collector.build(cap = 34)
    }

    private fun buildAutomationScore(values: FieldValueReader): SubScoreResult {
        val collector = SubScoreCollector("AutomationScore", values)
        collector.boolean("accessibility.enabled", 6, "辅助功能开启")
        collector.intMin("accessibility.enabledServiceCount", 8, "启用辅助功能服务较多", 2)
        collector.intMin("automation.accessibilityActionCount", 12, "无触摸动作计数", 1)
        collector.intMin("automation.accessibilityFocusJumpCount", 8, "焦点跳转计数", 1)
        collector.intMin("automation.accessibilityWriteCount", 16, "无触摸写入计数", 1)
        collector.boolean("accessibility.hasGestureCapableService", 8, "存在可发手势的无障碍服务")
        collector.boolean("accessibility.hasOverlayLikeService", 6, "存在类覆盖层服务")
        return collector.build(cap = 34)
    }

    private fun buildCostScore(values: FieldValueReader): SubScoreResult {
        val collector = SubScoreCollector("CostScore", values)
        collector.booleanFalseWithEvidence("deviceSecurity.hasLockScreen", 4, "未设置锁屏")
        collector.booleanFalseWithEvidence("deviceSecurity.isKeyguardSecure", 4, "锁屏不安全")
        collector.contains("deviceSecurity.biometricEnrolledSummary", 3, "生物识别未录入", "未录入", "无硬件")
        values.longValue("usage.foregroundSessionDurationMs")?.let { fgDuration ->
            if (fgDuration < 8_000L) {
                collector.manualContribution("usage.foregroundSessionDurationMs", "页面驻留时长偏短", 4, fgDuration.toString())
            }
        } ?: collector.trackIgnored("usage.foregroundSessionDurationMs")
        collector.contains("usage.nightActiveRate", 3, "夜间活跃", "夜间活跃")
        collector.boolean("usage.longOnlineFlag", 4, "长在线标记")
        return collector.build(cap = 15)
    }

    private fun buildReasons(values: FieldValueReader): List<ReasonMatch> {
        return config.reasonTemplates.mapNotNull { template ->
            val field = values.result(template.signalKey) ?: return@mapNotNull null
            if (field.status != FieldValueStatus.VALUE && field.status != FieldValueStatus.EMPTY) return@mapNotNull null
            val signal = field.value ?: field.detail ?: return@mapNotNull null
            if (signal == "false" || signal == "0" || signal.isBlank()) return@mapNotNull null
            ReasonMatch(template.label, template.signalKey, signal)
        }
    }

    private fun buildEscalationBoost(values: FieldValueReader): SubScoreResult {
        val collector = SubScoreCollector("EscalationBoost", values)
        val setTextDominant = isSetTextDominant(values)
        val inputWithoutTouch = values.stringValue("causality.inputWithoutTouch") == "true"
        val clickWithoutTouch = values.stringValue("causality.clickWithoutTouch") == "true"
        val accessibilityWriteHigh = (values.intValue("automation.accessibilityWriteCount") ?: 0) >= 2
        val accessibilityActionHigh = (values.intValue("automation.accessibilityActionCount") ?: 0) >= 2
        val sameCoordHigh = (values.doubleValue("causality.sameCoordClickRate") ?: 0.0) >= 0.85
        val uiPathStable = values.textContains("causality.uiPathStabilitySummary", "unique=1", "unique=2")
        val behaviorAbnormal = inputWithoutTouch || clickWithoutTouch
        val integrityAbnormal =
            values.isTrue("integrity.multiOpen.dualAppHit") ||
                values.stringValue("integrity.virtualization.mountRisk")?.contains("风险") == true ||
                values.stringValue("debug.isDebuggerConnected") == "true"

        if (inputWithoutTouch && setTextDominant) {
            collector.manualContribution(
                "boost.inputWithoutTouchSetTextDominant",
                "无触摸输入 + 程序写入主导",
                config.escalation.inputWithoutTouchSetTextDominant,
                "inputWithoutTouch=true, setTextDominant=true",
            )
        }
        if (clickWithoutTouch && accessibilityActionHigh) {
            collector.manualContribution(
                "boost.clickWithoutTouchAccessibilityAction",
                "无触摸点击 + 无触摸动作偏高",
                config.escalation.clickWithoutTouchWithAccessibilityActions,
                "clickWithoutTouch=true, accessibilityActionCount=${values.intValue("automation.accessibilityActionCount")}",
            )
        }
        if (values.stringValue("accessibility.enabled") == "true" && accessibilityWriteHigh && inputWithoutTouch) {
            collector.manualContribution(
                "boost.accessibilityWriteCombo",
                "辅助功能开启 + 无触摸写入 + 无触摸输入",
                config.escalation.accessibilityWriteCombo,
                "accessibility.enabled=true, accessibilityWriteCount=${values.intValue("automation.accessibilityWriteCount")}",
            )
        }
        if (sameCoordHigh && uiPathStable && clickWithoutTouch) {
            collector.manualContribution(
                "boost.fixedClickStablePath",
                "固定坐标点击 + 路径稳定 + 无触摸点击",
                config.escalation.fixedClickStablePathCombo,
                "sameCoord=${values.doubleValue("causality.sameCoordClickRate")}, uiPathStable=true",
            )
        }
        if (integrityAbnormal && behaviorAbnormal) {
            collector.manualContribution(
                "boost.integrityWithBehavior",
                "环境异常 + 无触摸行为组合",
                config.escalation.integrityWithBehaviorCombo,
                "integrityAbnormal=true, behaviorAbnormal=true",
            )
        }

        val hitCount = buildHighRiskHitCount(values, setTextDominant, uiPathStable)
        when {
            hitCount >= 4 -> collector.manualContribution(
                "boost.highRiskHitCount",
                "高危命中数>=4",
                config.escalation.highRiskHitCount4,
                "highRiskHitCount=$hitCount",
            )
            hitCount >= 3 -> collector.manualContribution(
                "boost.highRiskHitCount",
                "高危命中数>=3",
                config.escalation.highRiskHitCount3,
                "highRiskHitCount=$hitCount",
            )
        }

        return collector.build(cap = 20)
    }

    private fun buildHighRiskHitCount(values: FieldValueReader, setTextDominant: Boolean, uiPathStable: Boolean): Int {
        var count = 0
        if (values.stringValue("causality.inputWithoutTouch") == "true") count += 1
        if (values.stringValue("causality.clickWithoutTouch") == "true") count += 1
        if (setTextDominant) count += 1
        if ((values.intValue("automation.accessibilityWriteCount") ?: 0) >= 2) count += 1
        if ((values.doubleValue("causality.sameCoordClickRate") ?: 0.0) >= 0.85) count += 1
        if (uiPathStable) count += 1
        if (values.stringValue("integrity.virtualization.mountRisk")?.contains("风险") == true || values.isTrue("integrity.multiOpen.dualAppHit")) count += 1
        if (values.isTrue("integrity.hook.fridaPkgHit") || values.isTrue("integrity.hook.xposedPkgHit") || values.isTrue("integrity.root.suExists")) count += 1
        return count
    }

    private fun isSetTextDominant(values: FieldValueReader): Boolean {
        val summary = values.stringValue("input.sourceTypeSummary").orEmpty().lowercase()
        if (summary.isBlank()) return false
        val setText = extractCount(summary, "settext")
        val accessibilityWrite = extractCount(summary, "accessibility_write")
        val typing = extractCount(summary, "typing")
        return (setText + accessibilityWrite) > 0 && typing == 0
    }

    private fun extractCount(summary: String, key: String): Int {
        val regex = Regex("$key=(\\d+)")
        return regex.find(summary)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    }

    private fun sigmoidProbability(score: Int): Double {
        val centered = (score - config.probabilityCurve.center) / config.probabilityCurve.scale
        val probability = 1.0 / (1.0 + exp(-centered))
        return (probability * 1000).toInt() / 1000.0
    }
}

private data class ReasonMatch(
    val label: String,
    val signalKey: String,
    val signalValue: String,
)

private data class SubScoreResult(
    val name: String,
    val score: Int,
    val contributions: List<SignalContribution>,
    val ignoredSignals: List<IgnoredSignal>,
) {
    fun toBreakdown(weight: Double): SubScoreBreakdown {
        return SubScoreBreakdown(
            name = name,
            score = score,
            weightedContribution = ((score * weight) * 10).toInt() / 10.0,
        )
    }
}

private class SubScoreCollector(
    private val name: String,
    private val values: FieldValueReader,
) {
    private val contributions = mutableListOf<SignalContribution>()
    private val ignoredSignals = mutableListOf<IgnoredSignal>()

    fun boolean(key: String, points: Int, label: String) {
        val value = values.stringValue(key)
        when {
            value == "true" -> contributions += SignalContribution(key, label, name, points, value)
            value == null -> trackIgnored(key)
        }
    }

    fun booleanFalseWithEvidence(key: String, points: Int, label: String) {
        when {
            values.stringValue(key) == "false" && values.hasAnyEvidence(key) ->
                contributions += SignalContribution(key, label, name, points, "false")
            !values.hasAnyEvidence(key) -> trackIgnored(key)
        }
    }

    fun intMin(key: String, points: Int, label: String, threshold: Int) {
        val value = values.intValue(key)
        when {
            value == null -> trackIgnored(key)
            value >= threshold -> contributions += SignalContribution(key, label, name, points, value.toString())
        }
    }

    fun longInRange(key: String, points: Int, label: String, range: LongRange) {
        val value = values.longValue(key)
        when {
            value == null -> trackIgnored(key)
            value in range -> contributions += SignalContribution(key, label, name, points, value.toString())
        }
    }

    fun doubleMin(key: String, points: Int, label: String, threshold: Double) {
        val value = values.doubleValue(key)
        when {
            value == null -> trackIgnored(key)
            value >= threshold -> contributions += SignalContribution(key, label, name, points, value.toString())
        }
    }

    fun contains(key: String, points: Int, label: String, vararg needles: String) {
        val value = values.stringValue(key)
        when {
            value == null -> trackIgnored(key)
            needles.any { it.lowercase() in value.lowercase() } ->
                contributions += SignalContribution(key, label, name, points, value)
        }
    }

    fun manualContribution(key: String, label: String, points: Int, signalValue: String) {
        contributions += SignalContribution(key, label, name, points, signalValue)
    }

    fun trackIgnored(key: String) {
        values.result(key)?.let { field ->
            val reason = when (field.status) {
                FieldValueStatus.UNAVAILABLE -> field.detail ?: "未返回或未参与评分"
                FieldValueStatus.PERMISSION_REQUIRED -> field.detail ?: "权限受限"
                FieldValueStatus.ERROR -> field.detail ?: "读取错误"
                FieldValueStatus.MISSING -> "字段缺失"
                else -> "未参与评分"
            }
            ignoredSignals += IgnoredSignal(key, reason)
        } ?: run {
            ignoredSignals += IgnoredSignal(key, "本轮未采该字段")
        }
    }

    fun build(cap: Int): SubScoreResult {
        return SubScoreResult(
            name = name,
            score = contributions.sumOf { it.points }.coerceAtMost(cap),
            contributions = contributions.sortedByDescending { it.points },
            ignoredSignals = ignoredSignals.distinctBy { it.key },
        )
    }
}

private class FieldValueReader(
    fieldResults: List<FieldResult>,
) {
    private val map = fieldResults.associateBy { it.key }

    fun result(key: String): FieldResult? = map[key]

    fun hasAnyEvidence(key: String): Boolean = map[key]?.status == FieldValueStatus.VALUE || map[key]?.status == FieldValueStatus.EMPTY

    fun isTrue(key: String): Boolean = stringValue(key) == "true"

    fun stringValue(key: String): String? = map[key]
        ?.takeIf { it.status == FieldValueStatus.VALUE || it.status == FieldValueStatus.EMPTY }
        ?.value

    fun intValue(key: String): Int? = stringValue(key)?.toIntOrNull()

    fun longValue(key: String): Long? = stringValue(key)?.toLongOrNull()

    fun doubleValue(key: String): Double? = stringValue(key)?.toDoubleOrNull()

    fun textContains(key: String, vararg needles: String): Boolean {
        val value = stringValue(key)?.lowercase() ?: return false
        return needles.any { it.lowercase() in value }
    }
}

package com.example.sdkcollectorlab.data

data class EdgeRiskScoringConfig(
    val weights: ScoreWeights = ScoreWeights(),
    val thresholds: RiskThresholds = RiskThresholds(),
    val probabilityCurve: ProbabilityCurveConfig = ProbabilityCurveConfig(),
    val escalation: EscalationConfig = EscalationConfig(),
    val reasonTemplates: List<ReasonTemplate> = defaultReasonTemplates,
)

data class ScoreWeights(
    val integrity: Double = 0.24,
    val causality: Double = 0.28,
    val input: Double = 0.24,
    val automation: Double = 0.18,
    val cost: Double = 0.06,
)

data class RiskThresholds(
    val mediumMin: Int = 35,
    val highMin: Int = 60,
)

data class ProbabilityCurveConfig(
    val center: Double = 42.0,
    val scale: Double = 8.0,
)

data class EscalationConfig(
    val inputWithoutTouchSetTextDominant: Int = 10,
    val clickWithoutTouchWithAccessibilityActions: Int = 10,
    val accessibilityWriteCombo: Int = 12,
    val fixedClickStablePathCombo: Int = 12,
    val integrityWithBehaviorCombo: Int = 8,
    val highRiskHitCount3: Int = 6,
    val highRiskHitCount4: Int = 10,
)

data class ReasonTemplate(
    val signalKey: String,
    val label: String,
)

val defaultReasonTemplates = listOf(
    ReasonTemplate("causality.inputWithoutTouch", "存在无触摸输入"),
    ReasonTemplate("causality.clickWithoutTouch", "存在无触摸点击"),
    ReasonTemplate("accessibility.enabled", "辅助功能环境异常"),
    ReasonTemplate("input.sourceTypeSummary", "输入来源以程序写入为主"),
    ReasonTemplate("integrity.root.suExists", "设备环境完整性存在风险"),
    ReasonTemplate("integrity.hook.mapsSuspiciousSo", "发现可疑 Hook/注入线索"),
    ReasonTemplate("causality.sameCoordClickRate", "页面点击坐标重复率偏高"),
    ReasonTemplate("causality.uiPathStabilitySummary", "页面路径稳定性过高"),
    ReasonTemplate("overlay.hasObscuredTouch", "存在遮挡触摸或覆盖层风险"),
    ReasonTemplate("automation.accessibilityWriteCount", "存在无触摸写入行为"),
)

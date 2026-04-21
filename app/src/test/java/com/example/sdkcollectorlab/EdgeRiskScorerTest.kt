package com.example.sdkcollectorlab

import com.example.sdkcollectorlab.data.EdgeRiskScorer
import com.example.sdkcollectorlab.data.EdgeRiskScoringConfig
import com.example.sdkcollectorlab.data.FieldResult
import com.example.sdkcollectorlab.data.FieldValueStatus
import com.example.sdkcollectorlab.data.ProbabilityCurveConfig
import com.example.sdkcollectorlab.data.ReasonTemplate
import com.example.sdkcollectorlab.data.RiskThresholds
import com.example.sdkcollectorlab.data.ScoreWeights
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

class EdgeRiskScorerTest {
    @Test
    fun score_usesConfiguredWeightsAndThresholds() {
        val scorer = EdgeRiskScorer(
            EdgeRiskScoringConfig(
                weights = ScoreWeights(integrity = 1.0, causality = 0.0, input = 0.0, automation = 0.0, cost = 0.0),
                thresholds = RiskThresholds(mediumMin = 10, highMin = 20),
                probabilityCurve = ProbabilityCurveConfig(center = 10.0, scale = 5.0),
            ),
        )

        val result = scorer.score(
            listOf(
                field("debug.isDebuggerConnected", "true"),
            ),
        )

        assertEquals(12, result.score)
        assertEquals("medium", result.riskLevel)
        assertEquals("IntegrityScore", result.dominantSubScore)
    }

    @Test
    fun score_appliesEscalationBoostForHighRiskCombo() {
        val result = EdgeRiskScorer().score(
            listOf(
                field("causality.inputWithoutTouch", "true"),
                field("input.sourceTypeSummary", "setText=3, typing=0"),
                field("input.lastSourceType", "setText"),
                field("input.setTextCount", "3"),
                field("input.keyEventCount", "0"),
                field("input.commitTextCount", "0"),
            ),
        )

        assertTrue(result.score >= 20)
        assertTrue(result.topSignals.any { it.key == "boost.inputWithoutTouchSetTextDominant" })
    }

    @Test
    fun score_generatesReasonsAndMappings() {
        val scorer = EdgeRiskScorer(
            EdgeRiskScoringConfig(
                reasonTemplates = listOf(
                    ReasonTemplate("causality.inputWithoutTouch", "存在无触摸输入"),
                    ReasonTemplate("input.sourceTypeSummary", "输入来源以程序写入为主"),
                ),
            ),
        )

        val result = scorer.score(
            listOf(
                field("causality.inputWithoutTouch", "true"),
                field("input.sourceTypeSummary", "setText=3, typing=0"),
            ),
        )

        assertTrue(result.reasons.contains("存在无触摸输入"))
        assertTrue(result.reasons.contains("输入来源以程序写入为主"))
        assertEquals(listOf("causality.inputWithoutTouch"), result.reasonSignalMap["存在无触摸输入"])
        assertEquals("true", result.signalDetails["causality.inputWithoutTouch"])
    }

    @Test
    fun score_tracksIgnoredSignals() {
        val scorer = EdgeRiskScorer()

        val result = scorer.score(
            listOf(
                FieldResult(
                    key = "overlay.hasObscuredTouch",
                    displayName = "遮挡触摸",
                    categoryId = "overlay",
                    categoryTitle = "覆盖层 / 外挂窗口",
                    status = FieldValueStatus.UNAVAILABLE,
                    detail = "当前无事件样本",
                ),
            ),
        )

        assertTrue(result.ignoredSignals.any { it.key == "overlay.hasObscuredTouch" && it.reason.contains("当前无事件样本") })
    }

    @Test
    fun score_usesMoreAggressiveDefaults() {
        val config = EdgeRiskScoringConfig()

        assertEquals(0.24, config.weights.integrity, 0.0001)
        assertEquals(0.28, config.weights.causality, 0.0001)
        assertEquals(0.24, config.weights.input, 0.0001)
        assertEquals(0.18, config.weights.automation, 0.0001)
        assertEquals(0.06, config.weights.cost, 0.0001)
        assertEquals(35, config.thresholds.mediumMin)
        assertEquals(60, config.thresholds.highMin)
        assertEquals(42.0, config.probabilityCurve.center, 0.0001)
        assertEquals(8.0, config.probabilityCurve.scale, 0.0001)
    }

    private fun field(key: String, value: String): FieldResult {
        return FieldResult(
            key = key,
            displayName = key,
            categoryId = "test",
            categoryTitle = "test",
            status = FieldValueStatus.VALUE,
            value = value,
        )
    }
}

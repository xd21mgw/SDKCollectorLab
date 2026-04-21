package com.example.sdkcollectorlab.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.example.sdkcollectorlab.data.PageSessionSnapshot
import com.example.sdkcollectorlab.ui.UiFormatters
import kotlinx.coroutines.delay

private enum class ExperimentZone { INPUT, CLICK, SWIPE }

private data class SimulatorActionHint(
    val actionSummary: String,
    val fields: List<String>,
    val scores: List<String>,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InteractionExperimentScreen(
    snapshot: PageSessionSnapshot,
    onSessionStart: () -> Unit,
    onSubmit: () -> Unit,
    onReset: () -> Unit,
    onUiClick: (String) -> Unit,
    onControlClick: (String) -> Unit,
    onSyntheticTap: (String, Float, Float, Boolean) -> Unit,
    onSyntheticSwipe: (String, List<Pair<Float, Float>>, Long) -> Unit,
    onAddSceneTag: (String) -> Unit,
    onMarkActiveZone: (String) -> Unit,
    onUiFocusChange: (String, Boolean) -> Unit,
    onUiTextChange: (String, String, String) -> Unit,
    onMarkInputSource: (String) -> Unit,
) {
    val context = LocalContext.current
    var primaryInputText by remember { mutableStateOf("") }
    var secondaryInputText by remember { mutableStateOf("") }
    var targetClickCount by remember { mutableStateOf(0) }
    var started by remember { mutableStateOf(false) }
    var highlightedZone by remember { mutableStateOf<ExperimentZone?>(null) }
    var floatingPanelExpanded by rememberSaveable { mutableStateOf(false) }
    var pendingFocusTarget by remember { mutableStateOf<String?>(null) }
    val primaryFocusRequester = remember { FocusRequester() }
    val secondaryFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        if (!started) {
            onSessionStart()
            started = true
        }
    }

    LaunchedEffect(highlightedZone) {
        if (highlightedZone != null) {
            delay(650)
            highlightedZone = null
        }
    }

    LaunchedEffect(pendingFocusTarget) {
        val target = pendingFocusTarget ?: return@LaunchedEffect
        delay(48)
        runCatching {
            when (target) {
                "primary" -> primaryFocusRequester.requestFocus()
                "secondary" -> secondaryFocusRequester.requestFocus()
            }
        }
        pendingFocusTarget = null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                TitleCard(
                    title = "交互实验",
                    subtitle = "模拟工具栏只是触发器，不会计入本轮采集。touch 相关字段只记录输入区相关触摸、点击区目标触摸和滑动区轨迹，不采整页任意点击。",
                )
            }
            item {
                SectionCard("模拟工具栏") {
                    Text("控制动作不会进入页面会话采集窗口，只会在目标区制造可观测行为。模板已合并到工具栏里。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    CompactActionGroup("输入类", ExperimentZone.INPUT) {
                        SimulatorActionCard(
                            "输入写入模板",
                            "输入区",
                            "setText + paste + 焦点跳转",
                            zone = ExperimentZone.INPUT,
                            hint = SimulatorActionHint(
                                "组合触发程序写入、粘贴和焦点跳转，用于快速造输入类风险样本。",
                                listOf("input.lastSourceType", "input.setTextCount", "input.pasteCount", "focus.focusChangeBeforeInput", "causality.inputWithoutTouch"),
                                listOf("InputScore", "CauseScore", "AutomationScore"),
                            ),
                            onInfoClick = { onControlClick("tool.info.template_input_write") },
                        ) {
                            runControlAction("template.input_write", "template_input_write", onControlClick, onAddSceneTag) {
                                highlightZone(ExperimentZone.INPUT) { highlightedZone = it }
                                onMarkInputSource("setText")
                                onMarkActiveZone("输入区")
                                val writeText = "模板程序写入"
                                onUiTextChange("interaction.input.primary", primaryInputText, writeText)
                                primaryInputText = writeText
                                onMarkInputSource("paste")
                                val pasted = "${clipboardText(context) ?: "模板粘贴内容"}"
                                onUiTextChange("interaction.input.primary", primaryInputText, pasted)
                                primaryInputText = pasted
                                pendingFocusTarget = if (snapshot.interaction.currentFocusTag == "interaction.input.primary") "secondary" else "primary"
                            }
                        }
                        SimulatorActionCard(
                            "程序写入",
                            "输入区",
                            "自动写入文本",
                            zone = ExperimentZone.INPUT,
                            hint = SimulatorActionHint(
                                "自动把一段文本写入主输入框。",
                                listOf("input.lastSourceType", "input.setTextCount", "input.fullReplaceWrite", "causality.inputWithoutTouch"),
                                listOf("InputScore", "CauseScore"),
                            ),
                            onInfoClick = { onControlClick("tool.info.set_text") },
                        ) {
                            runControlAction("tool.set_text", "set_text", onControlClick, onAddSceneTag) {
                                highlightZone(ExperimentZone.INPUT) { highlightedZone = it }
                                onMarkInputSource("setText")
                                onMarkActiveZone("输入区")
                                val next = "程序写入-${System.currentTimeMillis().toString().takeLast(4)}"
                                onUiTextChange("interaction.input.primary", primaryInputText, next)
                                primaryInputText = next
                            }
                        }
                        SimulatorActionCard(
                            "整段替换写入",
                            "输入区",
                            "整段覆盖内容",
                            zone = ExperimentZone.INPUT,
                            hint = SimulatorActionHint(
                                "用新文本整段覆盖当前输入内容。",
                                listOf("input.setTextCount", "input.fullReplaceWrite", "input.textLengthDelta", "causality.inputWithoutTouch"),
                                listOf("InputScore", "CauseScore"),
                            ),
                            onInfoClick = { onControlClick("tool.info.replace_write") },
                        ) {
                            runControlAction("tool.replace_write", "replace_write", onControlClick, onAddSceneTag) {
                                highlightZone(ExperimentZone.INPUT) { highlightedZone = it }
                                onMarkInputSource("setText")
                                onMarkActiveZone("输入区")
                                val next = "整段替换写入内容-${System.currentTimeMillis().toString().takeLast(3)}"
                                onUiTextChange("interaction.input.primary", primaryInputText, next)
                                primaryInputText = next
                            }
                        }
                        SimulatorActionCard(
                            "分段批量写入",
                            "输入区",
                            "连续分段写入",
                            zone = ExperimentZone.INPUT,
                            hint = SimulatorActionHint(
                                "把一段文本拆成多次连续写入。",
                                listOf("input.batchInsertCount", "input.setTextCount", "input.textLengthDelta", "input.sourceTypeSummary"),
                                listOf("InputScore"),
                            ),
                            onInfoClick = { onControlClick("tool.info.batch_write") },
                        ) {
                            runControlAction("tool.batch_write", "batch_write", onControlClick, onAddSceneTag) {
                                highlightZone(ExperimentZone.INPUT) { highlightedZone = it }
                                onMarkInputSource("setText")
                                onMarkActiveZone("输入区")
                                listOf("A", "AB", "ABC", "ABCD").forEach { next ->
                                    onUiTextChange("interaction.input.primary", primaryInputText, next)
                                    primaryInputText = next
                                }
                            }
                        }
                        SimulatorActionCard(
                            "模拟粘贴",
                            "输入区",
                            "一键粘贴内容",
                            zone = ExperimentZone.INPUT,
                            hint = SimulatorActionHint(
                                "把剪贴板或模拟内容一次性写入输入框。",
                                listOf("input.lastSourceType", "input.pasteCount", "input.clipboardRelatedWrite", "causality.inputWithoutTouch"),
                                listOf("InputScore", "CauseScore"),
                            ),
                            onInfoClick = { onControlClick("tool.info.paste") },
                        ) {
                            runControlAction("tool.paste", "paste", onControlClick, onAddSceneTag) {
                                highlightZone(ExperimentZone.INPUT) { highlightedZone = it }
                                onMarkInputSource("paste")
                                onMarkActiveZone("输入区")
                                val next = clipboardText(context) ?: "模拟粘贴文本"
                                onUiTextChange("interaction.input.primary", primaryInputText, next)
                                primaryInputText = next
                            }
                        }
                        SimulatorActionCard(
                            "长文本粘贴",
                            "输入区",
                            "粘贴长文本内容",
                            zone = ExperimentZone.INPUT,
                            hint = SimulatorActionHint(
                                "把较长文本一次性粘贴到输入框。",
                                listOf("input.pasteCount", "input.textLengthDelta", "input.clipboardRelatedWrite", "input.sourceTypeSummary"),
                                listOf("InputScore"),
                            ),
                            onInfoClick = { onControlClick("tool.info.long_paste") },
                        ) {
                            runControlAction("tool.long_paste", "long_paste", onControlClick, onAddSceneTag) {
                                highlightZone(ExperimentZone.INPUT) { highlightedZone = it }
                                onMarkInputSource("paste")
                                onMarkActiveZone("输入区")
                                val next = List(8) { "长文本片段$it" }.joinToString(" ")
                                onUiTextChange("interaction.input.primary", primaryInputText, next)
                                primaryInputText = next
                            }
                        }
                        SimulatorActionCard(
                            "无触摸写入",
                            "输入区",
                            "程序直接写入",
                            zone = ExperimentZone.INPUT,
                            hint = SimulatorActionHint(
                                "在没有触摸前置的情况下直接写入文本。",
                                listOf("causality.inputWithoutTouch", "automation.accessibilityWriteCount", "input.lastSourceType", "input.setTextCount"),
                                listOf("CauseScore", "AutomationScore", "InputScore"),
                            ),
                            onInfoClick = { onControlClick("tool.info.no_touch_input") },
                        ) {
                            runControlAction("tool.no_touch_input", "no_touch_input", onControlClick, onAddSceneTag) {
                                highlightZone(ExperimentZone.INPUT) { highlightedZone = it }
                                onMarkInputSource("accessibility_write")
                                onMarkActiveZone("输入区")
                                val next = "无触摸写入-${System.currentTimeMillis().toString().takeLast(3)}"
                                onUiTextChange("interaction.input.primary", primaryInputText, next)
                                primaryInputText = next
                            }
                        }
                        SimulatorActionCard(
                            "焦点跳转",
                            "输入区",
                            "两个输入框间切换",
                            zone = ExperimentZone.INPUT,
                            hint = SimulatorActionHint(
                                "在两个输入框之间主动切换焦点。",
                                listOf("focus.focusChangeBeforeInput", "input.inputAfterFocusGapMs", "automation.accessibilityFocusJumpCount"),
                                listOf("CauseScore", "AutomationScore"),
                            ),
                            onInfoClick = { onControlClick("tool.info.focus_jump") },
                        ) {
                            runControlAction("tool.focus_jump", "focus_jump", onControlClick, onAddSceneTag) {
                                highlightZone(ExperimentZone.INPUT) { highlightedZone = it }
                                onMarkActiveZone("输入区")
                                pendingFocusTarget = if (snapshot.interaction.currentFocusTag == "interaction.input.primary") {
                                    "secondary"
                                } else {
                                    "primary"
                                }
                            }
                        }
                    }
                    CompactActionGroup("点击类", ExperimentZone.CLICK) {
                        SimulatorActionCard(
                            "固定点击模板",
                            "点击区",
                            "同点点击 + 无触摸点击",
                            zone = ExperimentZone.CLICK,
                            hint = SimulatorActionHint(
                                "组合触发连续同点点击和无触摸点击，用于快速验证点击链路和群控信号。",
                                listOf("causality.clickWithoutTouch", "causality.sameCoordClickRate", "click.touchToClickGapMs", "click.hasTouchBeforeClick"),
                                listOf("CauseScore", "AutomationScore"),
                            ),
                            onInfoClick = { onControlClick("tool.info.template_fixed_click") },
                        ) {
                            runControlAction("template.fixed_click", "template_fixed_click", onControlClick, onAddSceneTag) {
                                highlightZone(ExperimentZone.CLICK) { highlightedZone = it }
                                onMarkActiveZone("点击区")
                                repeat(3) {
                                    onSyntheticTap("click.target.fixed", 180f, 96f, true)
                                    targetClickCount += 1
                                }
                                onSyntheticTap("click.target.notouch", 180f, 96f, false)
                                targetClickCount += 1
                            }
                        }
                        SimulatorActionCard(
                            "连续同点点击",
                            "点击区",
                            "多次同点连点",
                            zone = ExperimentZone.CLICK,
                            hint = SimulatorActionHint(
                                "在点击区固定坐标重复触发点击。",
                                listOf("causality.sameCoordClickRate", "click.hasTouchBeforeClick", "click.clickTs", "causality.repeatedUiPathHash"),
                                listOf("CauseScore"),
                            ),
                            onInfoClick = { onControlClick("tool.info.fixed_coord_click") },
                        ) {
                            runControlAction("tool.fixed_coord_click", "fixed_coord_click", onControlClick, onAddSceneTag) {
                                highlightZone(ExperimentZone.CLICK) { highlightedZone = it }
                                onMarkActiveZone("点击区")
                                repeat(4) {
                                    onSyntheticTap("click.target.fixed", 180f, 96f, true)
                                    targetClickCount += 1
                                }
                            }
                        }
                        SimulatorActionCard(
                            "无触摸点击",
                            "点击区",
                            "程序触发点击",
                            zone = ExperimentZone.CLICK,
                            hint = SimulatorActionHint(
                                "在没有真实触摸前置的情况下触发目标点击。",
                                listOf("causality.clickWithoutTouch", "click.hasTouchBeforeClick", "click.touchToClickGapMs", "causality.sameCoordClickRate"),
                                listOf("CauseScore", "AutomationScore"),
                            ),
                            onInfoClick = { onControlClick("tool.info.no_touch_click") },
                        ) {
                            runControlAction("tool.no_touch_click", "no_touch_click", onControlClick, onAddSceneTag) {
                                highlightZone(ExperimentZone.CLICK) { highlightedZone = it }
                                onMarkActiveZone("点击区")
                                onSyntheticTap("click.target.notouch", 180f, 96f, false)
                                targetClickCount += 1
                            }
                        }
                    }
                    CompactActionGroup("滑动类", ExperimentZone.SWIPE) {
                        SimulatorActionCard(
                            "模拟短滑动",
                            "滑动区",
                            "在滑动区生成短轨迹",
                            zone = ExperimentZone.SWIPE,
                            hint = SimulatorActionHint(
                                "在滑动区生成一段较短的轨迹。",
                                listOf("touch.pathPointCount", "touch.pathLength", "touch.velocitySummary", "touch.downUpDurationMs"),
                                listOf("字段触发为主"),
                            ),
                            onInfoClick = { onControlClick("tool.info.short_swipe") },
                        ) {
                            runControlAction("tool.short_swipe", "short_swipe", onControlClick, onAddSceneTag) {
                                highlightZone(ExperimentZone.SWIPE) { highlightedZone = it }
                                onMarkActiveZone("滑动区")
                                onSyntheticSwipe("swipe.short", listOf(20f to 30f, 60f to 50f, 110f to 70f), 240L)
                            }
                        }
                        SimulatorActionCard(
                            "模拟长滑动",
                            "滑动区",
                            "在滑动区生成长轨迹",
                            zone = ExperimentZone.SWIPE,
                            hint = SimulatorActionHint(
                                "在滑动区生成一段更长、更明显的轨迹。",
                                listOf("touch.pathPointCount", "touch.pathLength", "touch.velocitySummary", "touch.lastUpTs"),
                                listOf("字段触发为主"),
                            ),
                            onInfoClick = { onControlClick("tool.info.long_swipe") },
                        ) {
                            runControlAction("tool.long_swipe", "long_swipe", onControlClick, onAddSceneTag) {
                                highlightZone(ExperimentZone.SWIPE) { highlightedZone = it }
                                onMarkActiveZone("滑动区")
                                onSyntheticSwipe("swipe.long", listOf(20f to 30f, 80f to 50f, 160f to 90f, 240f to 120f, 320f to 140f), 850L)
                            }
                        }
                        SimulatorActionCard(
                            "模拟匀速滑动",
                            "滑动区",
                            "生成平滑匀速轨迹",
                            zone = ExperimentZone.SWIPE,
                            hint = SimulatorActionHint(
                                "在滑动区生成较平滑的匀速轨迹。",
                                listOf("touch.pathLength", "touch.velocitySummary", "touch.pathPointCount"),
                                listOf("字段触发为主"),
                            ),
                            onInfoClick = { onControlClick("tool.info.constant_swipe") },
                        ) {
                            runControlAction("tool.constant_swipe", "constant_swipe", onControlClick, onAddSceneTag) {
                                highlightZone(ExperimentZone.SWIPE) { highlightedZone = it }
                                onMarkActiveZone("滑动区")
                                onSyntheticSwipe("swipe.constant", listOf(10f to 20f, 70f to 20f, 130f to 20f, 190f to 20f, 250f to 20f), 600L)
                            }
                        }
                    }
                }
            }
            item {
                ExperimentZoneCard(
                    title = "输入区",
                    subtitle = "这里只统计输入区里的输入、焦点变化和相关触摸，用于观察 typing / paste / setText / 无触摸写入。",
                    zone = ExperimentZone.INPUT,
                    highlightedZone = highlightedZone,
                ) {
                    OutlinedTextField(
                        value = primaryInputText,
                        onValueChange = {
                            onMarkActiveZone("输入区")
                            onUiTextChange("interaction.input.primary", primaryInputText, it)
                            primaryInputText = it
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(primaryFocusRequester)
                            .onFocusChanged { onUiFocusChange("interaction.input.primary", it.isFocused) },
                        label = { Text("主输入框") },
                        supportingText = { Text("文本长度：${primaryInputText.length}") },
                    )
                    OutlinedTextField(
                        value = secondaryInputText,
                        onValueChange = {
                            onMarkActiveZone("输入区")
                            onUiTextChange("interaction.input.secondary", secondaryInputText, it)
                            secondaryInputText = it
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(secondaryFocusRequester)
                            .onFocusChanged { onUiFocusChange("interaction.input.secondary", it.isFocused) },
                        label = { Text("辅助输入框（用于焦点跳转验证）") },
                        supportingText = { Text("焦点状态：${if (snapshot.activeInputCount > 0) "当前有焦点输入框" else "当前无焦点输入框"}") },
                    )
                }
            }
            item {
                ExperimentZoneCard(
                    title = "点击区",
                    subtitle = "这里只统计点击区里的标准点击按钮和固定坐标点击区，不采整个页面的任意点击。",
                    zone = ExperimentZone.CLICK,
                    highlightedZone = highlightedZone,
                ) {
                    Button(
                        onClick = {
                            onMarkActiveZone("点击区")
                            onUiClick("interaction.click.target")
                            targetClickCount += 1
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ZoneColors.click.primary),
                    ) {
                        Text("标准点击按钮")
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(82.dp)
                            .border(1.dp, ZoneColors.click.primary, MaterialTheme.shapes.medium)
                            .background(ZoneColors.click.primary.copy(alpha = 0.08f), MaterialTheme.shapes.medium)
                            .clickable {
                                onMarkActiveZone("点击区")
                                onUiClick("interaction.click.hotzone")
                                targetClickCount += 1
                            }
                            .padding(16.dp),
                    ) {
                        Text(
                            "固定坐标点击区（点这里）\n用于连续同点点击和 click.hasTouchBeforeClick 验证",
                            color = ZoneColors.click.primary,
                        )
                    }
                    Text("当前目标区点击次数：$targetClickCount", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                ExperimentZoneCard(
                    title = "滑动区",
                    subtitle = "这里只统计滑动区里的轨迹样本，用于 down / move / up、路径长度和速度摘要，不代表整页 touch。",
                    zone = ExperimentZone.SWIPE,
                    highlightedZone = highlightedZone,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .border(1.dp, ZoneColors.swipe.primary, MaterialTheme.shapes.medium)
                            .background(ZoneColors.swipe.primary.copy(alpha = 0.08f), MaterialTheme.shapes.medium)
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = {
                                        onMarkActiveZone("滑动区")
                                    },
                                    onDrag = { _, _ -> },
                                    onDragEnd = { },
                                    onDragCancel = { },
                                )
                            },
                    ) {
                        Text(
                            "在这里按住并滑动，生成真实轨迹样本",
                            modifier = Modifier.padding(16.dp),
                            color = ZoneColors.swipe.primary,
                        )
                    }
                    Text("最近一次轨迹摘要：${swipeSummary(snapshot)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                SectionCard("提交测试") {
                    Text("提交测试和重置本轮只负责控制会话结束与清空窗口，不会进入采集统计。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(onClick = onSubmit, modifier = Modifier.weight(1f)) {
                            Text("提交测试")
                        }
                        OutlinedButton(onClick = {
                            primaryInputText = ""
                            secondaryInputText = ""
                            targetClickCount = 0
                            onReset()
                        }, modifier = Modifier.weight(1f)) {
                            Text("重置本轮")
                        }
                    }
                }
            }
        }

        FloatingSessionPanel(
            snapshot = snapshot,
            expanded = floatingPanelExpanded,
            onToggle = {
                onControlClick(if (floatingPanelExpanded) "interaction.overlay.collapse" else "interaction.overlay.expand")
                floatingPanelExpanded = !floatingPanelExpanded
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.dp, end = 12.dp),
        )
    }
}

private object ZoneColors {
    val input = ZonePalette(Color(0xFF3B82F6))
    val click = ZonePalette(Color(0xFFF97316))
    val swipe = ZonePalette(Color(0xFF16A34A))
}

private data class ZonePalette(val primary: Color)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompactActionGroup(
    title: String,
    zone: ExperimentZone,
    content: @Composable () -> Unit,
) {
    val color = zoneColor(zone)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = color, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            maxItemsInEachRow = 3,
        ) {
            content()
        }
    }
}

@Composable
private fun FloatingSessionPanel(
    snapshot: PageSessionSnapshot,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = snapshot.interaction
    val collapsedCountSummary = buildString {
        append("t=${interaction.touchCount}")
        append(" c=${interaction.clickCount}")
        append(" i=${interaction.inputEventCount}")
    }
    Card(
        modifier = modifier.widthIn(min = if (expanded) 132.dp else 116.dp, max = if (expanded) 220.dp else 156.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (expanded) {
                MaterialTheme.colorScheme.surface.copy(alpha = 0.74f)
            } else {
                MaterialTheme.colorScheme.surface.copy(alpha = 0.52f)
            },
        ),
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = if (expanded) 10.dp else 8.dp,
                vertical = if (expanded) 8.dp else 6.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(if (expanded) 6.dp else 3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "本轮记录",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = if (expanded) MaterialTheme.typography.bodyMedium.fontSize else 11.sp,
                )
                TextButton(onClick = onToggle) {
                    Text(
                        if (expanded) "折叠" else "展开",
                        fontSize = if (expanded) MaterialTheme.typography.bodyMedium.fontSize else 11.sp,
                    )
                }
            }
            if (expanded) {
                Text("活跃区：${snapshot.activeZone ?: "暂无"}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "sceneTag：${snapshot.sceneTags.joinToString().ifBlank { "暂无" }}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "touch=${interaction.touchCount} / click=${interaction.clickCount} / input=${interaction.inputEventCount}",
                    fontFamily = FontFamily.Monospace,
                )
                Text(
                    "paste=${interaction.pasteCount} / setText=${interaction.setTextCount}",
                    fontFamily = FontFamily.Monospace,
                )
                Text("最近一次输入来源：${interaction.lastSourceType ?: "暂无"}", fontFamily = FontFamily.Monospace)
                Text("本轮来源分布：${interaction.sourceTypeSummary ?: "暂无"}", fontFamily = FontFamily.Monospace)
                Text("滑动摘要：${swipeSummary(snapshot)}", fontFamily = FontFamily.Monospace)
                Text("最近活跃时间：${snapshot.activeZoneUpdatedTs?.let(UiFormatters::formatMillis) ?: "暂无"}", fontFamily = FontFamily.Monospace)
                Text("当前有焦点输入框数：${snapshot.activeInputCount}", fontFamily = FontFamily.Monospace)
            } else {
                Text(
                    "活跃区：${snapshot.activeZone ?: "暂无"}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "scene：${snapshot.sceneTags.joinToString().ifBlank { "暂无" }}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SimulatorActionCard(
    title: String,
    zoneLabel: String,
    description: String,
    zone: ExperimentZone,
    hint: SimulatorActionHint,
    onInfoClick: () -> Unit,
    onClick: () -> Unit,
) {
    val color = zoneColor(zone)
    var expanded by remember(title) { mutableStateOf(false) }
    Card(
        modifier = Modifier.width(100.dp),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.10f)),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(color, shape = MaterialTheme.shapes.small),
                )
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        title,
                        fontWeight = FontWeight.SemiBold,
                        color = color,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                    )
                    Text(zoneLabel, color = color, fontSize = 8.sp, maxLines = 1)
                }
            }
            Text(
                description,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 8.sp,
                lineHeight = 10.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(
                onClick = {
                    onInfoClick()
                    expanded = !expanded
                },
                contentPadding = PaddingValues(0.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Info, contentDescription = "影响字段提示", tint = color, modifier = Modifier.size(14.dp))
                    Text("影响", color = color, maxLines = 1, fontSize = 8.sp)
                }
            }
            if (expanded) {
                Text(hint.actionSummary, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 8.sp, lineHeight = 10.sp)
                Text("字段：${hint.fields.joinToString()}", fontFamily = FontFamily.Monospace, fontSize = 7.sp, lineHeight = 9.sp)
                Text("子分：${hint.scores.joinToString()}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 7.sp, lineHeight = 9.sp)
            }
        }
    }
}

@Composable
private fun ExperimentZoneCard(
    title: String,
    subtitle: String,
    zone: ExperimentZone,
    highlightedZone: ExperimentZone?,
    content: @Composable () -> Unit,
) {
    val color = zoneColor(zone)
    val active = highlightedZone == zone
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (active) color.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
        ),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier
                .border(2.dp, color.copy(alpha = if (active) 0.9f else 0.5f), MaterialTheme.shapes.medium)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = color)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}

@Composable
private fun TitleCard(title: String, subtitle: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

private fun runControlAction(
    controlTag: String,
    sceneTag: String,
    onControlClick: (String) -> Unit,
    onAddSceneTag: (String) -> Unit,
    block: () -> Unit,
) {
    onControlClick(controlTag)
    onAddSceneTag(sceneTag)
    block()
}

private fun highlightZone(zone: ExperimentZone, update: (ExperimentZone) -> Unit) {
    update(zone)
}

private fun swipeSummary(snapshot: PageSessionSnapshot): String {
    val interaction = snapshot.interaction
    return if (interaction.pathPointCount > 0) {
        "点数=${interaction.pathPointCount} / 长度=${"%.1f".format(interaction.pathLength)} / ${interaction.velocitySummary ?: "无速度摘要"}"
    } else {
        "还没有轨迹样本"
    }
}

private fun clipboardText(context: Context): String? {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    return manager.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.takeIf { it.isNotBlank() }
}

private fun zoneColor(zone: ExperimentZone): Color {
    return when (zone) {
        ExperimentZone.INPUT -> ZoneColors.input.primary
        ExperimentZone.CLICK -> ZoneColors.click.primary
        ExperimentZone.SWIPE -> ZoneColors.swipe.primary
    }
}

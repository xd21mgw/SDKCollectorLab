package com.example.sdkcollectorlab.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sdkcollectorlab.data.ExperimentPreset
import com.example.sdkcollectorlab.data.FieldCatalog
import com.example.sdkcollectorlab.data.FieldDescriptor
import com.example.sdkcollectorlab.ui.UiFormatters
import com.example.sdkcollectorlab.viewmodel.MainUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    state: MainUiState,
    onExperimentNameChange: (String) -> Unit,
    onFieldSearchChange: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onToggleFieldSelection: (String) -> Unit,
    onSelectCategoryFields: (List<String>) -> Unit,
    onClearSelectedFields: () -> Unit,
    onToggleWatchField: (String) -> Unit,
    onDelayChange: (String) -> Unit,
    onRepeatChange: (String) -> Unit,
    onIntervalChange: (String) -> Unit,
    onInputTextChange: (String) -> Unit,
    onInputModeChange: (String) -> Unit,
    onSourceChange: (String) -> Unit,
    onSceneChange: (String) -> Unit,
    onClickXChange: (String) -> Unit,
    onClickYChange: (String) -> Unit,
    onGyroscopeToggle: (Boolean) -> Unit,
    onAddExtraParam: () -> Unit,
    onUpdateExtraKey: (Int, String) -> Unit,
    onUpdateExtraValue: (Int, String) -> Unit,
    onRemoveExtra: (Int) -> Unit,
    onSavePreset: () -> Unit,
    onLoadPreset: (ExperimentPreset) -> Unit,
    onUiClick: (String) -> Unit,
    onUiFocusChange: (String, Boolean) -> Unit,
    onUiTextChange: (String, String, String) -> Unit,
) {
    val spec = state.experimentSpec
    val selectedCategory = state.selectedCategoryId
    val searchQuery = state.fieldSearchQuery
    val filteredFields = remember(searchQuery, selectedCategory, state.permissions, state.isAppInForeground) {
        FieldCatalog.search(
            query = searchQuery,
            categoryId = if (searchQuery.isBlank()) selectedCategory else null,
        )
    }
    val selectedFields = spec.selectedFieldKeys.mapNotNull(FieldCatalog::descriptor)
    val showAdvanced = rememberSaveable { mutableStateOf(false) }
    val showTemplates = rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            ToolCard {
                Text("测试配置", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    "这里只保留字段搜索、字段选择、实验模板和附加条件配置。真正的测试提交、日志生成和原始上报查看都在“交互实验”和“测试结果”页完成。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = spec.experimentName,
                    onValueChange = {
                        onUiTextChange("experimentName", spec.experimentName, it)
                        onExperimentNameChange(it)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { onUiFocusChange("experimentName", it.isFocused) },
                    label = { Text("实验名称（可选）") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        onUiTextChange("fieldSearch", searchQuery, it)
                        onFieldSearchChange(it)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { onUiFocusChange("fieldSearch", it.isFocused) },
                    label = { Text("字段搜索") },
                    supportingText = { Text("可搜中文、原始 key、归一化 key 或关键词，如：锁屏 / 指纹 / adb / buildFingerprint") },
                    singleLine = true,
                )
            }
        }
        item {
            SectionTitle("能力分类", "先按分类浏览，也可以直接搜索字段")
        }
        item {
            ToolCard {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FieldCatalog.categories.forEach { category ->
                        FilterChip(
                            selected = selectedCategory == category.id,
                            onClick = {
                                onUiClick("category:${category.id}")
                                onSelectCategory(category.id)
                            },
                            label = { Text(category.title) },
                        )
                    }
                }
                if (searchQuery.isBlank()) {
                    val keys = FieldCatalog.fieldsForCategory(selectedCategory).map { it.key }
                    OutlinedButton(
                        onClick = {
                            onUiClick("selectCategoryFields:$selectedCategory")
                            onSelectCategoryFields(keys)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("勾选当前分类全部字段")
                    }
                }
            }
        }
        item {
            SectionTitle("已选字段", "长按或点按钮可移除，也可以直接设为重点字段")
        }
        item {
            ToolCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("已选 ${selectedFields.size} 个字段", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(
                        onClick = {
                            onUiClick("clearSelectedFields")
                            onClearSelectedFields()
                        },
                        enabled = selectedFields.isNotEmpty(),
                    ) { Text("一键清空") }
                }
                if (selectedFields.isEmpty()) {
                    HintBox("先从下方可选字段中勾选需要观察的字段。")
                } else {
                    selectedFields.forEach { descriptor ->
                        SelectedFieldRow(
                            descriptor = descriptor,
                            watched = descriptor.key in spec.watchFields,
                            onToggleWatchField = {
                                onUiClick("watch:${descriptor.key}")
                                onToggleWatchField(descriptor.key)
                            },
                            onRemove = {
                                onUiClick("remove:${descriptor.key}")
                                onToggleFieldSelection(descriptor.key)
                            },
                        )
                    }
                }
            }
        }
        item {
            SectionTitle("可选字段", "默认按分类浏览；输入搜索词时会跨分类搜索")
        }
        items(filteredFields, key = { it.key }) { descriptor ->
            FieldRow(
                descriptor = descriptor,
                selected = descriptor.key in spec.selectedFieldKeys,
                watched = descriptor.key in spec.watchFields,
                availability = availabilityLabel(descriptor, state),
                onToggleSelected = {
                    onUiClick("field:${descriptor.key}")
                    onToggleFieldSelection(descriptor.key)
                },
                onToggleWatch = {
                    onUiClick("watch:${descriptor.key}")
                    onToggleWatchField(descriptor.key)
                },
            )
        }
        item {
            ToolCard {
                ExpandableHeader(
                    title = "附加条件（高级）",
                    subtitle = "延迟、重复、输入上下文和动态附加条件都收在这里",
                    expanded = showAdvanced.value,
                    onToggle = { showAdvanced.value = !showAdvanced.value },
                )
                if (showAdvanced.value) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                    value = spec.trigger.delaySeconds.toString(),
                    onValueChange = {
                        onUiTextChange("delaySeconds", spec.trigger.delaySeconds.toString(), it)
                        onDelayChange(it)
                    },
                    modifier = Modifier.fillMaxWidth(),
                        label = { Text("延迟执行（秒）") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                    value = spec.trigger.repeatCount.toString(),
                    onValueChange = {
                        onUiTextChange("repeatCount", spec.trigger.repeatCount.toString(), it)
                        onRepeatChange(it)
                    },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("重复次数") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                    value = spec.trigger.intervalSeconds.toString(),
                    onValueChange = {
                        onUiTextChange("intervalSeconds", spec.trigger.intervalSeconds.toString(), it)
                        onIntervalChange(it)
                    },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("重复间隔（秒）") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                    value = spec.context.inputText,
                    onValueChange = {
                        onUiTextChange("inputText", spec.context.inputText, it)
                        onInputTextChange(it)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { onUiFocusChange("inputText", it.isFocused) },
                    label = { Text("输入文本") },
                )
                OutlinedTextField(
                    value = spec.context.inputMode,
                    onValueChange = {
                        onUiTextChange("inputMode", spec.context.inputMode, it)
                        onInputModeChange(it)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { onUiFocusChange("inputMode", it.isFocused) },
                    label = { Text("输入方式") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                    value = spec.context.source,
                    onValueChange = {
                        onUiTextChange("source", spec.context.source, it)
                        onSourceChange(it)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { onUiFocusChange("source", it.isFocused) },
                    label = { Text("来源") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                    value = spec.context.scene,
                    onValueChange = {
                        onUiTextChange("scene", spec.context.scene, it)
                        onSceneChange(it)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { onUiFocusChange("scene", it.isFocused) },
                    label = { Text("场景") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                    value = spec.context.clickX,
                    onValueChange = {
                        onUiTextChange("clickX", spec.context.clickX, it)
                        onClickXChange(it)
                    },
                    modifier = Modifier.fillMaxWidth(),
                        label = { Text("点击位置 X") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                    value = spec.context.clickY,
                    onValueChange = {
                        onUiTextChange("clickY", spec.context.clickY, it)
                        onClickYChange(it)
                    },
                    modifier = Modifier.fillMaxWidth(),
                        label = { Text("点击位置 Y") },
                        singleLine = true,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("陀螺仪状态", style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = spec.context.gyroscopeEnabled,
                            onCheckedChange = onGyroscopeToggle,
                        )
                    }
                    Text("附加条件", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = {
                        onUiClick("addExtra")
                        onAddExtraParam()
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text("新增附加条件")
                    }
                    if (spec.extras.isEmpty()) {
                        HintBox("当前没有附加条件。只有在确实需要额外上下文时再添加。")
                    }
                    spec.extras.forEachIndexed { index, param ->
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(12.dp),
                        ) {
                            OutlinedTextField(
                                value = param.key,
                                onValueChange = {
                                    onUiTextChange("extraKey:$index", param.key, it)
                                    onUpdateExtraKey(index, it)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("条件名") },
                                singleLine = true,
                            )
                            OutlinedTextField(
                                value = param.value,
                                onValueChange = {
                                    onUiTextChange("extraValue:$index", param.value, it)
                                    onUpdateExtraValue(index, it)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("条件值") },
                                singleLine = true,
                            )
                            OutlinedButton(onClick = {
                                onUiClick("removeExtra:$index")
                                onRemoveExtra(index)
                            }) { Text("删除") }
                        }
                    }
                }
            }
        }
        item {
            ToolCard {
                ExpandableHeader(
                    title = "实验模板",
                    subtitle = "保存当前字段选择与执行参数，方便以后直接复用",
                    expanded = showTemplates.value,
                    onToggle = { showTemplates.value = !showTemplates.value },
                )
                if (showTemplates.value) {
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = {
                        onUiClick("savePreset")
                        onSavePreset()
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text("保存为实验模板")
                    }
                    if (state.presets.isEmpty()) {
                        HintBox("暂无模板。你可以先选好字段，再保存。")
                    } else {
                        state.presets.forEach { preset ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.fillMaxWidth(0.72f)) {
                                    Text(preset.name, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${preset.spec.selectedFieldKeys.size} 个字段 • ${UiFormatters.formatMillis(preset.savedAtMillis)}",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                OutlinedButton(onClick = {
                                    onUiClick("loadPreset:${preset.id}")
                                    onLoadPreset(preset)
                                }) { Text("加载") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectedFieldRow(
    descriptor: FieldDescriptor,
    watched: Boolean,
    onToggleWatchField: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.fillMaxWidth(0.68f)) {
            Text(descriptor.displayName, fontWeight = FontWeight.Medium)
            Text(
                "原始 key: ${descriptor.rawKey}",
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "归一化: ${descriptor.normalizedKey}",
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            OutlinedButton(onClick = onToggleWatchField) {
                Text(if (watched) "取消重点" else "设为重点")
            }
            OutlinedButton(onClick = onRemove) { Text("移除") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FieldRow(
    descriptor: FieldDescriptor,
    selected: Boolean,
    watched: Boolean,
    availability: String,
    onToggleSelected: () -> Unit,
    onToggleWatch: () -> Unit,
) {
    ToolCard(
        modifier = Modifier.clickable { onToggleSelected() },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.fillMaxWidth(0.8f)) {
                Text(descriptor.displayName, style = MaterialTheme.typography.titleMedium)
                Text(
                    "原始 key: ${descriptor.rawKey}",
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "归一化: ${descriptor.normalizedKey}",
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Text(descriptor.description, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MetaChip("类型", descriptor.valueType)
                    MetaChip("采集", descriptor.collectionMode)
                    MetaChip("当前", availability)
                    MetaChip("条件", descriptor.conditionSummary)
                    if (descriptor.requiresForeground) MetaChip("条件", "需要前台")
                    if (descriptor.requiredPermission != null) MetaChip("权限", descriptor.requiredPermission.substringAfterLast('.'))
                    if (!descriptor.implemented) MetaChip("支持", "未实现")
                    descriptor.minSdk?.let { MetaChip("系统", "Android $it+") }
                }
            }
            Checkbox(checked = selected, onCheckedChange = { onToggleSelected() })
        }
        if (selected) {
            OutlinedButton(onClick = onToggleWatch) {
                Text(if (watched) "取消重点字段" else "加入重点字段")
            }
        }
    }
}

@Composable
private fun ExpandableHeader(
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(if (expanded) "收起" else "展开", color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun ToolCard(
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun HintBox(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            .padding(12.dp),
    ) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StatusChip(label: String, value: String) {
    AssistChip(
        onClick = {},
        enabled = false,
        label = { Text("$label: $value") },
        colors = AssistChipDefaults.assistChipColors(
            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            disabledLabelColor = MaterialTheme.colorScheme.onSurface,
        ),
    )
}

@Composable
private fun MetaChip(label: String, value: String) {
    AssistChip(
        onClick = {},
        enabled = false,
        label = { Text("$label: $value") },
        colors = AssistChipDefaults.assistChipColors(
            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            disabledLabelColor = MaterialTheme.colorScheme.onSurface,
        ),
    )
}

private fun availabilityLabel(descriptor: FieldDescriptor, state: MainUiState): String {
    if (!descriptor.implemented) return "未实现"
    if (descriptor.minSdk != null && Build.VERSION.SDK_INT < descriptor.minSdk) return "系统版本不足"
    if (descriptor.requiredPermission != null) {
        val granted = state.permissions.any { it.permission == descriptor.requiredPermission && it.granted }
        if (!granted) return "需要权限"
    }
    if (descriptor.requiresForeground && !state.isAppInForeground) return "需要前台"
    return "可用"
}

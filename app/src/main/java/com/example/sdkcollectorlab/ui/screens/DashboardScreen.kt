package com.example.sdkcollectorlab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sdkcollectorlab.data.ActionTypes
import com.example.sdkcollectorlab.data.ExperimentPreset
import com.example.sdkcollectorlab.data.ExportFormat
import com.example.sdkcollectorlab.ui.UiFormatters
import com.example.sdkcollectorlab.viewmodel.MainUiState

@Composable
fun DashboardScreen(
    state: MainUiState,
    onExperimentNameChange: (String) -> Unit,
    onActionTypeChange: (String) -> Unit,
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
    onAddWatchField: () -> Unit,
    onUpdateWatchField: (Int, String) -> Unit,
    onRemoveWatchField: (Int) -> Unit,
    onSavePreset: () -> Unit,
    onLoadPreset: (ExperimentPreset) -> Unit,
    onExecute: () -> Unit,
    onExport: (ExportFormat) -> Unit,
) {
    val spec = state.experimentSpec
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            StatusCard(
                sdkInitialized = state.sdkInitialized,
                network = if (state.networkStatus.connected) {
                    "${state.networkStatus.transport} / Connected"
                } else {
                    "${state.networkStatus.transport} / Offline"
                },
                appState = if (state.isAppInForeground) "Foreground" else "Background",
                latestMessage = state.latestMessage,
            )
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("实验配置", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = spec.experimentName,
                        onValueChange = onExperimentNameChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("experimentName") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = spec.trigger.actionType,
                        onValueChange = onActionTypeChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("actionType") },
                        supportingText = { Text("Common: ${ActionTypes.supported.joinToString()}") },
                        singleLine = true,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = spec.trigger.delaySeconds.toString(),
                            onValueChange = onDelayChange,
                            modifier = Modifier.weight(1f),
                            label = { Text("delaySeconds") },
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = spec.trigger.repeatCount.toString(),
                            onValueChange = onRepeatChange,
                            modifier = Modifier.weight(1f),
                            label = { Text("repeatCount") },
                            singleLine = true,
                        )
                    }
                    OutlinedTextField(
                        value = spec.trigger.intervalSeconds.toString(),
                        onValueChange = onIntervalChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("intervalSeconds") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = spec.context.inputText,
                        onValueChange = onInputTextChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("inputText") },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = spec.context.inputMode,
                            onValueChange = onInputModeChange,
                            modifier = Modifier.weight(1f),
                            label = { Text("inputMode") },
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = spec.context.source,
                            onValueChange = onSourceChange,
                            modifier = Modifier.weight(1f),
                            label = { Text("source") },
                            singleLine = true,
                        )
                    }
                    OutlinedTextField(
                        value = spec.context.scene,
                        onValueChange = onSceneChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("scene") },
                        singleLine = true,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = spec.context.clickX,
                            onValueChange = onClickXChange,
                            modifier = Modifier.weight(1f),
                            label = { Text("clickX") },
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = spec.context.clickY,
                            onValueChange = onClickYChange,
                            modifier = Modifier.weight(1f),
                            label = { Text("clickY") },
                            singleLine = true,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = spec.context.gyroscopeEnabled,
                            onCheckedChange = onGyroscopeToggle,
                        )
                        Text("gyroscopeEnabled")
                    }
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Extra Params", style = MaterialTheme.typography.titleMedium)
                        Button(onClick = onAddExtraParam) { Text("新增参数") }
                    }
                    if (spec.extras.isEmpty()) {
                        Text("暂无 extra params")
                    }
                    spec.extras.forEachIndexed { index, param ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = param.key,
                                onValueChange = { onUpdateExtraKey(index, it) },
                                modifier = Modifier.weight(1f),
                                label = { Text("key") },
                                singleLine = true,
                            )
                            OutlinedTextField(
                                value = param.value,
                                onValueChange = { onUpdateExtraValue(index, it) },
                                modifier = Modifier.weight(1f),
                                label = { Text("value") },
                                singleLine = true,
                            )
                            Button(onClick = { onRemoveExtra(index) }) { Text("删") }
                        }
                    }
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Watch Fields", style = MaterialTheme.typography.titleMedium)
                        Button(onClick = onAddWatchField) { Text("新增字段") }
                    }
                    if (spec.watchFields.isEmpty()) {
                        Text("暂无重点观察字段，例如：sdkPayload.brand 或 extras.channel")
                    }
                    spec.watchFields.forEachIndexed { index, field ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = field,
                                onValueChange = { onUpdateWatchField(index, it) },
                                modifier = Modifier.weight(1f),
                                label = { Text("field path") },
                                singleLine = true,
                            )
                            Button(onClick = { onRemoveWatchField(index) }) { Text("删") }
                        }
                    }
                }
            }
        }
        item {
            ActionPanel(
                isRunning = state.isRunning,
                presets = state.presets,
                lastExportRecord = state.lastExportRecord?.let(UiFormatters::formatExportRecord),
                onSavePreset = onSavePreset,
                onLoadPreset = onLoadPreset,
                onExecute = onExecute,
                onExport = onExport,
            )
        }
        item { PermissionCard(state.permissions) }
        if (state.results.isNotEmpty()) {
            item {
                Text("最近实验结果", style = MaterialTheme.typography.titleMedium)
            }
            itemsIndexed(state.results.take(5), key = { _, result -> result.traceId }) { _, result ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "${result.experimentName} • ${result.actionType} • ${if (result.success) "SUCCESS" else "FAIL"}",
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("traceId: ${result.traceId}")
                        Text("duration: ${result.durationMs} ms")
                        Text("watched: ${result.watchedFieldResults.joinToString { "${it.fieldName}=${it.value}" }}")
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusCard(
    sdkInitialized: Boolean,
    network: String,
    appState: String,
    latestMessage: String?,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("SDK Collector Lab", style = MaterialTheme.typography.headlineSmall)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusChip("SDK", if (sdkInitialized) "Initialized" else "Not Ready")
                StatusChip("Network", network)
                StatusChip("App", appState)
            }
            if (!latestMessage.isNullOrBlank()) {
                Text("状态: $latestMessage", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun StatusChip(label: String, value: String) {
    Box(
        modifier = Modifier
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text("$label: $value", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ActionPanel(
    isRunning: Boolean,
    presets: List<ExperimentPreset>,
    lastExportRecord: String?,
    onSavePreset: () -> Unit,
    onLoadPreset: (ExperimentPreset) -> Unit,
    onExecute: () -> Unit,
    onExport: (ExportFormat) -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("执行与导出", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onExecute,
                    enabled = !isRunning,
                    modifier = Modifier.weight(1f),
                ) { Text("执行实验") }
                Button(
                    onClick = onSavePreset,
                    enabled = !isRunning,
                    modifier = Modifier.weight(1f),
                ) { Text("保存 Preset") }
            }
            if (presets.isNotEmpty()) {
                Text("最近 Presets", style = MaterialTheme.typography.titleMedium)
                presets.forEach { preset ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(preset.name, modifier = Modifier.weight(1f))
                        Button(onClick = { onLoadPreset(preset) }) { Text("加载") }
                    }
                }
            }
            Text("导出结果", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { onExport(ExportFormat.JSON) },
                    modifier = Modifier.weight(1f),
                ) { Text("导出 JSON") }
                Button(
                    onClick = { onExport(ExportFormat.TXT) },
                    modifier = Modifier.weight(1f),
                ) { Text("导出 TXT") }
            }
            if (lastExportRecord != null) {
                Text("最近一次导出", style = MaterialTheme.typography.titleMedium)
                Text(lastExportRecord)
            }
        }
    }
}

@Composable
private fun PermissionCard(permissions: List<com.example.sdkcollectorlab.data.PermissionStatus>) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("当前权限状态", style = MaterialTheme.typography.titleMedium)
            permissions.forEach { permission ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(permission.permission.substringAfterLast('.'))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(
                                    if (permission.granted) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    },
                                    RoundedCornerShape(999.dp),
                                ),
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(if (permission.granted) "Granted" else "Denied")
                    }
                }
            }
        }
    }
}

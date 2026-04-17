package com.example.sdkcollectorlab.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.unit.dp
import com.example.sdkcollectorlab.data.ExperimentResult
import com.example.sdkcollectorlab.data.WatchedFieldStatus
import com.example.sdkcollectorlab.ui.UiFormatters

@Composable
fun ResultScreen(latestResult: ExperimentResult?) {
    val clipboardManager = LocalClipboardManager.current
    var expanded by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (latestResult == null) {
            item {
                Text("暂无结果。执行一次实验后会在这里显示摘要、关注字段和原始载荷。")
            }
        } else {
            item {
                SectionCard("标准摘要") {
                    Text(
                        text = UiFormatters.formatResultSummary(latestResult),
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
            item {
                SectionCard("Watched Fields") {
                    if (latestResult.watchedFieldResults.isEmpty()) {
                        Text("未配置 watch fields")
                    } else {
                        latestResult.watchedFieldResults.forEach { watched ->
                            val marker = when (watched.status) {
                                WatchedFieldStatus.PRESENT -> watched.value ?: ""
                                WatchedFieldStatus.MISSING -> "missing"
                                WatchedFieldStatus.NULL_VALUE -> "null"
                                WatchedFieldStatus.EMPTY -> "empty"
                            }
                            Text("${watched.fieldName}: $marker", fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
            item {
                SectionCard("Raw Payload") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(onClick = { expanded = !expanded }) {
                            Text(if (expanded) "折叠" else "展开")
                        }
                        Button(onClick = {
                            clipboardManager.setText(AnnotatedString(latestResult.rawPayload))
                        }) {
                            Text("复制")
                        }
                    }
                    Text(
                        text = if (expanded) {
                            latestResult.rawPayload
                        } else {
                            latestResult.rawPayload.take(1200)
                        },
                        modifier = Modifier.padding(top = 12.dp),
                        fontFamily = FontFamily.Monospace,
                    )
                    if (!expanded && latestResult.rawPayload.length > 1200) {
                        Text("内容较长，点击“展开”查看完整 JSON")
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
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

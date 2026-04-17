package com.example.sdkcollectorlab.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.sdkcollectorlab.data.TimelineEvent
import com.example.sdkcollectorlab.ui.UiFormatters

@Composable
fun TimelineScreen(timeline: List<TimelineEvent>) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (timeline.isEmpty()) {
            item {
                Text("暂无事件。执行一次 SDK 调用后会在这里显示时间线。")
            }
        } else {
            items(timeline, key = { "${it.timestampMillis}-${it.message}" }) { event ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    androidx.compose.foundation.layout.Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(UiFormatters.formatEvent(event), style = MaterialTheme.typography.labelLarge)
                        Text(event.message, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
    }
}

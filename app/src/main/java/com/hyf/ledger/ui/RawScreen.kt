package com.hyf.ledger.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyf.ledger.LedgerApp
import com.hyf.ledger.data.EventRecord
import com.hyf.ledger.ui.theme.MutedGray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun RawScreen(refreshKey: Int, onBack: () -> Unit) {
    var events by remember { mutableStateOf<List<EventRecord>>(emptyList()) }

    LaunchedEffect(refreshKey) {
        withContext(Dispatchers.IO) { events = LedgerApp.repo.recent(200) }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "‹ 返回",
                    fontSize = 14.sp,
                    color = Color(0xFF1F6FEB),
                    modifier = Modifier
                        .clickable { onBack() }
                        .padding(vertical = 8.dp, horizontal = 2.dp)
                )
                Spacer(Modifier.height(0.dp))
                Text(
                    "  原始证据（${events.size}）",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (events.isEmpty()) {
            item { EmptyState("还没有证据", "去付一笔，或检查通知使用权") }
        }

        items(events, key = { it.id }) { e ->
            NeumorphCard(
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(12.dp)
            ) {
                Column {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            if (e.source == "SMS") "短信 ${e.sender ?: ""}"
                            else (e.packageName ?: "?").substringAfterLast('.'),
                            fontSize = 11.sp,
                            color = Color(0xFF1F6FEB),
                            fontWeight = FontWeight.Medium
                        )
                        Text(timeLabel(e.receivedAt), fontSize = 10.sp, color = MutedGray)
                    }
                    if (!e.title.isNullOrBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(e.title, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                    if (!e.body.isNullOrBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            e.body,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }
    }
}

package com.hyf.ledger.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyf.ledger.LedgerApp
import com.hyf.ledger.data.TxnRow
import com.hyf.ledger.ui.theme.BrandBlue
import com.hyf.ledger.ui.theme.IncomeGreen
import com.hyf.ledger.ui.theme.MutedGray
import com.hyf.ledger.ui.theme.TextPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

@Composable
fun AssetsScreen(refreshKey: Int, onOpenSettings: () -> Unit = {}) {
    var rows by remember { mutableStateOf<List<TxnRow>>(emptyList()) }
    var expense by remember { mutableStateOf(0L) }
    var income by remember { mutableStateOf(0L) }

    LaunchedEffect(refreshKey) {
        withContext(Dispatchers.IO) {
            rows = LedgerApp.txns.txnsBetween(0, Long.MAX_VALUE, 5000)
            val totals = LedgerApp.txns.totals(0, Long.MAX_VALUE)
            expense = totals.first
            income = totals.second
        }
    }

    val balance = income - expense
    val accounts = remember(rows) {
        rows.groupBy { row ->
            row.account?.removePrefix("CARD-")?.let { "银行卡 · $it" }
                ?: channelLabel(row.channel)
        }.map { (label, items) ->
            label to items.sumOf { row ->
                if (row.direction == "INCOME") abs(row.amountCents) else -abs(row.amountCents)
            }
        }.sortedByDescending { it.second }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            PageHeader("资产", "掌握每一笔资金的去向", onOpenSettings)
        }

        item {
            NeumorphCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(18.dp)
            ) {
                Column {
                    Text("净资产", fontSize = 12.sp, color = MutedGray)
                    Spacer(Modifier.height(2.dp))
                    Text(money(balance), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        AssetMetric("总收入", moneyAbs(income), IncomeGreen)
                        AssetMetric("总支出", "-" + moneyAbs(expense), Color(0xFFE58B39))
                    }
                }
            }
        }

        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("资金账户 (${accounts.size})", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("按余额排序", fontSize = 11.sp, color = MutedGray)
            }
        }

        if (accounts.isEmpty()) {
            item { EmptyState("还没有资产记录", "记下一笔收入或支出后，这里会自动汇总") }
        } else {
            items(accounts, key = { it.first }) { (label, amount) ->
                AssetRow(label, amount)
            }
        }
    }
}

@Composable
private fun AssetMetric(label: String, value: String, color: Color) {
    Column {
        Text(label, fontSize = 11.sp, color = MutedGray)
        Spacer(Modifier.height(2.dp))
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}

@Composable
private fun AssetRow(label: String, amount: Long) {
    Row(
        Modifier
            .fillMaxWidth()
            .neumorph(RoundedCornerShape(12.dp), elevation = 2.dp)
            .padding(horizontal = 13.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(38.dp)
                .background(Color(0xFFEAF1FF), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(if (label.startsWith("银行卡")) "⌁" else "◉", color = BrandBlue, fontSize = 18.sp)
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
            Text("自动同步 · 本地账户", fontSize = 11.sp, color = MutedGray)
        }
        Text(money(amount), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
    }
}

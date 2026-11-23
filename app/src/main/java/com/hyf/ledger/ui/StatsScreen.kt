package com.hyf.ledger.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyf.ledger.LedgerApp
import com.hyf.ledger.data.StatRow
import com.hyf.ledger.ui.theme.BrandBlue
import com.hyf.ledger.ui.theme.ExpenseRed
import com.hyf.ledger.ui.theme.IncomeGreen
import com.hyf.ledger.ui.theme.MutedGray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

private val MODES = listOf("分类", "平台", "渠道")

private data class StatsRange(
    val start: Long,
    val end: Long,
    val label: String,
    val days: Int
)

private fun statsRange(period: Int, anchor: LocalDate): StatsRange {
    val dates = when (period) {
        0 -> {
            val start = anchor.with(DayOfWeek.MONDAY)
            start to start.plusDays(6)
        }
        1 -> {
            val start = anchor.withDayOfMonth(1)
            start to start.plusMonths(1).minusDays(1)
        }
        2 -> {
            val start = anchor.withDayOfYear(1)
            start to start.plusYears(1).minusDays(1)
        }
        else -> null
    }
    if (dates == null) return StatsRange(0L, Long.MAX_VALUE, "全部", 1)

    val zone = ZoneId.systemDefault()
    val startMs = dates.first.atStartOfDay(zone).toInstant().toEpochMilli()
    val endMs = dates.second.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
    val label = when (period) {
        0 -> "${dates.first.monthValue}月${dates.first.dayOfMonth}日 - ${dates.second.monthValue}月${dates.second.dayOfMonth}日"
        1 -> "${dates.first.year}年${dates.first.monthValue}月"
        2 -> "${dates.first.year}年"
        else -> "全部"
    }
    return StatsRange(startMs, endMs, label, (dates.second.toEpochDay() - dates.first.toEpochDay() + 1).toInt())
}

private fun moveAnchor(anchor: LocalDate, period: Int, delta: Long): LocalDate = when (period) {
    0 -> anchor.plusWeeks(delta)
    1 -> anchor.plusMonths(delta)
    2 -> anchor.plusYears(delta)
    else -> anchor
}

@Composable
fun StatsScreen(refreshKey: Int, onOpenSettings: () -> Unit = {}) {
    var anchor by remember { mutableStateOf(LocalDate.now()) }
    var mode by remember { mutableStateOf(0) }
    var period by remember { mutableStateOf(1) }
    var stats by remember { mutableStateOf<List<StatRow>>(emptyList()) }
    var expense by remember { mutableStateOf(0L) }
    var income by remember { mutableStateOf(0L) }

    LaunchedEffect(anchor, period, mode, refreshKey) {
        withContext(Dispatchers.IO) {
            val range = statsRange(period, anchor)
            val totals = LedgerApp.txns.totals(range.start, range.end)
            expense = totals.first
            income = totals.second
            stats = when (mode) {
                0 -> LedgerApp.txns.categoryStats(range.start, range.end)
                1 -> LedgerApp.txns.platformStats(range.start, range.end)
                else -> LedgerApp.txns.channelStats(range.start, range.end)
            }
        }
    }

    val displayStats = if (mode == 2) {
        stats.map { it.copy(label = channelLabel(it.label)) }
    } else stats

    val maxCents = displayStats.maxOfOrNull { kotlin.math.abs(it.amountCents) } ?: 0L
    val totalCount = displayStats.sumOf { it.count }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            PageHeader("统计", "看清每一笔支出的去向", onOpenSettings)
        }

        item {
            PeriodSelector(period) { period = it }
        }

        item {
            StatsSummaryCard(
                rangeLabel = statsRange(period, anchor).label,
                days = statsRange(period, anchor).days,
                expense = expense,
                income = income,
                count = totalCount,
                onPrev = { anchor = moveAnchor(anchor, period, -1) },
                onNext = { anchor = moveAnchor(anchor, period, 1) }
            )
        }

        item { ModeSelector(mode) { mode = it } }

        if (displayStats.isEmpty()) {
            item { EmptyState("没有可统计的数据", "换个分类维度看看，或先记几笔") }
        }

        item {
            NeumorphCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Column {
                    displayStats.forEach { s ->
                        StatBar(
                            label = s.label,
                            amountCents = kotlin.math.abs(s.amountCents),
                            count = s.count,
                            maxCents = maxCents,
                            color = BrandBlue
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodSelector(current: Int, onSelect: (Int) -> Unit) {
    val labels = listOf("周", "月", "年", "全部")
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFFF0EAF2), RoundedCornerShape(20.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == current
            Box(
                Modifier
                    .weight(1f)
                    .background(if (selected) Color.White else Color.Transparent, RoundedCornerShape(16.dp))
                    .clickable { onSelect(index) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(label, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

@Composable
private fun StatsSummaryCard(
    rangeLabel: String,
    days: Int,
    expense: Long,
    income: Long,
    count: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit
) {
    NeumorphCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        contentPadding = PaddingValues(14.dp)
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatsArrow("‹", onPrev)
                Text(rangeLabel, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                StatsArrow("›", onNext)
            }
            Spacer(Modifier.height(12.dp))
            Text("收支统计", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SummaryMetric("支出", "-" + moneyAbs(expense), ExpenseRed, Modifier.weight(1f))
                SummaryMetric("收入", moneyAbs(income), IncomeGreen, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SummaryMetric(
                    "结余",
                    money(income - expense),
                    if (income - expense < 0) ExpenseRed else BrandBlue,
                    Modifier.weight(1f)
                )
                SummaryMetric(
                    "日均支出",
                    "-" + moneyAbs(if (count == 0) 0 else expense / days.coerceAtLeast(1)),
                    Color.Black,
                    Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SummaryMetric(label: String, value: String, color: Color, modifier: Modifier) {
    Column(
        modifier
            .background(Color(0xFFF4F4F5), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(label, fontSize = 11.sp, color = MutedGray)
        Spacer(Modifier.height(3.dp))
        Text(value, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}

@Composable
private fun StatsArrow(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .background(BrandBlue, androidx.compose.foundation.shape.CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, fontSize = 24.sp)
    }
}

@Composable
private fun ModeSelector(current: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFFF0EAF2), RoundedCornerShape(20.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        MODES.forEachIndexed { index, label ->
            val selected = index == current
            androidx.compose.foundation.layout.Box(
                modifier = Modifier
                    .weight(1f)
                    .background(
                        if (selected) Color.White else Color.Transparent,
                        RoundedCornerShape(16.dp)
                    )
                    .clickable { onSelect(index) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    color = if (selected) Color(0xFF1A1C1E) else MutedGray
                )
            }
        }
    }
}

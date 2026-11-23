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
import androidx.compose.foundation.layout.width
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
import com.hyf.ledger.data.TxnRow
import com.hyf.ledger.ui.theme.ExpenseRed
import com.hyf.ledger.ui.theme.IncomeGreen
import com.hyf.ledger.ui.theme.MutedGray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.YearMonth

@Composable
fun LedgerScreen(
    refreshKey: Int,
    onEdit: (TxnRow) -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenCalendar: (YearMonth) -> Unit = {}
) {
    var month by remember { mutableStateOf(YearMonth.now()) }
    var rows by remember { mutableStateOf<List<TxnRow>>(emptyList()) }
    var expense by remember { mutableStateOf(0L) }
    var income by remember { mutableStateOf(0L) }

    LaunchedEffect(month, refreshKey) {
        withContext(Dispatchers.IO) {
            val (start, end) = monthRange(month)
            rows = LedgerApp.txns.txnsBetween(start, end)
            val t = LedgerApp.txns.totals(start, end)
            expense = t.first
            income = t.second
        }
    }

    val groups = remember(rows) {
        rows.groupBy { dayKey(it.occurredAt) }
            .toList()
            .sortedByDescending { it.first }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            PageHeader("默认账本", "随手记账，让您越记越有钱", onOpenSettings)
        }

        item {
            SearchBar()
        }

        item {
            MonthNavigator(
                month = month,
                onPrev = { month = month.minusMonths(1) },
                onNext = { month = month.plusMonths(1) },
                onOpenCalendar = { onOpenCalendar(month) }
            )
        }

        item { MonthHeader(expense = expense, income = income) }

        if (rows.isEmpty()) {
            item { EmptyState("这个月还没有账", "付一笔款，或用「原始」页检查采集是否正常") }
        }

        groups.forEach { (key, list) ->
            item(key = "day-$key") {
                DayHeader(list)
            }
            items(list, key = { it.id }) { txn ->
                TxnRowCard(txn) { onEdit(txn) }
            }
        }
    }
}

@Composable
private fun SearchBar() {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFFF0EDF2), RoundedCornerShape(24.dp))
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("⌕", fontSize = 25.sp, color = Color(0xFF42434A))
        Spacer(Modifier.width(8.dp))
        Text("输入关键词", fontSize = 15.sp, color = MutedGray)
    }
}

@Composable
private fun MonthNavigator(
    month: YearMonth,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onOpenCalendar: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(monthLabel(month), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            NavArrow("‹", onPrev)
            Spacer(Modifier.width(6.dp))
            NavArrow("›", onNext)
        }
        Text(
            "收支日历",
            fontSize = 13.sp,
            color = MutedGray,
            modifier = Modifier
                .clickable { onOpenCalendar() }
                .padding(horizontal = 6.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun MonthHeader(
    expense: Long,
    income: Long
) {
    NeumorphCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(18.dp)
    ) {
        Column {
            Text("总支出  ↔", fontSize = 13.sp, color = ExpenseRed, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text(
                "-" + moneyAbs(expense),
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                color = ExpenseRed
            )
            Spacer(Modifier.height(15.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                SummaryPill("总收入", moneyAbs(income), IncomeGreen)
                SummaryPill(
                    "月结余",
                    money(income - expense),
                    if (income - expense < 0) ExpenseRed else MutedGray
                )
            }
            Spacer(Modifier.height(8.dp))
            Text("●  ·  ·", Modifier.fillMaxWidth(), fontSize = 12.sp, color = Color(0xFFF0AE1B), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@Composable
private fun SummaryPill(label: String, value: String, color: Color) {
    Row(
        Modifier
            .background(Color(0xFFF5F6F8), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(label, fontSize = 11.sp, color = MutedGray)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}

@Composable
private fun NavArrow(text: String, onClick: () -> Unit) {
    NeumorphIconButton(text = text, onClick = onClick)
}

@Composable
private fun DayHeader(list: List<TxnRow>) {
    val dayExpense = list.filter { it.direction == "EXPENSE" }.sumOf { it.amountCents }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            dayLabel(list.first().occurredAt),
            fontSize = 12.sp,
            color = MutedGray
        )
        if (dayExpense != 0L) {
            Text(
                "支出 ${money(-dayExpense)}",
                fontSize = 12.sp,
                color = if (dayExpense < 0) IncomeGreen else ExpenseRed
            )
        }
    }
}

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
import com.hyf.ledger.ui.theme.ExpenseRed
import com.hyf.ledger.ui.theme.IncomeGreen
import com.hyf.ledger.ui.theme.MutedGray
import com.hyf.ledger.ui.theme.TextPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.YearMonth
import kotlin.math.abs

private data class CalendarDay(
    val expense: Long = 0L,
    val income: Long = 0L,
    val count: Int = 0
)

@Composable
fun CalendarScreen(
    refreshKey: Int,
    initialMonth: YearMonth = YearMonth.now(),
    onBack: () -> Unit,
    onEdit: (TxnRow) -> Unit = {}
) {
    var month by remember { mutableStateOf(initialMonth) }
    var rows by remember { mutableStateOf<List<TxnRow>>(emptyList()) }
    var selectedDay by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(month, refreshKey) {
        withContext(Dispatchers.IO) {
            val (start, end) = monthRange(month)
            rows = LedgerApp.txns.txnsBetween(start, end, 1000)
        }
        selectedDay = null
    }

    val dayMap = remember(rows, month) {
        rows.groupBy { dayKey(it.occurredAt) }.mapValues { (_, list) ->
            CalendarDay(
                expense = list.filter { it.direction == "EXPENSE" }.sumOf { abs(it.amountCents) },
                income = list.filter { it.direction == "INCOME" }.sumOf { abs(it.amountCents) },
                count = list.size
            )
        }
    }
    val selectedRows = remember(rows, selectedDay) {
        selectedDay?.let { day ->
            rows.filter { dayKey(it.occurredAt) == month.atDay(day).toString() }
        }.orEmpty()
    }
    val totalExpense = rows.filter { it.direction == "EXPENSE" }.sumOf { abs(it.amountCents) }
    val totalIncome = rows.filter { it.direction == "INCOME" }.sumOf { abs(it.amountCents) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            PageHeader("收支日历", "按天查看每一笔收支", onBack = onBack)
        }

        item {
            CalendarMonthHeader(
                month = month,
                expense = totalExpense,
                income = totalIncome,
                onPrev = { month = month.minusMonths(1) },
                onNext = { month = month.plusMonths(1) }
            )
        }

        item {
            CalendarGrid(
                month = month,
                days = dayMap,
                selectedDay = selectedDay,
                onSelectDay = { selectedDay = it }
            )
        }

        if (selectedDay != null) {
            item {
                Text(
                    "${month.monthValue}月${selectedDay}日的账单",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            if (selectedRows.isEmpty()) {
                item { EmptyState("这一天没有账单", "点击其他日期查看当天收支") }
            } else {
                items(selectedRows, key = { it.id }) { txn ->
                    TxnRowCard(txn) { onEdit(txn) }
                }
            }
        }
    }
}

@Composable
private fun CalendarMonthHeader(
    month: YearMonth,
    expense: Long,
    income: Long,
    onPrev: () -> Unit,
    onNext: () -> Unit
) {
    NeumorphCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                CalendarArrow("‹", onPrev)
                Text(monthLabel(month), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                CalendarArrow("›", onNext)
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                CalendarMetric("支出", "-" + moneyAbs(expense), ExpenseRed)
                CalendarMetric("收入", moneyAbs(income), IncomeGreen)
                CalendarMetric(
                    "结余",
                    money(income - expense),
                    if (income - expense < 0) ExpenseRed else TextPrimary
                )
            }
        }
    }
}

@Composable
private fun CalendarMetric(label: String, value: String, color: Color) {
    Column {
        Text(label, fontSize = 11.sp, color = MutedGray)
        Spacer(Modifier.height(2.dp))
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}

@Composable
private fun CalendarArrow(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .background(Color(0xFFF0F0F2), CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 24.sp, color = TextPrimary)
    }
}

@Composable
private fun CalendarGrid(
    month: YearMonth,
    days: Map<String, CalendarDay>,
    selectedDay: Int?,
    onSelectDay: (Int) -> Unit
) {
    val firstOffset = month.atDay(1).dayOfWeek.value - 1
    val cells = (0 until (firstOffset + month.lengthOfMonth())).toList()
    val rows = (cells.size + 6) / 7
    val weekdays = listOf("一", "二", "三", "四", "五", "六", "日")

    NeumorphCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp)
    ) {
        Column {
            Row(Modifier.fillMaxWidth()) {
                weekdays.forEach { day ->
                    Text(
                        day,
                        modifier = Modifier.weight(1f),
                        fontSize = 11.sp,
                        color = MutedGray,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
            Spacer(Modifier.height(7.dp))
            repeat(rows) { rowIndex ->
                Row(Modifier.fillMaxWidth()) {
                    repeat(7) { columnIndex ->
                        val index = rowIndex * 7 + columnIndex
                        val day = index - firstOffset + 1
                        if (day in 1..month.lengthOfMonth()) {
                            CalendarCell(
                                day = day,
                                summary = days[month.atDay(day).toString()],
                                selected = selectedDay == day,
                                modifier = Modifier.weight(1f),
                                onClick = { onSelectDay(day) }
                            )
                        } else {
                            Box(Modifier.weight(1f).height(58.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarCell(
    day: Int,
    summary: CalendarDay?,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier
            .height(58.dp)
            .background(
                if (selected) Color(0xFFEAF1FF) else Color.Transparent,
                RoundedCornerShape(10.dp)
            )
            .clickable { onClick() }
            .padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            day.toString(),
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = TextPrimary
        )
        if (summary != null) {
            if (summary.expense > 0) {
                Text("-${compactMoney(summary.expense)}", fontSize = 9.sp, color = ExpenseRed, maxLines = 1)
            } else if (summary.income > 0) {
                Text("+${compactMoney(summary.income)}", fontSize = 9.sp, color = IncomeGreen, maxLines = 1)
            } else {
                Text("·", fontSize = 11.sp, color = MutedGray)
            }
        }
    }
}

private fun compactMoney(cents: Long): String {
    val amount = abs(cents) / 100.0
    return when {
        amount >= 10000 -> "%.1fw".format(amount / 10000)
        amount >= 1000 -> "%.1fk".format(amount / 1000)
        else -> "%.0f".format(amount)
    }
}

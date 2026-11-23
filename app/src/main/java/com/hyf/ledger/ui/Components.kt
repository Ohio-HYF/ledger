package com.hyf.ledger.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyf.ledger.data.TxnRow
import com.hyf.ledger.ui.theme.BrandBlue
import com.hyf.ledger.ui.theme.CoolShadow
import com.hyf.ledger.ui.theme.ExpenseRed
import com.hyf.ledger.ui.theme.IncomeGreen
import com.hyf.ledger.ui.theme.MutedGray
import com.hyf.ledger.ui.theme.SurfaceGray
import com.hyf.ledger.ui.theme.TextPrimary
import com.hyf.ledger.ui.theme.TextSecondary
import com.hyf.ledger.ui.theme.WarmShadow
import java.time.YearMonth
import java.time.ZoneId
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val SurfaceGradient = Brush.linearGradient(
    colors = listOf(Color.White, Color(0xFFFBFBFC))
)

/** Shared surface primitive: a soft warm outer shadow and a cool edge highlight. */
fun Modifier.neumorph(
    shape: Shape = RoundedCornerShape(14.dp),
    elevation: androidx.compose.ui.unit.Dp = 2.dp,
    pressed: Boolean = false
): Modifier = this
    .shadow(
        elevation = if (pressed) 0.dp else elevation,
        shape = shape,
        clip = false,
        ambientColor = WarmShadow.copy(alpha = if (pressed) 0.2f else 0.28f),
        spotColor = WarmShadow.copy(alpha = if (pressed) 0.28f else 0.38f)
    )
    .background(SurfaceGradient, shape)
    .border(1.dp, Color(0xFFE8E8EC), shape)

@Composable
fun AppBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color.White, Color(0xFFF8F8FA), Color(0xFFF3F3F5))
                )
            )
    ) {
        content()
    }
}

@Composable
fun PageHeader(
    title: String,
    subtitle: String? = null,
    onAvatarClick: () -> Unit = {},
    onBack: (() -> Unit)? = null
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            Box(
                Modifier
                    .size(34.dp)
                    .background(Color.White, CircleShape)
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Text("‹", fontSize = 26.sp, color = TextPrimary)
            }
            Spacer(Modifier.width(8.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(subtitle, fontSize = 12.sp, color = TextSecondary)
            }
        }
        Box(
            Modifier
                .size(34.dp)
                .background(Color(0xFFE3E7ED), CircleShape)
                .border(1.dp, Color.White, CircleShape)
                .clickable { onAvatarClick() },
            contentAlignment = Alignment.Center
        ) {
            Text("●", color = BrandBlue, fontSize = 13.sp)
        }
    }
}

@Composable
fun NeumorphCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier.neumorph(shape = shape).padding(contentPadding),
        content = content
    )
}

@Composable
fun NeumorphButton(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .neumorph(RoundedCornerShape(12.dp), elevation = 2.dp)
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = BrandBlue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun NeumorphIconButton(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .size(42.dp)
            .neumorph(CircleShape, elevation = 2.dp)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = TextSecondary, fontSize = 22.sp, fontWeight = FontWeight.Light)
    }
}

fun monthRange(ym: YearMonth): Pair<Long, Long> {
    val zone = ZoneId.systemDefault()
    val start = ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val end = ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
    return start to end
}

fun money(cents: Long): String {
    val sign = if (cents < 0) "-" else ""
    return "%s¥%,.2f".format(sign, abs(cents) / 100.0)
}

fun moneyAbs(cents: Long): String = "¥%,.2f".format(abs(cents) / 100.0)

/**
 * 账目金额的显示文本：支出为负、收入为正。
 *
 * - 支出：`-¥23.00`（红）
 * - 收入：`¥50.00`（绿，不加正号，避免视觉噪音）
 * - 退款：`+¥23.00`（绿，冲减支出）
 * - 转账/还款：不带符号（灰）
 */
fun txnAmountText(txn: TxnRow): String = when {
    txn.direction == "INCOME" -> moneyAbs(txn.amountCents)
    isRefund(txn) -> "+" + moneyAbs(txn.amountCents)
    txn.direction == "TRANSFER" || txn.direction == "REPAYMENT" -> moneyAbs(txn.amountCents)
    else -> "-" + moneyAbs(txn.amountCents)
}

fun txnAmountColor(txn: TxnRow): Color = when {
    txn.direction == "INCOME" -> IncomeGreen
    isRefund(txn) -> IncomeGreen
    txn.direction == "TRANSFER" || txn.direction == "REPAYMENT" -> MutedGray
    else -> ExpenseRed
}

private fun isRefund(txn: TxnRow): Boolean =
    txn.kind == "REFUND" || txn.amountCents < 0

fun monthLabel(ym: YearMonth): String = "${ym.year}年${ym.monthValue}月"

fun dayKey(ts: Long): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    return fmt.format(Date(ts))
}

fun dayLabel(ts: Long): String {
    val fmt = SimpleDateFormat("M月d日 EEEE", Locale.CHINA)
    return fmt.format(Date(ts))
}

fun timeLabel(ts: Long): String {
    val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    return fmt.format(Date(ts))
}

fun channelLabel(channel: String): String = when (channel) {
    "BANK_SMS" -> "银行短信"
    "BANK_PUSH" -> "银行推送"
    "ALIPAY" -> "支付宝"
    "WECHAT" -> "微信"
    "MANUAL" -> "手动"
    else -> channel
}

@Composable
fun CategoryBadge(categoryName: String?, categoryId: String? = null, size: Int = 38) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .shadow(2.dp, CircleShape, clip = false)
            .background(Color(0xFFF26B63), CircleShape)
            .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        CategoryGlyph(
            categoryId = categoryId,
            categoryName = categoryName,
            tint = Color.White,
            size = (size * 0.42).dp,
            modifier = Modifier.size((size * 0.42).dp)
        )
    }
}

@Composable
fun TxnRowCard(txn: TxnRow, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .neumorph(RoundedCornerShape(12.dp), elevation = 2.dp)
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryBadge(txn.categoryName, txn.categoryId)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    txn.categoryName ?: "未分类",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    buildString {
                        append(channelLabel(txn.channel))
                        append(" · ")
                        append(timeLabel(txn.occurredAt))
                        if (txn.evidenceCount > 1) append(" · 已归并${txn.evidenceCount}条")
                    },
                    fontSize = 11.sp,
                    color = MutedGray
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    txnAmountText(txn),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = txnAmountColor(txn)
                )
                val kindText = when {
                    txn.kind == "REFUND" -> "退款"
                    txn.direction == "INCOME" -> "收入"
                    txn.direction == "TRANSFER" -> "转账"
                    else -> ""
                }
                if (kindText.isNotEmpty()) {
                    Spacer(Modifier.height(3.dp))
                    Text(kindText, fontSize = 10.sp, color = MutedGray)
                }
            }
        }
    }
}

@Composable
fun StatBar(label: String, amountCents: Long, count: Int, maxCents: Long, color: Color) {
    Column(Modifier.padding(vertical = 7.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, fontSize = 14.sp)
            Row {
                Text(moneyAbs(amountCents), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(6.dp))
                Text("$count 笔", fontSize = 11.sp, color = MutedGray)
            }
        }
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .background(SurfaceGray, RoundedCornerShape(3.dp))
                .border(1.dp, CoolShadow.copy(alpha = 0.45f), RoundedCornerShape(3.dp))
        ) {
            val frac = if (maxCents <= 0) 0f else (amountCents.toFloat() / maxCents).coerceIn(0f, 1f)
            Box(
                Modifier
                    .fillMaxWidth(frac)
                    .height(6.dp)
                    .background(
                        Brush.horizontalGradient(listOf(color.copy(alpha = 0.65f), color)),
                        RoundedCornerShape(3.dp)
                    )
            )
        }
    }
}

@Composable
fun EmptyState(title: String, hint: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .neumorph(CircleShape, elevation = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("✦", fontSize = 22.sp, color = BrandBlue)
            }
            Spacer(Modifier.height(14.dp))
            Text(title, fontSize = 15.sp, color = TextSecondary, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Text(hint, fontSize = 12.sp, color = MutedGray)
        }
    }
}

/** 支出 / 收入 双选，编辑弹窗与手动记账共用 */
@Composable
fun DirectionToggle(
    current: String,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit
) {
    Row(
        modifier
            .fillMaxWidth()
            .background(SurfaceGray, RoundedCornerShape(14.dp))
            .border(1.dp, CoolShadow.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        listOf("EXPENSE" to "支出", "INCOME" to "收入").forEach { (value, label) ->
            val selected = current == value
            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(if (selected) Modifier.neumorph(RoundedCornerShape(10.dp), elevation = 3.dp)
                    else Modifier)
                    .clickable { onSelect(value) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    color = when {
                        !selected -> Color(0xFF8A8F98)
                        value == "INCOME" -> Color(0xFF2E7D32)
                        else -> Color(0xFFD93F3F)
                    }
                )
            }
        }
    }
}

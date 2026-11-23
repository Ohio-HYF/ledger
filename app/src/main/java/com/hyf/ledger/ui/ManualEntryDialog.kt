package com.hyf.ledger.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.hyf.ledger.LedgerApp
import com.hyf.ledger.data.CategoryRow
import com.hyf.ledger.ui.theme.BrandBlue
import com.hyf.ledger.ui.theme.MutedGray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/** 手动补录一笔支出或收入 */
@Composable
fun ManualEntryDialog(
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }

    var leaves by remember { mutableStateOf<List<Pair<String?, CategoryRow>>>(emptyList()) }
    var direction by remember { mutableStateOf("EXPENSE") }
    var amountText by remember { mutableStateOf("") }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var occurredAt by remember { mutableStateOf(System.currentTimeMillis()) }
    var note by remember { mutableStateOf("") }

    LaunchedEffect(direction) {
        withContext(Dispatchers.IO) { leaves = LedgerApp.txns.orderedLeafCategories(direction) }
    }

    val valid = (amountText.trim().toDoubleOrNull() ?: 0.0) > 0.0

    val openDatePicker: () -> Unit = {
        val cal = Calendar.getInstance().apply { timeInMillis = occurredAt }
        DatePickerDialog(
            context,
            { _, year, month, day ->
                val picked = Calendar.getInstance().apply {
                    timeInMillis = occurredAt
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, day)
                }
                occurredAt = picked.timeInMillis
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    Dialog(onDismissRequest = onDismiss) {
        NeumorphCard(
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp)
        ) {
            Column {
                Text("手动记一笔", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(14.dp))

                DirectionToggle(direction) {
                    direction = it
                    selectedId = null
                }

                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("金额（元）", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(10.dp))

                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { openDatePicker() }
                        .background(Color(0xFFF7F8FA), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("日期", fontSize = 13.sp, color = MutedGray)
                    Text(dateFmt.format(Date(occurredAt)), fontSize = 13.sp, color = BrandBlue)
                }

                Spacer(Modifier.height(14.dp))
                Text("分类", fontSize = 12.sp, color = MutedGray)
                Spacer(Modifier.height(6.dp))

                CategoryGridPicker(
                    leaves = leaves,
                    selectedId = selectedId,
                    onSelect = { selectedId = it },
                    direction = direction
                )

                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（选填）", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(16.dp))

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text("取消", fontSize = 13.sp) }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = valid,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BrandBlue,
                            contentColor = Color.White,
                            disabledContainerColor = Color(0xFFD8E4F7),
                            disabledContentColor = Color.White
                        ),
                        onClick = {
                            val cents = Math.round(abs(amountText.trim().toDouble()) * 100)
                            LedgerApp.txns.addManual(
                                direction = direction,
                                amountAbsCents = cents,
                                categoryId = selectedId,
                                occurredAt = occurredAt,
                                note = note.trim()
                            )
                            onSaved()
                            onDismiss()
                        }
                    ) { Text("保存", fontSize = 13.sp) }
                }
            }
        }
    }
}


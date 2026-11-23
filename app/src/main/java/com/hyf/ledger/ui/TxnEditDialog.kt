package com.hyf.ledger.ui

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.hyf.ledger.LedgerApp
import com.hyf.ledger.data.CategoryRow
import com.hyf.ledger.data.TxnRow
import com.hyf.ledger.ui.theme.BrandBlue
import com.hyf.ledger.ui.theme.ExpenseRed
import com.hyf.ledger.ui.theme.IncomeGreen
import com.hyf.ledger.ui.theme.MutedGray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

@Composable
fun TxnEditDialog(
    txn: TxnRow,
    onDismiss: () -> Unit,
    onChanged: () -> Unit
) {
    var leaves by remember { mutableStateOf<List<Pair<String?, CategoryRow>>>(emptyList()) }
    var direction by remember {
        mutableStateOf(if (txn.direction == "INCOME") "INCOME" else "EXPENSE")
    }
    var amountText by remember { mutableStateOf("%.2f".format(abs(txn.amountCents) / 100.0)) }
    var selectedId by remember { mutableStateOf(txn.categoryId) }

    LaunchedEffect(direction) {
        withContext(Dispatchers.IO) {
            val available = LedgerApp.txns.orderedLeafCategories(direction)
            leaves = available
            if (selectedId != null && available.none { it.second.id == selectedId }) {
                selectedId = null
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        NeumorphCard(
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp)
        ) {
            Column {
                Text("编辑这笔账", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(14.dp))

                DirectionToggle(direction) {
                    direction = it
                    // A category from the previous direction is invalid after
                    // switching, so force an explicit choice from the new tree.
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

                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("分类", fontSize = 12.sp, color = MutedGray)
                    Text("顺序可在「分类管理」调整", fontSize = 10.sp, color = MutedGray)
                }
                Spacer(Modifier.height(6.dp))

                CategoryGridPicker(
                    leaves = leaves,
                    selectedId = selectedId,
                    onSelect = { selectedId = it },
                    direction = direction
                )

                Spacer(Modifier.height(16.dp))

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = {
                        LedgerApp.txns.deleteTxn(txn.id)
                        onChanged()
                        onDismiss()
                    }) {
                        Text("删除", color = Color(0xFFC62828), fontSize = 13.sp)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onDismiss) { Text("取消", fontSize = 13.sp) }
                        Button(
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BrandBlue,
                                contentColor = Color.White
                            ),
                            onClick = {
                            val cents = amountText.trim().toDoubleOrNull()?.let {
                                Math.round(abs(it) * 100)
                            }
                            if (cents != null && cents > 0) {
                                LedgerApp.txns.updateCore(
                                    txnId = txn.id,
                                    direction = direction,
                                    amountAbsCents = cents,
                                    categoryId = selectedId
                                )
                            }
                            onChanged()
                            onDismiss()
                            }
                        ) { Text("保存", fontSize = 13.sp) }
                    }
                }
            }
        }
    }
}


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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.hyf.ledger.data.CategoryRow
import com.hyf.ledger.ui.theme.BrandBlue
import com.hyf.ledger.ui.theme.MutedGray
import com.hyf.ledger.ui.theme.TextPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun CategoryManageScreen(onBack: () -> Unit) {
    var tree by remember { mutableStateOf<List<Pair<CategoryRow, List<CategoryRow>>>>(emptyList()) }
    var version by remember { mutableIntStateOf(0) }
    var activeDirection by remember { mutableStateOf("EXPENSE") }
    var showAdd by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<CategoryRow?>(null) }
    var deleting by remember { mutableStateOf<CategoryRow?>(null) }

    LaunchedEffect(version) {
        withContext(Dispatchers.IO) { tree = LedgerApp.txns.categoryTree() }
    }
    val visibleTree = tree.filter { (parent, _) ->
        if (activeDirection == "INCOME") parent.id == "income" else parent.id != "income"
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "‹ 返回",
                    fontSize = 14.sp,
                    color = BrandBlue,
                    modifier = Modifier
                        .clickable { onBack() }
                        .padding(vertical = 8.dp, horizontal = 2.dp)
                )
                Text("分类管理", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "＋ 新建",
                    fontSize = 14.sp,
                    color = BrandBlue,
                    modifier = Modifier
                        .clickable { showAdd = true }
                        .padding(vertical = 8.dp, horizontal = 2.dp)
                )
            }
        }

        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFF0F1F4), RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("EXPENSE" to "支出", "INCOME" to "收入").forEach { (value, label) ->
                    val selected = activeDirection == value
                    Text(
                        label,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) BrandBlue else MutedGray,
                        modifier = Modifier
                            .weight(1f)
                            .background(
                                if (selected) Color.White else Color.Transparent,
                                RoundedCornerShape(9.dp)
                            )
                            .clickable { activeDirection = value }
                            .padding(vertical = 9.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }

        item {
            Text(
                "顺序即「编辑账单」里的展示优先级，用 ↑ ↓ 调整。删除分类不会删除账目，只会变成未分类。",
                fontSize = 11.sp,
                color = MutedGray,
                lineHeight = 16.sp
            )
        }

        visibleTree.forEach { (parent, children) ->
            item(key = "h-${parent.id}") {
                NeumorphCard(
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Column {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CategoryGlyph(
                                categoryId = parent.id,
                                categoryName = parent.name,
                                tint = TextPrimary,
                                size = 18.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                parent.name,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            RowAction("↑") {
                                LedgerApp.txns.moveCategory(parent.id, -1)
                                version++
                            }
                            RowAction("↓") {
                                LedgerApp.txns.moveCategory(parent.id, 1)
                                version++
                            }
                            RowAction("改名") { renaming = parent }
                            RowAction("删除", Color(0xFFC62828)) { deleting = parent }
                        }

                        children.forEach { child ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 24.dp, top = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("· ${child.name}", fontSize = 13.sp, modifier = Modifier.weight(1f))
                                RowAction("↑") {
                                    LedgerApp.txns.moveCategory(child.id, -1)
                                    version++
                                }
                                RowAction("↓") {
                                    LedgerApp.txns.moveCategory(child.id, 1)
                                    version++
                                }
                                RowAction("改名") { renaming = child }
                                RowAction("删除", Color(0xFFC62828)) { deleting = child }
                            }
                        }

                        if (children.isEmpty()) {
                            Text(
                                "  暂无二级分类",
                                fontSize = 11.sp,
                                color = MutedGray,
                                modifier = Modifier.padding(start = 24.dp, top = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        AddCategoryDialog(
            parents = visibleTree.map { it.first },
            incomeMode = activeDirection == "INCOME",
            onDismiss = { showAdd = false },
            onConfirm = { name, parentId ->
                LedgerApp.txns.addCategory(name, parentId)
                showAdd = false
                version++
            }
        )
    }

    renaming?.let { cat ->
        RenameDialog(
            initial = cat.name,
            onDismiss = { renaming = null },
            onConfirm = { newName ->
                LedgerApp.txns.renameCategory(cat.id, newName)
                renaming = null
                version++
            }
        )
    }

    deleting?.let { cat ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("删除「${cat.name}」？") },
            text = { Text("该分类下的账目会变成「未分类」，账目本身不会被删除。") },
            confirmButton = {
                TextButton(onClick = {
                    LedgerApp.txns.deleteCategory(cat.id)
                    deleting = null
                    version++
                }) { Text("删除", color = Color(0xFFC62828)) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun RowAction(text: String, color: Color = Color(0xFF5A6068), onClick: () -> Unit) {
    Text(
        text,
        fontSize = 12.sp,
        color = color,
        modifier = Modifier
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 6.dp)
    )
}

@Composable
private fun AddCategoryDialog(
    parents: List<CategoryRow>,
    incomeMode: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, String?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var parentId by remember {
        mutableStateOf<String?>(if (incomeMode) parents.firstOrNull()?.id else null)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建分类") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("分类名称", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Text("归属", fontSize = 11.sp, color = MutedGray)
                Spacer(Modifier.height(6.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (!incomeMode) {
                        ParentOption("作为一级分类", selected = parentId == null) { parentId = null }
                    }
                    parents.forEach { p ->
                        ParentOption(
                            text = "归到「${p.name}」下",
                            selected = parentId == p.id
                        ) { parentId = p.id }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onConfirm(name.trim(), parentId) }
            ) { Text("创建") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun ParentOption(text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .background(
                if (selected) Color(0xFFE8F0FE) else Color.Transparent,
                RoundedCornerShape(8.dp)
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            (if (selected) "◉ " else "○ ") + text,
            fontSize = 13.sp,
            color = if (selected) BrandBlue else Color(0xFF1A1C1E)
        )
    }
}

@Composable
private fun RenameDialog(
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("重命名分类") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("新名称", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onConfirm(name.trim()) }
            ) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

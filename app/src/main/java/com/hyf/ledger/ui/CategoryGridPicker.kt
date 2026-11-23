package com.hyf.ledger.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.hyf.ledger.data.CategoryRow
import com.hyf.ledger.ui.theme.BrandBlue
import com.hyf.ledger.ui.theme.TextPrimary

private data class PickerGroup(
    val key: String,
    val label: String,
    val iconToken: String,
    val entries: List<Pair<String?, CategoryRow>>
)

@Composable
fun CategoryGridPicker(
    leaves: List<Pair<String?, CategoryRow>>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
    direction: String? = null
) {
    // Income and expense categories are separate trees.  Keep this guard in
    // the picker as a second line of defence so every caller gets the same
    // isolation even if it passes the full category list.
    val visibleLeaves = remember(leaves, direction) {
        val income = direction == "INCOME"
        leaves.filter { (parentId, category) ->
            val isIncome = parentId == "income" ||
                parentId.orEmpty().startsWith("income.") ||
                category.id.startsWith("income.")
            isIncome == income
        }
    }
    val groups = remember(visibleLeaves) {
        val categoryGroups = visibleLeaves
            .groupBy { it.first ?: it.second.id }
            .map { (key, entries) ->
                val label = entries.first().first ?: entries.first().second.name
                PickerGroup(key, label, categoryIconToken(key, label), entries)
            }
        listOf(PickerGroup("__none__", "未分类", "other.uncategorized", emptyList())) + categoryGroups
    }
    val selectedGroupKey = visibleLeaves
        .firstOrNull { it.second.id == selectedId }
        ?.let { it.first ?: it.second.id }
        ?: "__none__"
    var activeKey by remember(visibleLeaves, selectedId) { mutableStateOf(selectedGroupKey) }
    val activeGroup = groups.firstOrNull { it.key == activeKey } ?: groups.first()

    Column(
        modifier
            .fillMaxWidth()
            .background(Color(0xFFF7F7F8), RoundedCornerShape(16.dp))
            .padding(vertical = 10.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            groups.forEach { group ->
                CategoryGridItem(
                    label = group.label,
                    iconToken = group.iconToken,
                    categoryId = group.key,
                    selected = activeGroup.key == group.key,
                    compact = true,
                    modifier = Modifier.size(width = 76.dp, height = 78.dp),
                    onClick = {
                        activeKey = group.key
                        if (group.key == "__none__") onSelect(null)
                    }
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .background(Color(0xFFEFEFF1), RoundedCornerShape(16.dp))
                .padding(horizontal = 4.dp, vertical = 8.dp)
        ) {
            if (activeGroup.entries.isEmpty()) {
                CategoryGridItem(
                    label = "未分类",
                    iconToken = "other.uncategorized",
                    categoryId = "other.uncategorized",
                    selected = selectedId == null,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onSelect(null) }
                )
            } else {
                activeGroup.entries.chunked(5).forEach { rowEntries ->
                    Row(Modifier.fillMaxWidth()) {
                        rowEntries.forEach { (_, category) ->
                            CategoryGridItem(
                                label = category.name,
                                iconToken = categoryIconToken(category.id, category.name),
                                categoryId = category.id,
                                selected = selectedId == category.id,
                                modifier = Modifier.weight(1f),
                                onClick = { onSelect(category.id) }
                            )
                        }
                        repeat(5 - rowEntries.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryGridItem(
    label: String,
    iconToken: String,
    categoryId: String? = null,
    selected: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        modifier
            .clickable { onClick() }
            .padding(horizontal = 2.dp, vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(if (compact) 42.dp else 40.dp)
                .background(
                    if (selected) Color(0xFFF26B63) else Color(0xFFF8F8F9),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            CategoryGlyph(
                categoryId = iconToken,
                categoryName = label,
                tint = if (selected) Color.White else TextPrimary,
                size = if (compact) 22.dp else 20.dp,
                modifier = Modifier.size(if (compact) 22.dp else 20.dp)
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            fontSize = if (compact) 11.sp else 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) BrandBlue else TextPrimary,
            minLines = 1,
            maxLines = 2,
            lineHeight = 15.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

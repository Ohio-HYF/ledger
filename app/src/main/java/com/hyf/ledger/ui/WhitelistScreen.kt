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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyf.ledger.ui.theme.BrandBlue
import com.hyf.ledger.ui.theme.MutedGray
import com.hyf.ledger.ui.theme.TextPrimary
import com.hyf.ledger.util.Prefs
import com.hyf.ledger.util.Whitelist
import androidx.compose.ui.platform.LocalContext

@Composable
fun WhitelistScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    var candidates by remember { mutableStateOf<List<Triple<String, String, Int>>>(emptyList()) }
    var myWhitelist by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(version) {
        candidates = Prefs.candidateBanks(context, 30)
        myWhitelist = Prefs.userWhitelist(context)
    }

    val pending = candidates.filterNot { it.first in myWhitelist }

    AppBackground {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth(),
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
                    Spacer(Modifier.width(10.dp))
                    Text("白名单管理", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            item {
                Text(
                    "只有白名单里的应用通知会被处理。候补里的来源是「被挡下但内容像动账」的应用，点信任即加入。",
                    fontSize = 11.sp,
                    color = MutedGray,
                    lineHeight = 16.sp
                )
            }

            // ---------- 候补 ----------
            item {
                SectionTitle("候选来源", pending.size)
            }

            if (pending.isEmpty()) {
                item {
                    PlainCard {
                        Text("暂无候选。", fontSize = 12.sp, color = MutedGray)
                    }
                }
            } else {
                items(pending.size) { index ->
                    val (pkg, title, count) = pending[index]
                    PlainCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(pkg, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                                Spacer(Modifier.height(2.dp))
                                Text("$title · 被挡 $count 次", fontSize = 10.sp, color = MutedGray)
                            }
                            NeumorphButton(text = "信任", onClick = {
                                Prefs.addUserWhitelist(context, pkg)
                                version++
                            })
                        }
                    }
                }
            }

            // ---------- 自定义 ----------
            item {
                SectionTitle("我的白名单", myWhitelist.size)
            }

            if (myWhitelist.isEmpty()) {
                item {
                    PlainCard {
                        Text("还没有自定义来源。", fontSize = 12.sp, color = MutedGray)
                    }
                }
            } else {
                items(myWhitelist.size) { index ->
                    val pkg = myWhitelist.sorted()[index]
                    PlainCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(pkg, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    Whitelist.labelOf(pkg).takeIf { it != pkg } ?: "自定义来源",
                                    fontSize = 10.sp,
                                    color = MutedGray
                                )
                            }
                            Text(
                                "移除",
                                fontSize = 12.sp,
                                color = Color(0xFFD93F3F),
                                modifier = Modifier
                                    .clickable {
                                        Prefs.removeUserWhitelist(context, pkg)
                                        version++
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // ---------- 内置 ----------
            item {
                SectionTitle("内置来源", Whitelist.BUILTIN.size)
            }
            item {
                Text(
                    "随版本更新，不可移除。如果某家银行换了包名，旧条目会自动失效，不影响使用。",
                    fontSize = 10.sp,
                    color = MutedGray,
                    lineHeight = 15.sp
                )
            }
            items(Whitelist.BUILTIN.size) { index ->
                val (pkg, label) = Whitelist.BUILTIN[index]
                PlainCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
                            Spacer(Modifier.height(2.dp))
                            Text(pkg, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = MutedGray)
                        }
                        Text("内置", fontSize = 10.sp, color = MutedGray)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String, count: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        Text("$count", fontSize = 12.sp, color = MutedGray)
    }
}

@Composable
private fun PlainCard(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color.White, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        content()
    }
}

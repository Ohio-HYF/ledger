package com.hyf.ledger.ui

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.hyf.ledger.LedgerApp
import com.hyf.ledger.ui.theme.IncomeGreen
import com.hyf.ledger.ui.theme.MutedGray
import com.hyf.ledger.data.Ingest
import com.hyf.ledger.util.NotificationAccess
import com.hyf.ledger.util.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun SettingsScreen(
    refreshKey: Int,
    onExportCsv: () -> Unit,
    onShowRaw: () -> Unit,
    onManageCategories: () -> Unit,
    onRequestSms: () -> Unit,
    onOpenListenerSettings: () -> Unit,
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    var listenerGranted by remember { mutableStateOf(false) }
    var smsGranted by remember { mutableStateOf(false) }
    var connectedCount by remember { mutableStateOf(0) }
    var connectedAt by remember { mutableStateOf(0L) }
    var totalEvents by remember { mutableStateOf(0) }
    var totalTxns by remember { mutableStateOf(0) }
    var titles by remember { mutableStateOf<List<Triple<String, String, Int>>>(emptyList()) }
    var candidates by remember { mutableStateOf<List<Triple<String, String, Int>>>(emptyList()) }
    var myWhitelist by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var version by remember { mutableStateOf(refreshKey) }
    var replaying by remember { mutableStateOf(false) }
    var deduping by remember { mutableStateOf(false) }
    var dupCount by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(refreshKey, version) {
        withContext(Dispatchers.IO) {
            listenerGranted = NotificationAccess.isGranted(context)
            smsGranted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.READ_SMS
            ) == PackageManager.PERMISSION_GRANTED
            connectedCount = Prefs.connectCount(context)
            connectedAt = Prefs.connectedAt(context)
            totalEvents = LedgerApp.repo.totalCount()
            totalTxns = LedgerApp.txns.txnCount()
            titles = Prefs.titleStats(context, 12)
            candidates = Prefs.candidateBanks(context, 10)
            myWhitelist = Prefs.userWhitelist(context)
            dupCount = LedgerApp.txns.countDuplicates()
        }
    }

    val timeFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            PageHeader("设置", "让账本更贴合你的生活", onBack = onBack)
        }

        item {
            SectionCard("采集状态") {
                PermLine("通知使用权", listenerGranted) {
                    NeumorphButton("去开启", onClick = onOpenListenerSettings)
                }
                Spacer(Modifier.height(10.dp))
                PermLine("短信权限", smsGranted) {
                    NeumorphButton("去开启", onClick = onRequestSms)
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    if (connectedCount == 0) "监听服务：从未连上（可能被系统冻结）"
                    else "监听服务：已连接 $connectedCount 次，最近 ${timeFmt.format(Date(connectedAt))}",
                    fontSize = 11.sp,
                    color = if (connectedCount == 0) Color(0xFFEF6C00) else IncomeGreen
                )
                if (!listenerGranted) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "注意：要开的是「通知使用权」（读取别的 App 通知），不是给本 App 开通知。",
                        fontSize = 11.sp,
                        color = MutedGray,
                        lineHeight = 16.sp
                    )
                }
            }
        }

        item {
            SectionCard("数据") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeumorphButton("导出 CSV", modifier = Modifier.weight(1f), onClick = onExportCsv)
                    NeumorphButton("原始证据", modifier = Modifier.weight(1f), onClick = onShowRaw)
                }
                Spacer(Modifier.height(10.dp))
                Text("共 $totalTxns 笔账 · $totalEvents 条原始证据", fontSize = 11.sp, color = MutedGray)
                Spacer(Modifier.height(10.dp))
                NeumorphButton(
                    text = "分类管理",
                    onClick = onManageCategories,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                NeumorphButton(
                    text = if (replaying) "解析中…" else "重新解析未入账证据",
                    onClick = {
                        if (!replaying) {
                            replaying = true
                            scope.launch {
                                val n = withContext(Dispatchers.IO) { Ingest.replayUnparsed() }
                                replaying = false
                                Toast.makeText(context, "已补回 $n 笔", Toast.LENGTH_SHORT).show()
                                version++
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                NeumorphButton(
                    text = if (dupCount > 0) "合并重复账（$dupCount 组）" else "没有重复账",
                    onClick = {
                        if (dupCount > 0 && !deduping) {
                            deduping = true
                            scope.launch {
                                val n = withContext(Dispatchers.IO) {
                                    LedgerApp.txns.mergeDuplicates()
                                }
                                deduping = false
                                Toast.makeText(context, "已合并 $n 组", Toast.LENGTH_SHORT).show()
                                version++
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { showClearConfirm = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("清空全部数据", fontSize = 13.sp, color = Color(0xFFC62828))
                }
            }
        }

        item {
            SectionCard("通知标题分布（诊断）") {
                Text(
                    "微信/支付宝改标题会让识别失效。这里列出实际抓到的标题，异常时可据此调整规则。",
                    fontSize = 11.sp,
                    color = MutedGray,
                    lineHeight = 16.sp
                )
                Spacer(Modifier.height(8.dp))
                if (titles.isEmpty()) {
                    Text("暂无数据", fontSize = 11.sp, color = MutedGray)
                } else {
                    titles.forEach { (pkg, title, count) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "$pkg · $title",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.weight(1f)
                            )
                            Text("×$count", fontSize = 11.sp, color = MutedGray)
                            Spacer(Modifier.width(4.dp))
                        }
                    }
                }
            }
        }

        item {
            SectionCard("白名单候补") {
                Text(
                    "这些应用的包名不在白名单里，但消息内容像银行动账，已被挡下。" +
                        "点「信任」即可加入白名单，立刻生效，无需重新安装。",
                    fontSize = 11.sp,
                    color = MutedGray,
                    lineHeight = 16.sp
                )
                Spacer(Modifier.height(10.dp))

                val pending = candidates.filterNot { it.first in myWhitelist }
                if (pending.isEmpty()) {
                    Text("暂无待确认的来源。", fontSize = 11.sp, color = MutedGray)
                } else {
                    pending.forEach { (pkg, title, count) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    pkg,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    "$title · ×$count",
                                    fontSize = 10.sp,
                                    color = MutedGray
                                )
                            }
                            NeumorphButton(
                                text = "信任",
                                onClick = {
                                    Prefs.addUserWhitelist(context, pkg)
                                    version++
                                }
                            )
                        }
                    }
                }

                if (myWhitelist.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text("自定义白名单", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    myWhitelist.sorted().forEach { pkg ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                pkg,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "移除",
                                fontSize = 11.sp,
                                color = Color(0xFFC62828),
                                modifier = Modifier
                                    .clickable {
                                        Prefs.removeUserWhitelist(context, pkg)
                                        version++
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionCard("关于") {
                Text("悄记 v1.4.2", fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                Text("数据全部存在本机，不联网、不上传", fontSize = 11.sp, color = MutedGray)
                Spacer(Modifier.height(4.dp))
                Text("微信零钱支付因微信不推送系统通知，无法自动记录", fontSize = 11.sp, color = MutedGray)
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("清空全部数据？") },
            text = { Text("账目和原始证据都会被删除，无法恢复。建议先导出 CSV。") },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    LedgerApp.txns.clearAll()
                    Prefs.clearTitleStats(context)
                    version++
                }) { Text("确认清空", color = Color(0xFFC62828)) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    NeumorphCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(16.dp)
    ) {
        Column {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun PermLine(name: String, granted: Boolean, action: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.layout.Box(
                Modifier
                    .background(
                        if (granted) IncomeGreen else Color(0xFFC62828),
                        RoundedCornerShape(4.dp)
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    if (granted) "已开启" else "未开启",
                    color = Color.White,
                    fontSize = 10.sp
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(name, fontSize = 14.sp)
        }
        if (!granted) action() else Text("", fontSize = 1.sp)
    }
}

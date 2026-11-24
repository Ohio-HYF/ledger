package com.hyf.ledger.ui

import android.Manifest
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyf.ledger.LedgerApp
import com.hyf.ledger.data.CsvExporter
import com.hyf.ledger.data.TxnRow
import com.hyf.ledger.util.NotificationAccess
import com.hyf.ledger.ui.theme.BrandBlue
import com.hyf.ledger.ui.theme.MutedGray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth

private data class Tab(val icon: String, val label: String)

private val TABS = listOf(
    Tab("⌁", "账本"),
    Tab("◉", "资产"),
    Tab("◒", "统计")
)

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var tab by remember { mutableIntStateOf(0) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<TxnRow?>(null) }
    var rawMode by remember { mutableStateOf(false) }
    var categoryMode by remember { mutableStateOf(false) }
    var whitelistMode by remember { mutableStateOf(false) }
    var showManual by remember { mutableStateOf(false) }
    var settingsMode by remember { mutableStateOf(false) }
    var calendarMode by remember { mutableStateOf(false) }
    var calendarInitialMonth by remember { mutableStateOf(YearMonth.now()) }

    BackHandler(
        enabled = rawMode || categoryMode || whitelistMode || settingsMode || calendarMode || showManual || editing != null || tab != 0
    ) {
        when {
            rawMode -> rawMode = false
            categoryMode -> categoryMode = false
            whitelistMode -> whitelistMode = false
            showManual -> showManual = false
            editing != null -> editing = null
            calendarMode -> calendarMode = false
            settingsMode -> settingsMode = false
            else -> tab = 0
        }
    }

    // 导出 CSV
    var pendingCsv by remember { mutableStateOf("") }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { os ->
                            os.write(pendingCsv.toByteArray(Charsets.UTF_8))
                        }
                    }.isSuccess
                }
                Toast.makeText(
                    context,
                    if (ok) "已导出" else "导出失败",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    // 短信权限
    val smsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshKey++ }

    val openListenerSettings: () -> Unit = {
        if (!NotificationAccess.openSettings(context)) {
            Toast.makeText(
                context,
                "没找到系统页面，请手动进入：设置 → 应用与权限 → 特殊应用权限 → 通知使用权",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val settingsContent: @Composable () -> Unit = {
        SettingsScreen(
            refreshKey = refreshKey,
            onExportCsv = {
                scope.launch {
                    pendingCsv = withContext(Dispatchers.IO) {
                        CsvExporter.build(LedgerApp.txns.txnsBetween(0, Long.MAX_VALUE, 5000))
                    }
                    exportLauncher.launch(CsvExporter.suggestedFileName("${YearMonth.now()}"))
                }
            },
            onShowRaw = { rawMode = true },
            onManageCategories = { categoryMode = true },
            onManageWhitelist = { whitelistMode = true },
            onRequestSms = {
                smsLauncher.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
            },
            onOpenListenerSettings = openListenerSettings,
            onBack = { settingsMode = false }
        )
    }

    if (rawMode) {
        AppBackground {
            RawScreen(refreshKey) { rawMode = false }
        }
        return
    }

    if (whitelistMode) {
        WhitelistScreen { whitelistMode = false }
        return
    }

    if (categoryMode) {
        AppBackground {
            CategoryManageScreen {
                categoryMode = false
                refreshKey++
            }
        }
        return
    }

    if (calendarMode) {
        AppBackground {
            CalendarScreen(
                refreshKey = refreshKey,
                initialMonth = calendarInitialMonth,
                onBack = { calendarMode = false },
                onEdit = { editing = it }
            )
        }
        editing?.let { txn ->
            TxnEditDialog(
                txn = txn,
                onDismiss = { editing = null },
                onChanged = { refreshKey++ }
            )
        }
        return
    }

    if (settingsMode) {
        AppBackground(Modifier.padding(bottom = 0.dp)) {
            settingsContent()
        }
        return
    }

    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color.White)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TABS.forEachIndexed { index, item ->
                    val selected = tab == index
                    Column(
                        Modifier
                            .weight(1f)
                            .background(
                                if (selected) Color(0xFFF0F0F2) else Color.Transparent,
                                RoundedCornerShape(24.dp)
                            )
                            .clickable { tab = index }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            item.icon,
                            fontSize = 20.sp,
                            color = if (selected) BrandBlue else MutedGray,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            item.label,
                            fontSize = 10.sp,
                            color = if (selected) BrandBlue else MutedGray,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (tab == 0) {
                Box(
                    Modifier
                        .size(58.dp)
                        .shadow(8.dp, CircleShape, clip = false)
                        .background(Color.White, CircleShape)
                        .clickable { showManual = true },
                    contentAlignment = Alignment.Center
                ) {
                    Text("＋", color = Color.Black, fontSize = 32.sp, fontWeight = FontWeight.Light)
                }
            }
        }
    ) { padding ->
        AppBackground(Modifier.padding(padding)) {
            when (tab) {
                0 -> LedgerScreen(
                    refreshKey = refreshKey,
                    onEdit = { editing = it },
                    onOpenSettings = { settingsMode = true },
                    onOpenCalendar = { month ->
                        calendarInitialMonth = month
                        calendarMode = true
                    }
                )
                1 -> AssetsScreen(refreshKey) { settingsMode = true }
                else -> StatsScreen(refreshKey) { settingsMode = true }
            }
        }
    }

    if (showManual) {
        ManualEntryDialog(
            onDismiss = { showManual = false },
            onSaved = { refreshKey++ }
        )
    }

    editing?.let { txn ->
        TxnEditDialog(
            txn = txn,
            onDismiss = { editing = null },
            onChanged = { refreshKey++ }
        )
    }
}

package com.hyf.ledger.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.hyf.ledger.ui.theme.LedgerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // targetSdk 35 在 Android 15 上强制边到边，这里显式开启，
        // 避免老系统行为不一致
        enableEdgeToEdge()

        setContent {
            LedgerTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    // 统一在根部消费系统栏 insets：
                    // 二级页（设置/分类管理/原始证据/日历）没有 Scaffold，
                    // 不在这层加 padding 就会顶到状态栏下面。
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                    ) {
                        AppRoot()
                    }
                }
            }
        }
    }
}

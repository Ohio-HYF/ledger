package com.hyf.ledger.data

import android.util.Log
import com.hyf.ledger.LedgerApp

/**
 * 采集入口：先落证据，再尝试解析并入账。
 *
 * 顺序不能反 —— 解析失败也必须保留原文，否则规则改进后无法重放。
 */
object Ingest {

    fun onEvent(event: EventRecord) {
        val repo = LedgerApp.repo
        // 幂等：同内容同分钟重复投递直接丢掉
        if (!repo.insert(event)) return

        val parsed = Parser.parse(event.body, event.title)
        if (parsed == null) {
            Log.d(
                LedgerApp.TAG,
                "PARSE skip (no amount): ${event.body.orEmpty().take(60).replace("\n", " ")}"
            )
            return
        }
        attach(event, parsed)
    }

    /** 只做解析入账，不重复落证据；供重放使用 */
    fun attach(event: EventRecord, parsed: Parser.Parsed) {
        val id = runCatching {
            LedgerApp.txns.attach(event, parsed, channelOf(event))
        }.onFailure {
            Log.e(LedgerApp.TAG, "attach txn failed", it)
        }.getOrNull()

        if (id == null) {
            Log.e(LedgerApp.TAG, "attach produced no txn for event ${event.id.take(8)}")
        }
    }

    /**
     * 重放：把 `event` 里还没入账的证据重新解析一遍。
     * 用于两件事：①修了 FK/规则后补回丢失的账 ②规则升级后重算
     */
    fun replayUnparsed(limit: Int = 500): Int {
        val events = LedgerApp.repo.unparsed(limit)
        var recovered = 0
        events.forEach { e ->
            val parsed = Parser.parse(e.body, e.title) ?: return@forEach
            val id = runCatching {
                LedgerApp.txns.attach(e, parsed, channelOf(e))
            }.getOrNull()
            if (id != null) recovered++
        }
        Log.i(LedgerApp.TAG, "REPLAY scanned=${events.size} recovered=$recovered")
        return recovered
    }

    fun channelOf(event: EventRecord): String = when {
        event.source == "SMS" -> "BANK_SMS"
        event.packageName == EventRepository.WECHAT_PKG -> "WECHAT"
        event.packageName == EventRepository.ALIPAY_PKG -> "ALIPAY"
        else -> "BANK_PUSH"
    }
}

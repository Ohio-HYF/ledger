package com.hyf.ledger.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * CSV 导出。
 *
 * 两个关键点：
 * 1. 必须以 UTF-8 BOM 开头，否则 Excel 打开中文全是乱码
 * 2. 金额用"元"且带符号，不要在 Excel 里还要自己除 100
 */
object CsvExporter {

    private const val BOM = "\uFEFF"

    private val HEADER = listOf(
        "txn_id", "occurred_at", "date", "time", "amount", "currency",
        "direction", "kind", "category", "platform", "merchant",
        "channel", "account", "evidence", "note"
    )

    fun build(rows: List<TxnRow>): String {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.getDefault())

        val sb = StringBuilder(BOM)
        sb.append(HEADER.joinToString(",")).append("\r\n")

        for (r in rows) {
            val d = Date(r.occurredAt)
            val fields = listOf(
                r.id,
                isoFmt.format(d),
                dateFmt.format(d),
                timeFmt.format(d),
                "%.2f".format(r.amountCents / 100.0),
                "CNY",
                r.direction,
                r.kind,
                r.categoryName ?: "未分类",
                r.platformName ?: "",
                r.merchant ?: "",
                channelLabel(r.channel),
                r.account ?: "",
                r.evidenceCount.toString(),
                ""
            )
            sb.append(fields.joinToString(",") { escape(it) }).append("\r\n")
        }
        return sb.toString()
    }

    fun suggestedFileName(yearMonth: String): String = "记账-$yearMonth.csv"

    private fun channelLabel(channel: String): String = when (channel) {
        "BANK_SMS" -> "银行短信"
        "BANK_PUSH" -> "银行推送"
        "ALIPAY" -> "支付宝"
        "WECHAT" -> "微信"
        "MANUAL" -> "手动"
        else -> channel
    }

    /** RFC 4180：含逗号/引号/换行的字段用双引号包起来，内部引号翻倍 */
    private fun escape(value: String): String {
        val needQuote = value.contains(',') || value.contains('"') ||
            value.contains('\n') || value.contains('\r')
        return if (needQuote) "\"" + value.replace("\"", "\"\"") + "\"" else value
    }
}

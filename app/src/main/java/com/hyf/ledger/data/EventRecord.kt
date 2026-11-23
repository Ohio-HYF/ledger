package com.hyf.ledger.data

/** 原始采集事件。只追加，解析层从它推导交易。 */
data class EventRecord(
    val id: String,
    val source: String,          // NOTIFICATION / SMS
    val packageName: String?,
    val sender: String?,
    val title: String?,
    val body: String?,
    val receivedAt: Long,
    val parsed: Boolean = false
)

/** 通道自检结果，用于验证"微信通知是否带金额"（决策项 B1）。 */
data class ChannelHealth(
    val channel: String,
    val total: Int,
    val withAmount: Int
) {
    val ratio: Float get() = if (total == 0) 0f else withAmount.toFloat() / total
    val healthy: Boolean get() = total > 0 && ratio >= 0.8f
}

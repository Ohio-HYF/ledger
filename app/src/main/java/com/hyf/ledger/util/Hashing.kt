package com.hyf.ledger.util

import java.security.MessageDigest

object Hashing {

    /**
     * 事件主键：同一来源、同一内容、同一分钟视为同一条。
     * 用分钟粒度而不是秒，是为了吸收通知重投递造成的重复。
     */
    fun eventId(
        source: String,
        packageName: String?,
        sender: String?,
        title: String?,
        body: String?,
        timestamp: Long
    ): String {
        val minute = timestamp / 60_000L
        val raw = listOf(
            source,
            packageName.orEmpty(),
            sender.orEmpty(),
            title.orEmpty(),
            body.orEmpty(),
            minute.toString()
        ).joinToString("|")
        return sha1(raw)
    }

    private fun sha1(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            if (v < 0x10) sb.append('0')
            sb.append(Integer.toHexString(v))
        }
        return sb.toString()
    }
}

package com.hyf.ledger.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.hyf.ledger.LedgerApp

class EventRepository(context: Context) {

    private val helper = LedgerDb.get(context)

    private val db: SQLiteDatabase
        get() = helper.writableDatabase

    /** 幂等写入：同一份内容在同一分钟内重复投递会被忽略。 */
    fun insert(event: EventRecord): Boolean {
        val cv = ContentValues().apply {
            put("id", event.id)
            put("source", event.source)
            put("package_name", event.packageName)
            put("sender", event.sender)
            put("title", event.title)
            put("body", event.body)
            put("received_at", event.receivedAt)
            put("parsed", if (event.parsed) 1 else 0)
        }
        return try {
            db.insertWithOnConflict("event", null, cv, SQLiteDatabase.CONFLICT_IGNORE) != -1L
        } catch (e: Exception) {
            Log.e(LedgerApp.TAG, "insert event failed", e)
            false
        }
    }

    fun recent(limit: Int = 200): List<EventRecord> {
        val out = ArrayList<EventRecord>(limit)
        db.rawQuery(
            "SELECT id,source,package_name,sender,title,body,received_at,parsed " +
                "FROM event ORDER BY received_at DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out += EventRecord(
                    id = c.getString(0),
                    source = c.getString(1),
                    packageName = c.getString(2),
                    sender = c.getString(3),
                    title = c.getString(4),
                    body = c.getString(5),
                    receivedAt = c.getLong(6),
                    parsed = c.getInt(7) == 1
                )
            }
        }
        return out
    }

    fun totalCount(): Int = scalar("SELECT COUNT(*) FROM event")

    fun todayCount(): Int {
        // 本地时区的今天 00:00，不能用 epoch 除法（那是 UTC 零点）
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        return scalar(
            "SELECT COUNT(*) FROM event WHERE received_at >= ?",
            arrayOf(cal.timeInMillis.toString())
        )
    }

    fun countBySource(source: String): Int =
        scalar("SELECT COUNT(*) FROM event WHERE source = ?", arrayOf(source))

    fun countByPackage(pkg: String): Int =
        scalar("SELECT COUNT(*) FROM event WHERE package_name = ?", arrayOf(pkg))

    /** 解析过但没成功入账的证据（parsed=0 或 txn_id 为空），供重放 */
    fun unparsed(limit: Int = 500): List<EventRecord> {
        val out = ArrayList<EventRecord>()
        db.rawQuery(
            "SELECT id,source,package_name,sender,title,body,received_at,parsed FROM event " +
                "WHERE txn_id IS NULL ORDER BY received_at ASC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out += EventRecord(
                    id = c.getString(0),
                    source = c.getString(1),
                    packageName = c.getString(2),
                    sender = c.getString(3),
                    title = c.getString(4),
                    body = c.getString(5),
                    receivedAt = c.getLong(6),
                    parsed = c.getInt(7) == 1
                )
            }
        }
        return out
    }

    /**
     * 通道自检：该来源最近 N 条里有几条带金额。
     * 用来验证微信"通知显示消息详情"是否开启（B1）。
     */
    fun channelHealth(channel: Channel, sample: Int = 100): ChannelHealth {
        val where = when (channel) {
            Channel.WECHAT, Channel.ALIPAY -> "package_name = ?"
            Channel.BANK_SMS -> "source = 'SMS'"
            else -> "1 = 0"
        }
        val arg = when (channel) {
            Channel.WECHAT -> WECHAT_PKG
            Channel.ALIPAY -> ALIPAY_PKG
            else -> null
        }
        val rows = ArrayList<String>(sample)
        val args = if (arg != null) arrayOf(arg, sample.toString()) else arrayOf(sample.toString())
        db.rawQuery(
            "SELECT COALESCE(body,'') || ' ' || COALESCE(title,'') FROM event " +
                "WHERE $where ORDER BY received_at DESC LIMIT ?",
            args
        ).use { c -> while (c.moveToNext()) rows += c.getString(0) }

        val withAmount = rows.count { MONEY_RE.containsMatchIn(it) }
        return ChannelHealth(channel.label, rows.size, withAmount)
    }

    private fun scalar(sql: String, args: Array<String>? = null): Int {
        db.rawQuery(sql, args).use { c -> return if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    companion object {
        const val WECHAT_PKG = "com.tencent.mm"
        const val ALIPAY_PKG = "com.eg.android.AlipayGphone"

        private val MONEY_RE = Regex("""[¥￥]\s*\d+(?:\.\d+)?|\d+(?:\.\d+)?\s*元""")
    }
}

enum class Channel(val label: String) {
    WECHAT("微信"),
    ALIPAY("支付宝"),
    BANK_SMS("银行短信"),
    UNKNOWN("其他")
}

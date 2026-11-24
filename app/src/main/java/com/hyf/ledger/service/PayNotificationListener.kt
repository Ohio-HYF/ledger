package com.hyf.ledger.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.hyf.ledger.LedgerApp
import com.hyf.ledger.data.EventRecord
import com.hyf.ledger.data.Ingest
import com.hyf.ledger.data.PaymentFilter
import com.hyf.ledger.util.Hashing
import com.hyf.ledger.util.Prefs

/**
 * 支付通知采集器。
 *
 * 设计原则：这一层**只负责把原文存下来**，不做金额/商户解析。
 * 解析是解析层的事，规则改了可以对 event 表重放，不会丢历史。
 *
 * 诊断：所有通知都会打一条 LedgerSniff 日志（只有包名和标题），
 * 用于在不确定包名时反查真实来源：
 *   adb logcat -s LedgerSniff
 */
class PayNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        Prefs.markConnected(this)
        Log.i(TAG, "notification listener CONNECTED, count=${Prefs.connectCount(this)}")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Prefs.markDisconnected(this)
        Log.w(TAG, "notification listener DISCONNECTED")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val n = sbn ?: return
        val pkg = n.packageName ?: return
        if (pkg == packageName) return
        if (pkg in DENY) return

        val extras = n.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.joinToString("\n") { it.toString() }

        // 全量嗅探：白名单外的也记一条，只记包名和标题，用来定位真实包名
        Log.i(TAG_SNIFF, "[$pkg] ${title.orEmpty()} | ${(bigText ?: text).orEmpty().take(60)}")
        // 标题分布落盘，供界面反查（微信/支付宝标题会随版本变）
        Prefs.recordTitle(this, pkg, title)

        // bigText 通常最完整，放前面；其余去重后拼接
        val body = listOfNotNull(bigText, text, lines, subText)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString("\n")

        if (title.isNullOrBlank() && body.isBlank()) return

        val watched = pkg in WATCHED
        // 白名单外的包也收：只要正文是"卡尾号 + 动账动词 + 金额"的银行推送。
        // 各家银行 App 包名经常变，靠特征识别比维护包名清单可靠。
        if (!watched && !PaymentFilter.isBankPush(body)) {
            // 看起来像银行消息却没被收下，留一条痕迹便于排查
            if (BANK_ISH.containsMatchIn(body)) {
                Log.w(TAG, "BANKISH-DROP [$pkg] ${body.take(60).replace("\n", " ")}")
            }
            return
        }

        // 入口认人：微信/支付宝里绝大多数通知是聊天和营销，不是支付
        if (watched && !PaymentFilter.isCandidate(pkg, title, body)) {
            Log.d(TAG, "FILTERED [$pkg] ${title.orEmpty()} | ${body.take(40).replace("\n", " ")}")
            return
        }

        val ts = if (n.postTime > 0) n.postTime else System.currentTimeMillis()
        val id = Hashing.eventId("NOTIFICATION", pkg, null, title, body, ts)

        Ingest.onEvent(
            EventRecord(
                id = id,
                source = "NOTIFICATION",
                packageName = pkg,
                sender = null,
                title = title,
                body = body,
                receivedAt = ts
            )
        )
        Log.i(TAG, "NOTI [$pkg] ${title.orEmpty()} | ${body.replace("\n", " ⏎ ")}")
    }

    companion object {
        private const val TAG = "Ledger"
        private const val TAG_SNIFF = "LedgerSniff"

        private val BANK_ISH = Regex("""银行|账户|尾号|卡号|动账""")

        // 明确跳过的来源：
        // 短信 App 会为银行短信再发一条通知，与短信通道重复；
        // 且非银行短信（运营商等）也会从这里冒出来。
        private val DENY = setOf(
            "com.android.mms.service",
            "com.android.messaging",
            "com.google.android.apps.messaging"
        )

        private val WATCHED = setOf(
            // 微信支付（服务通知）
            "com.tencent.mm",
            // 支付宝（支付助手）
            "com.eg.android.AlipayGphone",

            // 银行 App：这里只是"直通白名单"，包名不对也无妨 ——
            // 白名单外的包若满足"卡尾号 + 动账动词 + 金额"同样会被收下。
            "com.icbc",                            // 工商银行
            "com.icbc.im",                         // 工银e生活
            "cmb.pb",                              // 招商银行（实测包名，非 com.cmbchina.*）
            "com.cmbchina.ccd.pluto.cmbActivity",  // 招商银行（旧版，保留兜底）
            "com.cmbchina.pocketbank",             // 掌上生活
            "com.chinamworld.main",                // 中国银行
            "com.chinamworld.bocmbci",             // 中国银行
            "com.ccb.longjiLife",                  // 建设银行
            "com.android.bankabc",                 // 农业银行
            "com.bankcomm.Bankcomm"                // 交通银行
        )
    }
}

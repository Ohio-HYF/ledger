package com.hyf.ledger.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.hyf.ledger.LedgerApp
import com.hyf.ledger.data.EventRecord
import com.hyf.ledger.data.Ingest
import com.hyf.ledger.util.BankSenders
import com.hyf.ledger.util.Hashing

/**
 * 银行动账短信采集。
 *
 * 只存"像交易"的短信：发件人像银行 + 正文同时含金额和动账动词。
 * 营销短信在入口就挡掉，避免污染 event 表。
 */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (messages.isEmpty()) return

        val sender = messages.firstOrNull()?.originatingAddress
        // 多段短信要拼起来，否则金额可能被截断
        val body = messages.joinToString(separator = "") { it.messageBody.orEmpty() }

        if (!BankSenders.isBankNumber(sender)) return
        if (!BankSenders.looksLikeTransaction(body)) {
            Log.d(LedgerApp.TAG, "SMS skipped (not a transaction): $sender")
            return
        }

        val ts = messages.firstOrNull()?.timestampMillis
            ?.takeIf { it > 0 } ?: System.currentTimeMillis()
        val id = Hashing.eventId("SMS", null, sender, null, body, ts)

        Ingest.onEvent(
            EventRecord(
                id = id,
                source = "SMS",
                packageName = null,
                sender = sender,
                title = null,
                body = body,
                receivedAt = ts
            )
        )
        Log.i(LedgerApp.TAG, "SMS [$sender] ${body.replace("\n", " ⏎ ")}")
    }
}

package com.hyf.ledger.data

/**
 * 判断一条通知是不是"支付通知"。
 *
 * 只按包名白名单是不够的 —— 微信包名下全是聊天消息，
 * 朋友发一句"我转你23.00元"就会被当成支付记一笔。
 *
 * 判断依据（按可靠性排序）：
 * 1. 通知标题就是支付服务本身的名字
 *    微信：「微信支付」「微信收款助手」（普通聊天标题是好友昵称）
 *    支付宝：「交易提醒」「退款提醒」
 * 2. 正文出现"微信支付凭证"这种只可能来自支付服务的字符串
 * 3. 兜底：支付宝标题为"支付宝/支付助手"且正文有支付语境
 */
object PaymentFilter {

    /** 支付语境词，正文必须沾一个 */
    private val PAY_HINT = Regex(
        """付款|支付成功|已支付|支付|消费|扣款|收款|到账|退款|交易|缴费|转账"""
    )

    /** 微信支付侧的通知标题（服务号名） */
    private val WECHAT_TITLES = listOf("微信支付", "微信收款助手")

    /** 支付宝侧的通知标题 */
    private val ALIPAY_TITLES = listOf("交易提醒", "退款提醒")

    /** 只可能来自支付服务的正文字符串 */
    private const val WECHAT_VOUCHER = "微信支付凭证"

    fun isCandidate(packageName: String, title: String?, body: String?): Boolean {
        val t = title.orEmpty()
        val b = body.orEmpty()
        return when (packageName) {
            WECHAT -> isWechatPayment(t, b)
            ALIPAY -> isAlipayPayment(t, b)
            // 银行 App 推送本身都是动账类，放行，交给解析层判断金额
            else -> true
        }
    }

    private fun isWechatPayment(title: String, body: String): Boolean {
        val byTitle = WECHAT_TITLES.any { title.contains(it) }
        // "微信支付凭证"这个串普通聊天不会出现，可作硬信号
        val byVoucher = body.contains(WECHAT_VOUCHER)
        if (!byTitle && !byVoucher) return false
        return PAY_HINT.containsMatchIn(body) || byVoucher
    }

    private fun isAlipayPayment(title: String, body: String): Boolean {
        // 标题或正文出现"交易提醒/退款提醒"即认定
        val byTag = ALIPAY_TITLES.any { title.contains(it) || body.contains(it) }
        if (byTag) return true

        // 兜底：部分版本标题就是"支付宝"，靠支付语境判断
        val fromAlipay = title.contains("支付宝") || title.contains("支付助手")
        return fromAlipay && PAY_HINT.containsMatchIn(body)
    }

    const val WECHAT = "com.tencent.mm"
    const val ALIPAY = "com.eg.android.AlipayGphone"
}

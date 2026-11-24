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

    /**
     * 所有通知的统一内容校验。
     *
     * 微信/支付宝走标题识别；**其余包（含银行白名单）一律走内容特征**。
     * 白名单不再决定"收不收"，只用于标记来源可信度 ——
     * 否则同一家银行，包名在名单里就宽松、不在就严格，标准是反的。
     */
    fun isCandidate(packageName: String, title: String?, body: String?): Boolean {
        val t = title.orEmpty()
        val b = body.orEmpty()
        return when (packageName) {
            WECHAT -> isWechatPayment(t, b)
            ALIPAY -> isAlipayPayment(t, b)
            else -> isBankPush(b)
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

    /**
     * 银行 App 推送的通用特征，不依赖包名：
     *
     * 尾号9338卡11月23日21:56支出(充值财付通-微信红包)9.99元
     *
     * 命中的是「卡尾号 + 动账动词 + 金额」三要素，
     * 这样工行、招行乃至任何一家银行换包名都能收到。
     */
    /**
     * 按标点切段，丢掉纯营销段落，返回剩下的文本。
     * 采集和解析都用它：否则营销段里的金额会在解析阶段被重新捡起来。
     */
    fun cleanMarketing(text: String): String =
        SEGMENT_SPLIT.split(text)
            .filter { it.isNotBlank() }
            .filterNot { MARKETING_MARK.containsMatchIn(it) }
            .joinToString(" ")
            .trim()

    fun isBankPush(body: String?): Boolean {
        val b = body.orEmpty()
        if (b.isBlank()) return false

        // 只丢掉「纯营销」的那几段，而不是整条否决。
        // 否则「…消费23.00元。新户还可领取立减金」这种带促销尾巴的动账会被漏记。
        val cleaned = cleanMarketing(b)
        if (cleaned.isBlank()) return false
        if (!CARD_MARK.containsMatchIn(cleaned)) return false
        // 不要求必须带金额：通知常被系统截断成「…发生快捷支付扣款，…」，
        // 先收下证据，金额缺失时解析层自然跳过，也不会有假账。
        return ACTION_WORD.containsMatchIn(cleaned)
    }

    // 账户/卡尾号必须恰好 4 位且后面不再接数字：
    // 否则「账户138****1234」这类手机号会被误判成银行卡
    private val CARD_MARK = Regex("""(?:尾号|卡号|账户)\s*\d{4}(?!\d)""")

    private val ACTION_WORD = Regex(
        """支出|消费|扣款|入账|存入|转入|转出|取现|收入|到账|还款|退款|缴费"""
    )

    private val AMOUNT_MARK = Regex("""[\d,]+\.\d{1,2}\s*元|[¥￥]\s*[\d,]+""")

    // 注意：不能含"点击" —— 银行推送常带"请点击查看详情"，会被误杀
    /// 段落切分：句号、感叹号、问号、分号、逗号、顿号、换行
    private val SEGMENT_SPLIT = Regex("""[。！？；;，,、\n\r]""")

    private val MARKETING_MARK = Regex(
        """领券|领取|优惠券|立减|满减|抽奖|积分|秒杀|免单|限时|返现|代金券"""
    )

    const val WECHAT = "com.tencent.mm"
    const val ALIPAY = "com.eg.android.AlipayGphone"
}

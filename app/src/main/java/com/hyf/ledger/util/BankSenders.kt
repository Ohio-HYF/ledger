package com.hyf.ledger.util

/**
 * 银行短信判定。
 * 两个条件必须同时满足才入库，避免把营销短信记成交易。
 */
object BankSenders {

    /** 常见银行客服号 */
    private val NUMBERS = setOf(
        "95555", // 招商
        "95588", // 工商
        "95566", // 中国银行
        "95533", // 建设
        "95599", // 农业
        "95559", // 交通
        "95568", // 民生
        "95595", // 光大
        "95561", // 兴业
        "95508", // 广发
        "95511", // 平安
        "95558", // 中信
        "95577", // 华夏
        "95580"  // 邮储
    )

    private val BANK_NAMES = listOf(
        "招商银行", "工商银行", "中国银行", "建设银行", "农业银行", "交通银行",
        "邮储银行", "中信银行", "民生银行", "兴业银行", "光大银行", "平安银行", "浦发银行"
    )

    /** 金额：至少带两位小数，避免把"满100元减20"之类的营销文案误判 */
    private val AMOUNT = Regex("""(?:人民币|RMB|CNY|¥|￥)?\s*[\d,]+\.\d{2}\s*(?:元)?""")

    /** 动账动词 */
    private val VERBS = listOf(
        "消费", "支出", "扣款", "取现", "转出", "转入", "退款", "存入",
        "支付", "转账", "汇款", "代扣", "缴费", "还款",
        "入账", "到账", "汇入", "收入", "工资", "利息"
    )

    fun normalize(sender: String?): String {
        if (sender.isNullOrBlank()) return ""
        return sender.replace("+86", "").replace(" ", "").replace("-", "").trim()
    }

    fun isBankNumber(sender: String?): Boolean {
        val s = normalize(sender)
        if (s.isEmpty()) return false
        if (s in NUMBERS) return true
        if (s.length >= 5 && s.take(5) in NUMBERS) return true
        // 106 通道短信里常带银行签名
        return BANK_NAMES.any { s.contains(it) }
    }

    /** 正文外观：金额 + 动账动词，缺一不可 */
    fun looksLikeTransaction(body: String?): Boolean {
        if (body.isNullOrBlank()) return false
        if (!AMOUNT.containsMatchIn(body)) return false
        return VERBS.any { body.contains(it) }
    }
}

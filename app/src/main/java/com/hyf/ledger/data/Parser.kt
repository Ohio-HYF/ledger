package com.hyf.ledger.data

/**
 * 从原始文本里抽字段。
 *
 * 两个坑必须处理：
 * 1. 广告尾巴（"点击领1元话费券"）里的数字不能被当成金额
 * 2. 商户名要尽量干净，分类只信它，不信正文
 */
object Parser {

    data class Parsed(
        val amountCents: Long,
        val isRefund: Boolean,
        val last4: String?,
        val merchant: String?
    )

    /** 贪心抓所有"像金额"的片段，再打分挑最优，避免被广告文案带偏 */
    private val AMT_ANY = Regex("""([¥￥])?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*(元)?""")

    /** 广告/权益类后缀：紧跟数字出现就不是金额 */
    private val AMT_NOISE = Regex("""^\s*(?:话费券|红包|优惠|折|积分|返现|立减|券|元券|代金券)""")

    /** 金额前的支付语境，加分用 */
    private val AMT_CONTEXT = Regex(
        """(?:付款|支付|消费|扣款|收款|实付|金额|转账|退款|缴费|""".trimIndent() +
            """入账|存入|转入|到账|汇入|收入|工资|奖金|利息|退款)[^\n\d]{0,12}$"""
    )

    private val LAST4_PATTERNS = listOf(
        Regex("""尾号\s*(\d{4})"""),
        Regex("""账户\s*(\d{4})"""),
        Regex("""卡号\s*(\d{4})"""),
        Regex("""\*{2,}\s*(\d{4})"""),
        Regex("""\((\d{4})\)""")
    )

    private val REFUND_WORDS = Regex("""退款|退货|冲正|撤销|已退回|已退""")

    /** 银行动账文案的卡标识与动账动词，用于放宽金额语境 */
    // 与 PaymentFilter 保持一致：恰好 4 位且后面不接数字
    private val CARD_MARK = Regex("""(?:尾号|卡号|账户)\s*\d{4}(?!\d)""")

    private val ACTION_WORD = Regex(
        """支出|消费|扣款|入账|存入|转入|转出|取现|收入|到账|还款|退款|缴费"""
    )

    private val MERCHANT_PATTERNS = listOf(
        Regex("""收款方[:：]\s*([^\n,，;；]{2,24})"""),
        Regex("""商户[:：]?\s*([^\n,，;；]{2,24})"""),
        Regex("""在\s*([^\n,，;；]{2,24}?)\s*(?:消费|支出|扣款|支付|取现|交易)"""),
        Regex("""(?:向|付给)\s*([^\n,，;；]{2,24})""")
    )

    fun parse(body: String?, title: String?): Parsed? {
        val raw = buildString {
            if (!title.isNullOrBlank()) append(title).append('\n')
            if (!body.isNullOrBlank()) append(body)
        }
        if (raw.isBlank()) return null

        // 先丢掉营销段落再解析。否则「消费满3笔，可领取50元立减金」里
        // 营销段的 50 元会被当成金额，记出一笔假账。
        val text = PaymentFilter.cleanMarketing(raw).ifBlank { raw }
        if (text.isBlank()) return null

        val amount = extractAmount(text) ?: return null
        if (amount <= 0L) return null

        return Parsed(
            amountCents = amount,
            isRefund = REFUND_WORDS.containsMatchIn(text),
            last4 = LAST4_PATTERNS.firstNotNullOfOrNull { re ->
                re.find(text)?.groupValues?.getOrNull(1)
            },
            merchant = MERCHANT_PATTERNS.firstNotNullOfOrNull { re ->
                re.find(text)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
            }
        )
    }

    /**
     * 给每个候选打分的思路：
     *   +100 带 ¥/￥        → 基本确定是金额
     *   +40  带"元"         → 较强
     *   +30  有两位小数      → 中文支付文案的标配
     *   +25  前面是支付动词   → 语境正确
     *   -150 后面跟"券/红包"  → 广告
     *   -40  纯整数且无符号   → 像年份/编号
     *
     * 另外还有一道硬门槛：**必须带 ¥/￥ 或前面有支付动词**。
     * 否则"我转你23.00元"这种聊天内容也会被记成支付。
     */
    private fun extractAmount(text: String): Long? {
        var best: Long? = null
        var bestScore = Int.MIN_VALUE
        var bestStrong = false

        for (m in AMT_ANY.findAll(text)) {
            val prefix = m.groupValues[1]
            val numberRaw = m.groupValues[2]
            val suffix = m.groupValues[3]
            if (numberRaw.isBlank()) continue

            val decimal = numberRaw.replace(",", "").toDoubleOrNull() ?: continue
            if (decimal <= 0.0 || decimal > 100_000.0) continue

            val after = text.substring(
                m.range.last + 1,
                minOf(text.length, m.range.last + 7)
            )
            // 窗口放宽到 24 字：银行文案常写成「支出(充值财付通-微信红包)9.99元」，
            // 动词和金额之间隔着一段括号说明
            val before = text.substring(
                maxOf(0, m.range.first - 24),
                m.range.first
            )

            val hasPrefix = prefix == "¥" || prefix == "￥"
            val hasContext = AMT_CONTEXT.containsMatchIn(before)

            // 银行动账文案：有卡尾号 + 动账动词，金额就算强语境，
            // 不要求动词紧挨着数字
            val bankLike = CARD_MARK.containsMatchIn(text) && ACTION_WORD.containsMatchIn(text)

            var score = 0
            if (hasPrefix) score += 100
            if (suffix == "元") score += 40
            if (numberRaw.contains('.')) score += 30
            if (hasContext) score += 25
            if (bankLike) score += 25
            if (AMT_NOISE.containsMatchIn(after)) score -= 150
            if (!numberRaw.contains('.') && prefix.isBlank() && suffix.isBlank()) score -= 40
            // 一长串没小数点的数字，多半是订单号/日期
            if (!numberRaw.contains('.') && numberRaw.replace(",", "").length >= 6) score -= 200

            if (score > bestScore) {
                bestScore = score
                best = Math.round(decimal * 100)
                bestStrong = hasPrefix || hasContext ||
                    (bankLike && (suffix == "元" || numberRaw.contains('.')))
            }
        }

        return if (bestScore >= 30 && bestStrong) best else null
    }
}

package com.hyf.ledger.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.hyf.ledger.LedgerApp
import java.util.UUID

/** 一条账（可能由多条原始证据归并而来） */
data class TxnRow(
    val id: String,
    val occurredAt: Long,
    val amountCents: Long,
    val direction: String,
    val kind: String,
    val channel: String,
    val merchant: String?,
    val categoryName: String?,
    val platformName: String?,
    val account: String?,
    val evidenceCount: Int,
    val categoryId: String? = null
)

/** 统计行：标签 + 金额 + 笔数 */
data class StatRow(
    val label: String,
    val amountCents: Long,
    val count: Int
)

/** 类目树的扁平节点 */
data class CategoryRow(
    val id: String,
    val name: String,
    val parentId: String?,
    val level: Int,
    val sort: Int
)

class TxnStore(context: Context) {

    private val helper = LedgerDb.get(context)

    private val db: SQLiteDatabase
        get() = helper.writableDatabase

    private val classifier: Classifier by lazy { Classifier(helper.readableDatabase) }

    /**
     * 把一条已解析的证据挂到账上：
     * 1. 先找可归并的账（金额相等 + 时间窗内 + 渠道不同）
     * 2. 找到就合并，没有就新建
     */
    fun attach(event: EventRecord, parsed: Parser.Parsed, channel: String): String? {
        val amount = if (parsed.isRefund) -parsed.amountCents else parsed.amountCents
        val absAmount = parsed.amountCents

        // 关键：卡尾号必须先写进 account 表。
        // txn.account_id 有外键约束，直接写 "CARD-1234" 会 FK 失败，账就建不出来。
        val accountId = parsed.last4?.let { ensureAccount(it, event.sender) }

        val candidate = findMergeCandidate(
            absAmountCents = absAmount,
            ts = event.receivedAt,
            channel = channel,
            accountId = accountId,
            merchant = parsed.merchant
        )

        val txnId = if (candidate != null) {
            mergeInto(candidate, event, parsed, channel, accountId)
            candidate
        } else {
            create(event, parsed, amount, channel, accountId) ?: return null
        }

        db.execSQL(
            "UPDATE event SET txn_id = ?, parsed = 1 WHERE id = ?",
            arrayOf(txnId, event.id)
        )
        return txnId
    }

    /** 首次见到某张卡时自动建档，否则 txn.account_id 外键会失败 */
    private fun ensureAccount(last4: String, sender: String?): String {
        val id = "CARD-$last4"
        val exists = db.rawQuery(
            "SELECT 1 FROM account WHERE id = ?", arrayOf(id)
        ).use { it.moveToFirst() }
        if (exists) return id

        val cv = ContentValues().apply {
            put("id", id)
            put("name", "${bankName(sender)}($last4)")
            put("type", "DEBIT")
            put("last4", last4)
            put("sort", 0)
        }
        db.insertWithOnConflict("account", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        Log.i(LedgerApp.TAG, "ACCOUNT created: $id")
        return id
    }

    private fun bankName(sender: String?): String = when {
        sender == null -> "银行卡"
        sender.contains("95555") -> "招商银行"
        sender.contains("95588") -> "工商银行"
        sender.contains("95566") -> "中国银行"
        sender.contains("95533") -> "建设银行"
        sender.contains("95599") -> "农业银行"
        sender.contains("95559") -> "交通银行"
        sender.contains("95568") -> "民生银行"
        else -> "银行卡"
    }

    /**
     * 找可归并的账。两条路径：
     *
     * 1. 跨渠道（支付宝通知 + 银行短信）：窗口放宽到 15 分钟，短信可能有延迟
     * 2. 同渠道重复（银行对一笔交易发"消费提醒 + 余额变动"两条短信、
     *    或通知被重复投递）：要求 90 秒内且卡号/商户一致
     *
     * 第 2 条是必须的 —— 早先版本用 `channel <> ?` 一刀切，
     * 导致同渠道的第二条证据永远建新账，重放时直接翻倍。
     */
    private fun findMergeCandidate(
        absAmountCents: Long,
        ts: Long,
        channel: String,
        accountId: String?,
        merchant: String?
    ): String? {
        val candidates = ArrayList<Candidate>()
        db.rawQuery(
            """
            SELECT id, channel, account_id, merchant_raw, occurred_at
            FROM txn
            WHERE status = 'CONFIRMED'
              AND ABS(amount_cents) = ?
              AND occurred_at BETWEEN ? AND ?
            """.trimIndent(),
            arrayOf(
                absAmountCents.toString(),
                (ts - WINDOW_MS).toString(),
                (ts + WINDOW_MS).toString()
            )
        ).use { c ->
            while (c.moveToNext()) {
                candidates += Candidate(
                    id = c.getString(0),
                    channel = c.getString(1),
                    accountId = c.getString(2),
                    merchant = c.getString(3),
                    occurredAt = c.getLong(4)
                )
            }
        }
        if (candidates.isEmpty()) return null

        // 1) 跨渠道：稍微远一点也算同一笔
        candidates
            .filter { it.channel != channel }
            .minByOrNull { kotlin.math.abs(it.occurredAt - ts) }
            ?.let {
                Log.i(LedgerApp.TAG, "MERGE by cross-channel -> ${it.channel}")
                return it.id
            }

        // 2) 同渠道：只认"同卡或同商户 + 90 秒内"，避免把两次真实消费并掉
        return candidates
            .filter { it.channel == channel }
            .filter { kotlin.math.abs(it.occurredAt - ts) <= SAME_CHANNEL_WINDOW_MS }
            .filter {
                (accountId != null && it.accountId == accountId) ||
                    (merchant != null && it.merchant == merchant)
            }
            .minByOrNull { kotlin.math.abs(it.occurredAt - ts) }
            ?.let {
                Log.i(LedgerApp.TAG, "MERGE by same-channel duplicate (${it.accountId ?: it.merchant})")
                it.id
            }
    }

    private data class Candidate(
        val id: String,
        val channel: String,
        val accountId: String?,
        val merchant: String?,
        val occurredAt: Long
    )

    private fun create(
        event: EventRecord,
        parsed: Parser.Parsed,
        amount: Long,
        channel: String,
        accountId: String?
    ): String? {
        val id = UUID.randomUUID().toString()
        val text = "${event.title.orEmpty()} ${event.body.orEmpty()}"

        // 括号里描述的是"对方是谁"，不是资金方向。
        // 例如「在【支付宝-支付宝小荷包-转入】发生快捷支付扣款」，
        // 不剥掉括号就会被"转入"误判成收入。
        val directionText = BRACKETED.replace(text, " ")

        val direction = when {
            parsed.isRefund -> "EXPENSE"          // 退款仍属支出方向，只是金额为负
            INCOME_WORDS.containsMatchIn(directionText) -> "INCOME"
            // 银行/支付明确写了"支出/消费/扣款"就按支出算。
            // 否则「支出(充值财付通-微信红包)」会因含"红包"被当成转账而漏记。
            EXPENSE_WORDS.containsMatchIn(directionText) -> "EXPENSE"
            TRANSFER_WORDS.containsMatchIn(directionText) -> "TRANSFER"
            else -> "EXPENSE"
        }

        val m = classifier.match(text, parsed.merchant, direction)
        val categoryId = m.categoryId
        val platformId = m.platformId

        val kind = when {
            parsed.isRefund -> "REFUND"
            direction == "INCOME" -> "INCOME"
            direction == "TRANSFER" -> "TRANSFER_OUT"
            else -> "PURCHASE"
        }

        val cv = ContentValues().apply {
            put("id", id)
            put("occurred_at", event.receivedAt)
            put("amount_cents", amount)
            put("direction", direction)
            put("kind", kind)
            put("status", "CONFIRMED")
            put("category_id", categoryId)
            put("platform_id", platformId)
            put("merchant_raw", parsed.merchant)
            put("account_id", accountId)
            put("channel", channel)
            put("group_id", id)
            put("confidence", if (parsed.merchant != null) 0.9 else 0.6)
            put("note", m.keyword?.let { "kw=$it" } ?: "kw=none")
            put("created_at", System.currentTimeMillis())
        }
        val rowId = db.insertWithOnConflict("txn", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        if (rowId == -1L) {
            Log.e(LedgerApp.TAG, "txn insert FAILED (check FK: account_id/category_id/platform_id)")
            return null
        }
        Log.i(
            LedgerApp.TAG,
            "TXN ¥%.2f %s cat=%s plat=%s kw=%s".format(
                amount / 100.0, channel, categoryId ?: "-", platformId ?: "-", m.keyword ?: "-"
            )
        )
        return id
    }

    /** 合并：保留优先级更高的渠道，补全商户和卡号 */
    private fun mergeInto(
        txnId: String,
        event: EventRecord,
        parsed: Parser.Parsed,
        newChannel: String,
        accountId: String?
    ) {
        val info = db.rawQuery(
            "SELECT channel, merchant_raw, account_id, occurred_at FROM txn WHERE id = ?",
            arrayOf(txnId)
        ).use { c ->
            if (!c.moveToFirst()) return
            Quad(c.getString(0), c.getString(1), c.getString(2), c.getLong(3))
        }

        val keepChannel = if (priority(newChannel) > priority(info.channel)) newChannel else info.channel
        val merchant = info.merchant ?: parsed.merchant
        val account = info.account ?: accountId
        val occurredAt = minOf(info.occurredAt, event.receivedAt)

        val cv = ContentValues().apply {
            put("channel", keepChannel)
            put("merchant_raw", merchant)
            put("account_id", account)
            put("occurred_at", occurredAt)
            put("confidence", 1.0f) // 两条独立证据互证，置信度拉满
        }
        db.update("txn", cv, "id = ?", arrayOf(txnId))
        Log.i(LedgerApp.TAG, "MERGED txn=$txnId <- event=${event.id.take(8)} channel=$newChannel")
    }

    fun recent(limit: Int = 100): List<TxnRow> {
        val out = ArrayList<TxnRow>(limit)
        db.rawQuery(
            """
            SELECT t.id, t.occurred_at, t.amount_cents, t.direction, t.kind, t.channel,
                   t.merchant_raw, c.name, p.name, t.account_id, t.category_id,
                   (SELECT COUNT(*) FROM event e WHERE e.txn_id = t.id) AS ev
            FROM txn t
            LEFT JOIN category c ON c.id = t.category_id
            LEFT JOIN platform p ON p.id = t.platform_id
            WHERE t.status <> 'MERGED'
            ORDER BY t.occurred_at DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out += TxnRow(
                    id = c.getString(0),
                    occurredAt = c.getLong(1),
                    amountCents = c.getLong(2),
                    direction = c.getString(3),
                    kind = c.getString(4),
                    channel = c.getString(5),
                    merchant = c.getString(6),
                    categoryName = c.getString(7),
                    platformName = c.getString(8),
                    account = c.getString(9),
                    categoryId = c.getString(10),
                    evidenceCount = c.getInt(11)
                )
            }
        }
        return out
    }

    fun totalExpenseCents(): Long {
        db.rawQuery(
            "SELECT COALESCE(SUM(amount_cents),0) FROM txn " +
                "WHERE direction = 'EXPENSE' AND status <> 'VOIDED'",
            null
        ).use { c -> return if (c.moveToFirst()) c.getLong(0) else 0L }
    }

    fun txnCount(): Int {
        db.rawQuery("SELECT COUNT(*) FROM txn", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    // ============================================================
    // 查询（账本 / 统计 / 搜索）
    // ============================================================

    fun txnsBetween(startMs: Long, endMs: Long, limit: Int = 500): List<TxnRow> {
        val out = ArrayList<TxnRow>()
        db.rawQuery(
            """
            SELECT t.id, t.occurred_at, t.amount_cents, t.direction, t.kind, t.channel,
                   t.merchant_raw, c.name, p.name, t.account_id, t.category_id,
                   (SELECT COUNT(*) FROM event e WHERE e.txn_id = t.id) AS ev
            FROM txn t
            LEFT JOIN category c ON c.id = t.category_id
            LEFT JOIN platform p ON p.id = t.platform_id
            WHERE t.status <> 'MERGED' AND t.occurred_at BETWEEN ? AND ?
            ORDER BY t.occurred_at DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(startMs.toString(), endMs.toString(), limit.toString())
        ).use { c ->
            while (c.moveToNext()) out += mapRow(c)
        }
        return out
    }

    fun search(keyword: String, limit: Int = 100): List<TxnRow> {
        if (keyword.isBlank()) return emptyList()
        val out = ArrayList<TxnRow>()
        val like = "%${keyword.trim()}%"
        db.rawQuery(
            """
            SELECT t.id, t.occurred_at, t.amount_cents, t.direction, t.kind, t.channel,
                   t.merchant_raw, c.name, p.name, t.account_id, t.category_id,
                   (SELECT COUNT(*) FROM event e WHERE e.txn_id = t.id) AS ev
            FROM txn t
            LEFT JOIN category c ON c.id = t.category_id
            LEFT JOIN platform p ON p.id = t.platform_id
            WHERE t.status <> 'MERGED'
              AND (t.merchant_raw LIKE ? OR c.name LIKE ? OR p.name LIKE ?)
            ORDER BY t.occurred_at DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(like, like, like, limit.toString())
        ).use { c ->
            while (c.moveToNext()) out += mapRow(c)
        }
        return out
    }

    private fun mapRow(c: android.database.Cursor): TxnRow = TxnRow(
        id = c.getString(0),
        occurredAt = c.getLong(1),
        amountCents = c.getLong(2),
        direction = c.getString(3),
        kind = c.getString(4),
        channel = c.getString(5),
        merchant = c.getString(6),
        categoryName = c.getString(7),
        platformName = c.getString(8),
        account = c.getString(9),
        categoryId = c.getString(10),
        evidenceCount = c.getInt(11)
    )

    /** (支出净额, 收入) */
    fun totals(startMs: Long, endMs: Long): Pair<Long, Long> {
        db.rawQuery(
            """
            SELECT COALESCE(SUM(CASE WHEN direction='EXPENSE' THEN amount_cents ELSE 0 END), 0),
                   COALESCE(SUM(CASE WHEN direction='INCOME'  THEN amount_cents ELSE 0 END), 0)
            FROM txn
            WHERE status <> 'VOIDED' AND occurred_at BETWEEN ? AND ?
            """.trimIndent(),
            arrayOf(startMs.toString(), endMs.toString())
        ).use { c ->
            return if (c.moveToFirst()) c.getLong(0) to c.getLong(1) else 0L to 0L
        }
    }

    /** 按一级类目聚合 */
    fun categoryStats(startMs: Long, endMs: Long): List<StatRow> =
        statQuery(
            """
            SELECT COALESCE(pc.name, c.name, '未分类') AS label,
                   COALESCE(SUM(t.amount_cents), 0) AS total,
                   COUNT(*) AS cnt
            FROM txn t
            LEFT JOIN category c  ON c.id  = t.category_id
            LEFT JOIN category pc ON pc.id = c.parent_id
            WHERE t.direction = 'EXPENSE' AND t.status <> 'VOIDED'
              AND t.occurred_at BETWEEN ? AND ?
            GROUP BY label
            HAVING total <> 0
            ORDER BY total DESC
            """.trimIndent(),
            startMs, endMs
        )

    fun platformStats(startMs: Long, endMs: Long): List<StatRow> =
        statQuery(
            """
            SELECT COALESCE(p.name, '未知平台') AS label,
                   COALESCE(SUM(t.amount_cents), 0) AS total,
                   COUNT(*) AS cnt
            FROM txn t
            LEFT JOIN platform p ON p.id = t.platform_id
            WHERE t.direction = 'EXPENSE' AND t.status <> 'VOIDED'
              AND t.occurred_at BETWEEN ? AND ?
            GROUP BY label
            HAVING total <> 0
            ORDER BY total DESC
            """.trimIndent(),
            startMs, endMs
        )

    fun channelStats(startMs: Long, endMs: Long): List<StatRow> =
        statQuery(
            """
            SELECT t.channel AS label,
                   COALESCE(SUM(t.amount_cents), 0) AS total,
                   COUNT(*) AS cnt
            FROM txn t
            WHERE t.direction = 'EXPENSE' AND t.status <> 'VOIDED'
              AND t.occurred_at BETWEEN ? AND ?
            GROUP BY label
            HAVING total <> 0
            ORDER BY total DESC
            """.trimIndent(),
            startMs, endMs
        )

    private fun statQuery(sql: String, startMs: Long, endMs: Long): List<StatRow> {
        val out = ArrayList<StatRow>()
        db.rawQuery(sql, arrayOf(startMs.toString(), endMs.toString())).use { c ->
            while (c.moveToNext()) {
                out += StatRow(c.getString(0) ?: "未分类", c.getLong(1), c.getInt(2))
            }
        }
        return out
    }

    fun categories(): List<CategoryRow> {
        val out = ArrayList<CategoryRow>()
        db.rawQuery(
            "SELECT id, name, parent_id, level, sort FROM category ORDER BY level ASC, sort ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out += CategoryRow(
                    id = c.getString(0),
                    name = c.getString(1),
                    parentId = c.getString(2),
                    level = c.getInt(3),
                    sort = c.getInt(4)
                )
            }
        }
        return out
    }

    // ============================================================
    // 编辑
    // ============================================================

    fun updateCategory(txnId: String, categoryId: String?) {
        val cv = ContentValues().apply {
            put("category_id", categoryId)
            put("confidence", 1.0f)
        }
        db.update("txn", cv, "id = ?", arrayOf(txnId))
    }

    fun updateMerchant(txnId: String, merchant: String?) {
        val cv = ContentValues().apply { put("merchant_raw", merchant) }
        db.update("txn", cv, "id = ?", arrayOf(txnId))
    }

    fun updateAmount(txnId: String, amountCents: Long) {
        val cv = ContentValues().apply { put("amount_cents", amountCents) }
        db.update("txn", cv, "id = ?", arrayOf(txnId))
    }

    fun updateDirection(txnId: String, direction: String) {
        val cv = ContentValues().apply { put("direction", direction) }
        db.update("txn", cv, "id = ?", arrayOf(txnId))
    }

    /**
     * 编辑弹窗的保存：收支方向 + 金额 + 分类 一起写。
     *
     * 符号规则不变：退款存负数（仍属支出方向），收入存正数。
     */
    /**
     * 手动补录一笔。
     *
     * 不产生 event（没有原始证据），channel 记为 MANUAL，
     * 这样统计时能和自动采集区分开。
     */
    fun addManual(
        direction: String,
        amountAbsCents: Long,
        categoryId: String?,
        occurredAt: Long,
        note: String?
    ): String {
        val id = UUID.randomUUID().toString()
        val isIncome = direction == "INCOME"
        val cv = ContentValues().apply {
            put("id", id)
            put("occurred_at", occurredAt)
            put("amount_cents", amountAbsCents)
            put("direction", if (isIncome) "INCOME" else "EXPENSE")
            put("kind", if (isIncome) "INCOME" else "PURCHASE")
            put("status", "CONFIRMED")
            put("category_id", categoryId)
            put("channel", "MANUAL")
            put("group_id", id)
            put("confidence", 1.0f)
            put("note", note?.takeIf { it.isNotBlank() })
            put("created_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict("txn", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        Log.i(
            LedgerApp.TAG,
            "MANUAL %s ¥%.2f cat=%s".format(
                if (isIncome) "收入" else "支出",
                amountAbsCents / 100.0,
                categoryId ?: "-"
            )
        )
        return id
    }

    fun updateCore(
        txnId: String,
        direction: String,
        amountAbsCents: Long,
        categoryId: String?
    ) {
        val kind = db.rawQuery("SELECT kind FROM txn WHERE id = ?", arrayOf(txnId)).use { c ->
            if (c.moveToFirst()) c.getString(0) else "PURCHASE"
        }
        val signed = when {
            direction == "INCOME" -> amountAbsCents
            kind == "REFUND" -> -amountAbsCents
            else -> amountAbsCents
        }
        val cv = ContentValues().apply {
            put("direction", direction)
            put("amount_cents", signed)
            put("category_id", categoryId)
            put("confidence", 1.0f)
        }
        db.update("txn", cv, "id = ?", arrayOf(txnId))
    }

    // ============================================================
    // 分类管理（增删改 + 排序）
    // ============================================================

    /** 一级分类 + 其下二级分类，按 sort 排序 */
    fun categoryTree(): List<Pair<CategoryRow, List<CategoryRow>>> {
        ensureIncomeTree()
        val all = categories()
        val level1 = all.filter { it.level == 1 }.sortedBy { it.sort }
        return level1.map { parent ->
            parent to all.filter { it.parentId == parent.id }.sortedBy { it.sort }
        }
    }

    /**
     * 自愈：任何原因导致收入分类树缺失（老库未迁移、被误删）时补回来。
     * 否则"记收入"的分类列表会是空的。
     */
    private fun ensureIncomeTree() {
        val exists = db.rawQuery(
            "SELECT 1 FROM category WHERE id = 'income'", null
        ).use { it.moveToFirst() }
        if (exists) return

        runCatching {
            db.execSQL(
                "INSERT OR IGNORE INTO category " +
                    "(id,name,parent_id,level,sort,exclude_from_stats) VALUES " +
                    "('income','收入',NULL,1,140,0)"
            )
            db.execSQL(
                "INSERT OR IGNORE INTO category (id,name,parent_id,level,sort,exclude_from_stats) VALUES " +
                    "('income.salary','工资','income',2,1,0)," +
                    "('income.redpacket','红包','income',2,2,0)," +
                    "('income.bonus','奖金','income',2,3,0)," +
                    "('income.reimbursement','报销','income',2,4,0)," +
                    "('income.investment','投资理财','income',2,5,0)," +
                    "('income.other','其他收入','income',2,6,0)"
            )
            Log.i(LedgerApp.TAG, "income tree self-healed")
        }.onFailure { Log.e(LedgerApp.TAG, "self-heal income tree failed", it) }
    }

    /**
     * 编辑账单时展示的扁平分类列表，顺序 = 用户调整后的优先级。
     * 收入和支出使用不同的分类树；传入 INCOME 时只返回 income.*。
     */
    fun orderedLeafCategories(direction: String? = null): List<Pair<String?, CategoryRow>> {
        val out = ArrayList<Pair<String?, CategoryRow>>()
        categoryTree().forEach { (parent, children) ->
            if (direction == "INCOME" && parent.id != "income") return@forEach
            if (direction == "EXPENSE" && parent.id == "income") return@forEach
            children.forEach { out += parent.name to it }
        }
        return out
    }

    fun addCategory(name: String, parentId: String?): String {
        val level = if (parentId == null) 1 else 2
        val id = "u" + System.currentTimeMillis().toString(36) +
            Integer.toHexString((name.hashCode() and 0xFFFF))
        val sort = nextSort(parentId)
        db.execSQL(
            "INSERT INTO category (id, name, parent_id, level, sort, exclude_from_stats) " +
                "VALUES (?, ?, ?, ?, ?, 0)",
            arrayOf(id, name, parentId, level, sort)
        )
        return id
    }

    private fun nextSort(parentId: String?): Int {
        val sql = if (parentId == null) {
            "SELECT COALESCE(MAX(sort), 0) + 10 FROM category WHERE parent_id IS NULL"
        } else {
            "SELECT COALESCE(MAX(sort), 0) + 10 FROM category WHERE parent_id = ?"
        }
        db.rawQuery(sql, if (parentId == null) null else arrayOf(parentId)).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 10
        }
    }

    fun renameCategory(id: String, newName: String) {
        val cv = ContentValues().apply { put("name", newName) }
        db.update("category", cv, "id = ?", arrayOf(id))
    }

    /**
     * 删除分类：账目解绑（不删账），关键词规则一起清掉。
     * 删一级分类会连带删除其下二级分类。
     */
    fun deleteCategory(id: String) {
        db.beginTransaction()
        try {
            val targets = ArrayList<String>()
            targets += id
            db.rawQuery("SELECT id FROM category WHERE parent_id = ?", arrayOf(id)).use { c ->
                while (c.moveToNext()) targets += c.getString(0)
            }
            targets.forEach { cid ->
                db.execSQL("UPDATE txn SET category_id = NULL WHERE category_id = ?", arrayOf(cid))
                db.execSQL("DELETE FROM keyword_rule WHERE category_id = ?", arrayOf(cid))
                db.execSQL("DELETE FROM category WHERE id = ?", arrayOf(cid))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** 上移/下移：delta = -1 上移，+1 下移；同父兄弟之间重排序号 */
    fun moveCategory(id: String, delta: Int) {
        val parentId = db.rawQuery(
            "SELECT parent_id FROM category WHERE id = ?", arrayOf(id)
        ).use { c -> if (c.moveToFirst()) c.getString(0) else return }

        val siblings = ArrayList<String>()
        val sql = if (parentId == null) {
            "SELECT id FROM category WHERE parent_id IS NULL ORDER BY sort, name"
        } else {
            "SELECT id FROM category WHERE parent_id = ? ORDER BY sort, name"
        }
        db.rawQuery(sql, if (parentId == null) null else arrayOf(parentId)).use { c ->
            while (c.moveToNext()) siblings += c.getString(0)
        }

        val index = siblings.indexOf(id)
        if (index < 0) return
        val target = index + delta
        if (target !in siblings.indices) return

        siblings.add(target, siblings.removeAt(index))
        db.beginTransaction()
        try {
            siblings.forEachIndexed { i, cid ->
                db.execSQL(
                    "UPDATE category SET sort = ? WHERE id = ?",
                    arrayOf(((i + 1) * 10).toString(), cid)
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** 删除一笔账，同时把证据解绑（原文还留着，可重放） */
    fun deleteTxn(txnId: String) {
        db.beginTransaction()
        try {
            db.execSQL("UPDATE event SET txn_id = NULL, parsed = 0 WHERE txn_id = ?", arrayOf(txnId))
            db.execSQL("DELETE FROM txn_link WHERE from_txn_id = ? OR to_txn_id = ?", arrayOf(txnId, txnId))
            db.delete("txn", "id = ?", arrayOf(txnId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun clearAll() {
        db.beginTransaction()
        try {
            db.execSQL("DELETE FROM txn_link")
            db.execSQL("DELETE FROM txn")
            db.execSQL("DELETE FROM event")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // ============================================================
    // 重复账清理
    //
    // 同一笔钱被两条证据各记一次的情况（多因银行短信延迟超出归并窗口）：
    // 金额相同 + 同一天 + 渠道不同 + 时间差 ≤ 30 分钟 → 视为重复。
    // 保留渠道优先级更高的那条，把另一条的证据迁过去。
    // ============================================================

    fun countDuplicates(): Int = findDuplicatePairs().size

    private fun findDuplicatePairs(): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        db.rawQuery(
            """
            SELECT a.id, a.channel, b.id, b.channel
            FROM txn a
            JOIN txn b ON a.id < b.id
            WHERE a.status <> 'MERGED' AND b.status <> 'MERGED'
              AND ABS(a.amount_cents) = ABS(b.amount_cents)
              AND date(a.occurred_at / 1000, 'unixepoch', 'localtime')
                = date(b.occurred_at / 1000, 'unixepoch', 'localtime')
              AND (
                    -- 跨渠道：同一笔的两条不同来源证据
                    (a.channel <> b.channel
                     AND ABS(a.occurred_at - b.occurred_at) <= 1800000)
                    -- 同渠道：同一张卡、3 分钟内（消费提醒 + 余额提醒）
                 OR (a.channel = b.channel
                     AND a.account_id IS NOT NULL
                     AND a.account_id = b.account_id
                     AND ABS(a.occurred_at - b.occurred_at) <= 180000)
              )
            ORDER BY a.occurred_at ASC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val aId = c.getString(0)
                val aChannel = c.getString(1)
                val bId = c.getString(2)
                val bChannel = c.getString(3)
                out += if (priority(aChannel) >= priority(bChannel)) aId to bId else bId to aId
            }
        }
        return out
    }

    fun mergeDuplicates(): Int {
        val pairs = findDuplicatePairs()
        val consumed = HashSet<String>()
        var merged = 0

        pairs.forEach { (keep, drop) ->
            if (keep in consumed || drop in consumed) return@forEach

            db.beginTransaction()
            try {
                // 证据迁到保留方
                db.execSQL(
                    "UPDATE event SET txn_id = ? WHERE txn_id = ?",
                    arrayOf(keep, drop)
                )
                db.execSQL(
                    "DELETE FROM txn_link WHERE from_txn_id = ? OR to_txn_id = ?",
                    arrayOf(drop, drop)
                )
                // 保留更早的发生时间；卡号补齐
                db.execSQL(
                    """
                    UPDATE txn SET
                      occurred_at = (SELECT MIN(occurred_at) FROM txn WHERE id IN (?, ?)),
                      account_id  = COALESCE(account_id, (SELECT account_id FROM txn WHERE id = ?)),
                      confidence  = 1.0
                    WHERE id = ?
                    """.trimIndent(),
                    arrayOf(keep, drop, drop, keep)
                )
                db.delete("txn", "id = ?", arrayOf(drop))
                db.setTransactionSuccessful()

                consumed += keep
                consumed += drop
                merged++
                Log.i(LedgerApp.TAG, "DEDUPE merged $drop -> $keep")
            } finally {
                db.endTransaction()
            }
        }
        return merged
    }

    private data class Quad(
        val channel: String,
        val merchant: String?,
        val account: String?,
        val occurredAt: Long
    )

    companion object {
        /** 短信可能有 1–3 分钟延迟，窗口给宽一点 */
        // 跨渠道归并窗口：5 分钟（实测银行短信时效性足够）
        private const val WINDOW_MS = 300_000L

        /// 同渠道重复证据（同一笔的重复投递）几乎同时到达。
        /// 收紧到 20 秒：像连续几个微信红包这样 60 秒内的两笔真实消费不能合并。
        private const val SAME_CHANNEL_WINDOW_MS = 20_000L

        private val TRANSFER_WORDS = Regex("""转账|红包|还款|提现""")

        /// 方括号/圆括号里的内容只描述对方，不参与方向判定
        private val BRACKETED = Regex("""[【\[（(][^】\]）)]{0,60}[】\]）)]""")

        /// 入账类词汇：钱进了账户，方向是收入而不是支出
        private val INCOME_WORDS = Regex("""入账|存入|转入|到账|汇入|收入|工资|利息|分红""")

        /// 明确的支出动词，优先级高于"转账/红包"这类弱信号
        private val EXPENSE_WORDS = Regex("""支出|消费|扣款|取现|缴费|转出""")



        /** 渠道可信度：银行短信 > 银行推送 > 支付宝 > 微信 */
        fun priority(channel: String): Int = when (channel) {
            "BANK_SMS" -> 40
            "BANK_PUSH" -> 30
            "ALIPAY" -> 20
            "WECHAT" -> 10
            else -> 0
        }
    }
}

/**
 * 商户/平台 → 类目。启动时把规则读进内存，之后纯内存匹配。
 */
private class Classifier(db: SQLiteDatabase) {

    data class Match(
        val categoryId: String?,
        val platformId: String?,
        val keyword: String?
    )

    private data class Rule(val pattern: String, val target: String)

    private val keywordRules: List<Rule>
    private val platformAliases: List<Rule>

    /// income.other 是否存在（用户可能删掉了它）
    private val hasIncomeOther: Boolean

    init {
        // DB 规则优先（有 priority 顺序），内置兜底规则追加在末尾，
        // 保证"超市"这种泛词不会抢在"星巴克"前面
        keywordRules = readRules(
            db,
            "SELECT pattern, category_id FROM keyword_rule ORDER BY priority ASC"
        ) + BUILTIN_KEYWORDS.map { Rule(it.first, it.second) }

        platformAliases = readRules(
            db,
            "SELECT pattern, platform_id FROM platform_alias ORDER BY priority ASC"
        )

        hasIncomeOther = db.rawQuery(
            "SELECT 1 FROM category WHERE id = 'income.other'", null
        ).use { it.moveToFirst() }

        Log.i(
            LedgerApp.TAG,
            "classifier loaded: ${keywordRules.size} kw, ${platformAliases.size} alias"
        )
    }

    private fun readRules(db: SQLiteDatabase, sql: String): List<Rule> {
        val list = ArrayList<Rule>()
        db.rawQuery(sql, null).use { c ->
            while (c.moveToNext()) list += Rule(c.getString(0), c.getString(1))
        }
        return list
    }

    /**
     * 只信"商户名"，其次信"清洗过的正文"。
     *
     * 之前直接拿整段通知匹配，结果"点击领1元话费券"这种广告尾巴
     * 把厨房用纸归成了话费。广告段落必须在匹配前就丢掉。
     */
    fun match(rawText: String, merchant: String?, direction: String = "EXPENSE"): Match {
        val candidates = listOfNotNull(
            merchant?.takeIf { it.isNotBlank() },
            sanitize(rawText).takeIf { it.isNotBlank() }
        )

        // 收入单独走一套关键词，不能命中支出类目（比如工资短信里的"转账"）
        if (direction == "INCOME") {
            for (text in candidates) {
                val hit = INCOME_KEYWORDS.firstOrNull { text.contains(it.first, ignoreCase = true) }
                if (hit != null) return Match(hit.second, null, hit.first)
            }
            // 收入没命中具体词就归到"其他收入"，比留"未分类"更有用
            val fallback = if (hasIncomeOther) "income.other" else null
            return Match(fallback, matchPlatform(rawText), if (fallback != null) "其他收入" else null)
        }

        for (text in candidates) {
            val hit = keywordRules.firstOrNull { text.contains(it.pattern, ignoreCase = true) }
            if (hit != null) {
                val platform = matchPlatform(text) ?: matchPlatform(rawText)
                return Match(hit.target, platform, hit.pattern)
            }
        }

        return Match(null, matchPlatform(rawText), null)
    }


    private fun matchPlatform(text: String): String? =
        platformAliases.firstOrNull { text.contains(it.pattern, ignoreCase = true) }?.target

    /** 按标点切段，丢掉任何像营销/权益的段落 */
    private fun sanitize(text: String): String =
        text.split(SEGMENT_SPLIT)
            .filter { it.isNotBlank() }
            .filterNot { MARKETING.containsMatchIn(it) }
            .joinToString(" ")
            .trim()

    companion object {
        private val SEGMENT_SPLIT = Regex("""[，。！？、,;；|\n\r]""")

        /** 出现这些词说明是营销/权益文案，不参与分类 */
        private val MARKETING = Regex(
            """领券|领取|点击|优惠券|红包|立减|满减|折扣|抽奖|积分|秒杀|""".trimIndent() +
                """免单|活动|限时|返现|代金券|话费券|会员日|抢购"""
        )

        /**
         * 内置兜底规则：DB 种子没覆盖的日用品类。
         * 放在 DB 规则之后，只在前面的规则都没命中时才生效。
         */
        /** 收入关键词：工资、奖金、报销等，只在 direction=INCOME 时使用 */
        private val INCOME_KEYWORDS = listOf(
            "工资" to "income.salary",
            "薪资" to "income.salary",
            "代发" to "income.salary",
            "奖金" to "income.bonus",
            "绩效" to "income.bonus",
            "年终" to "income.bonus",
            "报销" to "income.reimbursement",
            "利息" to "income.investment",
            "理财" to "income.investment",
            "分红" to "income.investment",
            "收益" to "income.investment",
            "红包" to "income.redpacket"
        )

        private val BUILTIN_KEYWORDS = listOf(
            "厨房用纸" to "daily.goods",
            "抽纸" to "daily.goods",
            "纸巾" to "daily.goods",
            "洗衣液" to "daily.goods",
            "洗洁精" to "daily.goods",
            "垃圾袋" to "daily.goods",
            "保鲜膜" to "daily.goods",
            "超市" to "daily.supermarket",
            "便利店" to "daily.supermarket",
            "生鲜" to "daily.supermarket"
        )
    }
}

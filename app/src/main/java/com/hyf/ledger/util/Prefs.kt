package com.hyf.ledger.util

import android.content.Context

/**
 * 健康状态与通知标题统计。
 *
 * 标题统计是为了解决一个现实问题：微信/支付宝的通知标题随版本和机型变化，
 * 硬编码猜不准。把实际出现的 (包名, 标题) 记下来，就能按真实数据调规则。
 */
object Prefs {

    private const val FILE = "health"
    private const val KEY_CONNECTED_AT = "listener_connected_at"
    private const val KEY_CONNECT_COUNT = "listener_connect_count"
    private const val KEY_TITLE_PREFIX = "title|"
    private const val KEY_CAND_PREFIX = "cand|"
    private const val MAX_CAND_KEYS = 40
    private const val KEY_USER_WHITELIST = "user_whitelist"

    /** 标题统计最多保留这么多条，防止无限增长 */
    private const val MAX_TITLE_KEYS = 120

    private fun sp(context: Context) =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun markConnected(context: Context) {
        val s = sp(context)
        s.edit()
            .putLong(KEY_CONNECTED_AT, System.currentTimeMillis())
            .putInt(KEY_CONNECT_COUNT, s.getInt(KEY_CONNECT_COUNT, 0) + 1)
            .apply()
    }

    fun markDisconnected(context: Context) {
        // 只记录，不改 connected_at，方便判断"断过"
    }

    fun connectedAt(context: Context): Long = sp(context).getLong(KEY_CONNECTED_AT, 0L)

    fun connectCount(context: Context): Int = sp(context).getInt(KEY_CONNECT_COUNT, 0)

    /** 记录一条通知的 (包名, 标题)，用于在界面上反查真实标题 */
    fun recordTitle(context: Context, packageName: String, title: String?) {
        if (title.isNullOrBlank()) return
        val s = sp(context)
        // 存完整包名：截断后无法判断真实来源（比如 cmb.pb 与 com.cmbchina...）
        val key = KEY_TITLE_PREFIX + packageName + "|" + title.take(24)

        // 新 key 且已超上限就不再新增，只累加已有的
        if (!s.contains(key) && s.all.keys.count { it.startsWith(KEY_TITLE_PREFIX) } >= MAX_TITLE_KEYS) {
            return
        }
        s.edit().putInt(key, s.getInt(key, 0) + 1).apply()
    }

    /** 返回 (包名, 标题, 次数)，按次数降序 */
    fun titleStats(context: Context, limit: Int = 15): List<Triple<String, String, Int>> =
        sp(context).all
            .filterKeys { it.startsWith(KEY_TITLE_PREFIX) }
            .mapNotNull { (k, v) ->
                val body = k.removePrefix(KEY_TITLE_PREFIX)
                val idx = body.indexOf('|')
                if (idx <= 0) null
                else Triple(body.substring(0, idx), body.substring(idx + 1), v as? Int ?: 0)
            }
            .sortedByDescending { it.third }
            .take(limit)

    fun clearTitleStats(context: Context) {
        val s = sp(context)
        val editor = s.edit()
        s.all.keys.filter { it.startsWith(KEY_TITLE_PREFIX) }.forEach { editor.remove(it) }
        editor.apply()
    }

    // ============================================================
    // 白名单候补：被包白名单挡下、但内容像银行动账的来源
    // 维护白名单时按这张表加，不用靠猜
    // ============================================================

    fun recordCandidateBank(context: Context, packageName: String, title: String?) {
        if (packageName.isBlank()) return
        val s = sp(context)
        val key = KEY_CAND_PREFIX + packageName + "|" + title.orEmpty().take(20)
        if (!s.contains(key) && s.all.keys.count { it.startsWith(KEY_CAND_PREFIX) } >= MAX_CAND_KEYS) {
            return
        }
        s.edit().putInt(key, s.getInt(key, 0) + 1).apply()
    }

    fun candidateBanks(context: Context, limit: Int = 12): List<Triple<String, String, Int>> =
        sp(context).all
            .filterKeys { it.startsWith(KEY_CAND_PREFIX) }
            .mapNotNull { (k, v) ->
                val body = k.removePrefix(KEY_CAND_PREFIX)
                val idx = body.indexOf('|')
                if (idx <= 0) null
                else Triple(body.substring(0, idx), body.substring(idx + 1), v as? Int ?: 0)
            }
            .sortedByDescending { it.third }
            .take(limit)

    // ============================================================
    // 用户自定义白名单：候补清单里点"信任"即可加入，即时生效
    // ============================================================

    fun userWhitelist(context: Context): Set<String> =
        sp(context).getStringSet(KEY_USER_WHITELIST, emptySet())?.toSet() ?: emptySet()

    fun addUserWhitelist(context: Context, packageName: String) {
        val next = userWhitelist(context) + packageName
        sp(context).edit().putStringSet(KEY_USER_WHITELIST, next).apply()
    }

    fun removeUserWhitelist(context: Context, packageName: String) {
        val next = userWhitelist(context) - packageName
        sp(context).edit().putStringSet(KEY_USER_WHITELIST, next).apply()
    }

    fun clearCandidates(context: Context) {
        val s = sp(context)
        val editor = s.edit()
        s.all.keys.filter { it.startsWith(KEY_CAND_PREFIX) }.forEach { editor.remove(it) }
        editor.apply()
    }
}

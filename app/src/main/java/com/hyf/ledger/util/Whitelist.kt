package com.hyf.ledger.util

/**
 * 代码内置的通知来源白名单。
 *
 * 这里的包名随版本更新；用户自己信任的来源存在 Prefs.userWhitelist 里，
 * 两者在监听服务里取并集。
 */
object Whitelist {

    /** 包名 → 展示名，顺序即管理页的展示顺序 */
    val BUILTIN: List<Pair<String, String>> = listOf(
        "com.tencent.mm" to "微信",
        "com.eg.android.AlipayGphone" to "支付宝",
        "com.icbc" to "工商银行",
        "com.icbc.im" to "工银 e 生活",
        "cmb.pb" to "招商银行",
        "com.cmbchina.ccd.pluto.cmbActivity" to "招商银行（旧版）",
        "com.cmbchina.pocketbank" to "掌上生活",
        "com.chinamworld.main" to "中国银行",
        "com.chinamworld.bocmbci" to "中国银行",
        "com.ccb.longjiLife" to "建设银行",
        "com.android.bankabc" to "农业银行",
        "com.bankcomm.Bankcomm" to "交通银行",
        "com.yitong.mbank.psbc" to "邮储银行",
        "com.ecitic.bank.mobile" to "中信银行",
        "com.cmbc.cc.mbank" to "民生银行",
        "com.cib.bank" to "兴业银行",
        "com.cebbank.mobile.cemb" to "光大银行",
        "com.pingan.pabank" to "平安银行",
        "com.spdbccc.app" to "浦发银行",
        "com.cgbchina.xpt" to "广发银行",
        "com.hxb.mobile.client" to "华夏银行",
        "com.unionpay" to "云闪付"
    )

    val BUILTIN_KEYS: Set<String> = BUILTIN.map { it.first }.toSet()

    /** 内置包的展示名，找不到就返回包名本身 */
    fun labelOf(packageName: String): String =
        BUILTIN.firstOrNull { it.first == packageName }?.second ?: packageName
}

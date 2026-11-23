package com.hyf.ledger.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings

object NotificationAccess {

    /** Settings.Secure 里的键，存的是所有已授权监听器的组件名，用 : 分隔 */
    private const val KEY_ENABLED_LISTENERS = "enabled_notification_listeners"

    /**
     * 系统里记录的原始授权列表。
     * 这个值 App 可以直接读（NotificationManagerCompat 内部也是这么干的），
     * 用来在界面上做"铁证"，避免用户看到的开关和实际状态不一致。
     */
    fun rawEnabledListeners(context: Context): String = runCatching {
        Settings.Secure.getString(context.contentResolver, KEY_ENABLED_LISTENERS)
    }.getOrNull().orEmpty()

    /** 我们期望被授权的组件名 */
    fun expectedComponent(context: Context): String =
        ComponentName(context, com.hyf.ledger.service.PayNotificationListener::class.java)
            .flattenToString()

    /** 是否已授权：系统记录里包含本包名 */
    fun isGranted(context: Context): Boolean {
        val raw = rawEnabledListeners(context)
        if (raw.isBlank()) return false
        return raw.split(':').any { it.contains(context.packageName) }
    }

    /**
     * 跳系统"通知使用权"页。
     * 返回 false 表示没跳成功——调用方必须提示用户手动找路径，
     * 不要静默 fallback 到设置首页（那会让人以为已经打开了）。
     */
    fun openSettings(context: Context): Boolean {
        val candidates = listOf(
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
            Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(context.packageManager) == null) continue
            val ok = runCatching { context.startActivity(intent) }.isSuccess
            if (ok) return true
        }
        return false
    }

    /** 跳本应用详情页，用于手动授予短信等运行时权限 */
    fun openAppDetail(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(android.net.Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}

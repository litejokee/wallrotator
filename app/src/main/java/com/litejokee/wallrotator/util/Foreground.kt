// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.util

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.util.Log

/**
 * 前台应用检测。
 *
 * 【为什么用 UsageStats 而不是 ActivityManager】
 * `getRunningAppProcesses()` 从 Android 5 起对第三方只返回自己，
 * `getRunningTasks()` 从 5.0 起直接是空列表，`ActivityManager.RunningAppProcessInfo`
 * 也一样。想拿到「现在前台是谁」只有三条路：
 *   1. 无障碍服务 —— 太重，还要用户手动开，且会读屏
 *   2. 使用情况访问（PACKAGE_USAGE_STATS）—— 系统设置里一个开关，只读本地统计
 *   3. 猜 —— 不可靠
 * 这里选 2。它是**纯本地**的，不联网不上传，和本应用的定位不冲突。
 *
 * 【没有权限时】
 * 所有方法都安全降级：hasUsageAccess() 返回 false，调用方据此跳过前台判断，
 * 行为退回到「不判断前台」，不会崩也不会误判。
 */
object Foreground {

    private const val TAG = "Foreground"

    /** 窗口内找不到事件时依次加长：+0 / +10 分钟 / +6 小时 */
    private val ESCALATE_MS = longArrayOf(0L, 10 * 60_000L, 6 * 3_600_000L)

    /** 用户是否授予了「使用情况访问」 */
    fun hasUsageAccess(context: Context): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
        val mode = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ops.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            } else {
                @Suppress("DEPRECATION")
                ops.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "查询使用情况权限失败", e)
            return false
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** 屏幕是否亮着（不需要任何权限） */
    fun isScreenOn(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            ?: return true
        return pm.isInteractive
    }

    /**
     * 默认桌面的包名。
     * 不同 ROM 不一样（MIUI 是 com.miui.home，原生是 com.android.launcher3……），
     * 所以必须问系统要，不能写死。
     */
    fun homePackage(context: Context): String? = runCatching {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.resolveActivity(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        info?.activityInfo?.packageName
    }.getOrNull()

    /**
     * 最近一次切换到前台的包名。
     *
     * 【为什么窗口要递进】
     * RESUMED 事件只在「切换」那一刻产生，不是持续上报的。用户在一个应用里
     * 待了半分钟以上，短窗口里就一条事件都没有 —— 直接返回 null 会被上层
     * 当成「不知道前台是谁」，进而放行轮换（第一版就是这么漏的：
     * 停在系统设置里，前两次正确拦住了，第三次因为窗口内无事件又换了一张）。
     * 所以短窗口没结果就依次扩大窗口，直到找到为止。
     */
    fun lastResumedPackage(context: Context, windowMs: Long = 15_000L): String? {
        for (extra in ESCALATE_MS) {
            resumedIn(context, windowMs + extra)?.let { return it }
        }
        return null
    }

    /** 窗口内最后一次切到前台的包名；没有事件返回 null */
    private fun resumedIn(context: Context, windowMs: Long): String? {
        if (!hasUsageAccess(context)) return null
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return null
        val end = System.currentTimeMillis()
        val events = try {
            usm.queryEvents(end - windowMs, end)
        } catch (e: Exception) {
            Log.w(TAG, "queryEvents 失败", e)
            return null
        } ?: return null

        val event = UsageEvents.Event()
        var last: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            @Suppress("DEPRECATION")
            if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                // MOVE_TO_FOREGROUND 和 ACTIVITY_RESUMED 是同一个值（1），
                // 后者只是 29 之后改了名，所以这里一套判断就够。
                last = event.packageName
            }
        }
        return last
    }

    /**
     * 这个前台应用算不算「用户能看见壁纸」的场景。
     *
     * 桌面 / 系统 UI（锁屏、下拉通知）→ 可以换
     * 其他应用**以及本应用自己** → 不换
     *
     * 【为什么把自己也排除】
     * MIUI 在壁纸变化后会按新壁纸重新生成动态图标和主题资源，
     * 一更新应用资源系统就把 Activity 重建一次（实测日志：
     * `ApplicationInfo updating for com.litejokee.wallrotator` → `onDestroy` → `onCreate`，
     * 每换一次壁纸必现）。用户正在应用里翻图时每 10 秒被重建一次，
     * 预览会直接消失、网格也会重新加载。
     * 反正应用在前台时也看不到桌面壁纸，干脆不换。
     */
    fun isOkToRotate(context: Context, pkg: String): Boolean {
        if (pkg == "com.android.systemui") return true
        return pkg == homePackage(context)
    }
}

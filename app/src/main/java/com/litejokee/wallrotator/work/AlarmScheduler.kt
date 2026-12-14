// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.work

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.Log

/**
 * 短间隔调度器（< 15 分钟）。
 *
 * WorkManager 周期任务最小 15 分钟，用户要 10 秒只能靠 AlarmManager。
 *
 * 【实测踩坑】用 setRepeating + ELAPSED_REALTIME 时，Android 对非精确 alarm
 * 有硬性下限。小米实测：设 10 秒被系统改成 repeatInterval=60000（60 秒）
 * + window=45s 模糊窗口，实际 60~105 秒才触发一次。
 *
 * 所以短间隔必须用 setExactAndAllowWhileIdle：
 * - 精确触发，不受 60 秒下限约束
 * - 允许在 Doze 休眠期触发（allow-while-idle）
 * - 代价：更耗电。但用户主动设 10 秒就说明他接受这个代价。
 *
 * 需要 SCHEDULE_EXACT_ALARM 权限（已加进 Manifest），
 * Android 12+ 还需用户在系统设置里授权「闹钟和提醒」。
 */
object AlarmScheduler {

    private const val TAG = "AlarmScheduler"
    private const val REQUEST_CODE = 0x5752  // "WR"
    private const val REQUEST_CODE_ONCE = 0x5753  // "WS"

    /** 一次性触发（解锁延迟）的 action，用来和周期链区分 */
    const val ACTION_ONCE = "com.litejokee.wallrotator.ALARM_ONCE"

    fun schedule(context: Context, intervalSeconds: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntent(context)

        val intervalMs = (intervalSeconds * 1000L).coerceAtLeast(10_000L)
        val triggerAt = SystemClock.elapsedRealtime() + intervalMs

        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else true

        if (canExact) {
            // 精确 + 允许 Doze 期触发。setExactAndAllowWhileIdle 是一次性的，
            // 触发后由 AlarmReceiver 重新登记下一次，形成链式调度。
            am.setExactAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                triggerAt,
                pi
            )
            Log.i(TAG, "精确 Alarm 已登记: ${intervalSeconds}s 后触发（可在 Doze 期运行）")
        } else {
            // 没授权精确闹钟：退回 setRepeating，但会受 60 秒下限约束
            am.setRepeating(AlarmManager.ELAPSED_REALTIME, triggerAt, intervalMs, pi)
            Log.w(
                TAG,
                "未授权精确闹钟，退回 setRepeating（系统会强制拉到 60s 下限）。" +
                    "请在 系统设置 → 应用 → 壁纸轮换 → 闹钟和提醒 里开启"
            )
        }
    }

    fun cancel(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pendingIntent(context))
        Log.d(TAG, "Alarm 已取消")
    }

    /**
     * 一次性精确触发（解锁延迟用）。
     *
     * 不用 WorkManager.setInitialDelay 的原因：那个延迟会被系统合并节流，
     * 1.5 秒经常被拉到几十秒甚至几分钟，解锁后换壁纸就完全没意义了。
     *
     * @param delayMs 延迟毫秒数
     */
    fun scheduleOnce(context: Context, delayMs: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntentOnce(context)
        val triggerAt = SystemClock.elapsedRealtime() + delayMs.coerceAtLeast(500L)

        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else true

        if (canExact) {
            am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
            Log.i(TAG, "一次性精确 Alarm: ${delayMs}ms 后触发")
        } else {
            am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
            Log.w(TAG, "未授权精确闹钟，退回 set（可能有最多几分钟延迟）")
        }
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_IMMUTABLE
            } else {
                0
            }
        return PendingIntent.getBroadcast(context, REQUEST_CODE, intent, flags)
    }

    /** 一次性触发用的独立 PendingIntent，避免和周期链互相覆盖 */
    private fun pendingIntentOnce(context: Context): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_ONCE
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_IMMUTABLE
            } else {
                0
            }
        return PendingIntent.getBroadcast(context, REQUEST_CODE_ONCE, intent, flags)
    }
}

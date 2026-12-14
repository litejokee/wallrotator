// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.work

import android.content.Context
import android.util.Log
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.litejokee.wallrotator.data.Prefs
import java.util.concurrent.TimeUnit

/**
 * 调度管理。
 *
 * WorkManager 的周期任务最小间隔是 15 分钟（系统硬限制）。
 * 所以：
 * - 间隔 >= 15 分钟：用 PeriodicWorkRequest
 * - 间隔 < 15 分钟：WorkManager 做不到，需要用 AlarmManager 补充
 *
 * 用户如果设 10 秒，周期任务会按 15 分钟跑，这和预期差太远。
 * 所以短间隔用 AlarmManager 精确触发（但不用 WAKEUP 类型，保持省电）。
 */
object WorkScheduler {

    private const val TAG = "WorkScheduler"

    /** WorkManager 周期任务最小间隔（系统硬限制） */
    const val MIN_PERIODIC_MINUTES = 15L

    /** 登记 / 更新周期任务 */
    fun schedule(context: Context, intervalSeconds: Int) {
        val wm = WorkManager.getInstance(context)

        // 统一用 Long，避免与 MIN_PERIODIC_MINUTES 比较时类型不匹配
        val minutes = (intervalSeconds / 60).toLong()
        if (minutes < MIN_PERIODIC_MINUTES) {
            Log.w(TAG, "间隔 ${intervalSeconds}s 小于 WorkManager 下限 ${MIN_PERIODIC_MINUTES} 分钟")
            // 取消已有的周期任务，短间隔交给 AlarmScheduler
            wm.cancelUniqueWork(RotateWorker.WORK_NAME_PERIODIC)
            AlarmScheduler.schedule(context, intervalSeconds)
            return
        }

        AlarmScheduler.cancel(context)

        val request = PeriodicWorkRequestBuilder<RotateWorker>(
            minutes.coerceAtLeast(MIN_PERIODIC_MINUTES), TimeUnit.MINUTES
        )
            // 允许系统延迟执行，省电（壁纸轮换不需要精确）
            .setInitialDelay(minutes, TimeUnit.MINUTES)
            .build()

        wm.enqueueUniquePeriodicWork(
            RotateWorker.WORK_NAME_PERIODIC,
            // UPDATE：间隔变了就更新，不叠加
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
        Log.i(TAG, "周期任务已登记: 每 ${minutes} 分钟")
    }

    /** 停止所有调度 */
    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(RotateWorker.WORK_NAME_PERIODIC)
        AlarmScheduler.cancel(context)
        Log.i(TAG, "所有调度已取消")
    }

    /** 开机后恢复调度 */
    suspend fun reschedule(context: Context) {
        val prefs = Prefs(context)
        if (prefs.getEnabledOnce()) {
            schedule(context, prefs.getIntervalOnce())
        }
    }
}

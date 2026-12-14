// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * 换壁纸任务（周期轮换专用）。
 *
 * 实际逻辑全在 [RotateEngine] 里，这里只负责适配 Worker 返回类型。
 * 亮屏/解锁不走 WorkManager——那条路径的中转开销实测有 5 秒以上，
 * 由前台服务直接调 RotateEngine。
 */
class RotateWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        private const val TAG = "RotateWorker"
        const val WORK_NAME_PERIODIC = "wallrotator_periodic"
        const val WORK_NAME_UNLOCK = "wallrotator_unlock"

        /** 两次切换之间的最小间隔，避免连续解锁/亮屏时疯狂解码 */
        const val MIN_SWITCH_INTERVAL_MS = 5_000L

        const val KEY_FORCE = "force"

        /**
         * 触发来源标记。传了它说明是「用户主动触发」（解锁 / 亮屏），
         * 此时不受周期轮换总开关 `enabled` 约束。
         * 现在服务直接执行不再用它，保留兼容旧的任务数据。
         */
        const val KEY_TRIGGER = "trigger"
    }

    override suspend fun doWork(): Result = try {
        val trigger = inputData.getString(KEY_TRIGGER)
        val force = inputData.getBoolean(KEY_FORCE, false) || trigger != null

        // 所有来源都必须尊重总开关。
        //
        // 这里以前是 `if (trigger == null && !enabled)`——带 trigger 的「触发式」
        // 任务刻意放行，本意是「解锁/亮屏不该被定时开关拦住」。结果总开关关掉后，
        // 旧的一次性触发任务、以及前台服务那条链仍会换壁纸，用户看到「关了还在换」。
        // RotateEngine 里也加了同一道门禁（最后防线），这里是提前挡掉、省一次进程开销。
        if (!Prefs0.enabled(applicationContext)) {
            Log.d(TAG, "轮换已关闭，跳过")
            return Result.success()
        }

        Log.i(TAG, if (trigger != null) "触发式切换：$trigger" else "周期轮换")
        // 只有周期轮换才允许「息屏 / 前台不是我 → 推迟」
        RotateEngine.rotate(applicationContext, force = force, byTimer = trigger == null)
        Result.success()
    } catch (e: SecurityException) {
        Log.e(TAG, "SAF 授权丢失", e)
        Result.failure()
    } catch (e: Exception) {
        Log.e(TAG, "任务异常", e)
        Result.retry()
    }

    /** 小工具：避免为了读一个布尔值把 suspend 泄漏到各处 */
    private object Prefs0 {
        suspend fun enabled(context: Context): Boolean =
            com.litejokee.wallrotator.data.Prefs(context).getEnabledOnce()
    }
}

// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.litejokee.wallrotator.data.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/**
 * 解锁 / 开机监听。
 *
 * 【关键修复：解锁卡顿】
 *
 * 原版的问题链路：
 *   ACTION_USER_PRESENT → unlockReceiver.onReceive → safeSwitchToNext()
 *   → decodeSampledBitmap()（同步解码 4K 图）
 *
 * 指纹验证通过的那一瞬间，正好撞上 4K 图解码 + 裁剪 + 写文件，
 * 解锁动画和壁纸解码抢 CPU → 用户感觉「先卡一下」。
 *
 * 这里的解法：
 * 1. 延迟触发：收到解锁广播后延迟 1.5 秒（可配置），
 *    让解锁动画先跑完，CPU 空出来再解码。
 * 2. 交给 WorkManager：BroadcastReceiver 的 onReceive 返回后进程可能被杀，
 *    不能在这里跑长任务。延迟 + 一次性任务交给 WorkManager 更稳。
 * 3. 节流：RotateWorker 内部有 MIN_SWITCH_INTERVAL_MS 保护，
 *    连续解锁不会反复解码。
 */
class UnlockReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "UnlockReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        Log.d(TAG, "收到: $action")

        when (action) {
            Intent.ACTION_USER_PRESENT -> handleUnlock(context)
            Intent.ACTION_BOOT_COMPLETED -> handleBoot(context)
        }
    }

    private fun handleUnlock(context: Context) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = Prefs(context)
                val enabled = prefs.getEnabledOnce()
                val unlockOn = prefs.getUnlockTriggerOnce()

                // 【门禁】轮换总开关关闭时，解锁触发也不该生效。
                //
                // 这里以前刻意只判断 unlockTrigger（注释还写着「不看轮换总开关」），
                // 那是为了修「开了解锁切换却完全没反应」——但当时真正的病根是
                // USER_PRESENT 广播被后台限制拦掉，不是总开关。
                // 现在总开关就是**轮换的总闸**：关掉之后任何自动触发都必须停。
                Log.i(TAG, "解锁广播到达: 轮换开关=$enabled 解锁触发=$unlockOn")
                if (!enabled || !unlockOn) {
                    Log.d(TAG, "轮换已关闭或解锁触发未启用，跳过")
                    return@launch
                }

                val delayMs = prefs.getUnlockDelayOnce()
                Log.i(TAG, "解锁触发，${delayMs}ms 后换壁纸")

                // 用精确 alarm 而非 WorkManager 延迟：
                // WorkManager 的 setInitialDelay 会被系统合并/延迟，
                // 1.5 秒这种短延迟经常被拉到几十秒甚至几分钟。
                AlarmScheduler.scheduleOnce(context, delayMs)
            } catch (e: Exception) {
                Log.e(TAG, "解锁触发失败", e)
            } finally {
                pending.finish()
            }
        }
    }

    private fun handleBoot(context: Context) {
        // 开机后重新登记周期任务（WorkManager 任务在重启后会丢失）
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = Prefs(context)
                if (prefs.getEnabledOnce()) {
                    Log.d(TAG, "开机，重新登记周期任务")
                    WorkScheduler.reschedule(context)
                }
                // 触发监听服务在开机后不会自动恢复，这里补上。
                // 三条都要满足：总开关开着，才有轮换可做；任一触发开关开着，才需要服务。
                // （USER_PRESENT 静态注册会被 Android 8+ 后台限制拦掉，必须靠服务动态注册。）
                if (prefs.getEnabledOnce() &&
                    (prefs.getScreenOnTriggerOnce() || prefs.getUnlockTriggerOnce())
                ) {
                    Log.d(TAG, "开机，启动触发监听服务")
                    ScreenMonitorService.start(context)
                } else {
                    Log.d(TAG, "开机：轮换关闭或未开触发，不启动服务")
                }
            } catch (e: Exception) {
                Log.e(TAG, "开机处理失败", e)
            } finally {
                pending.finish()
            }
        }
    }
}

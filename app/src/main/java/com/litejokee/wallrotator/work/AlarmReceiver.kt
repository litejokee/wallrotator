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

/**
 * AlarmManager 触发器。
 *
 * 做两件事：
 * 1. 把真正的活儿交给 WorkManager（BroadcastReceiver 里不能跑长任务，
 *    onReceive 返回后进程可能被杀）
 * 2. 【关键】链式重登记下一次 alarm。
 *    setExactAndAllowWhileIdle 是一次性的，触发后就没了。
 *    不重登记的话，切换只发生一次就停了。
 */
class AlarmReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "AlarmReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val isOnce = intent.action == AlarmScheduler.ACTION_ONCE
        Log.d(TAG, "Alarm 触发（${if (isOnce) "一次性/解锁" else "周期"}）")

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = Prefs(context)

                // 只有周期链才重登记；一次性触发（解锁延迟）不该动定时链
                if (!isOnce && prefs.getEnabledOnce()) {
                    val interval = prefs.getIntervalOnce()
                    AlarmScheduler.schedule(context, interval)
                    Log.d(TAG, "下一次 alarm 已重登记: ${interval}s")
                }

                // 交给 WorkManager 干活。
                // - 周期任务：force=true 绕过节流，「该换了」不该被上次切换时间拦住
                // - 一次性任务（解锁/亮屏）：带 KEY_TRIGGER，worker 会跳过 enabled 检查；
                //   不传 force，让它走 5 秒节流——亮屏和解锁几乎同时发生，正好去重
                val data = if (isOnce) {
                    workDataOf(RotateWorker.KEY_TRIGGER to "unlock_or_screen")
                } else {
                    workDataOf(RotateWorker.KEY_FORCE to true)
                }
                val request = OneTimeWorkRequestBuilder<RotateWorker>()
                    .setInputData(data)
                    .build()
                WorkManager.getInstance(context).enqueue(request)
            } catch (e: Exception) {
                Log.e(TAG, "Alarm 处理失败", e)
            } finally {
                pending.finish()
            }
        }
    }
}

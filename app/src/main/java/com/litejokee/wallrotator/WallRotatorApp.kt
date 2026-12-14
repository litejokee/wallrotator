// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator

import android.app.Application
import com.litejokee.wallrotator.data.Prefs
import com.litejokee.wallrotator.work.WorkScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class WallRotatorApp : Application() {

    /** 应用级协程作用域，随进程存活 */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()

        // 启动时恢复调度（WorkManager 任务在进程被杀后可能丢失）
        appScope.launch {
            val prefs = Prefs(this@WallRotatorApp)
            if (prefs.getEnabledOnce()) {
                WorkScheduler.reschedule(this@WallRotatorApp)
            }
        }
    }
}

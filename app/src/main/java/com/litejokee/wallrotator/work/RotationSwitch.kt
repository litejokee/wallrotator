// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.work

import android.content.Context
import com.litejokee.wallrotator.data.Prefs
import kotlinx.coroutines.flow.first

/**
 * 轮换总开关与前台服务的统一入口。
 *
 * 【为什么单独抽出来】总开关不只是改一个布尔值：
 *  - 打开：要按当前间隔登记调度
 *  - 关闭：要取消调度 + 清掉「待补」标记（否则亮屏/回桌面还会补一次）
 *  - 两边都要重算前台服务要不要活着（解锁/亮屏/仅桌面三种监听依赖它）
 *
 * 之前这套逻辑只写在 MainViewModel.setEnabled 里。快捷设置磁贴也会切开关，
 * 两份实现迟早分叉（例如磁贴漏停服务 → 关掉开关仍在换）。所以抽到这里，
 * ViewModel 和 TileService 都调它。
 */
object RotationSwitch {

    suspend fun setEnabled(context: Context, prefs: Prefs, enabled: Boolean) {
        prefs.setEnabled(enabled)
        val app = context.applicationContext
        if (enabled) {
            WorkScheduler.schedule(app, prefs.getIntervalOnce())
        } else {
            WorkScheduler.cancel(app)
            prefs.setPendingRotation(false)
        }
        syncService(app, prefs)
    }

    /** 前台服务是否需要活着：总开关开着 且（解锁 || 亮屏 || 仅桌面） */
    suspend fun syncService(context: Context, prefs: Prefs) {
        val need = prefs.getEnabledOnce() && (
            prefs.getUnlockTriggerOnce() ||
                prefs.getScreenOnTriggerOnce() ||
                prefs.foregroundOnly.first()
            )
        if (need) ScreenMonitorService.start(context) else ScreenMonitorService.stop(context)
    }
}

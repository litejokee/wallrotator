// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.data

/**
 * 「这次要不要换壁纸」的门禁判断。
 *
 * 【为什么单独抽出来】
 * 换壁纸有四条自动路径：定时（Worker）、解锁、亮屏、以及它们的补偿（回桌面/亮屏后补）。
 * 只要有一条没检查总开关，用户就会遇到「开关关掉了壁纸还在换」。
 * 判断集中在这个纯函数里、由 [com.litejokee.wallrotator.work.RotateEngine] 统一调用，
 * 新增触发方式就不必逐个记得加检查。
 *
 * 【为什么是纯函数】
 * 不碰 Context / DataStore，所以能在没有手机、没有 Robolectric 的情况下
 * 用 `tools/RotateGateCheck.kt` 直接跑真值表（见 DESIGN.md §12.6）。
 *
 * 【用户主动动作不走这里】
 * UI 上的「立即换一张」「设为壁纸」不经过 RotateEngine（走 ViewModel 的
 * applyNextInternal / applyItem），那是用户当场要结果的主动操作，与被关掉的自动轮换无关。
 */
object RotateGate {

    /** 跳过原因。null = 放行。 */
    enum class Skip(val reason: String) {
        /** 轮换总开关未打开（含首次安装、字段缺失） */
        DISABLED("轮换总开关已关闭"),

        /** 没选文件夹，无从取图 */
        NO_FOLDER("未选择文件夹"),

        /** 「更换桌面壁纸」「更换锁屏壁纸」都没勾 —— 写什么都不会发生 */
        NO_TARGET("桌面和锁屏壁纸都未勾选")
    }

    /**
     * @param enabled 「轮换」总开关，直接读 DataStore 的 ENABLED
     * @param changeHome 是否写桌面壁纸
     * @param changeLock 是否写锁屏壁纸
     * @param folderUri 已选 SAF 目录
     */
    fun check(
        enabled: Boolean?,
        changeHome: Boolean,
        changeLock: Boolean,
        folderUri: String?
    ): Skip? = when {
        // 总开关优先：关掉之后其他条件都不必看
        enabled != true -> Skip.DISABLED
        folderUri.isNullOrEmpty() -> Skip.NO_FOLDER
        // 两个写入目标都关掉时，扫文件夹 + 选图 + 解码全是白做，
        // 而且这张图还会被记为「已轮过」，进度会莫名减少。
        !changeHome && !changeLock -> Skip.NO_TARGET
        else -> null
    }
}

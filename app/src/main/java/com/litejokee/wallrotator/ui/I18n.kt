// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.ui

import java.util.Locale

/**
 * 极简多语言：界面源码里的中文原文就是 key，系统语言是英文时查表换成英文。
 *
 * 【为什么不用 strings.xml】
 * 全应用的界面文案都是 Compose 里直接写的中文（一百多条，含大量带参数的句子）。
 * 全部抽成资源 ID 改动面太大、容易漏。这里保留中文原文作 key：
 *  - 系统中文：原样返回，零成本
 *  - 系统英文：查 [en]；没收录的句子自动回落中文，不会崩也不会空
 *  - 默认跟随系统，不设应用内语言开关（用户要求）
 *
 * 带参数的句子统一用 `%s` 占位，[t] 重载做 String.format。
 */
object I18n {

    private val english: Boolean
        get() = Locale.getDefault().language == "en"

    fun t(zh: String): String = if (english) en[zh] ?: zh else zh

    fun t(zh: String, vararg args: Any?): String {
        val pattern = if (english) en[zh] ?: zh else zh
        return try {
            String.format(Locale.getDefault(), pattern, *args)
        } catch (t: Throwable) {
            pattern
        }
    }

    private val en: Map<String, String> = mapOf(
        // ---- 首页 ----
        "壁纸轮换" to "Wall Rotator",
        "私密 · 本地 · 不上传" to "Private · Local · No upload",
        "刷新" to "Refresh",
        "设置" to "Settings",
        "返回" to "Back",
        "轮换进行中" to "Rotating",
        "轮换已停止" to "Rotation stopped",
        "尚未选择图片文件夹" to "No folder selected",
        "文件夹里没有可用图片" to "No images in this folder",
        "共 %s 张 · 每 %s · %s" to "%s images · every %s · %s",
        "随机" to "Random",
        "顺序" to "Sequential",
        "还剩 %s 张未轮到" to "%s left to rotate",
        "全部轮过了" to "All rotated",
        "当前列表第 %s 张" to "Image %s in list",
        "选择文件夹" to "Choose folder",
        "立即换一张" to "Next wallpaper",
        "上一张" to "Previous",
        "跳到第几张（1 ~ %s）" to "Jump to image (1–%s)",
        "跳转" to "Go",
        "当前" to "Current",
        "已收藏" to "Favorited",
        "收藏" to "Favorite",
        "取消收藏" to "Unfavorite",
        "关闭" to "Close",
        "设为壁纸" to "Set wallpaper",
        "排除" to "Exclude",
        "恢复" to "Restore",
        "已排除" to "Excluded",
        "正在扫描…" to "Scanning…",
        "这个文件夹里没有可用图片" to "No usable images in this folder",
        "还没有选择图片文件夹" to "No image folder selected yet",
        "支持 jpg/png/webp/bmp/heic，以及私密后缀 wpr/prv/sec/wprimg" to
            "Supports jpg/png/webp/bmp/heic and private suffixes wpr/prv/sec/wprimg",
        "%d 秒" to "%d s",
        "%d 分钟" to "%d min",
        "%d 小时" to "%d h",
        "%d 小时 %d 分" to "%d h %d min",
        "第 %s / %s 张" to "%s / %s",

        // ---- 设置页 ----
        "轮换" to "Rotation",
        "定时间隔" to "Interval",
        "秒" to "s",
        "轮换顺序" to "Order",
        "随机抽取，收藏权重 ×3" to "Random draw, favorites weighted ×3",
        "按文件名依次轮换" to "In filename order",
        "更换桌面壁纸" to "Change home wallpaper",
        "更换锁屏壁纸" to "Change lock wallpaper",
        "还没有图片" to "No images yet",
        "还剩 %s 张没轮到" to "%s left",
        "已轮过 %s / 共 %s · 收藏 %s" to "%s / %s rotated · %s favorites",
        "已轮过 %s / 共 %s" to "%s / %s rotated",
        "重置" to "Reset",
        "仅轮换收藏" to "Favorites only",
        "锁屏壁纸" to "Lock screen wallpaper",
        "跟随桌面" to "Follow home",
        "单独选一张" to "Pick one",
        "选择锁屏壁纸" to "Choose lock screen wallpaper",
        "触发" to "Triggers",
        "解锁时切换" to "On unlock",
        "亮屏时切换" to "On screen on",
        "亮屏触发需要常驻一条静默通知" to "Needs a persistent silent notification",
        "切换延迟" to "Delay",
        "0 = 立即切换，卡顿时调大" to "0 = immediate; raise if it stutters",
        "仅桌面时切换" to "Only on home screen",
        "去授予「使用情况访问」" to "Grant Usage Access",
        "外观" to "Appearance",
        "背景跟随壁纸" to "Wallpaper background",
        "背景虚化" to "Blur / dim",
        "后台" to "Background",
        "已豁免电池优化" to "Battery optimization off",
        "未豁免电池优化" to "Battery optimization on",
        "不豁免的话锁屏后会被系统冻结" to "Otherwise the system freezes it on lock",
        "去豁免" to "Exempt",
        "自启动" to "Autostart",
        "小米 / HyperOS：应用管理 → 壁纸轮换 → 省电策略「无限制」、自启动「允许」" to
            "Xiaomi / HyperOS: App info → Wall Rotator → Battery: No restrictions, Autostart: Allow",
        "系统限制，只能手动设一次" to "System limit; set manually once",
        "图源" to "Sources",
        "添加文件夹" to "Add folder",
        "移除" to "Remove",
        "已排除 %s 张" to "%s excluded",
        "关于" to "About",
        "开发者" to "Developer",
        "后缀改成 .wpr / .prv / .sec / .wprimg 后，图库和其他应用都读不到，只有本应用能读。" to
            "With suffix .wpr / .prv / .sec / .wprimg, other apps can't see the images.",
        "主题配色" to "Accent color",
        "手动" to "Manual",
        "跟随壁纸" to "Follow wallpaper",
        "色相" to "Hue",
        "饱和度" to "Saturation",
        "取当前壁纸的主色" to "Uses the current wallpaper's dominant color",
        "换壁纸时取一次，最多 5 分钟一次；失败保持原色" to
            "Sampled on wallpaper change, at most every 5 min; keeps last color on failure",

        // ---- 更新 / 导出导入 / 快捷设置 ----
        "检查更新" to "Check for updates",
        "点此检查" to "Tap to check",
        "刚刚检查过" to "Checked just now",
        "检查中…" to "Checking…",
        "已是最新" to "Up to date",
        "检查失败，点此重试" to "Check failed, tap to retry",
        "%s 分钟前检查过" to "Checked %s min ago",
        "%s 小时前检查过" to "Checked %s h ago",
        "%s 天前检查过" to "Checked %s d ago",
        "v%s 可更新" to "v%s available",
        "下载中 %s%%" to "Downloading %s%%",
        "点击安装" to "Tap to install",
        "发现新版本 v%s" to "New version v%s",
        "下载并安装" to "Download & install",
        "以后再说" to "Later",
        "备份" to "Backup",
        "导出配置" to "Export config",
        "导入配置" to "Import config",
        "快捷设置磁贴" to "Quick Settings",
        "添加到快捷设置" to "Add tiles",
        "请在通知栏编辑里手动添加磁贴" to "Add the tiles in Quick Settings edit",
        "磁贴已添加" to "Tiles added",

        // ---- 照片管理（选择 / 删除） ----
        "管理照片" to "Manage photos",
        "选择照片" to "Select photos",
        "已选 %s 张" to "%s selected",
        "全选" to "Select all",
        "取消全选" to "Deselect all",
        "取消" to "Cancel",
        "删除" to "Delete",
        "删除（%s）" to "Delete (%s)",
        "删除这张照片？" to "Delete this photo?",
        "删除 %s 张照片？" to "Delete %s photos?",
        "文件将从文件夹中永久删除，无法恢复。" to
            "The file will be permanently deleted from the folder. This cannot be undone.",
        "已删除 %s 张" to "Deleted %s",
        "已删除 %s 张，%s 张失败" to "Deleted %s, %s failed",
        "删除失败" to "Delete failed",
        "需要重新授权" to "Permission needed",
        "这个文件夹当初只授权了读取，删除需要重新选择它并允许管理文件。" to
            "This folder was granted read-only access. Select it again and allow file management to delete.",
        "去授权" to "Grant access",
        "选的不是原来的文件夹" to "That is not the original folder",

        // ---- 导入照片 ----
        "导入" to "Import",
        "导入图片" to "Import images",
        "先选一个文件夹" to "Choose a folder first",
        "已导入 %s 张" to "Imported %s",
        "已导入 %s 张，跳过 %s 张" to "Imported %s, skipped %s",
        "重复的图片已跳过" to "Duplicates skipped",
        "导入失败" to "Import failed",
        "这个文件夹当初只授权了读取，导入需要重新选择它并允许管理文件。" to
            "This folder was granted read-only access. Select it again and allow file management to import.",

        // ---- 提示消息 ----
        "轮换已开启" to "Rotation on",
        "已选择文件夹" to "Folder selected",
        "已添加文件夹" to "Folder added",
        "已移除文件夹" to "Folder removed",
        "文件夹授权已失效，请重新选择" to "Folder permission expired, choose again",
        "扫描失败: %s" to "Scan failed: %s",
        "还没有收藏，先收藏几张" to "No favorites yet",
        "已排除：%s" to "Excluded: %s",
        "已恢复：%s" to "Restored: %s",
        "没有上一张了" to "No previous wallpaper",
        "切换失败" to "Failed to switch",
        "切换失败: %s" to "Failed to switch: %s",
        "已回到上一张" to "Back to previous",
        "锁屏壁纸已恢复跟随桌面" to "Lock screen follows home again",
        "锁屏壁纸已设置：%s" to "Lock screen set: %s",
        "设置失败" to "Failed to set",
        "配置已导出" to "Config exported",
        "配置已导入" to "Config imported",
        "导出失败" to "Export failed",
        "导入失败：文件格式不对" to "Import failed: invalid file",
        "正在切换…" to "Switching…",
        "已切换" to "Wallpaper changed",
        "已设为「%s」" to "Set to \"%s\"",
        "已收藏：%s" to "Favorited: %s",
        "已取消收藏" to "Unfavorited",
        "轮换进度已重置，从头开始" to "Progress reset",
        "一轮已走完，重新开始第二轮" to "Round finished, starting again",
        "主题色提取失败" to "Theme color extraction failed",
        "知道了" to "OK",
        "无法从当前壁纸提取主题色，已保持上一个颜色。\n\n可能是文件已删除、授权失效，或图片色彩过于单一。" to
            "Couldn't extract a theme color from the current wallpaper; keeping the previous one.\n\n" +
            "The file may be deleted, access expired, or the image too monochrome."
    )
}

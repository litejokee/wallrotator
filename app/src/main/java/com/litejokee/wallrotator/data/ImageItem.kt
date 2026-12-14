// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.data

import android.net.Uri

/**
 * 图片条目。
 *
 * 与原版的关键区别：原版每个 ImageItem 持有完整 Uri 对象 + fileName + lastModified，
 * 图片多了以后整个 List 常驻内存（实测原版 Native Heap 用到 45MB）。
 *
 * 这里改为：
 * - uriString 用 String 而非 Uri 对象（Uri 对象内部有更多结构开销）
 * - 不存 fileName（列表展示时才按需解析）
 * - 列表在 ViewModel 里用 LazyColumn 懒加载，不一次性全量构建对象
 */
data class ImageItem(
    val uriString: String,
    val lastModified: Long
) {
    val uri: Uri get() = Uri.parse(uriString)

    /**
     * 用于列表/预览展示的文件名，按需解析，不常驻。
     *
     * 用 lazy 缓存：排序要按文件名比较 1758 次，每次都跑一遍 Uri.decode +
     * substringAfterLast 就是几万次字符串分配，扫描完能明显卡一下。
     */
    val name: String by lazy {
        // SAF 的 document Uri 形如
        //   .../document/primary%3ADownload%2FFoo%2F2026-11-30%2002_03_42_0.wpr
        // 先整体解码再去掉目录部分，否则会显示成完整路径。
        val decoded = Uri.decode(uriString)
        decoded.substringAfterLast('/').ifEmpty { decoded }
    }

    val displayName: String get() = name
}

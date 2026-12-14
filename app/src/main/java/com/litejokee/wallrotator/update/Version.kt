// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.update

/**
 * 版本号比较。纯函数，不碰网络也不碰 Android，便于单测。
 *
 * 只比较数字段：`1.2.10 > 1.2.9`（按字符串比会得出相反结果，这是最常见的坑）。
 * 非数字段（`-beta`、`+build`）一律当 0 处理——本项目只发正式版，够用。
 */
object Version {

    /** @return 负数表示 [a] 更旧，0 相同，正数表示 [a] 更新 */
    fun compare(a: String, b: String): Int {
        val pa = segments(a)
        val pb = segments(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return if (x > y) 1 else -1
        }
        return 0
    }

    fun isNewer(candidate: String, current: String): Boolean = compare(candidate, current) > 0

    private fun segments(v: String): List<Int> =
        v.trim()
            .removePrefix("v")
            .removePrefix("V")
            .split('.', '-', '+', '_')
            .map { it.toIntOrNull() ?: 0 }
}

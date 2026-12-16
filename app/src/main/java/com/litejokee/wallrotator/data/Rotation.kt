// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.data

import kotlin.random.Random

/**
 * 下一张选谁 —— 纯函数，UI 和后台引擎共用同一套逻辑。
 *
 * 【设计要点】顺序不再是「上张索引 +1」
 * 网格按「收藏 → 未轮到 → 已轮到」分层，随着轮换进行列表每换一次就重排一次，
 * 索引完全不稳定。所以选图只看「还没轮过的池子」：
 *
 * - 顺序模式：池子里第一个（也就是网格里「未轮到」区的最上面那张）
 * - 随机模式：池子里加权随机，收藏 ×3 权重
 *
 * 两种模式都是**不放回**的：抽中即从池子里消失（调用方标记为已轮过），
 * 所以「还剩几张」永远是真话，不会出现同一张被反复抽到、
 * 而进度条一动不动的情况。
 *
 * 池子空了 = 一轮走完，返回 reset=true，调用方清空进度重新开始第二轮。
 */
object Rotation {

    /** 收藏在随机模式下的抽中权重 */
    const val FAVORITE_WEIGHT = 3

    data class Decision(
        val target: ImageItem,
        /** true 表示这一轮已经走完，调用方需要先清空 watched 再接着走 */
        val reset: Boolean
    )

    /**
     * @param items 基准顺序的完整列表（按文件名排好，不能是网格里重排过的顺序）
     * @param watched 已轮过的 Uri
     * @param favorites 收藏的 Uri
     * @param excluded 被排除的 Uri（永远不参与轮换；在 watched 之前过滤，不占进度）
     * @param favoritesOnly 为 true 时只在收藏里选（收藏为空 → 无可选，返回 null）
     * @param currentUri 当前正显示的图。池子只剩/重置后随机可能抽回它，视觉上等于没换
     *                   （用户会以为间隔乱了）；池中还有其他候选时避开它
     */
    fun decide(
        items: List<ImageItem>,
        watched: Set<String>,
        favorites: Set<String>,
        orderMode: String,
        excluded: Set<String> = emptySet(),
        favoritesOnly: Boolean = false,
        currentUri: String? = null
    ): Decision? {
        if (items.isEmpty()) return null

        // 先去掉被排除的 / 非收藏的，得到「可选池」。
        // 排除必须在这里而不是「事到临头跳过」：否则被排除的图永远进不了 watched，
        // 会一直卡在池子头部被反复抽中。
        val base = items.filter { item ->
            item.uriString !in excluded && (!favoritesOnly || item.uriString in favorites)
        }
        if (base.isEmpty()) return null

        // watched 为空时省掉一次 1700+ 元素的过滤
        var pool = if (watched.isEmpty()) base else base.filter { it.uriString !in watched }
        var reset = false
        if (pool.isEmpty()) {
            reset = true
            pool = base
        }

        // 避开当前正在显示的那张（只在池里还有别的候选时）。
        // 仅收藏 + 2 张时：一轮走完重置后随机有 50% 抽回当前图 → 这次看不到变化，
        // 下一次才换 —— 用户看到的就是「有时 10 秒、有时 20 秒」。
        val pick = if (pool.size > 1 && currentUri != null) {
            pool.filter { it.uriString != currentUri }.ifEmpty { pool }
        } else pool

        val target = if (orderMode == Prefs.ORDER_RANDOM) {
            weightedPick(pick, favorites)
        } else {
            pick.first()
        }
        return Decision(target, reset)
    }

    /** 加权随机：收藏 3 份、其它 1 份，不放回由调用方保证 */
    private fun weightedPick(pool: List<ImageItem>, favorites: Set<String>): ImageItem {
        if (pool.size == 1) return pool[0]
        if (favorites.isEmpty()) return pool[Random.nextInt(pool.size)]

        var total = 0
        for (item in pool) total += weightOf(item, favorites)
        if (total <= 0) return pool[Random.nextInt(pool.size)]

        var r = Random.nextInt(total)
        for (item in pool) {
            r -= weightOf(item, favorites)
            if (r < 0) return item
        }
        return pool.last()
    }

    private fun weightOf(item: ImageItem, favorites: Set<String>): Int =
        if (item.uriString in favorites) FAVORITE_WEIGHT else 1
}

// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 选图池的三层过滤：排除 → 仅收藏 → 已轮过（不放回）。
 *
 * 规则错了的后果：
 *  - 排除没在候选池里生效 → 被排除的图进不了 watched，会一直卡在池头被反复抽中
 *  - 仅收藏开启但收藏为空 → 必须返回 null（不能退回成全量）
 */
class RotationTest {

    private fun items(vararg ids: String) =
        ids.map { ImageItem(uriString = "content://test/$it", lastModified = 0L) }

    private fun uri(id: String) = "content://test/$id"

    @Test
    fun `排除的图不参与轮换`() {
        val d = Rotation.decide(
            items = items("a", "b", "c"),
            watched = emptySet(),
            favorites = emptySet(),
            orderMode = Prefs.ORDER_SEQUENTIAL,
            excluded = setOf(uri("a"))
        )
        assertEquals(uri("b"), d!!.target.uriString)
    }

    @Test
    fun `全部被排除时无可选`() {
        val all = items("a", "b")
        val d = Rotation.decide(
            items = all,
            watched = emptySet(),
            favorites = emptySet(),
            orderMode = Prefs.ORDER_SEQUENTIAL,
            excluded = all.map { it.uriString }.toSet()
        )
        assertNull(d)
    }

    @Test
    fun `仅轮换收藏时只在收藏里选`() {
        val d = Rotation.decide(
            items = items("a", "b", "c"),
            watched = emptySet(),
            favorites = setOf(uri("c")),
            orderMode = Prefs.ORDER_SEQUENTIAL,
            favoritesOnly = true
        )
        assertEquals(uri("c"), d!!.target.uriString)
    }

    @Test
    fun `仅轮换收藏但没有收藏时返回空`() {
        val d = Rotation.decide(
            items = items("a", "b"),
            watched = emptySet(),
            favorites = emptySet(),
            orderMode = Prefs.ORDER_SEQUENTIAL,
            favoritesOnly = true
        )
        assertNull(d)
    }

    @Test
    fun `收藏被排除后同样不选`() {
        val d = Rotation.decide(
            items = items("a", "b", "c"),
            watched = emptySet(),
            favorites = setOf(uri("a"), uri("b")),
            orderMode = Prefs.ORDER_SEQUENTIAL,
            excluded = setOf(uri("a")),
            favoritesOnly = true
        )
        assertEquals(uri("b"), d!!.target.uriString)
    }

    @Test
    fun `可选的都轮过之后从头开始并标记 reset`() {
        val all = items("a", "b", "c")
        val d = Rotation.decide(
            items = all,
            watched = setOf(uri("a"), uri("b")), // c 被排除，可选池已全部轮完
            favorites = emptySet(),
            orderMode = Prefs.ORDER_SEQUENTIAL,
            excluded = setOf(uri("c"))
        )
        assertNotNull(d)
        assertTrue(d!!.reset)
        assertEquals(uri("a"), d.target.uriString)
    }

    @Test
    fun `随机模式不会抽到被排除的图`() {
        val all = items("a", "b", "c")
        repeat(40) {
            val d = Rotation.decide(
                items = all,
                watched = emptySet(),
                favorites = emptySet(),
                orderMode = Prefs.ORDER_RANDOM,
                excluded = setOf(uri("a"), uri("b"))
            )
            assertEquals(uri("c"), d!!.target.uriString)
        }
    }

    @Test
    fun `重置后随机不抽回当前这张`() {
        val all = items("a", "b")
        val fav = setOf(uri("a"), uri("b"))
        repeat(40) {
            val d = Rotation.decide(
                items = all,
                watched = fav, // 两张都轮过 → 触发重置
                favorites = fav,
                orderMode = Prefs.ORDER_RANDOM,
                favoritesOnly = true,
                currentUri = uri("a")
            )
            assertTrue(d!!.reset)
            assertEquals(uri("b"), d.target.uriString)
        }
    }

    @Test
    fun `池里只有当前这一张时仍会选它`() {
        val d = Rotation.decide(
            items = items("a"),
            watched = emptySet(),
            favorites = setOf(uri("a")),
            orderMode = Prefs.ORDER_SEQUENTIAL,
            favoritesOnly = true,
            currentUri = uri("a")
        )
        assertEquals(uri("a"), d!!.target.uriString)
    }
}

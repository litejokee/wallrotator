// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 版本比较的真值表。
 *
 * 这个函数决定「要不要提示更新」，错了会有两种后果：
 * - 判断成"没更新"：用户永远收不到新版本
 * - 判断成"有更新"：每次打开都提示升级到同一个版本（很烦）
 * 所以按字符串直接比是绝对不行的（"1.2.10" < "1.2.9"）。
 */
class VersionTest {

    @Test
    fun `补丁号按数字比较而不是字符串`() {
        assertTrue(Version.isNewer("1.2.10", "1.2.9"))
        assertTrue(Version.isNewer("1.10.0", "1.9.9"))
        assertFalse(Version.isNewer("1.2.9", "1.2.10"))
    }

    @Test
    fun `相同版本不算新版本`() {
        assertEquals(0, Version.compare("1.3.0", "1.3.0"))
        assertFalse(Version.isNewer("1.3.0", "1.3.0"))
    }

    @Test
    fun `v 前缀与空白不影响比较`() {
        assertEquals(0, Version.compare("v1.3.0", "1.3.0"))
        assertEquals(0, Version.compare(" 1.3.0 ", "v1.3.0"))
        assertTrue(Version.isNewer("V1.3.1", "1.3.0"))
    }

    @Test
    fun `位数不同时缺的段按 0 处理`() {
        assertEquals(0, Version.compare("1.3", "1.3.0"))
        assertTrue(Version.isNewer("1.3.0.1", "1.3.0"))
        assertFalse(Version.isNewer("1.3", "1.3.0.1"))
    }

    @Test
    fun `预发布后缀不参与比较`() {
        assertEquals(0, Version.compare("1.3.0-beta", "1.3.0"))
        assertTrue(Version.isNewer("1.3.1-beta", "1.3.0"))
    }

    @Test
    fun `大幅跨版本`() {
        assertTrue(Version.isNewer("2.0.0", "1.99.99"))
        assertFalse(Version.isNewer("1.99.99", "2.0.0"))
    }
}

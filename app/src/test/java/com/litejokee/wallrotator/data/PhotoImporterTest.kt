// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 导入命名规则：统一 .wpr、同名同大小跳过、重名不覆盖 */
class PhotoImporterTest {

    @Test
    fun `文件名去后缀并清理路径符号`() {
        assertEquals("IMG_20261231_1200", PhotoImporter.baseName("IMG_20261231_1200.jpg"))
        assertEquals("a_b", PhotoImporter.baseName("a/b.png"))
        assertEquals("image", PhotoImporter.baseName(""))
        assertEquals("image", PhotoImporter.baseName(".hidden"))
    }

    @Test
    fun `同名同大小算重复`() {
        assertTrue(PhotoImporter.isSameFile(2048L, 2048L))
        assertFalse(PhotoImporter.isSameFile(2048L, 1024L))
        assertFalse(PhotoImporter.isSameFile(null, 2048L))
        // 源大小未知时，同名即算重复
        assertTrue(PhotoImporter.isSameFile(2048L, -1L))
    }

    @Test
    fun `重名自动加序号且始终保留 wpr 后缀`() {
        assertEquals("cat.wpr", PhotoImporter.uniqueName("cat", emptySet()))
        assertEquals("cat-1.wpr", PhotoImporter.uniqueName("cat", setOf("cat.wpr")))
        assertEquals(
            "cat-2.wpr",
            PhotoImporter.uniqueName("cat", setOf("cat.wpr", "cat-1.wpr"))
        )
    }
}

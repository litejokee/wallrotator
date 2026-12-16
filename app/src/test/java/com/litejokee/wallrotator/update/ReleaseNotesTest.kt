// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 更新弹窗里的 Markdown 清理：不能把 ## / ** / 反引号原样给用户看 */
class ReleaseNotesTest {

    @Test
    fun `标题粗体代码列表符号都清掉`() {
        val md = """
            ## 这次加了七样东西

            ### 1. 快捷设置磁贴
            下拉通知栏里多两个开关：**壁纸轮换**（开关）和 `换一张壁纸`。

            - **排除**：不再参与轮换
            - 仅轮换收藏

            ---
            1. 第一步
            2. 第二步
        """.trimIndent()
        val text = ReleaseNotes.format(md)
        assertFalse(text.contains("#"))
        assertFalse(text.contains("**"))
        assertFalse(text.contains("`"))
        assertFalse(text.contains("---"))
        assertTrue(text.contains("这次加了七样东西"))
        assertTrue(text.contains("• 排除：不再参与轮换"))
        assertTrue(text.contains("1. 第一步"))
        assertTrue(text.contains("2. 第二步"))
        assertTrue(text.contains("壁纸轮换（开关）"))
    }

    @Test
    fun `链接图片只留文字`() {
        val md = "看 [发布页](https://example.com) 和 ![截图](https://example.com/a.png)"
        val text = ReleaseNotes.format(md)
        assertEquals("看 发布页 和 截图", text)
    }

    @Test
    fun `超出行数截断并加省略号`() {
        val md = (1..40).joinToString("\n") { "第 $it 行" }
        val lines = ReleaseNotes.format(md, maxLines = 24).lines()
        assertEquals(25, lines.size)
        assertEquals("…", lines.last())
    }

    @Test
    fun `连续空行压成一个`() {
        val text = ReleaseNotes.format("a\n\n\n\nb")
        assertEquals("a\n\nb", text)
    }
}

// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** SAF 树内文档 Uri → 所属 tree Uri：删除权限是按 tree 授予的，必须解析对 */
class PhotoFilesTest {

    @Test
    fun `从树内文档 Uri 取 tree Uri`() {
        val doc = "content://com.android.externalstorage.documents/tree/primary%3APictures/document/primary%3APictures%2F2026-11-30%2002_03_42_0.wpr"
        assertEquals(
            "content://com.android.externalstorage.documents/tree/primary%3APictures",
            PhotoFiles.treeUriString(doc)
        )
    }

    @Test
    fun `tree Uri 自身再解析结果不变`() {
        val tree = "content://com.android.externalstorage.documents/tree/primary%3ADownload%2FFoo"
        assertEquals(tree, PhotoFiles.treeUriString(tree))
    }

    @Test
    fun `不是文档 Uri 时返回空`() {
        assertNull(PhotoFiles.treeUriString("content://media/external/images/media/123"))
        assertNull(PhotoFiles.treeUriString("file:///sdcard/a.jpg"))
        assertNull(PhotoFiles.treeUriString(""))
    }
}

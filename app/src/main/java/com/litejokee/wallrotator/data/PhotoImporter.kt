// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log

/**
 * 把外部图片（分享进来的 / 系统照片选择器选的）导入到图源文件夹。
 *
 * 代替以前「保存图片 → 手动改后缀 → 手动移动到图源目录」三步：
 * - 读源图 → 在目标文件夹根目录新建文档，文件名统一改成私密后缀 .wpr
 * - **不复制**：MIME 用 application/octet-stream，防止系统按 MIME 自动补上 .jpg
 * - 判重：目标里已有同名同大小的文件 → 视为同一张，跳过
 * - 重名不同大小：自动加 -1、-2 后缀，不覆盖已有文件
 * - 失败不留下半截文件：写失败就把刚建的文档删掉
 */
object PhotoImporter {

    private const val TAG = "PhotoImporter"
    private const val PRIVATE_SUFFIX = "wpr"
    private const val COPY_BUFFER = 64 * 1024

    data class Summary(val imported: Int, val skipped: Int, val failed: Int)

    /**
     * @param destTree 目标文件夹的 SAF tree Uri（第一个图源）
     * @param sources 待导入的 content Uri 列表
     */
    fun import(resolver: ContentResolver, destTree: Uri, sources: List<Uri>): Summary {
        val treeDocId = DocumentsContract.getTreeDocumentId(destTree)
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(destTree, treeDocId)
        val existing = listExisting(resolver, destTree, treeDocId)

        var imported = 0
        var skipped = 0
        var failed = 0
        for (src in sources) {
            try {
                val (rawName, size) = sourceMeta(resolver, src)
                val base = baseName(rawName)
                if (isSameFile(existing["$base.$PRIVATE_SUFFIX"], size)) {
                    skipped++
                    Log.i(TAG, "跳过重复图: $rawName")
                    continue
                }
                val name = uniqueName(base, existing.keys)
                val created = runCatching {
                    DocumentsContract.createDocument(
                        resolver, parentDocUri, "application/octet-stream", name
                    )
                }.getOrNull()
                if (created == null) {
                    failed++
                    continue
                }

                val copied = runCatching {
                    resolver.openInputStream(src).use { input ->
                        checkNotNull(input) { "无法读取源图片" }
                        resolver.openOutputStream(created, "w").use { out ->
                            checkNotNull(out) { "无法写入目标文件" }
                            val buf = ByteArray(COPY_BUFFER)
                            var total = 0L
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                total += n
                            }
                            check(total > 0) { "源文件为空" }
                        }
                    }
                }
                if (copied.isSuccess) {
                    existing[name] = size
                    imported++
                } else {
                    Log.w(TAG, "复制失败: $rawName", copied.exceptionOrNull())
                    // 不留半截文件
                    runCatching { DocumentsContract.deleteDocument(resolver, created) }
                    failed++
                }
            } catch (e: Exception) {
                Log.w(TAG, "导入失败: $src", e)
                failed++
            }
        }
        return Summary(imported, skipped, failed)
    }

    /** 原文件名 → 去掉后缀、去路径符号的基础名；空则 image */
    internal fun baseName(rawName: String): String =
        rawName.substringBeforeLast('.', rawName)
            .replace('/', '_')
            .replace('\\', '_')
            .trim()
            .ifEmpty { "image" }

    /** 目标里已有同名文件且大小一致 → 同一张图；源大小未知时同名即视为重复 */
    internal fun isSameFile(existingSize: Long?, sourceSize: Long): Boolean =
        existingSize != null && (sourceSize <= 0L || existingSize == sourceSize)

    /** 重名就加 -1、-2…，返回最终文件名（始终带 .wpr） */
    internal fun uniqueName(base: String, existingNames: Set<String>): String {
        var name = "$base.$PRIVATE_SUFFIX"
        var seq = 1
        while (name in existingNames) {
            name = "$base-$seq.$PRIVATE_SUFFIX"
            seq++
        }
        return name
    }

    /** 目标文件夹现有文件：名字 → 大小 */
    private fun listExisting(
        resolver: ContentResolver,
        destTree: Uri,
        treeDocId: String
    ): MutableMap<String, Long> {
        val map = HashMap<String, Long>()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(destTree, treeDocId)
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        resolver.query(childrenUri, cols, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                if (c.getString(2) == FolderScanner.MIME_DIRECTORY) continue
                val name = c.getString(0) ?: continue
                map[name] = if (c.isNull(1)) -1L else c.getLong(1)
            }
        }
        return map
    }

    /** 源图名字与大小（拿不到就退回默认名 / -1） */
    private fun sourceMeta(resolver: ContentResolver, uri: Uri): Pair<String, Long> {
        var name = "image"
        var size = -1L
        runCatching {
            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null, null, null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (ni >= 0) c.getString(ni)?.let { name = it }
                    val si = c.getColumnIndex(OpenableColumns.SIZE)
                    if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
                }
            }
        }
        return name to size
    }
}

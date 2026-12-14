// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * 文件夹扫描器。
 *
 * 修复的原版问题：
 * 1. 原版在 Dispatchers.Main（UI 主线程）扫描 → 图片多了界面卡死
 *    这里强制 Dispatchers.IO
 * 2. 原版 computeSignature 要再遍历一遍全量列表算哈希 → 扫两遍
 *    这里扫描时顺带累加，只遍历一次
 * 3. 原版没有分页，一次性构建全量对象列表
 *    这里提供分页接口，UI 用 LazyColumn 按需加载
 */
class FolderScanner(private val resolver: ContentResolver) {

    companion object {
        /** 原始图片后缀 */
        val BUILTIN_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "bmp", "heic")

        /** 私密后缀：系统图库和 MediaStore 不识别，只有本 app 认 */
        val PRIVATE_EXTENSIONS = setOf("wpr", "prv", "sec", "wprimg")

        const val MIME_DIRECTORY = "vnd.android.document/directory"

        private const val TAG = "FolderScanner"
        private const val PAGE_SIZE = 200
    }

    /**
     * 扫描文件夹，返回图片列表。
     *
     * @param folderUri SAF 授权的文件夹 Uri
     * @param extensions 接受的后缀集合（默认原始 + 私密）
     * @param limit 最多返回多少条（0 = 不限）。用于列表懒加载
     * @param offset 跳过前多少条
     */
    suspend fun scan(
        folderUri: Uri,
        extensions: Set<String> = BUILTIN_EXTENSIONS + PRIVATE_EXTENSIONS,
        limit: Int = 0,
        offset: Int = 0
    ): List<ImageItem> = withContext(Dispatchers.IO) {
        val treeDocId = DocumentsContract.getTreeDocumentId(folderUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(folderUri, treeDocId)

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        val result = ArrayList<ImageItem>()
        var skipped = 0

        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val modCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

            while (cursor.moveToNext()) {
                // 跳过子目录
                val mime = cursor.getString(mimeCol)
                if (mime == MIME_DIRECTORY) continue

                val name = cursor.getString(nameCol) ?: continue
                // 隐藏文件跳过
                if (name.startsWith(".")) continue

                val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                if (ext.isEmpty() || ext !in extensions) continue

                if (skipped < offset) {
                    skipped++
                    continue
                }

                val docId = cursor.getString(idCol)
                val fileUri = DocumentsContract.buildDocumentUriUsingTree(folderUri, docId)
                result.add(
                    ImageItem(
                        uriString = fileUri.toString(),
                        lastModified = cursor.getLong(modCol)
                    )
                )

                if (limit > 0 && result.size >= limit) break
            }
        }

        result
    }

    /**
     * 只统计数量，不构建对象。用于「共 N 张」这类展示，避免全量遍历的内存开销。
     */
    suspend fun count(
        folderUri: Uri,
        extensions: Set<String> = BUILTIN_EXTENSIONS + PRIVATE_EXTENSIONS
    ): Int = withContext(Dispatchers.IO) {
        val treeDocId = DocumentsContract.getTreeDocumentId(folderUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(folderUri, treeDocId)

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )

        var n = 0
        var rows = 0
        var dirs = 0
        var hidden = 0
        var noExt = 0
        var wrongExt = 0
        val wrongExtSamples = LinkedHashSet<String>()

        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                rows++
                if (cursor.getString(mimeCol) == MIME_DIRECTORY) { dirs++; continue }
                val name = cursor.getString(nameCol) ?: continue
                if (name.startsWith(".")) { hidden++; continue }
                val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                if (ext.isEmpty()) { noExt++; continue }
                if (ext !in extensions) {
                    wrongExt++
                    if (wrongExtSamples.size < 8) wrongExtSamples.add(ext)
                    continue
                }
                n++
            }
        } ?: Log.e(TAG, "query 返回 null cursor: $childrenUri")

        Log.i(
            TAG,
            "count=$n | cursor总行=$rows 目录=$dirs 隐藏=$hidden 无后缀=$noExt 后缀不符=$wrongExt" +
                (if (wrongExtSamples.isNotEmpty()) " | 不符样例=$wrongExtSamples" else "")
        )
        n
    }

    /**
     * 计算文件夹内容签名，用于判断「图片有没有增删」。
     *
     * 原版做法：遍历全量 List<ImageItem> 取 max(lastModified) 拼字符串 → 要扫两遍。
     * 这里：直接用 cursor 累加，单次遍历，且不构建任何对象。
     */
    suspend fun signature(
        folderUri: Uri,
        extensions: Set<String> = BUILTIN_EXTENSIONS + PRIVATE_EXTENSIONS
    ): String = withContext(Dispatchers.IO) {
        val treeDocId = DocumentsContract.getTreeDocumentId(folderUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(folderUri, treeDocId)

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        var count = 0
        var maxModified = 0L
        var hashAcc = 0L

        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val modCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

            while (cursor.moveToNext()) {
                if (cursor.getString(mimeCol) == MIME_DIRECTORY) continue
                val name = cursor.getString(nameCol) ?: continue
                if (name.startsWith(".")) continue
                val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                if (ext !in extensions) continue

                val mod = cursor.getLong(modCol)
                count++
                if (mod > maxModified) maxModified = mod
                // 用文件名哈希累加，文件名变了签名也会变
                hashAcc = hashAcc * 31 + name.hashCode()
            }
        }

        "${count}_${maxModified}_${hashAcc}"
    }

    /** 默认分页大小 */
    fun pageSize(): Int = PAGE_SIZE
}

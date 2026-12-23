// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract

/**
 * 图库文件操作（SAF）。
 *
 * 私密后缀（.wpr / .prv / .sec / .wprimg）的文件在系统图库和文件管理器里都看不到，
 * 不想要了只能靠本 App 自己删 —— 所以删除放到这里做，并且删完要清掉 App 内所有引用
 * （见 Prefs.forgetImage）。
 */
object PhotoFiles {

    /**
     * 从「树内文档 Uri」反推所属的 tree Uri。
     *
     * SAF 的文档 Uri 形如：
     *   content://authority/tree/primary%3APictures/document/primary%3APictures%2Ffoo.wpr
     * 持久化授权是按 tree 授予的，判断能否删除必须拿 tree Uri 去和授权列表比对。
     *
     * 纯字符串切分、保留原始编码：用 Uri.pathSegments 会先解码再 buildTreeDocumentUri
     * 重新编码，不同 ROM 的编码细节可能对不上。
     */
    fun treeUriOf(documentUri: Uri): Uri? =
        treeUriString(documentUri.toString())?.let(Uri::parse)

    internal fun treeUriString(documentUri: String): String? {
        val schemeIdx = documentUri.indexOf("://")
        if (schemeIdx < 0) return null
        val authEnd = documentUri.indexOf('/', schemeIdx + 3)
        if (authEnd < 0) return null
        val rest = documentUri.substring(authEnd + 1)
        val segments = rest.split('/')
        val treeIdx = segments.indexOf("tree")
        if (treeIdx < 0 || treeIdx + 1 >= segments.size) return null
        val treeId = segments[treeIdx + 1]
        if (treeId.isEmpty()) return null
        return documentUri.substring(0, authEnd + 1) + "tree/" + treeId
    }

    /** 当前是否持有该文档所属文件夹的写权限（拿到它才能删除） */
    fun canWrite(resolver: ContentResolver, documentUri: Uri): Boolean {
        val tree = treeUriOf(documentUri) ?: return false
        return resolver.persistedUriPermissions.any {
            it.isWritePermission && it.uri == tree
        }
    }

    /** 永久删除文档；失败（不存在 / 无权限 / 提供方拒绝）返回 false */
    fun delete(resolver: ContentResolver, documentUri: Uri): Boolean =
        runCatching { DocumentsContract.deleteDocument(resolver, documentUri) }.getOrDefault(false)
}

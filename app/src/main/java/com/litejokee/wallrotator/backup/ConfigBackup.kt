// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.backup

import android.content.Context
import android.net.Uri
import com.litejokee.wallrotator.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 配置导出 / 导入：一个 JSON 文件，走 SAF（用户自己挑存哪）。
 *
 * 不申请存储权限、不上传网络 —— 文件就在用户选的位置。
 * JSON 的字段规则在 [Prefs.exportJson] / [Prefs.importJson] 里。
 */
object ConfigBackup {

    suspend fun export(context: Context, prefs: Prefs, uri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val json = prefs.exportJson()
                val out = context.contentResolver.openOutputStream(uri, "wt")
                    ?: return@withContext false
                out.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                true
            } catch (t: Throwable) {
                false
            }
        }

    suspend fun import(context: Context, prefs: Prefs, uri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val input = context.contentResolver.openInputStream(uri)
                    ?: return@withContext false
                val text = input.use { it.readBytes().toString(Charsets.UTF_8) }
                prefs.importJson(text)
            } catch (t: Throwable) {
                false
            }
        }
}

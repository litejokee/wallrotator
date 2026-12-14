// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val versionName: String,
    val downloadUrl: String,
    val notes: String,
    val sizeBytes: Long
)

/**
 * 查 GitHub Releases，挑出版本号最高的正式版。
 *
 * 【为什么不用 /releases/latest】
 * 那个接口的「latest」按 release 关联 commit 的时间排序，而且带 CDN 缓存：
 * 实测新建了一个更高的 tag 之后，它仍然返回旧版本好几十分钟。对于"发完版
 * 立刻要能看到更新"的场景，这是不可接受的。
 * 这里改成拉最近几条 release，自己按版本号取最大——语义明确，也不怕缓存。
 *
 * 【容错原则】
 * 更新检查是"锦上添花"，任何异常都必须安静失败：不能因为公司网络拦了 GitHub
 * 就弹红框打断用户。所以只返回 null，不把异常抛给 UI。
 */
object GithubUpdate {

    private const val LIST_URL =
        "https://api.github.com/repos/litejokee/wallrotator/releases?per_page=5"
    private const val TIMEOUT_MS = 10_000

    suspend fun fetchLatest(): UpdateInfo? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(LIST_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "WallRotator-Android")
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
            }
            if (conn.responseCode != 200) return@withContext null
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            pickHighest(parseList(text))
        } catch (t: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /** 拆出来便于单独验证解析与挑选逻辑 */
    internal fun pickHighest(list: List<UpdateInfo>): UpdateInfo? =
        list.reduceOrNull { a, b ->
            if (Version.compare(b.versionName, a.versionName) > 0) b else a
        }

    internal fun parseList(json: String): List<UpdateInfo> = try {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                // 草稿和预发布不参与，避免测试包被当成正式更新推给所有人
                if (obj.optBoolean("draft") || obj.optBoolean("prerelease")) continue
                parseOne(obj)?.let { add(it) }
            }
        }
    } catch (t: Throwable) {
        emptyList()
    }

    private fun parseOne(obj: JSONObject): UpdateInfo? {
        val tag = obj.optString("tag_name").trim().removePrefix("v").removePrefix("V")
        if (tag.isBlank()) return null

        val assets = obj.optJSONArray("assets") ?: return null
        var url = ""
        var size = 0L
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                url = a.optString("browser_download_url")
                size = a.optLong("size")
                break
            }
        }
        if (url.isBlank()) return null
        return UpdateInfo(tag, url, obj.optString("body"), size)
    }
}

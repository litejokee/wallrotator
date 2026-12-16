// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.update

/**
 * 把 GitHub Release 正文（Markdown）收拾成纯文本，供更新弹窗直接显示。
 *
 * GitHub 的 release body 天生是 Markdown（`##`、`**`、`- ` 等），
 * 原样塞进 AlertDialog 会满屏符号（v1.4.0 实测）。
 * 维护者写 release notes 时不必迁就客户端，这里统一去符号：
 * - 标题 / 引用去掉前缀
 * - 有序 / 无序列表保留层级感（`- ` → `• `），有序列表原样
 * - 粗体、行内代码、链接、图片转成文字
 * - 分隔线、代码围栏去掉；连续空行压成一个
 */
object ReleaseNotes {

    private val HR = Regex("^[-*_]{3,}$")
    private val ORDERED = Regex("^\\d+[.)]\\s+")
    private val IMAGE = Regex("!\\[([^]]*)]\\([^)]*\\)")
    private val LINK = Regex("\\[([^]]+)]\\([^)]+\\)")
    private val CODE = Regex("`([^`]*)`")

    fun format(markdown: String, maxLines: Int = 24): String {
        val out = ArrayList<String>()
        var inCode = false
        for (raw in markdown.lineSequence()) {
            val t = raw.trim()
            if (t.startsWith("```")) {
                inCode = !inCode
                continue
            }
            if (inCode) {
                out.add(raw.trimEnd())
                continue
            }
            if (t.isEmpty()) {
                if (out.isNotEmpty() && out.last().isNotEmpty()) out.add("")
                continue
            }
            if (HR.matches(t)) continue

            val cleaned = when {
                t.startsWith("#") -> t.trimStart('#').trim()
                t.startsWith(">") -> t.trimStart('>').trim()
                t.startsWith("- ") || t.startsWith("* ") || t.startsWith("+ ") ->
                    "• " + t.substring(2).trim()
                ORDERED.containsMatchIn(t) -> t
                else -> t
            }
            val line = inline(cleaned)
            if (line.isNotEmpty()) out.add(line)
        }
        while (out.isNotEmpty() && out.last().isEmpty()) out.removeAt(out.lastIndex)
        if (out.size <= maxLines) return out.joinToString("\n")
        return out.take(maxLines).joinToString("\n") + "\n…"
    }

    private fun inline(s: String): String {
        var r = IMAGE.replace(s) { it.groupValues[1] }
        r = LINK.replace(r) { it.groupValues[1] }
        r = CODE.replace(r) { it.groupValues[1] }
        r = r.replace("**", "").replace("__", "").replace("~~", "")
        return r.trim()
    }
}

// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.util

/**
 * 颜色小工具。
 *
 * 只用 android.graphics.Color 的 HSV 转换，不引外部调色库：
 * androidx.palette 会额外带进来几十 KB 和一套 swatch 打分逻辑，
 * 而这里要的只是「从一张缩略图里挑一个鲜艳的主色」，
 * 自己统计颜色直方图反而更可控（可以直接按饱和度加权）。
 */
object ColorUtils {

    /** ARGB -> [h(0..360), s(0..1), v(0..1)] */
    fun toHsv(argb: Int): FloatArray {
        val out = FloatArray(3)
        android.graphics.Color.colorToHSV(argb, out)
        return out
    }

    fun hsv(h: Float, s: Float, v: Float): Int = android.graphics.Color.HSVToColor(
        floatArrayOf(
            ((h % 360f) + 360f) % 360f,
            s.coerceIn(0f, 1f),
            v.coerceIn(0f, 1f)
        )
    )

    /** 旋转色相，用来造渐变里的第二个色 */
    fun shiftHue(argb: Int, degrees: Float): Int {
        val hsv = toHsv(argb)
        return hsv(hsv[0] + degrees, hsv[1], hsv[2])
    }

    /**
     * 把任意颜色「拉成能用的强调色」。
     *
     * 直接从壁纸里取出来的主色经常是灰蓝、米黄这种低彩度色，
     * 拿去做按钮描边会糊在背景里。这里设一个彩度/明度下限，
     * 既保留壁纸的色相倾向，又保证任何背景上都能看清。
     */
    fun harmonize(argb: Int): Int {
        val hsv = toHsv(argb)
        val s = hsv[1].coerceIn(0.52f, 0.95f)
        val v = hsv[2].coerceIn(0.78f, 1f)
        return hsv(hsv[0], s, v)
    }

    /** 简单亮度判断，决定叠在上面的字用白还是黑 */
    fun isLight(argb: Int): Boolean {
        val hsv = toHsv(argb)
        return hsv[2] > 0.72f && hsv[1] < 0.45f
    }
}

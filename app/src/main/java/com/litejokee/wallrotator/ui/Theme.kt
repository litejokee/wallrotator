// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.litejokee.wallrotator.data.Prefs
import com.litejokee.wallrotator.util.ColorUtils

/**
 * 主题强调色的派生结果。
 *
 * 整个 UI 只用两个色（base / alt）做渐变，加一个低透明度底；
 * 全部从「一个 ARGB 主色」派生，所以手动预设、自定义取色、跟随壁纸
 * 三条路径最终都只需要往这里塞一个 Int。
 */
data class Accent(
    val base: Color,
    val alt: Color,
    val soft: Color
) {
    /** 主按钮/选中态的渐变 */
    val gradient: Brush get() = Brush.horizontalGradient(listOf(base, alt))

    companion object {
        val Default: Accent = from(Prefs.DEFAULT_ACCENT)

        fun from(argb: Int): Accent {
            // 不做 harmonize：手动选的色、预设色都是用户明确要的，
            // 再夹一次饱和度会让取色器滑杆「自己往回弹」。
            // 从壁纸提取出来的色在 ThemeExtractor 里已经处理过了。
            return Accent(
                base = Color(argb),
                // 色相后移 24° —— 两个色拉开一点，渐变才有体积感
                alt = Color(ColorUtils.shiftHue(argb, 24f)),
                soft = Color(argb).copy(alpha = 0.16f)
            )
        }
    }
}

/** 全应用共享的强调色。由 MainActivity 按当前设置 provide */
val LocalAccent = staticCompositionLocalOf { Accent.Default }

/**
 * 预设色板。
 *
 * 8 个色相刻意均匀铺开（蓝/紫/靛青/青/绿/橙/玫红/金），
 * 任选一个都能和玻璃质感的灰底拉开对比。
 */
object AccentPresets {
    val items: List<Pair<String, Int>> = listOf(
        "远山蓝" to 0xFF5B7CFF.toInt(),
        "暮光紫" to 0xFF7B5BFF.toInt(),
        "靛青" to 0xFF3D6BE0.toInt(),
        "湖水青" to 0xFF22B7C9.toInt(),
        "薄荷绿" to 0xFF2FBF87.toInt(),
        "落日橙" to 0xFFFF8A3D.toInt(),
        "胭脂" to 0xFFF0537A.toInt(),
        "琥珀金" to 0xFFE0A02A.toInt()
    )
}

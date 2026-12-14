// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

/**
 * 液态玻璃（Liquid Glass）视觉体系。
 *
 * 做法和 iOS 26 / HyperOS 的毛玻璃一致，但只用 Compose 原生能力：
 *
 * 1. **背景层**：当前壁纸铺满 + 高斯模糊（Modifier.blur）
 * 2. **色调层**：半透明纯色叠加，保证前景文字对比度
 * 3. **玻璃卡片**：半透明填充 + 1dp 渐变描边 + 圆角
 *    描边是关键——真实玻璃边缘会折射出亮边，没有描边的半透明色块
 *    看起来像「贴纸」而不是玻璃。
 *
 * 为什么不做实时背景模糊（backdrop blur）：
 * Compose 的 Modifier.blur 作用于自身内容，做实时背景模糊需要
 * RenderEffect + graphicsLayer 组合，滚动时每帧重算，开销大且部分机型不支持。
 * 这里「壁纸层只模糊一次」，滚动时零额外开销。
 */
object Glass {

    /** 卡片圆角 */
    val cardShape = RoundedCornerShape(22.dp)

    /** 小圆角（按钮、输入框） */
    val smallShape = RoundedCornerShape(14.dp)

    /** 胶囊形（标签、分段控件） */
    val pillShape = RoundedCornerShape(50)

    /**
     * 玻璃表面：半透明垂直渐变。
     *
     * @param dark 深色模式。深色用黑底，浅色用白底
     * @param intensity 不透明度基数
     */
    fun surfaceBrush(dark: Boolean, intensity: Float = 0.28f): Brush {
        val base = if (dark) Color.Black else Color.White
        val alpha = if (dark) intensity + 0.16f else intensity + 0.34f
        return Brush.verticalGradient(
            listOf(
                base.copy(alpha = (alpha + 0.06f).coerceAtMost(1f)),
                base.copy(alpha = alpha.coerceAtMost(1f))
            )
        )
    }

    /** 玻璃边缘：左上偏亮、右下偏暗，模拟折射 */
    fun edgeBrush(dark: Boolean): Brush = Brush.linearGradient(
        listOf(
            if (dark) Color.White.copy(alpha = 0.26f) else Color.White.copy(alpha = 0.85f),
            if (dark) Color.White.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.18f)
        )
    )

    fun border(dark: Boolean, width: Dp = 1.dp): BorderStroke =
        BorderStroke(width, edgeBrush(dark))
}

/** 玻璃卡片容器 */
@Composable
fun GlassCard(
    dark: Boolean,
    modifier: Modifier = Modifier,
    contentPadding: Dp = 16.dp,
    shape: Shape = Glass.cardShape,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(Glass.surfaceBrush(dark), shape)
            .border(Glass.border(dark), shape)
    ) {
        Box(modifier = Modifier.padding(PaddingValues(contentPadding)), content = content)
    }
}

/**
 * 全屏壁纸背景：模糊壁纸 + 色调叠加。
 *
 * @param imageModel 壁纸图（Uri / String）
 * @param scrimAlpha 虚化强度 0..1：0 = 原图清晰，1 = 最糊最暗
 */
@Composable
fun WallpaperBackdrop(
    imageModel: Any?,
    dark: Boolean,
    scrimAlpha: Float,
    maxBlur: Dp = 28.dp,
    content: @Composable BoxScope.() -> Unit
) {
    // 模糊要跟着滑杆走，不能是常数。
    //
    // 【为什么】之前模糊恒为 28dp，滑杆只改压暗 —— 用户把「遮罩」拉到 0，
    // 图还是糊的，自然会觉得「我明明拉到 0 了怎么没变化」。一个滑杆就该
    // 控制一件事的完整效果：它叫虚化，就得同时决定模糊和压暗。
    // 60% 正好对应满额 28dp，所以默认观感和旧版一致。
    val blur = maxBlur * (scrimAlpha / 0.6f).coerceIn(0f, 1f)
    // 渐变兜底必须**常驻在最底层**，不能只在「没有壁纸」时画。
    // 背景图是异步解码的，页面刚组合出来的那几帧里 AsyncImage 还什么都没画，
    // 这时如果没有底色，透出去的就是窗口背景（浅色主题下是纯白）——
    // 页面切换时那道白光就是这么来的。
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    if (dark) listOf(Color(0xFF14161C), Color(0xFF232838))
                    else listOf(Color(0xFFE8EEFF), Color(0xFFF7F3FF))
                )
            )
    ) {
        // 换壁纸时背景不再「啪」地一下换掉 —— 350ms 交叉淡入，
        // 观感上像是壁纸自己慢慢显影，而不是界面闪了一下。
        // 交叉期间两层都是 420px 的缩略图，多一层的代价可以忽略。
        Crossfade(
            targetState = imageModel,
            animationSpec = tween(350),
            label = "backdropCrossfade"
        ) { model ->
            if (model != null) {
                // 背景要整张铺满再模糊，分辨率低一点完全看不出来，
                // 但能省掉十几 MB 内存（原图 2160x3840 一张 33MB）
                AsyncImage(
                    model = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                        .data(model)
                        .size(420)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        // blur(0.dp) 在部分 Compose 版本上不被接受，这里显式跳过
                        .then(if (blur > 0.dp) Modifier.blur(blur) else Modifier)
                )
            } else {
                // 底色已经在最底层铺好了，这里什么都不画
                Spacer(Modifier.fillMaxSize())
            }
        }

        if (imageModel != null) {
            // 色调层：深色压黑、浅色压白。
            // 浅色模式不能用同等强度——白色叠 60% 会把壁纸糊成一片白，
            // 玻璃感全丢。这里浅色用 45% 强度，壁纸纹理仍能透出来。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (dark) Color.Black.copy(alpha = scrimAlpha.coerceIn(0f, 0.92f))
                        else Color.White.copy(alpha = (scrimAlpha * 0.45f).coerceIn(0f, 0.5f))
                    )
            )
        }
        content()
    }
}

// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.litejokee.wallrotator.util.ColorUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * 从壁纸里提取强调色（跟随壁纸主题）。
 *
 * 【为什么自己写而不引 androidx.palette】
 * 1. 只要一个颜色，Palette 的 6 种 swatch + 打分公式大部分用不上；
 * 2. 自己统计直方图可以直接按饱和度加权 —— 壁纸里占面积最大的往往是
 *    天空/墙面这种大面积低彩度区域，按「面积」取色出来永远是灰的；
 * 3. 不增加依赖，APK 不再涨。
 *
 * 【开销】
 * 解码到长边 ≤ 96px 的缩略图（约 9K 像素），一次提取不到 10ms，
 * 且全程 Dispatchers.IO。配合 5 分钟节流，对电量几乎无感。
 */
object ThemeExtractor {

    private const val TAG = "ThemeExtractor"

    /** 分析用的缩略图长边。够统计颜色分布，又便宜到可以随便跑 */
    private const val MAX_SIDE = 96

    /** 5 bit/通道 = 32×32×32 = 32768 个桶，足够区分色相又不会把样本摊太碎 */
    private const val BUCKETS = 32 * 32 * 32

    /**
     * 提取强调色。
     *
     * @return ARGB；读不到图 / 解码失败返回 null（调用方保持上一个颜色）
     */
    suspend fun extract(resolver: ContentResolver, uri: Uri): Int? = withContext(Dispatchers.IO) {
        // 刚设完壁纸的瞬间去开同一个文件，个别 ROM（含 HyperOS）的
        // MediaProvider 会短暂返回 null —— 实测确实撞到过。
        // 与其直接判失败弹框，不如隔 250ms 重试两次，绝大多数情况能自愈。
        repeat(3) { attempt ->
            try {
                val bmp = decodeSmall(resolver, uri)
                if (bmp != null) {
                    val color = bmp.use { dominantColor(it) }
                    if (color == null) {
                        Log.w(TAG, "图像里没有可用像素: $uri")
                        return@withContext null
                    }
                    val result = ColorUtils.harmonize(color)
                    Log.i(TAG, "提取成功 #${Integer.toHexString(result)} <- $uri")
                    return@withContext result
                }
            } catch (e: SecurityException) {
                // 授权问题重试也没用
                Log.w(TAG, "无读取权限（SAF 授权可能已失效）: $uri", e)
                return@withContext null
            } catch (e: Exception) {
                Log.w(TAG, "第 ${attempt + 1} 次提取异常: ${e.message}", e)
            }
            if (attempt < 2) delay(250)
        }
        Log.w(TAG, "重试后仍读不到图片: $uri")
        null
    }

    private fun decodeSmall(resolver: ContentResolver, uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsOk = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
            true
        } ?: false
        if (!boundsOk) {
            Log.w(TAG, "openInputStream 返回 null: $uri")
            return null
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            Log.w(TAG, "读不到尺寸: ${bounds.outWidth}x${bounds.outHeight}")
            return null
        }

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) {
            sample *= 2
        }

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        if (bmp == null) Log.w(TAG, "第二遍解码返回 null: $uri")
        return bmp
    }

    /**
     * 直方图取主色。
     *
     * 打分 = 像素数 × (1 + 饱和度 × 2)
     * —— 纯按像素数会把灰墙选出来，纯按饱和度会把角落里一个红点选出来。
     * 加权后「大面积 + 有一定彩度」的区域胜出，观感最接近人眼说的「这张图的主色」。
     */
    private fun dominantColor(bmp: Bitmap): Int? {
        val counts = IntArray(BUCKETS)
        val sumR = LongArray(BUCKETS)
        val sumG = LongArray(BUCKETS)
        val sumB = LongArray(BUCKETS)

        val w = bmp.width
        val h = bmp.height
        if (w <= 0 || h <= 0) return null

        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)

        for (px in pixels) {
            val a = px ushr 24
            if (a < 128) continue            // 透明像素跳过
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF

            val r5 = r shr 3
            val g5 = g shr 3
            val b5 = b shr 3
            val idx = (r5 shl 10) or (g5 shl 5) or b5

            counts[idx]++
            sumR[idx] += r.toLong()
            sumG[idx] += g.toLong()
            sumB[idx] += b.toLong()
        }

        var bestScore = -1.0
        var bestColor: Int? = null

        for (i in 0 until BUCKETS) {
            val n = counts[i]
            if (n == 0) continue
            val r = (sumR[i] / n).toInt()
            val g = (sumG[i] / n).toInt()
            val b = (sumB[i] / n).toInt()
            val argb = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            val hsv = ColorUtils.toHsv(argb)

            // 接近纯黑/纯白的不参与竞争：它们只会让强调色变脏
            if (hsv[2] < 0.10f || (hsv[2] > 0.96f && hsv[1] < 0.08f)) continue

            val score = n * (1.0 + hsv[1] * 2.0)
            if (score > bestScore) {
                bestScore = score
                bestColor = argb
            }
        }

        return bestColor
    }

    /** Bitmap 没有实现 Closeable，这里手动包一层，避免 try/finally 写两遍 */
    private inline fun <T> Bitmap.use(block: (Bitmap) -> T): T = try {
        block(this)
    } finally {
        recycle()
    }
}

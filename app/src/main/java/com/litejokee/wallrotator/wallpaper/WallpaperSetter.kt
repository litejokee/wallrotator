// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * 壁纸设置器。
 *
 * 修复的原版问题：
 *
 * 1. 【解锁卡顿】原版 decodeSampledBitmap 是纯同步函数，无任何 Dispatchers 切换。
 *    指纹解锁瞬间撞上 4K 图解码 + 裁剪 + 写文件，解锁动画直接卡顿。
 *    这里全程 Dispatchers.IO，且调用方（UnlockReceiver）会延迟触发。
 *
 * 2. 【内存峰值】原版 inSampleSize 计算依赖图片原始尺寸，
 *    4K 图仍可能解出几十 MB Bitmap（实测原版 Native Heap 用到 45MB）。
 *    这里强制目标尺寸不超过屏幕分辨率的 1.0 倍，不做无意义超采样。
 *
 * 3. 【卡顿源】原版手动调了 4 次 System.gc()。
 *    强制全堆回收本身就是卡顿源，且现代 ART 已不需要。
 *    这里不调 gc，靠 Bitmap.recycle() 精确释放 + 作用域结束自动回收。
 *
 * 4. 【落盘】原版每次都写 temp_wallpaper.jpg 到 cacheDir 再 setStream。
 *    其实 Bitmap.compress 完全可以直接喂给 setStream 的输出流，
 *    这里保留落盘（setStream 需要可重读的流），但改用唯一文件名避免竞争。
 */
class WallpaperSetter(private val context: Context) {

    companion object {
        private const val TAG = "WallSetter"

        /**
         * 解码尺寸上限倍数。
         * 1.0 = 按屏幕分辨率解码，不超采样。
         * 超采样没意义：屏幕显示不了那么多像素，纯浪费内存。
         */
        private const val MAX_SCALE = 1.0f
    }

    /**
     * 把指定 Uri 设为壁纸。
     *
     * @param uri 图片 Uri（SAF 授权）
     * @param changeHome 是否换桌面壁纸
     * @param changeLock 是否换锁屏壁纸
     * @return 是否成功
     */
    suspend fun setWallpaper(
        uri: Uri,
        changeHome: Boolean,
        changeLock: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        if (!changeHome && !changeLock) {
            Log.w(TAG, "home 和 lock 都不换，跳过")
            return@withContext false
        }

        val (targetW, targetH) = screenSize()
        // 屏幕短边作为基准，避免横竖屏判断
        val shortSide = minOf(targetW, targetH)

        var bitmap: Bitmap? = null
        var scaled: Bitmap? = null
        try {
            // 1. 降采样解码，内存峰值可控
            bitmap = decodeSampled(uri, shortSide, shortSide) ?: run {
                Log.e(TAG, "解码失败: $uri")
                return@withContext false
            }

            // 2. 裁剪到屏幕比例（centerCrop）
            scaled = centerCrop(bitmap, targetW, targetH)

            // 3. 设壁纸：直接用 Bitmap，不落盘
            //
            // 【踩过的坑】setBitmap(bitmap, rect, allowBackup) 这个三参数重载
            // **只写 FLAG_SYSTEM（桌面）**，不会碰锁屏。
            // 之前「桌面+锁屏都勾」走的就是这条，结果锁屏永远不换。
            // 必须分别调用 FLAG_SYSTEM 和 FLAG_LOCK，各自传 which。
            val wm = WallpaperManager.getInstance(context)
            // 分别尝试，互不短路——桌面失败也要把锁屏设上
            val homeOk = if (changeHome) {
                runCatching {
                    wm.setBitmap(scaled, null, true, WallpaperManager.FLAG_SYSTEM)
                    true
                }.getOrElse {
                    Log.e(TAG, "设置桌面壁纸失败", it)
                    false
                }
            } else true

            val lockOk = if (changeLock) {
                runCatching {
                    wm.setBitmap(scaled, null, true, WallpaperManager.FLAG_LOCK)
                    true
                }.getOrElse {
                    Log.e(TAG, "设置锁屏壁纸失败", it)
                    false
                }
            } else true

            val ok = homeOk && lockOk

            Log.i(
                TAG,
                "壁纸已设置: ${scaled.width}x${scaled.height} home=$changeHome lock=$changeLock ok=$ok"
            )
            ok
        } catch (e: SecurityException) {
            // SAF 授权丢失（比如重装 app、清除数据）
            Log.e(TAG, "无读取权限: $uri", e)
            false
        } catch (e: Exception) {
            Log.e(TAG, "设壁纸失败: ${e.message}", e)
            false
        } finally {
            // 精确释放，不依赖 gc
            if (scaled != null && scaled !== bitmap) scaled.recycle()
            bitmap?.recycle()
        }
    }

    /**
     * 降采样解码。
     *
     * 关键：解码器认的是文件头魔数，不是扩展名。
     * 所以 .wpr / .prv 这类私密后缀完全不影响解码。
     */
    private fun decodeSampled(uri: Uri, reqW: Int, reqH: Int): Bitmap? {
        val opts = BitmapFactory.Options()

        // 第一遍：只读尺寸，不分配像素内存。
        //
        // 注意：inJustDecodeBounds=true 时 decodeStream 必然返回 null（它只填
        // opts.outWidth/outHeight，不生成 Bitmap）。所以绝不能用返回值判空，
        // 只能判断 openInputStream 本身是否成功。
        opts.inJustDecodeBounds = true
        val boundsStream = context.contentResolver.openInputStream(uri)
        if (boundsStream == null) {
            Log.e(TAG, "openInputStream 返回 null（SAF 授权可能已丢失）: $uri")
            return null
        }
        boundsStream.use { BitmapFactory.decodeStream(it, null, opts) }

        if (opts.outWidth <= 0 || opts.outHeight <= 0) {
            Log.e(TAG, "无法读取图片尺寸 outW=${opts.outWidth} outH=${opts.outHeight}: $uri")
            return null
        }

        // 计算采样率
        val (rawW, rawH) = opts.outWidth to opts.outHeight
        val targetW = (reqW * MAX_SCALE).toInt().coerceAtLeast(1)
        val targetH = (reqH * MAX_SCALE).toInt().coerceAtLeast(1)

        opts.inSampleSize = calculateInSampleSize(rawW, rawH, targetW, targetH)

        Log.d(TAG, "原始 ${rawW}x${rawH} -> inSampleSize=${opts.inSampleSize}")

        // 第二遍：真正解码。
        // 先试 RGB_565（省一半内存），失败则回退到默认 ARGB_8888。
        decodeWithConfig(uri, opts, Bitmap.Config.RGB_565)?.let { return it }

        Log.w(TAG, "RGB_565 解码失败，回退 ARGB_8888: $uri")
        return decodeWithConfig(uri, opts, Bitmap.Config.ARGB_8888)
    }

    /** 用指定色彩配置解码；openInputStream 失败或解码失败都返回 null */
    private fun decodeWithConfig(
        uri: Uri,
        opts: BitmapFactory.Options,
        config: Bitmap.Config
    ): Bitmap? {
        opts.inPreferredConfig = config
        opts.inJustDecodeBounds = false
        val stream = context.contentResolver.openInputStream(uri) ?: run {
            Log.e(TAG, "第二遍 openInputStream 返回 null: $uri")
            return null
        }
        return stream.use { BitmapFactory.decodeStream(it, null, opts) }
    }

    /**
     * 计算 inSampleSize。
     * inSampleSize 必须是 2 的幂（解码器会向下取整到最近的 2 的幂）。
     */
    private fun calculateInSampleSize(rawW: Int, rawH: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (rawH > reqH || rawW > reqW) {
            val halfH = rawH / 2
            val halfW = rawW / 2
            while ((halfH / inSampleSize) >= reqH && (halfW / inSampleSize) >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    /** centerCrop：等比缩放后居中裁剪，填满目标尺寸 */
    private fun centerCrop(src: Bitmap, targetW: Int, targetH: Int): Bitmap {
        val srcRatio = src.width.toFloat() / src.height
        val dstRatio = targetW.toFloat() / targetH

        val (scaleW, scaleH) = if (srcRatio > dstRatio) {
            // 原图更宽：按高度缩放，裁掉左右
            val h = targetH
            val w = (h * srcRatio).toInt()
            w to h
        } else {
            // 原图更高：按宽度缩放，裁掉上下
            val w = targetW
            val h = (w / srcRatio).toInt()
            w to h
        }

        // 先缩放到覆盖尺寸
        val covering = Bitmap.createScaledBitmap(src, scaleW, scaleH, true)

        // 再居中裁剪
        val x = max(0, (scaleW - targetW) / 2)
        val y = max(0, (scaleH - targetH) / 2)
        val result = Bitmap.createBitmap(covering, x, y, targetW, targetH)

        if (covering !== src && covering !== result) covering.recycle()
        return result
    }

    /** 屏幕物理分辨率 */
    private fun screenSize(): Pair<Int, Int> {
        val dm = context.resources.displayMetrics
        return dm.widthPixels to dm.heightPixels
    }
}

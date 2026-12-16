// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.work

import android.content.Context
import android.net.Uri
import android.util.Log
import com.litejokee.wallrotator.data.FolderScanner
import com.litejokee.wallrotator.data.ImageItem
import com.litejokee.wallrotator.data.Prefs
import com.litejokee.wallrotator.data.RotateGate
import com.litejokee.wallrotator.data.Rotation
import com.litejokee.wallrotator.util.Foreground
import com.litejokee.wallrotator.wallpaper.WallpaperSetter
import kotlinx.coroutines.sync.Mutex

/**
 * 换壁纸的执行引擎（纯逻辑，不管调度）。
 *
 * 【为什么要单独抽出来】
 * 之前解锁/亮屏的路径是：
 *   广播 → AlarmScheduler 登记 1.5s alarm → AlarmReceiver → WorkManager 入队 → Worker 执行
 * 实测这条链在真机上要 **9 秒**才把壁纸设上：
 *   - Alarm 的 1.5 秒被 MIUI 调度成实际 5 秒
 *   - WorkManager 入队 + 启动又有几百毫秒
 * 用户解锁后盯着屏幕等不到变化，就以为「完全没生效」。
 *
 * 现在亮屏/解锁由前台服务直接调用这里（延迟 → 执行），
 * 只剩「延迟 + 解码 + 设置」三段真实耗时，中间零中转。
 *
 * 定时轮换仍然走 Alarm + WorkManager（周期任务必须是那种形态）。
 */
object RotateEngine {

    private const val TAG = "RotateEngine"

    /**
     * 互斥锁。
     *
     * 「亮屏时切换」和「解锁时切换」都开的时候，两个事件可能撞在一起
     * （尤其指纹解锁时系统会连发 SCREEN_ON + USER_PRESENT）。
     * 500ms 合并窗口只能挡住贴得很近的，挡不住「亮屏解锁动画还没结束
     * 用户又按了指纹」这种情况。两次并发进来会各自解码一张原图，
     * 既浪费 CPU 又可能互相覆盖壁纸。
     *
     * 用 tryLock 而不是 withLock：正在跑就直接丢弃这一次，
     * 排队执行没意义（用户不需要连换两张）。
     */
    private val mutex = Mutex()

    /**
     * 执行一次轮换。
     *
     * @param force true 时跳过「距上次切换不足 5 秒」的节流
     * @param byTimer true = 由定时任务发起。只有这种来源才做「息屏 / 前台判断」，
     *                因为解锁、亮屏、点「立即换一张」都是用户当场要结果的动作。
     * @return true = 成功设上壁纸
     */
    suspend fun rotate(
        context: Context,
        force: Boolean,
        byTimer: Boolean = false,
        /** true = 用户主动动作（磁贴「换一张」）。门禁仍看文件夹/目标，但不看总开关 */
        manual: Boolean = false
    ): Boolean {
        if (!mutex.tryLock()) {
            Log.d(TAG, "已有一次切换在执行，丢弃本次触发")
            return false
        }
        try {
            return rotateInternal(context, force, byTimer, manual)
        } finally {
            mutex.unlock()
        }
    }

    private suspend fun rotateInternal(
        context: Context,
        force: Boolean,
        byTimer: Boolean,
        manual: Boolean
    ): Boolean {
        val prefs = Prefs(context)

        // 一次读完整份配置。原来是 7 次独立的 flow.first()，每次都走一遍
        // DataStore 的串行读取，在解锁这条对延迟最敏感的路径上纯属自找麻烦。
        val snap = prefs.snapshotOnce()

        // ================= 门禁 =================
        //
        // 判断集中在 [RotateGate]（纯函数，可单测），这里只负责打日志并早退。
        //
        // 【为什么必须放在引擎里】换壁纸有四条自动路径：定时（Worker）、解锁、
        // 亮屏、以及回桌面/亮屏后的补偿。只要有一条漏检，用户就会遇到
        // 「关了开关壁纸还在换」。门禁放在唯一入口，新增触发方式自动受约束。
        val folderUris = Prefs.folderUrisOf(snap)
        val changeHome = snap[Prefs.CHANGE_HOME] ?: true
        val lockUri = snap[Prefs.LOCK_URI]
        // 「锁屏单独一张」生效时，锁屏不归轮换管——否则每换一次桌面就把用户选的锁屏冲掉。
        // 门禁看到的 also 就是「实际要写的目标」，避免「只开了锁屏」时白转一圈。
        val changeLock = (snap[Prefs.CHANGE_LOCK] ?: true) && lockUri.isNullOrEmpty()

        // 自动路径走完整门禁（含总开关）；用户主动（manual）只挡「没图源 / 没有写入目标」，
        // 和首页「立即换一张」一样，总开关关着也能用。
        val skip = if (manual) {
            when {
                folderUris.isEmpty() -> RotateGate.Skip.NO_FOLDER
                !changeHome && !changeLock -> RotateGate.Skip.NO_TARGET
                else -> null
            }
        } else {
            RotateGate.check(snap[Prefs.ENABLED], changeHome, changeLock, folderUris.firstOrNull())
        }

        when (skip) {
            RotateGate.Skip.DISABLED -> {
                Log.d(TAG, "轮换总开关已关闭，跳过（byTimer=$byTimer）")
                return false
            }
            RotateGate.Skip.NO_FOLDER -> {
                Log.w(TAG, "未选择文件夹")
                return false
            }
            RotateGate.Skip.NO_TARGET -> {
                Log.d(TAG, "桌面和锁屏壁纸都未勾选，跳过")
                return false
            }
            null -> Unit
        }

        // 节流：连续解锁/亮屏时避免反复解码。
        // 亮屏和解锁几乎同时发生，这一层也顺便把它们去重。
        if (!force) {
            val last = snap[Prefs.LAST_SWITCH_TIME] ?: 0L
            val gap = System.currentTimeMillis() - last
            if (gap in 0 until RotateWorker.MIN_SWITCH_INTERVAL_MS) {
                Log.d(TAG, "距上次切换仅 ${gap}ms，节流跳过")
                return false
            }
        }

        // ---- 定时轮换：看不见或白费电的情况先不换 ----
        //
        // 只在「定时」这条路上判断：
        //   · 息屏时换壁纸，用户看不见，但解码一张 4K + setBitmap 是实打实的
        //     几十毫秒 CPU 和一次 IO，纯浪费；
        //   · 前台是别的应用时同理，而且会让人回到桌面时发现壁纸「莫名其妙变了」。
        // 解锁 / 亮屏 / 用户点按钮都不走这里 —— 那几种是当场要看到结果的。
        if (byTimer) {
            // 防「堆积连换」：息屏或省电期间 WorkManager 会把多次触发攒到唤醒后一起跑，
            // 一醒来连换三张，观感上就是「壁纸自己抽风」。
            //
            // 【为什么不能按「距上次切换成功」算】—— v1.2.0 在这里踩过坑：
            // 一次切换要 3.5 秒（解码 1s + setBitmap 2.5s），LAST_SWITCH_TIME 记的是
            // **结束**时刻。10 秒周期下，下一次定时触发时「距上次切换」只剩 6.5 秒，
            // 当时用的阈值是间隔的 80%（8 秒）→ 6.5 < 8 被判掉，而再下一次是 16.5 秒
            // 又能过 —— 于是每隔一次被吞，**实际周期翻倍成 20 秒**。
            //
            // 现在改按「距上次定时任务**开始**」算（LAST_TIMER_RUN），阈值取间隔的一半：
            //   · 正常周期必然通过（10s 周期 → 10s > 5s）
            //   · 与一次切换耗多长时间完全无关
            //   · 堆积的任务前后只差几秒，会被稳稳挡住
            val intervalMs =
                (snap[Prefs.INTERVAL_SECONDS] ?: Prefs.DEFAULT_INTERVAL_SECONDS) * 1000L
            val sinceRun = System.currentTimeMillis() - (snap[Prefs.LAST_TIMER_RUN] ?: 0L)
            val minGap = (intervalMs / 2).coerceAtLeast(4_000L)
            if (sinceRun in 0 until minGap) {
                Log.d(TAG, "距上次定时触发仅 ${sinceRun}ms（阈值 ${minGap}ms），跳过这次堆积触发")
                return false
            }
            // 先记账再干活：切换本身要几秒，记在开头才能挡住紧随其后的堆积任务
            prefs.setLastTimerRun(System.currentTimeMillis())

            if (!Foreground.isScreenOn(context)) {
                Log.i(TAG, "息屏中，本次定时轮换推迟到亮屏后")
                prefs.setPendingRotation(true)
                return false
            }
            if ((snap[Prefs.FOREGROUND_ONLY] ?: false) && Foreground.hasUsageAccess(context)) {
                val front = Foreground.lastResumedPackage(context)
                if (front != null && !Foreground.isOkToRotate(context, front)) {
                    Log.i(TAG, "前台是 $front，本次定时轮换推迟到回到桌面")
                    prefs.setPendingRotation(true)
                    return false
                }
            }
        }

        // 条件满足、真要换了，把「待补」标记清掉
        if (snap[Prefs.PENDING_ROTATION] == true) prefs.setPendingRotation(false)


        val extensions = snap[Prefs.EXTENSIONS] ?: Prefs.DEFAULT_EXTENSIONS

        val scanner = FolderScanner(context.contentResolver)
        // 多个图源合并成一个池子（按 Uri 去重），再按文件名排序 —— 顺序轮换的基准顺序，
        // 必须和 UI 里扫描时一致。
        val seen = HashSet<String>()
        val items = ArrayList<ImageItem>()
        for (fu in folderUris) {
            val one = try {
                scanner.scan(Uri.parse(fu), extensions)
            } catch (e: Exception) {
                Log.w(TAG, "扫描图源失败，跳过: $fu", e)
                emptyList()
            }
            for (it in one) if (seen.add(it.uriString)) items.add(it)
        }
        items.sortBy { it.name }
        if (items.isEmpty()) {
            Log.e(TAG, "扫描结果为空！folders=$folderUris")
            return false
        }

        val orderMode = snap[Prefs.ORDER_MODE] ?: Prefs.DEFAULT_ORDER_MODE
        val watched = snap[Prefs.WATCHED_URIS] ?: emptySet()
        val favorites = snap[Prefs.FAVORITE_URIS] ?: emptySet()
        val excluded = snap[Prefs.EXCLUDED_URIS] ?: emptySet()
        val favoritesOnly = snap[Prefs.FAVORITES_ONLY] ?: false

        val decision = Rotation.decide(
            items, watched, favorites, orderMode, excluded, favoritesOnly,
            currentUri = snap[Prefs.CURRENT_IMAGE_URI]
        )
        if (decision == null) {
            Log.e(TAG, "没有可选的图片")
            return false
        }

        // 一轮走完自动开始第二轮
        if (decision.reset) {
            Log.i(TAG, "一轮已走完，重置进度开始第二轮")
            prefs.resetWatched()
        }

        val target = decision.target
        val setter = WallpaperSetter(context)
        val ok = setter.setWallpaper(
            uri = target.uri,
            changeHome = changeHome,
            changeLock = changeLock
        )

        // 无论成败都标记已轮过，避免卡在同一张坏图上无限重试
        prefs.markWatched(target.uriString)

        val remaining = items.count { it.uriString !in watched && it.uriString != target.uriString }
        if (ok) {
            prefs.setCurrentImageUri(target.uriString)
            prefs.setLastSwitchTime(System.currentTimeMillis())
            prefs.pushHistory(target.uriString)
            Log.i(TAG, "切换成功[$orderMode]: ${target.displayName}，剩余未轮 $remaining 张")
        } else {
            Log.w(TAG, "切换失败，已跳过: ${target.displayName}")
        }
        return ok
    }
}

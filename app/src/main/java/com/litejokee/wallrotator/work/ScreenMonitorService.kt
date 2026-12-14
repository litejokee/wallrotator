// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.work

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.litejokee.wallrotator.data.Prefs
import com.litejokee.wallrotator.util.Foreground
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

/**
 * 亮屏监听服务（可选，默认关闭）。
 *
 * 【为什么要常驻服务】
 * ACTION_SCREEN_ON 是 system 保护的 broadcast，**只能在代码里动态
 * registerReceiver 监听，无法在 Manifest 静态注册**（官方文档明确写了
 * "You cannot receive this through components declared in manifests"）。
 * 想在锁屏息屏后一按电源键就切壁纸，就必须有一个存活的组件。
 *
 * 【省电与内存】
 * - 只在「亮屏时切换」开关打开时启动，关掉立即 stopSelf
 * - 前台服务通知走 IMPORTANCE_MIN 静默通道，不响不震不亮屏
 * - 收到 SCREEN_ON 只是登记一个精确 alarm，不做解码，开销可忽略
 * - 真正的解码/裁剪在 RotateWorker 里跑，跑完就结束
 *
 * 【为什么不会和解锁触发切两次】
 * 亮屏 → USER_PRESENT 只隔几百毫秒，两者都用 AlarmScheduler.scheduleOnce，
 * 而 scheduleOnce 用的是同一个 PendingIntent（REQUEST_CODE 相同），
 * 后登记的会替换先登记的，最终只会触发一次。
 */
class ScreenMonitorService : Service() {

    private var receiver: BroadcastReceiver? = null

    /** 服务自己的协程作用域，onDestroy 时统一取消，避免泄漏 */
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 「等回到桌面再补」的轮询任务，只在有待补轮换时存在 */
    private var resumeJob: Job? = null

    /** 上一次触发的时间戳，用于合并亮屏+解锁的重复触发 */
    private var lastTriggerAt = 0L

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_ON -> {
                    handleTrigger(context, "screen_on")
                    // 定时轮换被息屏挡下的那一次，亮屏后补上
                    resumePending(context)
                }
                Intent.ACTION_USER_PRESENT -> handleTrigger(context, "unlock")
                Intent.ACTION_SCREEN_OFF -> Log.d(TAG, "息屏，等待下次亮屏")
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "服务创建，注册亮屏监听")
        startForegroundCompat()
        registerScreenReceiver()
        observePendingRotation()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // 兜底：轮换关着时这个服务没有任何存在意义。
        // 可能是「刚关掉开关、stop 还在路上」或者是旧进程/系统重启把它拉起来的，
        // 判断一次就自然退出，别留一条常驻通知白跑。
        serviceScope.launch {
            if (!Prefs(this@ScreenMonitorService).getEnabledOnce()) {
                Log.i(TAG, "轮换已关闭，服务自我停止")
                stopSelf()
                return@launch
            }
            // 从通知栏点进来的情况不处理，只是保证服务活着
        }
        return START_STICKY
    }

    override fun onDestroy() {
        Log.i(TAG, "服务销毁，注销监听")
        serviceScope.cancel()
        runCatching { receiver?.let { unregisterReceiver(it) } }
        receiver = null
        super.onDestroy()
    }

    private fun registerScreenReceiver() {
        if (receiver != null) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            // USER_PRESENT 也在这里收：
            // Manifest 静态注册的那个会被 Android 8+ 的后台执行限制拦掉
            // （广播转储里明确写着 "skipped by policy at enqueue:
            //   Background execution not allowed"），因为 USER_PRESENT
            // 不在隐式广播豁免名单里。服务常驻后进程处于前台服务状态，
            // 动态注册就不再受限。
            addAction(Intent.ACTION_USER_PRESENT)
        }
        receiver = screenReceiver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(screenReceiver, filter)
        }
        Log.d(TAG, "亮屏 / 解锁监听已注册")
    }

    /**
     * 统一的触发入口。
     *
     * @param source "screen_on" 或 "unlock"
     *
     * 两个开关各管各的：只开亮屏就只认 SCREEN_ON，只开解锁就只认 USER_PRESENT。
     * 两个都开时，SCREEN_ON 先到、USER_PRESENT 后到，但 scheduleOnce 用的是
     * 同一个 PendingIntent，后登记的会替换先登记的 → 只切一次。
     */
    /**
     * 触发后直接在这里执行轮换，不再中转 Alarm / WorkManager。
     *
     * 【为什么改】
     * 旧路径：广播 → AlarmScheduler(1.5s) → AlarmReceiver → WorkManager → Worker
     * 真机实测这条链要 **9 秒**才把壁纸设上：Alarm 的 1.5 秒被 MIUI 调度成 5 秒，
     * WorkManager 入队又几百毫秒。用户解锁后等不到变化，就认定「完全没生效」。
     *
     * 现在只剩「延迟 + 解码 + 设置」三段真实耗时。前台服务进程是活的，
     * 开个协程直接跑完即可，不用广播那套保命机制。
     */
    private fun handleTrigger(context: Context, source: String) {
        serviceScope.launch {
            try {
                val prefs = Prefs(context)

                // 总开关关掉时，服务本身就不该还活着（见 MainViewModel.syncTriggerService），
                // 但它是常驻组件，可能因为「刚关掉、还没停掉」或旧进程残留继续收到广播。
                // 在这里再挡一次，省掉后面一次解码 + setBitmap（约 3.5 秒 CPU）。
                if (!prefs.getEnabledOnce()) {
                    Log.d(TAG, "$source 触发到达，但轮换总开关已关闭，跳过")
                    return@launch
                }

                val allowed = if (source == "screen_on") {
                    prefs.getScreenOnTriggerOnce()
                } else {
                    prefs.getUnlockTriggerOnce()
                }
                if (!allowed) {
                    Log.d(TAG, "$source 触发已关闭，跳过")
                    return@launch
                }

                // 亮屏和解锁几乎同时到达，500ms 内重复触发直接合并，
                // 避免解一次锁切两张。
                val now = System.currentTimeMillis()
                if (now - lastTriggerAt < 500L) {
                    Log.d(TAG, "$source 与上次触发间隔 ${now - lastTriggerAt}ms，合并")
                    return@launch
                }
                lastTriggerAt = now

                val delayMs = prefs.getUnlockDelayOnce()
                Log.i(TAG, "触发（$source），${delayMs}ms 后执行")
                if (delayMs > 0) delay(delayMs)

                val ok = RotateEngine.rotate(context, force = false)
                Log.i(TAG, "触发（$source）执行完成: ok=$ok")
            } catch (e: Exception) {
                Log.e(TAG, "$source 处理失败", e)
            }
        }
    }

    /**
     * 盯「待补的那次轮换」。
     *
     * 定时任务到点时如果息屏 / 前台是别的应用，RotateEngine 会把它标成
     * pending 然后跳过。这里监听这个标记：一旦出现，就开一个**只在待补期间存在**
     * 的轮询协程，等条件满足（亮屏 + 回到桌面）后补上。
     *
     * 为什么不用常驻轮询：没有待补任务时一次都不跑，开销为零。
     * DataStore 的写入是事件驱动的，不需要定时去读。
     */
    private fun observePendingRotation() {
        serviceScope.launch {
            Prefs(this@ScreenMonitorService).pendingRotation
                .distinctUntilChanged()
                .collect { pending -> if (pending) startResumeWatcher() }
        }
    }

    /**
     * 只在「有被推迟的轮换」时运行的轮询。
     *
     * 回桌面后延迟 1.5 秒再补 —— 用户要求「返回桌面后延迟一两秒再继续」，
     * 一是别让刚进桌面就变，二是避开图标加载的那一阵。
     */
    private fun startResumeWatcher() {
        if (resumeJob?.isActive == true) return
        resumeJob = serviceScope.launch {
            val prefs = Prefs(this@ScreenMonitorService)
            var lastSeen: String? = Foreground.lastResumedPackage(this@ScreenMonitorService)
            Log.d(TAG, "开始等待回到桌面（当前前台: $lastSeen）")
            while (isActive) {
                delay(POLL_MS)
                if (!prefs.pendingRotation.first()) {
                    Log.d(TAG, "待补任务已消失，停止轮询")
                    return@launch
                }
                // 用户刚关掉总开关：待补的那次已经作废，清标记别再补
                if (!prefs.getEnabledOnce()) {
                    Log.d(TAG, "轮换已关闭，清掉待补标记并停止轮询")
                    prefs.setPendingRotation(false)
                    return@launch
                }
                if (!Foreground.isScreenOn(this@ScreenMonitorService)) continue

                // 只有在「发生切换」时才更新判断：窗口内没有事件就沿用上一次结论，
                // 否则用户在一个应用里待久了会被误判成「没有前台应用」。
                Foreground.lastResumedPackage(this@ScreenMonitorService, POLL_MS + 2_000L)
                    ?.let { lastSeen = it }
                val pkg = lastSeen ?: continue
                if (!Foreground.isOkToRotate(this@ScreenMonitorService, pkg)) continue

                Log.i(TAG, "回到 $pkg，1.5 秒后补上被推迟的轮换")
                delay(RESUME_DELAY_MS)
                prefs.setPendingRotation(false)
                RotateEngine.rotate(this@ScreenMonitorService, force = true)
                return@launch
            }
        }
    }

    /**
     * 亮屏时补一次被息屏挡下的轮换。
     *
     * 判断完前台再补：如果解锁后直接进了别的应用，这里不动，
     * 交给 [startResumeWatcher] 等回到桌面。
     */
    private fun resumePending(context: Context) {
        serviceScope.launch {
            try {
                val prefs = Prefs(context)
                if (!prefs.pendingRotation.first()) return@launch
                // 关闭总开关后不再补：待补的那次已经作废
                if (!prefs.getEnabledOnce()) {
                    Log.d(TAG, "轮换已关闭，清掉待补标记")
                    prefs.setPendingRotation(false)
                    return@launch
                }
                if (!Foreground.isScreenOn(context)) return@launch
                if (prefs.foregroundOnly.first() && Foreground.hasUsageAccess(context)) {
                    val front = Foreground.lastResumedPackage(context, 3_000L)
                    if (front != null && !Foreground.isOkToRotate(context, front)) {
                        Log.i(TAG, "亮屏但前台是 $front，等回到桌面再补")
                        startResumeWatcher()
                        return@launch
                    }
                }
                Log.i(TAG, "亮屏，${RESUME_DELAY_MS}ms 后补上被推迟的轮换")
                delay(RESUME_DELAY_MS)
                prefs.setPendingRotation(false)
                RotateEngine.rotate(context, force = true)
            } catch (e: Exception) {
                Log.e(TAG, "补轮换失败", e)
            }
        }
    }

    private fun startForegroundCompat() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "亮屏监听",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "亮屏时自动切换壁纸"
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(channel)
        }

        val notification: Notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
            .setContentTitle("壁纸轮换")
            .setContentText("亮屏时自动切换壁纸")
            .setSmallIcon(android.R.drawable.ic_menu_gallery)
            .setOngoing(true)
            .setPriority(Notification.PRIORITY_MIN)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val TAG = "ScreenMonitor"
        private const val CHANNEL_ID = "screen_monitor"
        private const val NOTIFICATION_ID = 0x5754

        /** 待补轮换的轮询间隔 */
        private const val POLL_MS = 1_500L

        /** 回到桌面后延迟多久再补 */
        private const val RESUME_DELAY_MS = 1_500L

        fun start(context: Context) {
            runCatching {
                val intent = Intent(context, ScreenMonitorService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }.onFailure { Log.e(TAG, "启动服务失败", it) }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, ScreenMonitorService::class.java)) }
        }
    }
}

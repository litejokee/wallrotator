// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "wallrotator_prefs")

/**
 * 配置存储。
 *
 * 与原版的关键区别：
 * - 原版 WallpaperPreferences 有 12 个 saveXxx 方法，每个都是 suspend 单次读改写
 * - 这里统一用 Flow 响应式，UI 自动跟随数据变化，不用手动 syncState
 */
class Prefs(private val context: Context) {

    companion object {
        // 壁纸来源
        val FOLDER_URI = stringPreferencesKey("folder_uri")
        val EXTENSIONS = stringSetPreferencesKey("extensions")
        val SCAN_SIGNATURE = stringPreferencesKey("scan_signature")

        // 轮换规则
        val ENABLED = booleanPreferencesKey("enabled")
        val INTERVAL_SECONDS = intPreferencesKey("interval_seconds")
        val UNLOCK_TRIGGER = booleanPreferencesKey("unlock_trigger")
        val UNLOCK_DELAY_MS = longPreferencesKey("unlock_delay_ms")

        /**
         * 亮屏触发。true 时会启动前台服务动态监听 ACTION_SCREEN_ON
         * （该广播是 registered-only，无法静态注册，只能靠常驻服务）。
         */
        val SCREEN_ON_TRIGGER = booleanPreferencesKey("screen_on_trigger")
        val CHANGE_HOME = booleanPreferencesKey("change_home")
        val CHANGE_LOCK = booleanPreferencesKey("change_lock")

        /**
         * 「别的前台时暂停」。
         *
         * 定时轮换到点时，如果前台不是桌面/本应用，就先不换，
         * 等回到桌面后延迟 1.5 秒再补上。需要「使用情况访问」权限，
         * 没授权时此开关不生效（行为退回成一直轮换）。
         */
        val FOREGROUND_ONLY = booleanPreferencesKey("foreground_only")

        /**
         * 有一次轮换被推迟了（息屏 / 前台不是桌面），等条件满足时补上。
         *
         * 必须落盘而不是只放内存：定时 alarm 触发时进程可能是被拉起来的，
         * 换完就结束，内存标记带不过去。
         */
        val PENDING_ROTATION = booleanPreferencesKey("pending_rotation")

        /**
         * 上一次「定时轮换任务开始执行」的时刻。
         *
         * 和 LAST_SWITCH_TIME 分开存：后者写的是切换**成功**的时刻，
         * 而一次切换本身要 3.5 秒（解码 1s + setBitmap 2.5s）。
         * 拿它判断「这次定时是不是堆积重复触发」会把正常周期误杀掉。
         */
        val LAST_TIMER_RUN = longPreferencesKey("last_timer_run")

        /** 轮换顺序：sequential（顺序）/ random（随机） */
        val ORDER_MODE = stringPreferencesKey("order_mode")

        /** 最后真正设为壁纸的那张图的 Uri。界面上用它做背景—— 比 WallpaperManager.drawable 可靠 */
        val CURRENT_IMAGE_URI = stringPreferencesKey("current_image_uri")

        // 进度
        val CURRENT_INDEX = intPreferencesKey("current_index")
        val LAST_SWITCH_TIME = longPreferencesKey("last_switch_time")

        /**
         * 已经轮过的图片 Uri 集合。
         *
         * 【为什么按 Uri 存而不是按索引】
         * 索引只在「同一个文件夹、同一份扫描顺序」里才有意义。用户换文件夹、
         * 增删几张图、系统返回顺序变化，索引全乱。Uri 是文件身份，跨文件夹变化也稳。
         * 1758 张的 Uri 全串起来约 200KB，DataStore 完全扛得住。
         */
        val WATCHED_URIS = stringSetPreferencesKey("watched_uris")

        /** 收藏的图片 Uri 集合。收藏不影响顺序轮换，只在随机模式加权 */
        val FAVORITE_URIS = stringSetPreferencesKey("favorite_uris")

        // 外观
        val BG_OPACITY = intPreferencesKey("bg_opacity")
        val USE_WALLPAPER_BG = booleanPreferencesKey("use_wallpaper_bg")

        /** 主题色模式：manual（手动/预设+取色器）/ wallpaper（跟随壁纸） */
        val THEME_MODE = stringPreferencesKey("theme_mode")

        /** 手动模式下的强调色（ARGB） */
        val THEME_MANUAL_COLOR = intPreferencesKey("theme_manual_color")

        /** 跟随壁纸时上一次提取成功的强调色（ARGB） */
        val THEME_AUTO_COLOR = intPreferencesKey("theme_auto_color")

        /** 上一次提取对应的图片 Uri —— 同一张不重复提取 */
        val THEME_AUTO_URI = stringPreferencesKey("theme_auto_uri")

        /** 上一次提取的时间戳，用于 5 分钟节流 */
        val THEME_AUTO_TIME = longPreferencesKey("theme_auto_time")

        /**
         * 上一次「检查更新」成功返回的时刻。
         *
         * 只用来在设置页显示「几小时前检查过」，避免用户反复点。
         * 检查失败不写这个值，所以它永远代表"真的连上过"。
         */
        val LAST_UPDATE_CHECK = longPreferencesKey("last_update_check")

        /** 默认私密后缀 */
        val DEFAULT_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "webp", "bmp", "heic",
            "wpr", "prv", "sec", "wprimg"
        )

        const val DEFAULT_INTERVAL_SECONDS = 3600  // 1 小时
        // 去掉 Alarm/WorkManager 中转后，延迟是「真实的延迟」了：
        // 之前 1.5 秒会被 MIUI 调度成 5 秒，所以要留大一点；
        // 现在直接在前台服务里 delay，500ms 足够避开解锁动画。
        const val DEFAULT_UNLOCK_DELAY_MS = 500L

        const val ORDER_SEQUENTIAL = "sequential"
        const val ORDER_RANDOM = "random"
        const val DEFAULT_ORDER_MODE = ORDER_SEQUENTIAL

        const val THEME_MANUAL = "manual"
        const val THEME_WALLPAPER = "wallpaper"
        const val DEFAULT_THEME_MODE = THEME_MANUAL

        /** 默认强调色（蓝紫） */
        val DEFAULT_ACCENT = 0xFF5B7CFF.toInt()

        /**
         * 跟随壁纸的节流间隔：5 分钟。
         * 定时间隔设成 10 秒时，如果每换一张就重新取色，等于每 10 秒做一次
         * 解码 + 统计，纯属浪费电。5 分钟一次既跟得上观感，也几乎看不出开销。
         */
        const val THEME_THROTTLE_MS = 5 * 60 * 1000L

        // ---------------- 多图源 / 排除 / 历史 / 锁屏单图 ----------------

        /**
         * 图源文件夹列表（JSON 数组字符串）。
         *
         * 旧的 [FOLDER_URI] 保留只读兼容：读的时候列表为空就回退成单文件夹，
         * 第一次写入新列表时顺带删掉旧键，不用写迁移代码。
         */
        val FOLDER_URIS = stringPreferencesKey("folder_uris")

        /** 被排除的图片 Uri，永远不参与轮换（收藏/已轮过之外的第二套过滤） */
        val EXCLUDED_URIS = stringSetPreferencesKey("excluded_uris")

        /** 开启后只在收藏里轮换 */
        val FAVORITES_ONLY = booleanPreferencesKey("favorites_only")

        /** 最近设过的壁纸 Uri（JSON 数组，最新的在末尾），「回退上一张」用 */
        val HISTORY_URIS = stringPreferencesKey("history_uris")

        /** 锁屏单独一张图的 Uri；null = 跟随桌面（和旧版一样） */
        val LOCK_URI = stringPreferencesKey("lock_uri")

        const val HISTORY_LIMIT = 30

        /** 从 DataStore 快照里取出多图源列表（含旧单文件夹键的兼容回退） */
        fun folderUrisOf(p: Preferences): List<String> {
            val list = parseUriList(p[FOLDER_URIS])
            if (list.isNotEmpty()) return list
            val legacy = p[FOLDER_URI]
            return if (!legacy.isNullOrEmpty()) listOf(legacy) else emptyList()
        }

        fun parseUriList(s: String?): List<String> {
            if (s.isNullOrBlank()) return emptyList()
            return try {
                val a = JSONArray(s)
                val out = ArrayList<String>(a.length())
                for (i in 0 until a.length()) {
                    val v = a.optString(i)
                    if (v.isNotEmpty()) out.add(v)
                }
                out
            } catch (t: Throwable) {
                emptyList()
            }
        }
    }

    val flow: Flow<Preferences> = context.dataStore.data

    val folderUri: Flow<String?> = flow.map { it[FOLDER_URI] }
    val extensions: Flow<Set<String>> = flow.map { it[EXTENSIONS] ?: DEFAULT_EXTENSIONS }
    val enabled: Flow<Boolean> = flow.map { it[ENABLED] ?: false }
    val intervalSeconds: Flow<Int> = flow.map { it[INTERVAL_SECONDS] ?: DEFAULT_INTERVAL_SECONDS }
    val unlockTrigger: Flow<Boolean> = flow.map { it[UNLOCK_TRIGGER] ?: false }
    val screenOnTrigger: Flow<Boolean> = flow.map { it[SCREEN_ON_TRIGGER] ?: false }
    val foregroundOnly: Flow<Boolean> = flow.map { it[FOREGROUND_ONLY] ?: false }
    val pendingRotation: Flow<Boolean> = flow.map { it[PENDING_ROTATION] ?: false }
    val unlockDelayMs: Flow<Long> = flow.map { it[UNLOCK_DELAY_MS] ?: DEFAULT_UNLOCK_DELAY_MS }
    val changeHome: Flow<Boolean> = flow.map { it[CHANGE_HOME] ?: true }
    val changeLock: Flow<Boolean> = flow.map { it[CHANGE_LOCK] ?: true }
    val currentIndex: Flow<Int> = flow.map { it[CURRENT_INDEX] ?: 0 }
    val bgOpacity: Flow<Int> = flow.map { it[BG_OPACITY] ?: 60 }
    val useWallpaperBg: Flow<Boolean> = flow.map { it[USE_WALLPAPER_BG] ?: true }
    val currentImageUri: Flow<String?> = flow.map { it[CURRENT_IMAGE_URI] }

    /** 已轮过 / 收藏的 Uri 集合。UI 按它给网格分层排序 */
    val watchedUris: Flow<Set<String>> = flow.map { it[WATCHED_URIS] ?: emptySet() }
    val favoriteUris: Flow<Set<String>> = flow.map { it[FAVORITE_URIS] ?: emptySet() }

    val themeMode: Flow<String> = flow.map { it[THEME_MODE] ?: DEFAULT_THEME_MODE }
    val themeManualColor: Flow<Int> = flow.map { it[THEME_MANUAL_COLOR] ?: DEFAULT_ACCENT }
    val themeAutoColor: Flow<Int> = flow.map { it[THEME_AUTO_COLOR] ?: DEFAULT_ACCENT }

    /** 0 表示从未成功检查过 */
    val lastUpdateCheck: Flow<Long> = flow.map { it[LAST_UPDATE_CHECK] ?: 0L }

    /** 多图源列表（含旧单文件夹键的兼容回退） */
    val folderUris: Flow<List<String>> = flow.map { Prefs.folderUrisOf(it) }
    val excludedUris: Flow<Set<String>> = flow.map { it[EXCLUDED_URIS] ?: emptySet() }
    val favoritesOnly: Flow<Boolean> = flow.map { it[FAVORITES_ONLY] ?: false }
    val lockUri: Flow<String?> = flow.map { it[LOCK_URI] }
    val historyUris: Flow<List<String>> = flow.map { parseList(it[HISTORY_URIS]) }

    suspend fun setFolderUri(uri: String?) = context.dataStore.edit {
        if (uri == null) it.remove(FOLDER_URI) else it[FOLDER_URI] = uri
    }

    suspend fun setExtensions(exts: Set<String>) = context.dataStore.edit { it[EXTENSIONS] = exts }
    suspend fun setEnabled(v: Boolean) = context.dataStore.edit { it[ENABLED] = v }
    suspend fun setIntervalSeconds(v: Int) = context.dataStore.edit { it[INTERVAL_SECONDS] = v }
    suspend fun setUnlockTrigger(v: Boolean) = context.dataStore.edit { it[UNLOCK_TRIGGER] = v }
    suspend fun setScreenOnTrigger(v: Boolean) = context.dataStore.edit { it[SCREEN_ON_TRIGGER] = v }
    suspend fun setForegroundOnly(v: Boolean) = context.dataStore.edit { it[FOREGROUND_ONLY] = v }

    /** 记下「有一次轮换被推迟了」，等服务/下一次亮屏补上 */
    suspend fun setPendingRotation(v: Boolean) = context.dataStore.edit {
        if (v) it[PENDING_ROTATION] = true else it.remove(PENDING_ROTATION)
    }
    suspend fun setUnlockDelayMs(v: Long) = context.dataStore.edit { it[UNLOCK_DELAY_MS] = v }
    suspend fun setLastTimerRun(v: Long) = context.dataStore.edit { it[LAST_TIMER_RUN] = v }
    suspend fun setChangeHome(v: Boolean) = context.dataStore.edit { it[CHANGE_HOME] = v }
    suspend fun setChangeLock(v: Boolean) = context.dataStore.edit { it[CHANGE_LOCK] = v }
    suspend fun setBgOpacity(v: Int) = context.dataStore.edit { it[BG_OPACITY] = v }
    suspend fun setUseWallpaperBg(v: Boolean) = context.dataStore.edit { it[USE_WALLPAPER_BG] = v }

    suspend fun setCurrentIndex(v: Int) = context.dataStore.edit { it[CURRENT_INDEX] = v }
    suspend fun setLastSwitchTime(v: Long) = context.dataStore.edit { it[LAST_SWITCH_TIME] = v }
    suspend fun setScanSignature(v: String) = context.dataStore.edit { it[SCAN_SIGNATURE] = v }
    suspend fun setOrderMode(v: String) = context.dataStore.edit { it[ORDER_MODE] = v }
    suspend fun setCurrentImageUri(v: String?) = context.dataStore.edit {
        if (v == null) it.remove(CURRENT_IMAGE_URI) else it[CURRENT_IMAGE_URI] = v
    }

    // ---- 轮换状态追踪 ----

    /**
     * 标记某张图已轮过。
     *
     * 【为什么用完立刻沉底】
     * 1758 张里靠肉眼找「哪些还没轮到」是不现实的。用过的自动排到列表尾部，
     * 顶部永远是「还没用过的池子」，一眼就能看出还剩多少。
     */
    suspend fun markWatched(uriString: String) = context.dataStore.edit {
        val cur = it[WATCHED_URIS] ?: emptySet()
        if (uriString !in cur) it[WATCHED_URIS] = cur + uriString
    }

    /** 清空进度：一轮走完自动调用，也支持用户手动重置 */
    suspend fun resetWatched() = context.dataStore.edit { it.remove(WATCHED_URIS) }

    /**
     * 切换收藏。
     * @return 切换后是否为收藏状态
     */
    suspend fun toggleFavorite(uriString: String): Boolean {
        var nowFavorite = false
        context.dataStore.edit { p ->
            val cur = p[FAVORITE_URIS] ?: emptySet()
            if (uriString in cur) {
                p[FAVORITE_URIS] = cur - uriString
                nowFavorite = false
            } else {
                p[FAVORITE_URIS] = cur + uriString
                nowFavorite = true
            }
        }
        return nowFavorite
    }

    /**
     * 删掉一张照片后，把它在 App 里的所有痕迹一起清掉：
     * 进度、收藏、排除、历史、锁屏单图、当前壁纸、主题取色来源。
     *
     * 不清的话会留下指向已删除文件的 Uri：计数对不上、回退时设壁纸失败、
     * 背景图加载不出来。
     */
    suspend fun forgetImage(uriString: String) = context.dataStore.edit { p ->
        val watched = p[WATCHED_URIS]
        if (watched != null && uriString in watched) p[WATCHED_URIS] = watched - uriString
        val favorites = p[FAVORITE_URIS]
        if (favorites != null && uriString in favorites) p[FAVORITE_URIS] = favorites - uriString
        val excluded = p[EXCLUDED_URIS]
        if (excluded != null && uriString in excluded) p[EXCLUDED_URIS] = excluded - uriString
        val hist = parseList(p[HISTORY_URIS])
        if (uriString in hist) {
            p[HISTORY_URIS] = JSONArray(hist.filter { it != uriString }).toString()
        }
        if (p[LOCK_URI] == uriString) p.remove(LOCK_URI)
        if (p[CURRENT_IMAGE_URI] == uriString) p.remove(CURRENT_IMAGE_URI)
        if (p[THEME_AUTO_URI] == uriString) p.remove(THEME_AUTO_URI)
    }

    // ---- 主题色 ----

    suspend fun setThemeMode(mode: String) = context.dataStore.edit { it[THEME_MODE] = mode }
    suspend fun setThemeManualColor(argb: Int) =
        context.dataStore.edit { it[THEME_MANUAL_COLOR] = argb }

    suspend fun setLastUpdateCheck(timeMs: Long) = context.dataStore.edit {
        it[LAST_UPDATE_CHECK] = timeMs
    }

    /** 记录一次提取结果。失败时只更新时间/来源图，颜色保持上一次的 */
    suspend fun saveThemeExtraction(
        argb: Int?,
        sourceUri: String?,
        timeMs: Long = System.currentTimeMillis()
    ) = context.dataStore.edit { p ->
        if (argb != null) p[THEME_AUTO_COLOR] = argb
        if (sourceUri != null) p[THEME_AUTO_URI] = sourceUri else p.remove(THEME_AUTO_URI)
        p[THEME_AUTO_TIME] = timeMs
    }

    // ---- 一次性读取（Worker 里用）----

    suspend fun getFolderUriOnce(): String? = flow.first()[FOLDER_URI]
    suspend fun getExtensionsOnce(): Set<String> = flow.first()[EXTENSIONS] ?: DEFAULT_EXTENSIONS
    suspend fun getEnabledOnce(): Boolean = flow.first()[ENABLED] ?: false
    suspend fun getIntervalOnce(): Int = flow.first()[INTERVAL_SECONDS] ?: DEFAULT_INTERVAL_SECONDS
    suspend fun getUnlockTriggerOnce(): Boolean = flow.first()[UNLOCK_TRIGGER] ?: false
    suspend fun getScreenOnTriggerOnce(): Boolean = flow.first()[SCREEN_ON_TRIGGER] ?: false
    suspend fun getUnlockDelayOnce(): Long = flow.first()[UNLOCK_DELAY_MS] ?: DEFAULT_UNLOCK_DELAY_MS
    suspend fun getChangeHomeOnce(): Boolean = flow.first()[CHANGE_HOME] ?: true
    suspend fun getChangeLockOnce(): Boolean = flow.first()[CHANGE_LOCK] ?: true
    suspend fun getCurrentIndexOnce(): Int = flow.first()[CURRENT_INDEX] ?: 0
    suspend fun getScanSignatureOnce(): String? = flow.first()[SCAN_SIGNATURE]
    suspend fun getOrderModeOnce(): String = flow.first()[ORDER_MODE] ?: DEFAULT_ORDER_MODE
    suspend fun getCurrentImageUriOnce(): String? = flow.first()[CURRENT_IMAGE_URI]
    suspend fun getWatchedUrisOnce(): Set<String> = flow.first()[WATCHED_URIS] ?: emptySet()
    suspend fun getFavoriteUrisOnce(): Set<String> = flow.first()[FAVORITE_URIS] ?: emptySet()
    suspend fun getThemeModeOnce(): String = flow.first()[THEME_MODE] ?: DEFAULT_THEME_MODE

    /**
     * 一次读出整份快照。
     *
     * 之前每个 getXxxOnce() 都是一次 `flow.first()` —— 也就是一次完整的
     * DataStore 读取 + 反序列化。轮换引擎要读 8 个值就得读 8 遍，
     * 而 DataStore 的读取是串行化的，8 次叠加在解锁路径上是能感觉到的几十毫秒。
     */
    suspend fun snapshotOnce(): Preferences = flow.first()

    // ---------------- 多图源 ----------------

    suspend fun getFolderUrisOnce(): List<String> {
        val p = flow.first()
        return parseList(p[FOLDER_URIS]).ifEmpty {
            p[FOLDER_URI]?.takeIf { it.isNotEmpty() }?.let { listOf(it) } ?: emptyList()
        }
    }

    suspend fun setFolderUris(uris: List<String>) = context.dataStore.edit {
        if (uris.isEmpty()) it.remove(FOLDER_URIS) else it[FOLDER_URIS] = JSONArray(uris).toString()
        // 旧键只做兼容读取，有了新列表就顺手清掉，避免两边不一致
        if (uris.isNotEmpty()) it[FOLDER_URI] = uris.first() else it.remove(FOLDER_URI)
    }

    suspend fun addFolderUri(uri: String) {
        val cur = getFolderUrisOnce().toMutableList()
        if (uri !in cur) cur.add(uri)
        setFolderUris(cur)
    }

    suspend fun removeFolderUri(uri: String) {
        val cur = getFolderUrisOnce().toMutableList()
        cur.remove(uri)
        setFolderUris(cur)
    }

    // ---------------- 排除 / 收藏模式 ----------------

    /** @return 切换后是否处于「已排除」 */
    suspend fun toggleExcluded(uriString: String): Boolean {
        var nowExcluded = false
        context.dataStore.edit { p ->
            val cur = p[EXCLUDED_URIS] ?: emptySet()
            if (uriString in cur) {
                p[EXCLUDED_URIS] = cur - uriString
                nowExcluded = false
            } else {
                p[EXCLUDED_URIS] = cur + uriString
                nowExcluded = true
            }
        }
        return nowExcluded
    }

    suspend fun getExcludedUrisOnce(): Set<String> = flow.first()[EXCLUDED_URIS] ?: emptySet()
    suspend fun setFavoritesOnly(v: Boolean) = context.dataStore.edit { it[FAVORITES_ONLY] = v }
    suspend fun getFavoritesOnlyOnce(): Boolean = flow.first()[FAVORITES_ONLY] ?: false

    // ---------------- 轮换历史 ----------------

    suspend fun getHistoryOnce(): List<String> = parseList(flow.first()[HISTORY_URIS])

    /** 记一次成功设上的壁纸。连续同一张不重复记，最多留 HISTORY_LIMIT 条 */
    suspend fun pushHistory(uriString: String) = context.dataStore.edit { p ->
        val list = parseList(p[HISTORY_URIS]).toMutableList()
        if (list.lastOrNull() != uriString) {
            list.add(uriString)
            while (list.size > HISTORY_LIMIT) list.removeAt(0)
            p[HISTORY_URIS] = JSONArray(list).toString()
        }
    }

    /** 回退之后去掉末尾的「当前」，让上一张成为新的末尾 */
    suspend fun popHistory() = context.dataStore.edit { p ->
        val list = parseList(p[HISTORY_URIS]).toMutableList()
        if (list.isNotEmpty()) list.removeAt(list.size - 1)
        p[HISTORY_URIS] = JSONArray(list).toString()
    }

    // ---------------- 锁屏单图 ----------------

    suspend fun setLockUri(uri: String?) = context.dataStore.edit {
        if (uri == null) it.remove(LOCK_URI) else it[LOCK_URI] = uri
    }
    suspend fun getLockUriOnce(): String? = flow.first()[LOCK_URI]

    // ---------------- 配置导出 / 导入 ----------------

    /**
     * 把所有用户配置编成一份 JSON。
     *
     * 不导出纯运行态（last_timer_run、last_switch_time、pending_rotation）：
     * 导到新机上这些旧时间戳只会造成误判，重置更安全。
     */
    suspend fun exportJson(): String {
        val p = flow.first()
        val o = JSONObject()
        o.put("schema", 1)
        o.put("app", "wallrotator")
        o.put("exportedAt", System.currentTimeMillis())

        o.put("folderUris", JSONArray(getFolderUrisOnce()))
        o.put("extensions", JSONArray((p[EXTENSIONS] ?: DEFAULT_EXTENSIONS).toList().sorted()))
        o.put("enabled", p[ENABLED] ?: false)
        o.put("intervalSeconds", p[INTERVAL_SECONDS] ?: DEFAULT_INTERVAL_SECONDS)
        o.put("unlockTrigger", p[UNLOCK_TRIGGER] ?: false)
        o.put("unlockDelayMs", p[UNLOCK_DELAY_MS] ?: DEFAULT_UNLOCK_DELAY_MS)
        o.put("screenOnTrigger", p[SCREEN_ON_TRIGGER] ?: false)
        o.put("foregroundOnly", p[FOREGROUND_ONLY] ?: false)
        o.put("changeHome", p[CHANGE_HOME] ?: true)
        o.put("changeLock", p[CHANGE_LOCK] ?: true)
        o.put("orderMode", p[ORDER_MODE] ?: DEFAULT_ORDER_MODE)
        o.put("favoritesOnly", p[FAVORITES_ONLY] ?: false)
        o.put("watchedUris", JSONArray((p[WATCHED_URIS] ?: emptySet()).toList()))
        o.put("favoriteUris", JSONArray((p[FAVORITE_URIS] ?: emptySet()).toList()))
        o.put("excludedUris", JSONArray((p[EXCLUDED_URIS] ?: emptySet()).toList()))
        o.put("history", JSONArray(parseList(p[HISTORY_URIS])))
        o.put("themeMode", p[THEME_MODE] ?: DEFAULT_THEME_MODE)
        o.put("themeManualColor", p[THEME_MANUAL_COLOR] ?: DEFAULT_ACCENT)
        o.put("themeAutoColor", p[THEME_AUTO_COLOR] ?: DEFAULT_ACCENT)
        o.put("bgOpacity", p[BG_OPACITY] ?: 60)
        o.put("useWallpaperBg", p[USE_WALLPAPER_BG] ?: true)
        o.put("lockUri", p[LOCK_URI] ?: JSONObject.NULL)
        o.put("currentImageUri", p[CURRENT_IMAGE_URI] ?: JSONObject.NULL)
        return o.toString(2)
    }

    /** 导入配置。字段缺失时保留当前值，不做全量清空 */
    suspend fun importJson(text: String): Boolean {
        val o = try {
            JSONObject(text)
        } catch (t: Throwable) {
            return false
        }
        if (o.optString("app") != "wallrotator") return false

        if (o.has("folderUris")) setFolderUris(jsonToList(o.optJSONArray("folderUris")))
        if (o.has("extensions")) setExtensions(jsonToList(o.optJSONArray("extensions")).toSet())
        optBoolean(o, "enabled")?.let { setEnabled(it) }
        optInt(o, "intervalSeconds")?.let { setIntervalSeconds(it.coerceIn(10, 86400)) }
        optBoolean(o, "unlockTrigger")?.let { setUnlockTrigger(it) }
        optLong(o, "unlockDelayMs")?.let { setUnlockDelayMs(it) }
        optBoolean(o, "screenOnTrigger")?.let { setScreenOnTrigger(it) }
        optBoolean(o, "foregroundOnly")?.let { setForegroundOnly(it) }
        optBoolean(o, "changeHome")?.let { setChangeHome(it) }
        optBoolean(o, "changeLock")?.let { setChangeLock(it) }
        o.optString("orderMode").takeIf { it.isNotEmpty() }?.let { setOrderMode(it) }
        optBoolean(o, "favoritesOnly")?.let { setFavoritesOnly(it) }
        if (o.has("watchedUris")) context.dataStore.edit {
            it[WATCHED_URIS] = jsonToList(o.optJSONArray("watchedUris")).toSet()
        }
        if (o.has("favoriteUris")) context.dataStore.edit {
            it[FAVORITE_URIS] = jsonToList(o.optJSONArray("favoriteUris")).toSet()
        }
        if (o.has("excludedUris")) context.dataStore.edit {
            it[EXCLUDED_URIS] = jsonToList(o.optJSONArray("excludedUris")).toSet()
        }
        if (o.has("history")) context.dataStore.edit {
            it[HISTORY_URIS] = JSONArray(
                jsonToList(o.optJSONArray("history")).takeLast(HISTORY_LIMIT)
            ).toString()
        }
        o.optString("themeMode").takeIf { it.isNotEmpty() }?.let { setThemeMode(it) }
        optInt(o, "themeManualColor")?.let { setThemeManualColor(it) }
        optInt(o, "themeAutoColor")?.let { c ->
            context.dataStore.edit { p -> p[THEME_AUTO_COLOR] = c }
        }
        optInt(o, "bgOpacity")?.let { setBgOpacity(it) }
        optBoolean(o, "useWallpaperBg")?.let { setUseWallpaperBg(it) }
        if (o.has("lockUri")) {
            setLockUri(if (o.isNull("lockUri")) null else o.optString("lockUri").takeIf { it.isNotEmpty() })
        }
        if (o.has("currentImageUri")) {
            setCurrentImageUri(
                if (o.isNull("currentImageUri")) null else o.optString("currentImageUri").takeIf { it.isNotEmpty() }
            )
        }
        return true
    }

    private fun parseList(s: String?): List<String> {
        if (s.isNullOrBlank()) return emptyList()
        return try {
            jsonToList(JSONArray(s))
        } catch (t: Throwable) {
            emptyList()
        }
    }

    private fun jsonToList(a: JSONArray?): List<String> {
        if (a == null) return emptyList()
        val out = ArrayList<String>(a.length())
        for (i in 0 until a.length()) {
            val v = a.optString(i)
            if (v.isNotEmpty()) out.add(v)
        }
        return out
    }

    private fun optBoolean(o: JSONObject, key: String): Boolean? =
        if (o.has(key) && !o.isNull(key)) o.optBoolean(key) else null

    private fun optInt(o: JSONObject, key: String): Int? =
        if (o.has(key) && !o.isNull(key)) o.optInt(key) else null

    private fun optLong(o: JSONObject, key: String): Long? =
        if (o.has(key) && !o.isNull(key)) o.optLong(key) else null
}

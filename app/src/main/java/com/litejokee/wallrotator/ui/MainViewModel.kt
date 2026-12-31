// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.litejokee.wallrotator.BuildConfig
import com.litejokee.wallrotator.backup.ConfigBackup
import com.litejokee.wallrotator.data.FolderScanner
import com.litejokee.wallrotator.data.ImageItem
import com.litejokee.wallrotator.data.PhotoFiles
import com.litejokee.wallrotator.data.PhotoImporter
import com.litejokee.wallrotator.data.Prefs
import com.litejokee.wallrotator.data.Rotation
import com.litejokee.wallrotator.data.ThemeExtractor
import com.litejokee.wallrotator.update.ApkInstaller
import com.litejokee.wallrotator.update.GithubUpdate
import com.litejokee.wallrotator.update.UpdateInfo
import com.litejokee.wallrotator.update.Version
import com.litejokee.wallrotator.util.Foreground
import com.litejokee.wallrotator.wallpaper.WallpaperSetter
import com.litejokee.wallrotator.work.RotationSwitch
import com.litejokee.wallrotator.work.ScreenMonitorService
import com.litejokee.wallrotator.work.WorkScheduler
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UiState(
    /** 多图源文件夹；旧的单文件夹字段按 first 兼容 */
    val folderUris: List<String> = emptyList(),
    val enabled: Boolean = false,
    val intervalSeconds: Int = Prefs.DEFAULT_INTERVAL_SECONDS,
    val unlockTrigger: Boolean = false,
    val screenOnTrigger: Boolean = false,
    val unlockDelayMs: Long = Prefs.DEFAULT_UNLOCK_DELAY_MS,
    val changeHome: Boolean = true,
    val changeLock: Boolean = true,
    val bgOpacity: Int = 60,
    val useWallpaperBg: Boolean = true,
    val imageCount: Int = 0,
    val orderMode: String = Prefs.DEFAULT_ORDER_MODE,
    /** 当前正作为壁纸的那张图，界面背景用它 */
    val currentImageUri: String? = null,
    /** 系统是否已给电池优化豁免（国产 ROM 不豁免会冻结后台） */
    val batteryExempt: Boolean = false,
    /** 是否已授予「使用情况访问」。没有它，「仅桌面时切换」不生效 */
    val usageAccess: Boolean = false,
    /** 定时轮换时，前台不是桌面/本应用就先不换 */
    val foregroundOnly: Boolean = false,
    /** 只在收藏里轮换 */
    val favoritesOnly: Boolean = false,
    /** 被排除、永远不参与轮换的图片在文件夹里的数量 */
    val excludedCount: Int = 0,
    /** 锁屏单独一张；null = 跟随桌面 */
    val lockUri: String? = null,
    /** 历史里够不够两张（回退按钮是否可用） */
    val canRevert: Boolean = false,
    // ---- 轮换进度 ----
    val watchedCount: Int = 0,
    val favoriteCount: Int = 0,
    val unwatchedCount: Int = 0,
    // ---- 主题色 ----
    val themeMode: String = Prefs.DEFAULT_THEME_MODE,
    val accentColor: Int = Prefs.DEFAULT_ACCENT
) {
    /** 兼容旧调用：有图源就有首个文件夹 */
    val folderUri: String? get() = folderUris.firstOrNull()
    val hasFolder: Boolean get() = folderUris.isNotEmpty()
    val isRandom: Boolean get() = orderMode == Prefs.ORDER_RANDOM
    val followsWallpaper: Boolean get() = themeMode == Prefs.THEME_WALLPAPER
}

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = Prefs(app)
    private val scanner = FolderScanner(app.contentResolver)
    private val setter = WallpaperSetter(app)

    private val _images = MutableStateFlow<List<ImageItem>>(emptyList())
    val images: StateFlow<List<ImageItem>> = _images.asStateFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _imageCount = MutableStateFlow(0)
    private val _batteryExempt = MutableStateFlow(false)

    /** 是否已授予「使用情况访问」—— 前台暂停功能的前提 */
    private val _usageAccess = MutableStateFlow(false)

    /**
     * 网格展示顺序：收藏 → 未轮到 → 已轮到。
     *
     * 注意这里**不是**轮换用的顺序。轮换按基准顺序从「未轮到」池子里取，
     * 所以换一次壁纸这个列表就重排一次（用过的那张沉到底），
     * 但选图逻辑完全不依赖它 —— 依赖它的话，索引每次都在动，根本没法定位。
     */
    val orderedImages: StateFlow<List<ImageItem>> = combine(
        _images, prefs.watchedUris, prefs.favoriteUris
    ) { items, watched, favorites ->
        if (items.isEmpty()) {
            emptyList()
        } else {
            val fav = ArrayList<ImageItem>()
            val fresh = ArrayList<ImageItem>()
            val done = ArrayList<ImageItem>()
            for (item in items) {
                when {
                    item.uriString in favorites -> fav.add(item)
                    item.uriString in watched -> done.add(item)
                    else -> fresh.add(item)
                }
            }
            ArrayList<ImageItem>(items.size).apply {
                addAll(fav)
                addAll(fresh)
                addAll(done)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** 每成功换一次壁纸 +1，UI 用它触发触感反馈 */
    private val _switchPulse = MutableStateFlow(0)
    val switchPulse: StateFlow<Int> = _switchPulse.asStateFlow()

    /**
     * 网格逐个格子都要判断「是不是收藏、是不是已轮过」，
     * 所以在这里固化成 Set 暴露出去，而不是每个 cell 去读一遍 DataStore。
     */
    val watchedUris: StateFlow<Set<String>> = prefs.watchedUris
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())
    val favoriteUris: StateFlow<Set<String>> = prefs.favoriteUris
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    /** 跟随壁纸取色失败时的提示（非 null 就弹框） */
    private val _themeFailMessage = MutableStateFlow<String?>(null)
    val themeFailMessage: StateFlow<String?> = _themeFailMessage.asStateFlow()

    /**
     * 组合配置流。
     *
     * 必须 combine 上 _imageCount / _images —— 之前只 map prefs.flow，
     * 而 imageCount 读的是快照，扫描完数量变了也不会重新发射。
     */
    val uiState: StateFlow<UiState> = combine(
        prefs.flow, _imageCount, _batteryExempt, _images, _usageAccess
    ) { p, count, exempt, images, usage ->
        val watched = p[Prefs.WATCHED_URIS] ?: emptySet()
        val favorites = p[Prefs.FAVORITE_URIS] ?: emptySet()
        val excluded = p[Prefs.EXCLUDED_URIS] ?: emptySet()
        val favoritesOnly = p[Prefs.FAVORITES_ONLY] ?: false
        var watchedInFolder = 0
        var favoriteInFolder = 0
        var excludedInFolder = 0
        var unwatched = 0
        for (item in images) {
            val u = item.uriString
            if (u in excluded) {
                excludedInFolder++
                continue
            }
            val inFav = u in favorites
            if (inFav) favoriteInFolder++
            if (u in watched) {
                watchedInFolder++
            } else if (!favoritesOnly || inFav) {
                unwatched++
            }
        }
        val themeMode = p[Prefs.THEME_MODE] ?: Prefs.DEFAULT_THEME_MODE
        val accent = if (themeMode == Prefs.THEME_WALLPAPER) {
            p[Prefs.THEME_AUTO_COLOR] ?: Prefs.DEFAULT_ACCENT
        } else {
            p[Prefs.THEME_MANUAL_COLOR] ?: Prefs.DEFAULT_ACCENT
        }
        UiState(
            folderUris = Prefs.folderUrisOf(p),
            enabled = p[Prefs.ENABLED] ?: false,
            intervalSeconds = p[Prefs.INTERVAL_SECONDS] ?: Prefs.DEFAULT_INTERVAL_SECONDS,
            unlockTrigger = p[Prefs.UNLOCK_TRIGGER] ?: false,
            screenOnTrigger = p[Prefs.SCREEN_ON_TRIGGER] ?: false,
            unlockDelayMs = p[Prefs.UNLOCK_DELAY_MS] ?: Prefs.DEFAULT_UNLOCK_DELAY_MS,
            changeHome = p[Prefs.CHANGE_HOME] ?: true,
            changeLock = p[Prefs.CHANGE_LOCK] ?: true,
            bgOpacity = p[Prefs.BG_OPACITY] ?: 60,
            useWallpaperBg = p[Prefs.USE_WALLPAPER_BG] ?: true,
            imageCount = count,
            orderMode = p[Prefs.ORDER_MODE] ?: Prefs.DEFAULT_ORDER_MODE,
            currentImageUri = p[Prefs.CURRENT_IMAGE_URI],
            batteryExempt = exempt,
            usageAccess = usage,
            foregroundOnly = p[Prefs.FOREGROUND_ONLY] ?: false,
            favoritesOnly = favoritesOnly,
            excludedCount = excludedInFolder,
            lockUri = p[Prefs.LOCK_URI],
            canRevert = Prefs.parseUriList(p[Prefs.HISTORY_URIS]).size >= 2,
            watchedCount = watchedInFolder,
            favoriteCount = favoriteInFolder,
            unwatchedCount = unwatched,
            themeMode = themeMode,
            accentColor = accent
        )
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState())

    /** 被排除的 Uri 集合（网格打标用） */
    val excludedUris: StateFlow<Set<String>> = prefs.excludedUris
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    // ==================== 检查更新 ====================

    /**
     * 更新流程的状态。
     *
     * 只有 [Found] 会弹对话框；其余状态都压缩成设置页里的一行文字。
     * 网络失败（公司网 / 墙 / 限流）一律安静降级成 [Failed]，不打断使用者。
     */
    sealed interface UpdateUi {
        data object Idle : UpdateUi
        data object Checking : UpdateUi
        data object Latest : UpdateUi
        data class Found(val info: UpdateInfo) : UpdateUi
        data class Downloading(val percent: Int) : UpdateUi
        data class NeedPermission(val file: File) : UpdateUi
        data object Failed : UpdateUi
    }

    private val _update = MutableStateFlow<UpdateUi>(UpdateUi.Idle)
    val updateUi: StateFlow<UpdateUi> = _update.asStateFlow()

    /** 上次成功检查的时间，0 = 从没查过 */
    val lastUpdateCheck: StateFlow<Long> = prefs.lastUpdateCheck
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    fun checkUpdate() {
        val s = _update.value
        if (s is UpdateUi.Checking || s is UpdateUi.Downloading) return
        viewModelScope.launch {
            _update.value = UpdateUi.Checking
            val info = GithubUpdate.fetchLatest()
            if (info == null) {
                _update.value = UpdateUi.Failed
                return@launch
            }
            prefs.setLastUpdateCheck(System.currentTimeMillis())
            _update.value = if (Version.isNewer(info.versionName, BuildConfig.VERSION_NAME)) {
                UpdateUi.Found(info)
            } else {
                UpdateUi.Latest
            }
        }
    }

    fun downloadAndInstall() {
        val found = _update.value as? UpdateUi.Found ?: return
        val app = getApplication<Application>()
        viewModelScope.launch {
            _update.value = UpdateUi.Downloading(0)
            val target = ApkInstaller.cacheTarget(app, found.info.versionName)
            val ok = runCatching {
                ApkInstaller.download(found.info.downloadUrl, target) { pct ->
                    _update.value = UpdateUi.Downloading(pct)
                }
            }.isSuccess
            if (!ok) {
                runCatching { target.delete() }
                _update.value = UpdateUi.Failed
                return@launch
            }

            // 验签不过 = 不是同一个签名者的包，删掉，不给"再试一次"的机会
            if (!ApkInstaller.verifySignature(app, target)) {
                runCatching { target.delete() }
                _update.value = UpdateUi.Failed
                return@launch
            }

            if (!ApkInstaller.canInstall(app)) {
                _update.value = UpdateUi.NeedPermission(target)
                return@launch
            }
            launchInstall(app, target)
        }
    }

    /**
     * 点「需允许安装」这一行时调用。
     *
     * 两种情况：还没给权限 → 打开系统设置；已经给了（用户从设置页回来了）
     * → 直接装。所以这个方法要自己判断，不能让 UI 写死成"总是去设置"，
     * 否则用户授权回来再点一次还是跳设置，永远装不上。
     */
    fun installDownloaded() {
        val file = (_update.value as? UpdateUi.NeedPermission)?.file ?: return
        val app = getApplication<Application>()
        if (!ApkInstaller.canInstall(app)) {
            ApkInstaller.openInstallPermissionSettings(app)
            return
        }
        launchInstall(app, file)
    }

    fun openInstallPermissionSettings() =
        ApkInstaller.openInstallPermissionSettings(getApplication())

    fun dismissUpdate() {
        _update.value = UpdateUi.Idle
    }

    private fun launchInstall(app: Application, file: File) {
        runCatching { ApkInstaller.install(app, file) }
            .onSuccess { _update.value = UpdateUi.Idle }
            .onFailure { _update.value = UpdateUi.Failed }
    }

    init {
        refreshBatteryState()
        viewModelScope.launch {
            val uris = prefs.getFolderUrisOnce()
            if (uris.isNotEmpty()) refresh()
        }
        // 应用每次启动都对一次服务状态。
        // 不能放在 Compose 的 LaunchedEffect(Unit) 里——那时
        // uiState 还是 stateIn 的初始值（全 false），DataStore 首个值还没到，
        // 会导致「开关是开的但服务没起来」。
        viewModelScope.launch { syncTriggerService() }
        // 跟随壁纸取色：壁纸变了就（按 5 分钟节流）重新取一次
        viewModelScope.launch {
            combine(prefs.themeMode, prefs.currentImageUri) { mode, uri -> mode to uri }
                .distinctUntilChanged()
                .collect { (mode, uri) -> scheduleThemeExtraction(mode, uri) }
        }
    }

    fun refreshBatteryState() {
        val app = getApplication<Application>()
        _batteryExempt.value = com.litejokee.wallrotator.isIgnoringBatteryOptimizations(app)
        // 顺手把使用情况权限也刷新一下：用户从系统设置回来后不用重启 App
        _usageAccess.value = Foreground.hasUsageAccess(app)
    }

    /** 打开「使用情况访问」系统页后回到应用时调用 */
    fun refreshPermissions() = refreshBatteryState()

    /**
     * 扫描全部图源（多文件夹合并、按 Uri 去重、按文件名排序）。
     *
     * 顺序轮换的基准顺序就是这个排序，必须在 UI 和引擎里保持同一种排法。
     * 某个文件夹授权失效只跳过那一个，不连累其它图源。
     */
    private suspend fun scanAll(): List<ImageItem> {
        val uris = prefs.getFolderUrisOnce()
        if (uris.isEmpty()) return emptyList()
        val exts = prefs.getExtensionsOnce()
        val seen = HashSet<String>()
        val all = ArrayList<ImageItem>()
        for (u in uris) {
            try {
                for (item in scanner.scan(Uri.parse(u), exts)) {
                    if (seen.add(item.uriString)) all.add(item)
                }
            } catch (e: Exception) {
                Log.w("MainViewModel", "扫描图源失败: $u", e)
            }
        }
        all.sortBy { it.name }
        return all
    }

    /**
     * 刷新图片列表。
     *
     * 关键：FolderScanner 内部已切到 Dispatchers.IO，
     * 这里不会阻塞 UI 线程（原版就是在这里卡死的）。
     */
    fun refresh(folderUri: Uri? = null) {
        if (folderUri != null) {
            viewModelScope.launch { prefs.setFolderUris(listOf(folderUri.toString())) }
        }
        viewModelScope.launch {
            _scanning.value = true
            try {
                // 一次性扫全量，不再分页。
                // 原因：分页时懒加载每次只追加 200 张，1758 张要追加 9 次，
                // 滚动条的比例也是错的。而 ImageItem 只是 Uri + 名字的元数据，
                // 1758 个对象不到 1MB，全量加载完全不心疼。
                val all = scanAll()
                _imageCount.value = all.size
                _images.value = all

                _message.value = if (all.isEmpty() && prefs.getFolderUrisOnce().isNotEmpty()) {
                    I18n.t("文件夹里没有可用图片")
                } else null
            } catch (e: SecurityException) {
                _message.value = I18n.t("文件夹授权已失效，请重新选择")
                _images.value = emptyList()
                _imageCount.value = 0
            } catch (e: Exception) {
                _message.value = I18n.t("扫描失败: %s", e.message.orEmpty())
            } finally {
                _scanning.value = false
            }
        }
    }

    /** 保留接口：当前是全量加载，调用时兜底补扫一次 */
    fun loadMore() {
        viewModelScope.launch { runCatching { ensureAllLoaded() } }
    }

    /** 首页「选择文件夹」：替换当前图源（单文件夹语义，符合老的直觉） */
    fun onFolderSelected(uri: Uri) {
        viewModelScope.launch {
            prefs.setFolderUris(listOf(uri.toString()))
            // 换文件夹不清空 watched —— 按 Uri 存的意义就在这里：
            // 换回来的时候进度还在，不会白轮一遍。
            refresh()
            _message.value = I18n.t("已选择文件夹")
        }
    }

    /** 设置「图源」里「添加文件夹」：追加到列表，与现有图源合并 */
    fun addFolder(uri: Uri) {
        viewModelScope.launch {
            prefs.addFolderUri(uri.toString())
            refresh()
            _message.value = I18n.t("已添加文件夹")
        }
    }

    fun removeFolder(uri: String) {
        viewModelScope.launch {
            prefs.removeFolderUri(uri)
            refresh()
            _message.value = I18n.t("已移除文件夹")
        }
    }

    fun setEnabled(v: Boolean) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            withContext(Dispatchers.IO) { RotationSwitch.setEnabled(app, prefs, v) }
            _message.value = if (v) I18n.t("轮换已开启") else I18n.t("轮换已停止")
        }
    }

    fun setInterval(seconds: Int) {
        viewModelScope.launch {
            val clamped = seconds.coerceIn(10, 86400)
            prefs.setIntervalSeconds(clamped)
            if (prefs.getEnabledOnce()) {
                WorkScheduler.schedule(getApplication(), clamped)
            }
        }
    }

    fun setUnlockTrigger(v: Boolean) = viewModelScope.launch {
        prefs.setUnlockTrigger(v)
        syncTriggerService()
    }

    /**
     * 亮屏触发开关。打开时启动前台服务动态监听 ACTION_SCREEN_ON，
     * 关闭时立刻停服释放资源。
     */
    fun setScreenOnTrigger(v: Boolean) = viewModelScope.launch {
        prefs.setScreenOnTrigger(v)
        syncTriggerService()
    }

    /**
     * 「别的前台时暂停」开关。
     * 打开后服务必须活着（它才是盯着「回到桌面」这一刻的组件）。
     */
    fun setForegroundOnly(v: Boolean) = viewModelScope.launch {
        prefs.setForegroundOnly(v)
        if (!v) prefs.setPendingRotation(false)
        syncTriggerService()
    }

    /**
     * 决定前台服务要不要活着。
     *
     * 判据 = **轮换总开关开着** 且（解锁触发 || 亮屏触发 || 别的前台时暂停）。
     *
     * 前面这个 `enabled` 是必须的：总开关关掉后没有任何轮换可做，
     * 服务还活着只会白白响应广播、唤起进程（国产 ROM 上还会占一条常驻通知）。
     * 这一条就是「首页关掉轮换，壁纸还在换」的直接原因。
     *
     * 为什么服务必须存在：USER_PRESENT 不在 Android 8+ 的隐式广播豁免名单里，
     * Manifest 静态注册会被后台执行限制拦掉；而「回到桌面」也只能靠常驻组件轮询。
     */
    private suspend fun syncTriggerService() {
        RotationSwitch.syncService(getApplication(), prefs)
    }

    fun setUnlockDelay(ms: Long) = viewModelScope.launch { prefs.setUnlockDelayMs(ms) }
    fun setChangeHome(v: Boolean) = viewModelScope.launch { prefs.setChangeHome(v) }
    fun setChangeLock(v: Boolean) = viewModelScope.launch { prefs.setChangeLock(v) }
    fun setBgOpacity(v: Int) = viewModelScope.launch { prefs.setBgOpacity(v) }
    fun setUseWallpaperBg(v: Boolean) = viewModelScope.launch { prefs.setUseWallpaperBg(v) }
    fun setOrderMode(mode: String) = viewModelScope.launch { prefs.setOrderMode(mode) }

    /** 仅轮换收藏 */
    fun setFavoritesOnly(v: Boolean) = viewModelScope.launch {
        prefs.setFavoritesOnly(v)
        if (v && prefs.getFavoriteUrisOnce().isEmpty()) {
            _message.value = I18n.t("还没有收藏，先收藏几张")
        }
    }

    // ======================= 排除 / 回退 / 锁屏单图 =======================

    /** 把一张图排除出轮换池（再点一次恢复） */
    fun toggleExcluded(item: ImageItem) {
        viewModelScope.launch {
            val nowExcluded = prefs.toggleExcluded(item.uriString)
            _message.value = if (nowExcluded) {
                I18n.t("已排除：%s", item.name)
            } else {
                I18n.t("已恢复：%s", item.name)
            }
        }
    }

    /**
     * 回到上一张。
     *
     * 历史里最后一条是当前这张，倒数第二条才是上一张。回退后把末尾弹掉：
     * 这样再点一次还能继续往回走，而「立即换一张」仍按正常进度继续。
     * 不动 watched —— 回退只是换回壁纸，不撤销「这张已经看过」的进度。
     */
    fun revertPrevious() {
        viewModelScope.launch {
            val hist = prefs.getHistoryOnce()
            if (hist.size < 2) {
                _message.value = I18n.t("没有上一张了")
                return@launch
            }
            val prev = hist[hist.size - 2]
            val lockUri = prefs.getLockUriOnce()
            val ok = runCatching {
                setter.setWallpaper(
                    Uri.parse(prev),
                    prefs.getChangeHomeOnce(),
                    prefs.getChangeLockOnce() && lockUri.isNullOrEmpty()
                )
            }.getOrDefault(false)
            if (ok) {
                prefs.setCurrentImageUri(prev)
                prefs.popHistory()
                prefs.setLastSwitchTime(System.currentTimeMillis())
                _switchPulse.value++
                _message.value = I18n.t("已回到上一张")
            } else {
                _message.value = I18n.t("切换失败")
            }
        }
    }

    /** 锁屏单独一张：传 null 恢复「跟随桌面」 */
    fun setLockImage(item: ImageItem?) {
        viewModelScope.launch {
            if (item == null) {
                prefs.setLockUri(null)
                _message.value = I18n.t("锁屏壁纸已恢复跟随桌面")
                return@launch
            }
            val ok = runCatching {
                setter.setWallpaper(item.uri, changeHome = false, changeLock = true)
            }.getOrDefault(false)
            if (ok) {
                prefs.setLockUri(item.uriString)
                _message.value = I18n.t("锁屏壁纸已设置：%s", item.name)
            } else {
                _message.value = I18n.t("设置失败")
            }
        }
    }

    // ======================= 删除照片 =======================

    sealed interface DeleteUi {
        data object Idle : DeleteUi
        /** 文件夹当初只授了读权限：需要重新选一次该文件夹授予写权限才能删 */
        data class NeedWrite(val folders: List<String>) : DeleteUi
        /** 这一批处理完了（成功或失败都走这里） */
        data class Finished(val deleted: Int) : DeleteUi
    }

    private val _deleteUi = MutableStateFlow<DeleteUi>(DeleteUi.Idle)
    val deleteUi: StateFlow<DeleteUi> = _deleteUi.asStateFlow()

    /** 等写权限到位后要继续删的那批图 */
    private var pendingDelete: List<ImageItem>? = null

    /**
     * 删除照片（单张或批量）。
     *
     * 先整体查写权限：要么全删，要么先去授权，不做「删一半」。
     * 删成功的，用 Prefs.forgetImage 清掉它在 App 里的全部痕迹。
     */
    fun deleteImages(items: List<ImageItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch { deleteInternal(items) }
    }

    private suspend fun deleteInternal(items: List<ImageItem>) {
        val resolver = getApplication<Application>().contentResolver

        val noPermission = items.filter { !PhotoFiles.canWrite(resolver, it.uri) }
        if (noPermission.isNotEmpty()) {
            pendingDelete = items
            val trees = noPermission
                .mapNotNull { PhotoFiles.treeUriOf(it.uri) }
                .map { it.toString() }
                .distinct()
            _deleteUi.value = DeleteUi.NeedWrite(trees)
            return
        }

        val deleted = ArrayList<String>()
        var failed = 0
        for (item in items) {
            if (PhotoFiles.delete(resolver, item.uri)) {
                deleted.add(item.uriString)
                prefs.forgetImage(item.uriString)
            } else {
                failed++
                Log.w("MainViewModel", "删除失败: ${item.name}")
            }
        }
        pendingDelete = null

        if (deleted.isEmpty()) {
            _message.value = I18n.t("删除失败")
            _deleteUi.value = DeleteUi.Finished(0)
            return
        }

        val gone = deleted.toSet()
        // 立刻从内存列表拿掉，不等重扫
        _images.value = _images.value.filter { it.uriString !in gone }
        _imageCount.value = (_imageCount.value - deleted.size).coerceAtLeast(0)
        _message.value = if (failed == 0) {
            I18n.t("已删除 %s 张", deleted.size)
        } else {
            I18n.t("已删除 %s 张，%s 张失败", deleted.size, failed)
        }
        _deleteUi.value = DeleteUi.Finished(deleted.size)
        refresh() // 以磁盘实际内容为准再核一遍
    }

    /** 用户在系统选择器里重新选了文件夹并授权（读写）后回来 */
    fun onWriteGranted(uri: Uri) {
        val app = getApplication<Application>()
        runCatching {
            app.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }

        // 导入等写权限的情况优先处理
        val pendingImp = pendingImport
        if (pendingImp != null) {
            viewModelScope.launch {
                val dest = prefs.getFolderUrisOnce().firstOrNull()?.let { Uri.parse(it) }
                val granted = PhotoFiles.treeUriOf(uri)?.toString() ?: uri.toString()
                if (dest == null || granted != dest.toString()) {
                    _message.value = I18n.t("选的不是原来的文件夹")
                    return@launch
                }
                importInternal(pendingImp, dest)
            }
            return
        }

        val pending = pendingDelete
        if (pending.isNullOrEmpty()) {
            _deleteUi.value = DeleteUi.Idle
            return
        }
        val granted = PhotoFiles.treeUriOf(uri)?.toString() ?: uri.toString()
        val wanted = pending
            .mapNotNull { PhotoFiles.treeUriOf(it.uri) }
            .map { it.toString() }
            .toSet()
        if (granted !in wanted) {
            _message.value = I18n.t("选的不是原来的文件夹")
            return
        }
        viewModelScope.launch { deleteInternal(pending) }
    }

    /** 放弃这次删除（取消授权弹窗） */
    fun cancelDelete() {
        pendingDelete = null
        _deleteUi.value = DeleteUi.Idle
    }

    /** UI 处理完结果后复位 */
    fun consumeDelete() {
        _deleteUi.value = DeleteUi.Idle
    }

    // ======================= 导入照片 =======================

    sealed interface ImportUi {
        data object Idle : ImportUi
        /** 第一个图源只有读权限：要重新选一次它、授予写权限才能导入 */
        data class NeedWrite(val folder: String) : ImportUi
        data class Finished(val imported: Int, val skipped: Int, val failed: Int) : ImportUi
    }

    private val _importUi = MutableStateFlow<ImportUi>(ImportUi.Idle)
    val importUi: StateFlow<ImportUi> = _importUi.asStateFlow()

    /** 等写权限到位后要继续导入的那批 Uri */
    private var pendingImport: List<Uri>? = null

    /**
     * 分享进来（ACTION_SEND / SEND_MULTIPLE）。
     * tick 用于让界面先切回首页（万一分享时正停在设置页）。
     */
    fun importShared(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _shareImportTick.value++
        importImages(uris)
    }

    private val _shareImportTick = MutableStateFlow(0)
    val shareImportTick: StateFlow<Int> = _shareImportTick.asStateFlow()

    /**
     * 导入图片到第一个图源文件夹：自动改成 .wpr 私密后缀、重名不覆盖、同名同大小跳过。
     * 相册/来源里的原图不删。
     */
    fun importImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val dest = prefs.getFolderUrisOnce().firstOrNull()?.let { Uri.parse(it) }
            if (dest == null) {
                _message.value = I18n.t("先选一个文件夹")
                return@launch
            }
            if (!PhotoFiles.canWrite(getApplication<Application>().contentResolver, dest)) {
                pendingImport = uris
                _importUi.value = ImportUi.NeedWrite(dest.toString())
                return@launch
            }
            importInternal(uris, dest)
        }
    }

    private suspend fun importInternal(uris: List<Uri>, dest: Uri) {
        val resolver = getApplication<Application>().contentResolver
        val summary = withContext(Dispatchers.IO) {
            runCatching { PhotoImporter.import(resolver, dest, uris) }.getOrNull()
        }
        pendingImport = null
        if (summary == null) {
            _message.value = I18n.t("导入失败")
            _importUi.value = ImportUi.Finished(0, 0, uris.size)
            return
        }
        val skippedAll = summary.skipped + summary.failed
        _message.value = when {
            summary.imported > 0 && skippedAll == 0 -> I18n.t("已导入 %s 张", summary.imported)
            summary.imported > 0 -> I18n.t("已导入 %s 张，跳过 %s 张", summary.imported, skippedAll)
            summary.skipped > 0 && summary.failed == 0 -> I18n.t("重复的图片已跳过")
            else -> I18n.t("导入失败")
        }
        _importUi.value = ImportUi.Finished(summary.imported, summary.skipped, summary.failed)
        if (summary.imported > 0) refresh()
    }

    /** 放弃这次导入（取消授权弹窗） */
    fun cancelImport() {
        pendingImport = null
        _importUi.value = ImportUi.Idle
    }

    /** UI 处理完结果后复位 */
    fun consumeImport() {
        _importUi.value = ImportUi.Idle
    }

    // ======================= 配置备份 =======================

    fun exportConfig(uri: Uri) {
        viewModelScope.launch {
            val ok = runCatching {
                ConfigBackup.export(getApplication(), prefs, uri)
            }.getOrDefault(false)
            _message.value = if (ok) I18n.t("配置已导出") else I18n.t("导出失败")
        }
    }

    fun importConfig(uri: Uri) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val ok = runCatching { ConfigBackup.import(app, prefs, uri) }.getOrDefault(false)
            if (ok) {
                // 同设备通常仍然有效；换机则授权丢了，尽力重取一次
                prefs.getFolderUrisOnce().forEach { u ->
                    runCatching {
                        app.contentResolver.takePersistableUriPermission(
                            Uri.parse(u), Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                }
                refresh()
                syncTriggerService()
                _message.value = I18n.t("配置已导入")
            } else {
                _message.value = I18n.t("导入失败：文件格式不对")
            }
        }
    }

    // ======================= 收藏 / 进度 =======================

    fun toggleFavorite(item: ImageItem) {
        viewModelScope.launch {
            val nowFavorite = prefs.toggleFavorite(item.uriString)
            _message.value = if (nowFavorite) I18n.t("已收藏：%s", item.name) else I18n.t("已取消收藏")
        }
    }

    fun resetProgress() {
        viewModelScope.launch {
            prefs.resetWatched()
            _message.value = I18n.t("轮换进度已重置，从头开始")
        }
    }

    // ======================= 主题色 =======================

    fun setThemeMode(mode: String) = viewModelScope.launch {
        prefs.setThemeMode(mode)
        // 切到「跟随壁纸」时立刻按当前壁纸取一次（仍受 5 分钟节流约束）
        if (mode == Prefs.THEME_WALLPAPER) {
            scheduleThemeExtraction(mode, prefs.getCurrentImageUriOnce())
        }
    }

    fun setThemeManualColor(argb: Int) = viewModelScope.launch {
        prefs.setThemeManualColor(argb)
    }

    fun clearThemeFail() {
        _themeFailMessage.value = null
    }

    private var themeJob: Job? = null

    /**
     * 节流取色。
     *
     * 规则（按用户要求）：按时间节流，最少 5 分钟一次；失败不换色、只弹框。
     *
     * 【为什么不能「每次变化都起一个 delay 任务」】
     * 定时间隔设成 10 秒时，currentImageUri 每 10 秒变一次。如果每次变化都
     * 启动一个「等满 5 分钟再取」的任务，后一个会把前一个取消掉 ——
     * 只要切换比节流窗口快，任务永远等不到执行，颜色会永久卡住。
     *
     * 所以这里只维护**一个**常驻任务：循环判断「节流到期没有」，
     * 到期时重新读一次**当时**的当前壁纸再取色。
     * 缺点是颜色最多滞后 5 分钟，好处是永远只对「真正正在用的那张」取色，
     * 而且 5 分钟内最多解码一次。
     */
    private fun scheduleThemeExtraction(mode: String, uriStr: String?) {
        if (mode != Prefs.THEME_WALLPAPER || uriStr.isNullOrEmpty()) {
            themeJob?.cancel()
            return
        }
        // 已经有一个在等节流了，不重复建
        if (themeJob?.isActive == true) return

        themeJob = viewModelScope.launch {
            while (true) {
                val snap = prefs.snapshotOnce()
                val current = snap[Prefs.CURRENT_IMAGE_URI] ?: return@launch
                // 这张已经取过（成功或失败都记过），不用再试
                if (snap[Prefs.THEME_AUTO_URI] == current) return@launch

                val wait = (snap[Prefs.THEME_AUTO_TIME] ?: 0L) +
                    Prefs.THEME_THROTTLE_MS - System.currentTimeMillis()
                if (wait > 0) {
                    // 等够节流窗口，再回头读「那时」的壁纸，避免给一张已经换掉的图取色
                    delay(wait)
                    continue
                }

                val color = ThemeExtractor.extract(
                    getApplication<Application>().contentResolver,
                    Uri.parse(current)
                )
                if (color == null) {
                    // 失败：颜色保持上一个，只记下「这张试过了」，避免反复重试
                    prefs.saveThemeExtraction(null, current)
                    _themeFailMessage.value =
                        I18n.t("无法从当前壁纸提取主题色，已保持上一个颜色。\n\n") +
                            I18n.t("可能是文件已删除、授权失效，或图片色彩过于单一。")
                } else {
                    prefs.saveThemeExtraction(color, current)
                    _themeFailMessage.value = null
                }
                return@launch
            }
        }
    }

    // ======================= 换壁纸 =======================

    /** 立即换一张（按当前顺序模式挑下一张未轮过的） */
    fun switchNow() {
        viewModelScope.launch {
            _message.value = I18n.t("正在切换…")
            try {
                _message.value = if (applyNextInternal()) I18n.t("已切换") else I18n.t("切换失败")
            } catch (e: Exception) {
                _message.value = I18n.t("切换失败: %s", e.message.orEmpty())
            }
        }
    }

    /**
     * 把指定的一张设为壁纸（预览页「设为壁纸」/ 跳转都用它）。
     *
     * 传 item 而不是索引：网格顺序会随着「已轮过沉底」不断变化，
     * 索引在两次点击之间就失效了。
     */
    fun setWallpaper(item: ImageItem) {
        viewModelScope.launch {
            _message.value = I18n.t("正在切换…")
            try {
                _message.value = if (applyItem(item)) I18n.t("已设为「%s」", item.name) else I18n.t("切换失败")
            } catch (e: Exception) {
                _message.value = I18n.t("切换失败: %s", e.message.orEmpty())
            }
        }
    }

    /** 打开预览前调用：把全量列表灌进来，左右滑动才能翻到任意一张 */
    fun loadAllForPreview() {
        viewModelScope.launch {
            if (_images.value.size >= _imageCount.value && _images.value.isNotEmpty()) return@launch
            _message.value = null
            runCatching { ensureAllLoaded() }
        }
    }

    // ======================= 预览快照 =======================

    /**
     * 打开预览那一刻的列表快照。
     *
     * 【为什么要冻结】预览开着的时候定时轮换照样会跑（在后台），一换
     * `orderedImages` 就重排，pager 里正在看的那张会被换成别人。
     *
     * 【为什么放在 ViewModel 而不是 remember】
     * MIUI 每次换壁纸都会按新壁纸重建应用资源，导致 Activity 被系统重建
     * （日志：`ApplicationInfo updating` → `onDestroy` → `onCreate`）。
     * 放在 `remember` 里一重建就没了，预览会「啪」地消失——这正是用户报的
     * 「返回时图片刚好轮换了就直接闪没了」。ViewModel 能扛过重建。
     */
    private var previewSnapshot: List<ImageItem>? = null

    fun beginPreview(list: List<ImageItem>) {
        previewSnapshot = list
    }

    fun previewList(): List<ImageItem>? = previewSnapshot

    fun endPreview() {
        previewSnapshot = null
    }

    /** 统一逻辑：算出下一张并设为壁纸。手动/定时/解锁共用 */
    private suspend fun applyNextInternal(): Boolean {
        val items = ensureAllLoaded() ?: return false
        val watched = prefs.getWatchedUrisOnce()
        val favorites = prefs.getFavoriteUrisOnce()
        val excluded = prefs.getExcludedUrisOnce()
        val decision = Rotation.decide(
            items, watched, favorites, prefs.getOrderModeOnce(),
            excluded, prefs.getFavoritesOnlyOnce(),
            currentUri = prefs.getCurrentImageUriOnce()
        ) ?: return false

        // 一轮走完：清空进度，立刻从第二轮开头继续（不空转一次）
        if (decision.reset) prefs.resetWatched()

        val ok = applyItem(decision.target)
        if (ok && decision.reset) {
            _message.value = I18n.t("一轮已走完，重新开始第二轮")
        }
        return ok
    }

    /** 真正设壁纸 + 记账（标记已轮过、更新当前图、记历史、通知 UI） */
    private suspend fun applyItem(item: ImageItem): Boolean {
        // 「锁屏单独一张」生效时只写桌面，别把用户选的锁屏冲掉
        val lockUri = prefs.getLockUriOnce()
        val ok = setter.setWallpaper(
            item.uri,
            prefs.getChangeHomeOnce(),
            prefs.getChangeLockOnce() && lockUri.isNullOrEmpty()
        )
        // 成功失败都标记：失败的多半是坏图，不标记会一直卡在池子头部重试
        prefs.markWatched(item.uriString)
        if (ok) {
            prefs.setCurrentImageUri(item.uriString)
            prefs.setLastSwitchTime(System.currentTimeMillis())
            prefs.pushHistory(item.uriString)
            _switchPulse.value++
        }
        return ok
    }

    /** 需要全量列表（随机/下一张都要看全量），按需补扫 */
    private suspend fun ensureAllLoaded(): List<ImageItem>? {
        val cached = _images.value
        if (cached.size >= _imageCount.value && cached.isNotEmpty()) return cached

        val all = scanAll()
        if (all.isEmpty()) return cached.ifEmpty { null }
        _images.value = all
        _imageCount.value = all.size
        return all
    }

    fun clearMessage() { _message.value = null }
}

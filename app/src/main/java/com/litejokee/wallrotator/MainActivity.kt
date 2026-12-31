// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.litejokee.wallrotator.ui.Accent
import com.litejokee.wallrotator.ui.I18n
import com.litejokee.wallrotator.ui.LocalAccent
import com.litejokee.wallrotator.ui.MainScreen
import com.litejokee.wallrotator.ui.MainViewModel
import com.litejokee.wallrotator.ui.SettingsScreen
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // 从「分享」冷启动：只在首次创建时处理，避免重建（换壁纸/深色切换）重复导入
        if (savedInstanceState == null) handleShareIntent(intent)

        setContent {
            val state by vm.uiState.collectAsStateWithLifecycle()
            // remember 一下：staticCompositionLocalOf 每次 provider 重组都会
            // 让所有读取者失效，Accent 每次都新建就等于全树重绘。
            val accent = remember(state.accentColor) { Accent.from(state.accentColor) }
            WallRotatorTheme {
                CompositionLocalProvider(LocalAccent provides accent) {
                    AppRoot(vm)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // 分享时复用已有界面（singleTask）
        handleShareIntent(intent)
    }

    /** 分享菜单进来的图片 → 交给 ViewModel 导入（自动改 .wpr 后缀存进第一个图源） */
    private fun handleShareIntent(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_SEND -> {
                val uri = readSharedUri(intent)
                if (uri != null) vm.importShared(listOf(uri))
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = readSharedUris(intent)
                if (uris.isNotEmpty()) vm.importShared(uris)
            }
        }
    }

    private fun readSharedUri(intent: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
        }

    private fun readSharedUris(intent: Intent): List<Uri> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                .orEmpty().filterNotNull()
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                ?.filterNotNull().orEmpty()
        }

    override fun onResume() {
        super.onResume()
        // 从系统设置页回来（电池豁免 / 使用情况访问）后刷新一次状态，
        // 不用重启 App 才能看到开关生效
        vm.refreshPermissions()
    }
}

@Composable
private fun AppRoot(vm: MainViewModel) {
    // rememberSaveable：Activity 被系统 relaunch（改深色模式、字体大小、
    // 分屏切换等）时能恢复状态。之前用 remember，一重建就弹回首页。
    var showSettings by rememberSaveable { mutableStateOf(false) }

    // 从分享进来时若正停在设置页，先切回首页（导完能直接看到网格变化）
    val shareTick by vm.shareImportTick.collectAsStateWithLifecycle()
    LaunchedEffect(shareTick) {
        if (shareTick > 0) showSettings = false
    }

    // 物理返回键：在设置页时返回首页，而不是直接退出 App
    BackHandler(enabled = showSettings) { showSettings = false }

    // 取色失败的提示框放在这一层：不管当前在首页还是设置页都弹得出来
    val themeFail by vm.themeFailMessage.collectAsStateWithLifecycle()
    if (themeFail != null) {
        val darkTheme = isSystemInDarkTheme()
        AlertDialog(
            onDismissRequest = { vm.clearThemeFail() },
            title = {
                Text(I18n.t("主题色提取失败"), fontWeight = FontWeight.SemiBold)
            },
            text = { Text(themeFail!!, fontSize = 13.sp, lineHeight = 20.sp) },
            confirmButton = {
                TextButton(onClick = { vm.clearThemeFail() }) {
                    Text(I18n.t("知道了"), color = LocalAccent.current.base)
                }
            },
            containerColor = if (darkTheme) Color(0xFF1B1F2A) else Color(0xFFF7F8FC),
            titleContentColor = if (darkTheme) Color.White else Color(0xFF10131A),
            textContentColor = if (darkTheme) Color.White.copy(alpha = 0.72f)
            else Color(0xFF10131A).copy(alpha = 0.72f)
        )
    }

    // 文件夹授权统一走这里：读写都要，删除照片要有写权限。
    // 万一系统只给了读（个别 ROM），退回只授读，不影响浏览轮换。
    fun takeFolderPermission(uri: Uri) {
        val resolver = vm.getApplication<android.app.Application>().contentResolver
        val rw = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { resolver.takePersistableUriPermission(uri, rw) }
            .onFailure {
                runCatching {
                    resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
    }

    // SAF 文件夹选择器
    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        uri?.let {
            // 持久化授权，否则重启后失效
            takeFolderPermission(it)
            vm.onFolderSelected(it)
        }
    }

    // 设置「图源」里「添加文件夹」：追加而不是替换
    val addFolderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        uri?.let {
            takeFolderPermission(it)
            vm.addFolder(it)
        }
    }

    // 删除时发现文件夹只有读权限：重新选一次原文件夹授予写权限
    val writeGrantPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        uri?.let {
            takeFolderPermission(it)
            vm.onWriteGranted(it)
        }
    }

    // 首页「导入图片」：系统照片选择器，多选（不需要相册权限，靠系统授权临时读取）
    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) vm.importImages(uris)
    }

    // 电池优化豁免申请（国产 ROM 必需，否则锁屏后进程被冻结）
    val batteryOptLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { /* 结果不影响使用，用户拒绝也能跑，只是可能不准时 */ }

    // 「使用情况访问」授权页。这是「别的前台时暂停」的前提，
    // 没授权就只能一直轮换（检测不到前台是谁）
    val usageAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { vm.refreshPermissions() }

    // 服务对齐逻辑放在 MainViewModel.init 里（那边能可靠读到 DataStore 首个值）。

    // ---------------- 首页 ↔ 设置 的转场 ----------------
    //
    // 【设计】首页常驻在最底层，设置页像「一张纸」从右下轻轻盖上来：
    //   · 首页：缩小到 0.96 + 圆角 + 压一层暗（读起来就是「退到后面去了」）
    //   · 设置页：从右下 1/5 处滑入 + 淡入
    //
    // 【为什么不 fade 首页】首页一旦半透明，透出来的就是窗口底色（浅色主题纯白），
    // 又会出现之前那道白光。这里首页始终 100% 不透明，只靠「压暗」表达退后；
    // 设置页的淡入是盖在**不透明的首页**上的，所以怎么淡都不会露底。
    //
    // 【为什么不用 AnimatedContent】它会销毁/重建页面：每次进设置都要重新组合、
    // 重新解码背景和缩略图，出来时还要重新布局网格。首页常驻则完全没这些开销，
    // 从设置返回也就不用「恢复」任何东西。
    val push = remember { Animatable(0f) }
    LaunchedEffect(showSettings) {
        push.animateTo(
            targetValue = if (showSettings) 1f else 0f,
            animationSpec = tween(if (showSettings) 300 else 260, easing = FastOutSlowInEasing)
        )
    }

    val darkTheme = isSystemInDarkTheme()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (darkTheme) Color(0xFF0F1116) else Color(0xFFF7F8FC))
    ) {
        // ---- 首页（常驻）----
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // 读 push.value 在绘制阶段发生，不触发重组
                    val s = 1f - 0.04f * push.value
                    scaleX = s
                    scaleY = s
                    shape = RoundedCornerShape((22f * push.value).dp)
                    clip = push.value > 0.001f
                }
        ) {
            MainScreen(
                vm = vm,
                onPickFolder = { folderPicker.launch(null) },
                onOpenSettings = { showSettings = true },
                onRequestWriteGrant = { writeGrantPicker.launch(null) },
                onImportImages = {
                    imagePicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            )
        }

        // ---- 压暗层：让首页「退后」----
        // 用绘制阶段读值，避免每帧重组整棵树
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val a = 0.42f * push.value
                    if (a > 0.001f) drawRect(Color.Black, alpha = a)
                }
        )

        // ---- 设置页（推动式进入/退出）----
        // visibleState + AnimatedVisibility：退出动画播完才从组合里移除
        val settingsState = remember { MutableTransitionState(false) }
        settingsState.targetState = showSettings
        AnimatedVisibility(
            visibleState = settingsState,
            // 整页推入、**不做淡入**：设置页是满屏文字，半透明叠在图片网格上会糊成一片
            // （实测中段帧里文字和照片全搅在一起，比原来的位移还难看）。
            // 这里靠「首页缩退 + 压暗」表达纵深，设置页本身始终不透明，边缘是一条干净的线。
            enter = slideInHorizontally(
                animationSpec = tween(300, easing = FastOutSlowInEasing),
                initialOffsetX = { it }
            ),
            exit = slideOutHorizontally(
                animationSpec = tween(260, easing = FastOutSlowInEasing),
                targetOffsetX = { it }
            )
        ) {
            SettingsScreen(
                vm = vm,
                onBack = { showSettings = false },
                onRequestBatteryExemption = {
                    runCatching {
                        batteryOptLauncher.launch(
                            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                data = Uri.parse("package:${vm.getApplication<android.app.Application>().packageName}")
                            }
                        )
                    }
                },
                onRequestUsageAccess = {
                    runCatching {
                        usageAccessLauncher.launch(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    }
                },
                onAddFolder = { addFolderPicker.launch(null) }
            )
        }
    }

}

/** 系统是否已给本应用电池优化豁免 */
internal fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

@Composable
private fun WallRotatorTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (dark) darkColorScheme() else lightColorScheme(),
        content = content
    )
}

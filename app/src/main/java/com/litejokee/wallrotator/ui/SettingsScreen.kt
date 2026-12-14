// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.litejokee.wallrotator.BuildConfig
import com.litejokee.wallrotator.R
import com.litejokee.wallrotator.data.Prefs
import com.litejokee.wallrotator.util.ColorUtils

/**
 * 设置界面（液态玻璃风格）。
 *
 * 分 5 组，只留「需要调的」和「必须知道的」：
 *   1. 轮换   —— 间隔、顺序、作用范围、进度/重置
 *   2. 触发   —— 解锁 / 亮屏 / 延迟
 *   3. 外观   —— 主题配色、背景
 *   4. 后台   —— 电池豁免、自启动
 *   5. 关于   —— 版本、隐私
 *
 * 上一版是 7 个分组、十几段 11sp 的解释，扫一眼全是字、找不到开关。
 * 这一版原则：标题说清「是什么」，11sp 只在有坑或看不出来时才写一行，
 * 能用滑杆表达的就不再配文字。
 */
@Composable
fun SettingsScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onRequestUsageAccess: () -> Unit
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val dark = isSystemInDarkTheme()
    val accent = LocalAccent.current
    val textColor = if (dark) Color.White else Color(0xFF10131A)
    val context = LocalContext.current

    var intervalText by remember(state.intervalSeconds) {
        mutableStateOf(state.intervalSeconds.toString())
    }

    val updateUi by vm.updateUi.collectAsStateWithLifecycle()
    val lastCheck by vm.lastUpdateCheck.collectAsStateWithLifecycle()
    var showUpdateDialog by remember { mutableStateOf(false) }
    // 只有「真的查到了新版本」才弹框；查不到/没网/已最新都只在行里显示
    LaunchedEffect(updateUi) {
        if (updateUi is MainViewModel.UpdateUi.Found) showUpdateDialog = true
    }

    Box(modifier = Modifier.fillMaxSize()) {
        WallpaperBackdrop(
            imageModel = if (state.useWallpaperBg) state.currentImageUri else null,
            dark = dark,
            scrimAlpha = (state.bgOpacity / 100f).coerceAtLeast(0.35f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // ---- 顶栏 ----
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val iconShape = RoundedCornerShape(14.dp)
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(iconShape)
                            .background(Glass.surfaceBrush(dark, 0.22f), iconShape)
                            .border(Glass.border(dark), iconShape)
                            .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = textColor)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "设置",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = textColor
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Spacer(Modifier.height(2.dp))

                    // ================= 1. 轮换 =================
                    GlassGroup(title = "轮换", dark = dark) {
                        SettingRow(
                            dark = dark,
                            title = "定时间隔",
                            hint = formatInterval(state.intervalSeconds),
                            trailing = {
                                OutlinedTextField(
                                    value = intervalText,
                                    onValueChange = { v ->
                                        intervalText = v.filter { it.isDigit() }.take(6)
                                        intervalText.toIntOrNull()?.let { vm.setInterval(it) }
                                    },
                                    modifier = Modifier.width(104.dp),
                                    singleLine = true,
                                    suffix = {
                                        Text("秒", fontSize = 12.sp, color = textColor.copy(alpha = 0.55f))
                                    },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = textColor,
                                        unfocusedTextColor = textColor,
                                        focusedBorderColor = accent.base.copy(alpha = 0.85f),
                                        unfocusedBorderColor = textColor.copy(alpha = 0.16f),
                                        focusedContainerColor = if (dark) Color.Black.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.6f),
                                        unfocusedContainerColor = if (dark) Color.Black.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.5f)
                                    )
                                )
                            }
                        )

                        RowDivider(dark)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("轮换顺序", fontSize = 15.sp, color = textColor)
                            Spacer(Modifier.weight(1f))
                            Row(
                                modifier = Modifier.width(180.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SegmentChip(
                                    label = "顺序",
                                    selected = !state.isRandom,
                                    dark = dark,
                                    modifier = Modifier.weight(1f),
                                    onClick = { vm.setOrderMode(Prefs.ORDER_SEQUENTIAL) }
                                )
                                SegmentChip(
                                    label = "随机",
                                    selected = state.isRandom,
                                    dark = dark,
                                    modifier = Modifier.weight(1f),
                                    onClick = { vm.setOrderMode(Prefs.ORDER_RANDOM) }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        HintText(
                            if (state.isRandom) "随机抽取，收藏权重 ×3" else "按文件名依次轮换",
                            dark
                        )

                        RowDivider(dark)

                        SwitchRow(
                            dark = dark,
                            title = "更换桌面壁纸",
                            checked = state.changeHome,
                            onCheckedChange = { vm.setChangeHome(it) }
                        )

                        RowDivider(dark)

                        SwitchRow(
                            dark = dark,
                            title = "更换锁屏壁纸",
                            checked = state.changeLock,
                            onCheckedChange = { vm.setChangeLock(it) }
                        )

                        RowDivider(dark)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (state.imageCount == 0) "还没有图片"
                                    else "还剩 ${state.unwatchedCount} 张没轮到",
                                    fontSize = 15.sp,
                                    color = textColor
                                )
                                Text(
                                    text = if (state.favoriteCount > 0)
                                        "已轮过 ${state.watchedCount} / 共 ${state.imageCount} · 收藏 ${state.favoriteCount}"
                                    else "已轮过 ${state.watchedCount} / 共 ${state.imageCount}",
                                    fontSize = 11.sp,
                                    color = textColor.copy(alpha = 0.45f)
                                )
                            }
                            Text(
                                text = "重置",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (state.watchedCount > 0) accent.base
                                else textColor.copy(alpha = 0.25f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    // 纯文字按钮太隐蔽，垫一层 16% 的主题色，一眼看得出能点
                                    .background(
                                        if (state.watchedCount > 0) accent.soft else Color.Transparent
                                    )
                                    .clickable(enabled = state.watchedCount > 0) { vm.resetProgress() }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }

                    // ================= 2. 触发 =================
                    GlassGroup(title = "触发", dark = dark) {
                        SwitchRow(
                            dark = dark,
                            title = "解锁时切换",
                            checked = state.unlockTrigger,
                            onCheckedChange = { vm.setUnlockTrigger(it) }
                        )

                        RowDivider(dark)

                        SwitchRow(
                            dark = dark,
                            title = "亮屏时切换",
                            checked = state.screenOnTrigger,
                            onCheckedChange = { vm.setScreenOnTrigger(it) }
                        )

                        if (state.screenOnTrigger) {
                            Spacer(Modifier.height(6.dp))
                            HintText("亮屏触发需要常驻一条静默通知", dark)
                        }

                        if (state.unlockTrigger || state.screenOnTrigger) {
                            RowDivider(dark)

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("切换延迟", fontSize = 15.sp, color = textColor)
                                Spacer(Modifier.weight(1f))
                                Text(
                                    "${state.unlockDelayMs} ms",
                                    fontSize = 13.sp,
                                    color = textColor.copy(alpha = 0.6f)
                                )
                            }
                            Slider(
                                value = state.unlockDelayMs.toFloat(),
                                onValueChange = { vm.setUnlockDelay(it.toLong()) },
                                valueRange = 0f..2000f,
                                steps = 7,
                                colors = SliderDefaults.colors(
                                    thumbColor = accent.base,
                                    activeTrackColor = accent.base
                                )
                            )
                            HintText("0 = 立即切换，卡顿时调大", dark)
                        }

                        RowDivider(dark)

                        SwitchRow(
                            dark = dark,
                            title = "别的前台时暂停",
                            checked = state.foregroundOnly,
                            onCheckedChange = { vm.setForegroundOnly(it) }
                        )

                        when {
                            // 开了但没授权：就地给个入口，不然开关形同虚设
                            state.foregroundOnly && !state.usageAccess -> {
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onRequestUsageAccess() }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "需要授予「使用情况访问」",
                                        fontSize = 12.sp,
                                        color = accent.base,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Icon(
                                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        null,
                                        Modifier.size(16.dp),
                                        tint = accent.base
                                    )
                                }
                            }
                            state.foregroundOnly -> {
                                Spacer(Modifier.height(6.dp))
                                HintText(
                                    "应用内、息屏时不换；回桌面 1.5 秒后补一次\n需常驻一条静默通知",
                                    dark
                                )
                            }
                        }
                    }

                    // ================= 3. 外观 =================
                    GlassGroup(title = "外观", dark = dark) {
                        ThemeSection(vm = vm, state = state, dark = dark)

                        RowDivider(dark)

                        SwitchRow(
                            dark = dark,
                            title = "背景跟随壁纸",
                            checked = state.useWallpaperBg,
                            onCheckedChange = { vm.setUseWallpaperBg(it) }
                        )

                        if (state.useWallpaperBg) {
                            RowDivider(dark)

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("背景遮罩", fontSize = 15.sp, color = textColor)
                                Spacer(Modifier.weight(1f))
                                Text(
                                    "${state.bgOpacity}%",
                                    fontSize = 13.sp,
                                    color = textColor.copy(alpha = 0.6f)
                                )
                            }
                            Slider(
                                value = state.bgOpacity.toFloat(),
                                onValueChange = { vm.setBgOpacity(it.toInt()) },
                                valueRange = 0f..100f,
                                colors = SliderDefaults.colors(
                                    thumbColor = accent.base,
                                    activeTrackColor = accent.base
                                )
                            )
                        }
                    }

                    // ================= 4. 后台 =================
                    GlassGroup(title = "后台", dark = dark) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        if (state.batteryExempt) Color(0xFF34D399)
                                        else Color(0xFFF87171)
                                    )
                            )
                            Spacer(Modifier.width(9.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    if (state.batteryExempt) "已豁免电池优化" else "未豁免电池优化",
                                    fontSize = 15.sp,
                                    color = textColor
                                )
                                if (!state.batteryExempt) {
                                    Text(
                                        "不豁免的话锁屏后会被系统冻结",
                                        fontSize = 11.sp,
                                        color = textColor.copy(alpha = 0.45f)
                                    )
                                }
                            }
                            if (!state.batteryExempt) {
                                val btnShape = RoundedCornerShape(12.dp)
                                Box(
                                    modifier = Modifier
                                        .clip(btnShape)
                                        .background(accent.gradient, btnShape)
                                        .clickable {
                                            onRequestBatteryExemption()
                                            vm.refreshBatteryState()
                                        }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        "去豁免",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        RowDivider(dark)

                        Text("自启动", fontSize = 15.sp, color = textColor)
                        Spacer(Modifier.height(6.dp))
                        HintText(
                            "小米 / HyperOS：应用管理 → 壁纸轮换 → 省电策略「无限制」、自启动「允许」",
                            dark
                        )
                        Spacer(Modifier.height(2.dp))
                        HintText("系统限制，只能手动设一次", dark)
                    }

                    // ================= 5. 关于 =================
                    GlassGroup(title = "关于", dark = dark) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("壁纸轮换", fontSize = 15.sp, color = textColor)
                            Spacer(Modifier.weight(1f))
                            Text(
                                "v${BuildConfig.VERSION_NAME}",
                                fontSize = 13.sp,
                                color = textColor.copy(alpha = 0.5f)
                            )
                        }

                        RowDivider(dark)

                        UpdateRow(
                            update = updateUi,
                            lastCheck = lastCheck,
                            dark = dark,
                            textColor = textColor,
                            accent = accent,
                            onClick = {
                                when (updateUi) {
                                    is MainViewModel.UpdateUi.Found -> showUpdateDialog = true
                                    is MainViewModel.UpdateUi.NeedPermission -> vm.installDownloaded()
                                    is MainViewModel.UpdateUi.Checking,
                                    is MainViewModel.UpdateUi.Downloading -> Unit
                                    else -> vm.checkUpdate()
                                }
                            }
                        )

                        RowDivider(dark)

                        // 开发者署名。做成可点的：既是署名，也是「原创出处」的入口。
                        // 别人拆包重打包，删掉这一行就违反 LICENSE；留着就还能追溯到作者。
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("开发者", fontSize = 15.sp, color = textColor)
                            Spacer(Modifier.weight(1f))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        runCatching {
                                            context.startActivity(
                                                Intent(
                                                    Intent.ACTION_VIEW,
                                                    Uri.parse(context.getString(R.string.app_author_url))
                                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    context.getString(R.string.app_author),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = accent.base
                                )
                                Spacer(Modifier.width(3.dp))
                                Text("›", fontSize = 15.sp, color = accent.base.copy(alpha = 0.6f))
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        HintText(
                            "${context.getString(R.string.app_copyright)} · " +
                                context.getString(R.string.app_copyright_notice),
                            dark
                        )

                        RowDivider(dark)

                        HintText(
                            "图片只在本机读取和处理。联网只发生在你点「检查更新」时：" +
                                "向 GitHub 查一次最新版本号并下载安装包，不上传任何数据。",
                            dark
                        )

                        RowDivider(dark)

                        HintText(
                            "后缀改成 .wpr / .prv / .sec / .wprimg 后，" +
                                "图库和其他应用都读不到，只有本应用能读。",
                            dark
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                }
            }
        }

        // 发现新版本时的确认框。不自动下载，用户点了才下。
        val found = updateUi as? MainViewModel.UpdateUi.Found
        if (showUpdateDialog && found != null) {
            val info = found.info
            AlertDialog(
                onDismissRequest = {
                    showUpdateDialog = false
                    vm.dismissUpdate()
                },
                // 对话框不叠在壁纸上，所以用接近实色的底，保证更新说明读得清
                containerColor = if (dark) Color(0xFF171A21) else Color(0xFFF7F8FB),
                titleContentColor = textColor,
                textContentColor = textColor.copy(alpha = 0.8f),
                title = {
                    Text(
                        "发现新版本 v${info.versionName}",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                text = {
                    Column {
                        Text(
                            buildString {
                                append("当前 v${BuildConfig.VERSION_NAME}")
                                if (info.sizeBytes > 0) {
                                    append(" · ")
                                    append("%.1f MB".format(info.sizeBytes / 1024.0 / 1024.0))
                                }
                            },
                            fontSize = 12.sp,
                            color = textColor.copy(alpha = 0.5f)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            info.notes.lineSequence()
                                .map { it.trimEnd() }
                                .filter { it.isNotBlank() }
                                .take(14)
                                .joinToString("\n"),
                            fontSize = 13.sp,
                            color = textColor.copy(alpha = 0.82f)
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        showUpdateDialog = false
                        vm.downloadAndInstall()
                    }) {
                        Text("下载并安装", color = accent.base, fontWeight = FontWeight.Medium)
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showUpdateDialog = false
                        vm.dismissUpdate()
                    }) {
                        Text("以后再说", color = textColor.copy(alpha = 0.6f))
                    }
                }
            )
        }
    }
}

/** 「检查更新」这一行：右侧显示状态，整行可点 */
@Composable
private fun UpdateRow(
    update: MainViewModel.UpdateUi,
    lastCheck: Long,
    dark: Boolean,
    textColor: Color,
    accent: Accent,
    onClick: () -> Unit
) {
    val clickable: Boolean
    val hint: String
    val highlight: Boolean
    when (update) {
        is MainViewModel.UpdateUi.Found -> {
            clickable = true
            hint = "v${update.info.versionName} 可更新"
            highlight = true
        }
        is MainViewModel.UpdateUi.Downloading -> {
            clickable = false
            hint = "下载中 ${update.percent}%"
            highlight = true
        }
        is MainViewModel.UpdateUi.NeedPermission -> {
            clickable = true
            hint = "需允许安装，点此去设置"
            highlight = true
        }
        MainViewModel.UpdateUi.Checking -> {
            clickable = false
            hint = "检查中…"
            highlight = false
        }
        MainViewModel.UpdateUi.Latest -> {
            clickable = true
            hint = "已是最新"
            highlight = false
        }
        MainViewModel.UpdateUi.Failed -> {
            clickable = true
            hint = "检查失败，点此重试"
            highlight = false
        }
        MainViewModel.UpdateUi.Idle -> {
            clickable = true
            hint = relativeCheckTime(lastCheck)
            highlight = false
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = clickable, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("检查更新", fontSize = 15.sp, color = textColor)
        Spacer(Modifier.weight(1f))
        Text(
            hint,
            fontSize = 13.sp,
            color = if (highlight) accent.base else textColor.copy(alpha = 0.5f)
        )
        if (clickable) {
            Spacer(Modifier.width(3.dp))
            Text(
                "›",
                fontSize = 15.sp,
                color = if (highlight) accent.base.copy(alpha = 0.8f) else textColor.copy(alpha = 0.35f)
            )
        }
    }
}

/** 把时间戳说成人话，避免用户对着 "1734260000000" 发呆 */
private fun relativeCheckTime(ms: Long): String {
    if (ms <= 0L) return "点此检查"
    val diff = System.currentTimeMillis() - ms
    return when {
        diff < 0 -> "点此检查"
        diff < 60_000L -> "刚刚检查过"
        diff < 3_600_000L -> "${diff / 60_000L} 分钟前检查过"
        diff < 86_400_000L -> "${diff / 3_600_000L} 小时前检查过"
        else -> "${diff / 86_400_000L} 天前检查过"
    }
}

// ============================ 主题配色 ============================

/**
 * 配色方式二选一：手动（预设 + 取色器）或跟随壁纸。
 * 手动时给 8 个色点和两个滑杆；跟随壁纸只显示当前色和一句规则。
 */
@Composable
private fun ThemeSection(vm: MainViewModel, state: UiState, dark: Boolean) {
    val textColor = if (dark) Color.White else Color(0xFF10131A)
    val accent = LocalAccent.current
    // 用色值做 key：切预设/拖滑杆后重新取一次基准，滑杆不会「往回弹」
    val hsv = remember(state.accentColor) { ColorUtils.toHsv(state.accentColor) }
    var hue by remember(state.accentColor) { mutableFloatStateOf(hsv[0]) }
    var sat by remember(state.accentColor) { mutableFloatStateOf(hsv[1]) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("主题配色", fontSize = 15.sp, color = textColor)
        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier.width(180.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SegmentChip(
                label = "手动",
                selected = !state.followsWallpaper,
                dark = dark,
                modifier = Modifier.weight(1f),
                onClick = { vm.setThemeMode(Prefs.THEME_MANUAL) }
            )
            SegmentChip(
                label = "跟随壁纸",
                selected = state.followsWallpaper,
                dark = dark,
                modifier = Modifier.weight(1f),
                onClick = { vm.setThemeMode(Prefs.THEME_WALLPAPER) }
            )
        }
    }

    Spacer(Modifier.height(14.dp))

    if (!state.followsWallpaper) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            AccentPresets.items.forEach { (_, argb) ->
                // 直接比色值：手动模式的 accentColor 就是用户选的那个数，
                // 一个预设只会有自己亮起
                val selected = state.accentColor == argb
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(argb))
                        .border(
                            BorderStroke(
                                if (selected) 2.dp else 1.dp,
                                if (selected) Color.White.copy(alpha = 0.95f)
                                else Color.Black.copy(alpha = 0.12f)
                            ),
                            RoundedCornerShape(50)
                        )
                        .clickable { vm.setThemeManualColor(argb) },
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(Icons.Default.Check, null, Modifier.size(15.dp), tint = Color.White)
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("色相", fontSize = 13.sp, color = textColor.copy(alpha = 0.7f))
            Spacer(Modifier.weight(1f))
            Text("${hue.toInt()}°", fontSize = 12.sp, color = textColor.copy(alpha = 0.45f))
        }
        Slider(
            value = hue,
            onValueChange = {
                hue = it
                vm.setThemeManualColor(ColorUtils.hsv(hue, sat, 0.95f))
            },
            valueRange = 0f..360f,
            colors = SliderDefaults.colors(
                thumbColor = accent.base,
                activeTrackColor = accent.alt
            )
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("饱和度", fontSize = 13.sp, color = textColor.copy(alpha = 0.7f))
            Spacer(Modifier.weight(1f))
            Text("${(sat * 100).toInt()}%", fontSize = 12.sp, color = textColor.copy(alpha = 0.45f))
        }
        Slider(
            value = sat,
            onValueChange = {
                sat = it
                vm.setThemeManualColor(ColorUtils.hsv(hue, sat, 0.95f))
            },
            valueRange = 0.3f..1f,
            colors = SliderDefaults.colors(
                thumbColor = accent.base,
                activeTrackColor = accent.base
            )
        )
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(50))
                    .background(accent.gradient)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                "取当前壁纸的主色",
                fontSize = 13.sp,
                color = textColor.copy(alpha = 0.7f)
            )
        }
        Spacer(Modifier.height(8.dp))
        HintText("换壁纸时取一次，最多 5 分钟一次；失败保持原色", dark)
    }
}

// ============================ 通用组件 ============================

/** 设置分组卡片 */
@Composable
private fun GlassGroup(
    title: String,
    dark: Boolean,
    content: @Composable () -> Unit
) {
    val accent = LocalAccent.current
    Column {
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = accent.base.copy(alpha = 0.9f),
            modifier = Modifier.padding(start = 6.dp, bottom = 7.dp)
        )
        GlassCard(dark = dark, modifier = Modifier.fillMaxWidth()) {
            Column { content() }
        }
    }
}

/** 组内行分隔线。10dp 上下留白，比上一版的 12dp 紧凑一点 */
@Composable
private fun RowDivider(dark: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .height(1.dp)
            .background(
                if (dark) Color.White.copy(alpha = 0.08f)
                else Color(0xFF10131A).copy(alpha = 0.07f)
            )
    )
}

/** 统一行：标题（+可选一行提示）+ 右侧控件 */
@Composable
private fun SettingRow(
    dark: Boolean,
    title: String,
    hint: String? = null,
    trailing: @Composable () -> Unit
) {
    val textColor = if (dark) Color.White else Color(0xFF10131A)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, color = textColor)
            if (hint != null) {
                Text(hint, fontSize = 11.sp, color = textColor.copy(alpha = 0.45f))
            }
        }
        trailing()
    }
}

/** 11sp 说明文字。全页统一这个样式，避免 11/12sp 到处混用 */
@Composable
private fun HintText(text: String, dark: Boolean) {
    Text(
        text = text,
        fontSize = 11.sp,
        lineHeight = 17.sp,
        color = if (dark) Color.White.copy(alpha = 0.42f) else Color(0xFF10131A).copy(alpha = 0.42f)
    )
}

/** 顺序/随机、手动/跟随壁纸 分段选择 */
@Composable
private fun SegmentChip(
    label: String,
    selected: Boolean,
    dark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val accent = LocalAccent.current
    val shape = RoundedCornerShape(12.dp)
    val textColor = if (dark) Color.White else Color(0xFF10131A)
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(shape)
            .background(
                if (selected) accent.gradient else Glass.surfaceBrush(dark, 0.16f),
                shape
            )
            .border(
                if (selected) BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
                else Glass.border(dark),
                shape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selected) {
                Icon(Icons.Default.Check, null, Modifier.size(14.dp), tint = Color.White)
                Spacer(Modifier.width(4.dp))
            }
            Text(
                label,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                color = if (selected) Color.White else textColor
            )
        }
    }
}

/** 开关行。需要解释时由调用方在外面补 HintText */
@Composable
private fun SwitchRow(
    dark: Boolean,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val accent = LocalAccent.current
    val textColor = if (dark) Color.White else Color(0xFF10131A)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 15.sp, color = textColor, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accent.base
            )
        )
    }
}

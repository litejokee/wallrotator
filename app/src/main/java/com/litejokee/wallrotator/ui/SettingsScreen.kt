// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.ui

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon as DrawableIcon
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.litejokee.wallrotator.BuildConfig
import com.litejokee.wallrotator.R
import com.litejokee.wallrotator.data.Prefs
import com.litejokee.wallrotator.quick.NextWallpaperTileService
import com.litejokee.wallrotator.quick.RotationTileService
import com.litejokee.wallrotator.update.ReleaseNotes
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
    onRequestUsageAccess: () -> Unit,
    onAddFolder: () -> Unit = {}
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

    // ---- 备份：配置 JSON 导出/导入（文件位置用户自己挑） ----
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let { vm.exportConfig(it) }
    }
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { vm.importConfig(it) }
    }

    // ---- 锁屏壁纸选择器 ----
    val allImages by vm.images.collectAsStateWithLifecycle()
    var showLockPicker by remember { mutableStateOf(false) }
    val lockName = remember(state.lockUri, allImages) {
        state.lockUri?.let { lockUriToName(it, allImages) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        WallpaperBackdrop(
            imageModel = if (state.useWallpaperBg) state.currentImageUri else null,
            dark = dark,
            scrimAlpha = state.bgOpacity / 100f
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
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, I18n.t("返回"), tint = textColor)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        I18n.t("设置"),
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

                    // ================= 0. 图源（多文件夹） =================
                    GlassGroup(title = I18n.t("图源"), dark = dark) {
                        state.folderUris.forEachIndexed { idx, uri ->
                            if (idx > 0) RowDivider(dark)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = folderLabel(uri),
                                    fontSize = 15.sp,
                                    color = textColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { vm.removeFolder(uri) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        I18n.t("移除"),
                                        Modifier.size(17.dp),
                                        tint = textColor.copy(alpha = 0.45f)
                                    )
                                }
                            }
                        }
                        if (state.folderUris.isNotEmpty()) RowDivider(dark)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onAddFolder)
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Add, null, Modifier.size(18.dp), tint = accent.base)
                            Spacer(Modifier.width(7.dp))
                            Text(I18n.t("添加文件夹"), fontSize = 14.sp, color = accent.base)
                        }
                    }

                    // ================= 1. 轮换 =================
                    GlassGroup(title = I18n.t("轮换"), dark = dark) {
                        SettingRow(
                            dark = dark,
                            title = I18n.t("定时间隔"),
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
                                        Text(I18n.t("秒"), fontSize = 12.sp, color = textColor.copy(alpha = 0.55f))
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
                            Text(I18n.t("轮换顺序"), fontSize = 15.sp, color = textColor)
                            Spacer(Modifier.weight(1f))
                            Row(
                                modifier = Modifier.width(180.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SegmentChip(
                                    label = I18n.t("顺序"),
                                    selected = !state.isRandom,
                                    dark = dark,
                                    modifier = Modifier.weight(1f),
                                    onClick = { vm.setOrderMode(Prefs.ORDER_SEQUENTIAL) }
                                )
                                SegmentChip(
                                    label = I18n.t("随机"),
                                    selected = state.isRandom,
                                    dark = dark,
                                    modifier = Modifier.weight(1f),
                                    onClick = { vm.setOrderMode(Prefs.ORDER_RANDOM) }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        HintText(
                            if (state.isRandom) I18n.t("随机抽取，收藏权重 ×3") else I18n.t("按文件名依次轮换"),
                            dark
                        )

                        RowDivider(dark)

                        SwitchRow(
                            dark = dark,
                            title = I18n.t("更换桌面壁纸"),
                            checked = state.changeHome,
                            onCheckedChange = { vm.setChangeHome(it) }
                        )

                        RowDivider(dark)

                        SwitchRow(
                            dark = dark,
                            title = I18n.t("更换锁屏壁纸"),
                            checked = state.changeLock,
                            onCheckedChange = { vm.setChangeLock(it) }
                        )

                        RowDivider(dark)

                        // 锁屏单独一张：点开选图；轮换只改桌面，不动它
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showLockPicker = true }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(I18n.t("锁屏壁纸"), fontSize = 15.sp, color = textColor)
                            Spacer(Modifier.width(12.dp))
                            // 值右对齐、箭头固定贴右边：不能让值用 weight(fill=false)，
                            // 否则剩余空间被 Spacer 和它各分一半，箭头会跟着文字长度左右漂
                            Text(
                                text = if (state.lockUri == null) I18n.t("跟随桌面")
                                else (lockName ?: I18n.t("单独选一张")),
                                fontSize = 13.sp,
                                color = if (state.lockUri == null) textColor.copy(alpha = 0.45f) else accent.base,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(2.dp))
                            Icon(
                                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                null,
                                Modifier.size(18.dp),
                                tint = textColor.copy(alpha = 0.35f)
                            )
                        }

                        RowDivider(dark)

                        SwitchRow(
                            dark = dark,
                            title = I18n.t("仅轮换收藏"),
                            checked = state.favoritesOnly,
                            onCheckedChange = { vm.setFavoritesOnly(it) }
                        )

                        RowDivider(dark)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (state.imageCount == 0) I18n.t("还没有图片")
                                    else I18n.t("还剩 %s 张没轮到", state.unwatchedCount),
                                    fontSize = 15.sp,
                                    color = textColor
                                )
                                Text(
                                    text = if (state.favoriteCount > 0)
                                        I18n.t("已轮过 %s / 共 %s · 收藏 %s", state.watchedCount, state.imageCount, state.favoriteCount)
                                    else I18n.t("已轮过 %s / 共 %s", state.watchedCount, state.imageCount),
                                    fontSize = 11.sp,
                                    color = textColor.copy(alpha = 0.45f)
                                )
                            }
                            Text(
                                text = I18n.t("重置"),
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
                    GlassGroup(title = I18n.t("触发"), dark = dark) {
                        SwitchRow(
                            dark = dark,
                            title = I18n.t("解锁时切换"),
                            checked = state.unlockTrigger,
                            onCheckedChange = { vm.setUnlockTrigger(it) }
                        )

                        RowDivider(dark)

                        SwitchRow(
                            dark = dark,
                            title = I18n.t("亮屏时切换"),
                            checked = state.screenOnTrigger,
                            onCheckedChange = { vm.setScreenOnTrigger(it) }
                        )

                        if (state.screenOnTrigger) {
                            Spacer(Modifier.height(6.dp))
                            HintText(I18n.t("亮屏触发需要常驻一条静默通知"), dark)
                        }

                        if (state.unlockTrigger || state.screenOnTrigger) {
                            RowDivider(dark)

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(I18n.t("切换延迟"), fontSize = 15.sp, color = textColor)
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
                            HintText(I18n.t("0 = 立即切换，卡顿时调大"), dark)
                        }

                        RowDivider(dark)

                        SwitchRow(
                            dark = dark,
                            title = I18n.t("仅桌面时切换"),
                            checked = state.foregroundOnly,
                            onCheckedChange = { vm.setForegroundOnly(it) }
                        )

                        // 只有「开了但没授权」时才出现这一行：开关点了没反应才需要解释，
                        // 一切正常时不该有小字占地方
                        if (state.foregroundOnly && !state.usageAccess) {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onRequestUsageAccess() }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    I18n.t("去授予「使用情况访问」"),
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
                    }

                    // ================= 3. 外观 =================
                    GlassGroup(title = I18n.t("外观"), dark = dark) {
                        ThemeSection(vm = vm, state = state, dark = dark)

                        RowDivider(dark)

                        SwitchRow(
                            dark = dark,
                            title = I18n.t("背景跟随壁纸"),
                            checked = state.useWallpaperBg,
                            onCheckedChange = { vm.setUseWallpaperBg(it) }
                        )

                        if (state.useWallpaperBg) {
                            RowDivider(dark)

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(I18n.t("背景虚化"), fontSize = 15.sp, color = textColor)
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
                    GlassGroup(title = I18n.t("后台"), dark = dark) {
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
                                    if (state.batteryExempt) I18n.t("已豁免电池优化") else I18n.t("未豁免电池优化"),
                                    fontSize = 15.sp,
                                    color = textColor
                                )
                                if (!state.batteryExempt) {
                                    Text(
                                        I18n.t("不豁免的话锁屏后会被系统冻结"),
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
                                        I18n.t("去豁免"),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        RowDivider(dark)

                        Text(I18n.t("自启动"), fontSize = 15.sp, color = textColor)
                        Spacer(Modifier.height(6.dp))
                        HintText(
                            I18n.t("小米 / HyperOS：应用管理 → 壁纸轮换 → 省电策略「无限制」、自启动「允许」"),
                            dark
                        )
                        Spacer(Modifier.height(2.dp))
                        HintText(I18n.t("系统限制，只能手动设一次"), dark)

                        RowDivider(dark)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { addQuickSettingsTiles(context) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(I18n.t("快捷设置磁贴"), fontSize = 15.sp, color = textColor)
                            Spacer(Modifier.weight(1f))
                            Text(
                                I18n.t("添加到快捷设置"),
                                fontSize = 13.sp,
                                color = accent.base
                            )
                            Spacer(Modifier.width(2.dp))
                            Icon(
                                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                null,
                                Modifier.size(18.dp),
                                tint = accent.base.copy(alpha = 0.8f)
                            )
                        }
                    }

                    // ================= 备份 =================
                    GlassGroup(title = I18n.t("备份"), dark = dark) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    exportLauncher.launch("wallrotator-backup-${BuildConfig.VERSION_NAME}.json")
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(I18n.t("导出配置"), fontSize = 15.sp, color = textColor)
                        }
                        RowDivider(dark)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    importLauncher.launch(arrayOf("application/json", "*/*"))
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(I18n.t("导入配置"), fontSize = 15.sp, color = textColor)
                        }
                    }

                    // ================= 5. 关于 =================
                    GlassGroup(title = I18n.t("关于"), dark = dark) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(I18n.t("壁纸轮换"), fontSize = 15.sp, color = textColor)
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
                            Text(I18n.t("开发者"), fontSize = 15.sp, color = textColor)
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
                            I18n.t("后缀改成 .wpr / .prv / .sec / .wprimg 后，" +
                                "图库和其他应用都读不到，只有本应用能读。"),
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
                        I18n.t("发现新版本 v%s", info.versionName),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                text = {
                    // GitHub Release 正文是 Markdown，先去掉符号再显示（否则满屏 ## / **）
                    val notes = remember(info.notes) { ReleaseNotes.format(info.notes) }
                    Column(
                        modifier = Modifier
                            .heightIn(max = 380.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            notes,
                            fontSize = 13.sp,
                            color = textColor.copy(alpha = 0.82f),
                            lineHeight = 19.sp
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        showUpdateDialog = false
                        vm.downloadAndInstall()
                    }) {
                        Text(I18n.t("下载并安装"), color = accent.base, fontWeight = FontWeight.Medium)
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showUpdateDialog = false
                        vm.dismissUpdate()
                    }) {
                        Text(I18n.t("以后再说"), color = textColor.copy(alpha = 0.6f))
                    }
                }
            )
        }

        // 锁屏壁纸选择：跟随桌面 / 从图库里挑一张
        if (showLockPicker) {
            AlertDialog(
                onDismissRequest = { showLockPicker = false },
                containerColor = if (dark) Color(0xFF171A21) else Color(0xFFF7F8FB),
                titleContentColor = textColor,
                title = {
                    Text(
                        I18n.t("选择锁屏壁纸"),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                text = {
                    Column {
                        Text(
                            I18n.t("跟随桌面"),
                            fontSize = 13.sp,
                            color = if (state.lockUri == null) accent.base else textColor.copy(alpha = 0.6f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    vm.setLockImage(null)
                                    showLockPicker = false
                                }
                                .padding(vertical = 6.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 420.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(allImages, key = { it.uriString }) { item ->
                                val selected = item.uriString == state.lockUri
                                val shape = RoundedCornerShape(10.dp)
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(item.uri)
                                        .size(300)
                                        .build(),
                                    contentDescription = item.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .aspectRatio(0.62f)
                                        .clip(shape)
                                        .border(
                                            if (selected) BorderStroke(2.dp, accent.base)
                                            else Glass.border(dark),
                                            shape
                                        )
                                        .clickable {
                                            vm.setLockImage(item)
                                            showLockPicker = false
                                        }
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showLockPicker = false }) {
                        Text(I18n.t("关闭"), color = textColor.copy(alpha = 0.7f))
                    }
                }
            )
        }
    }
}

/** SAF 目录 Uri → 给人看的文件夹名 */
private fun folderLabel(uri: String): String {
    val decoded = Uri.decode(uri)
    val tail = decoded.substringAfterLast('/').ifEmpty { decoded }
    return if (tail.endsWith(":")) tail.dropLast(1).ifEmpty { tail } else tail
}

private fun lockUriToName(uri: String, images: List<com.litejokee.wallrotator.data.ImageItem>): String? =
    images.firstOrNull { it.uriString == uri }?.name ?: docFileName(uri)

private fun docFileName(uri: String): String {
    val decoded = Uri.decode(uri)
    return decoded.substringAfterLast('/').ifEmpty { decoded }.substringAfterLast(':')
        .ifEmpty { decoded.substringAfterLast('/') }
}

/**
 * 把两个磁贴添加到快捷设置（Android 13+ 官方接口，会弹系统确认）。
 * 低版本没有这个接口，只能提示用户去通知栏编辑里手动加。
 */
private fun addQuickSettingsTiles(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, I18n.t("请在通知栏编辑里手动添加磁贴"), Toast.LENGTH_LONG).show()
        return
    }
    val sbm = context.getSystemService(StatusBarManager::class.java)
    if (sbm == null) {
        Toast.makeText(context, I18n.t("请在通知栏编辑里手动添加磁贴"), Toast.LENGTH_LONG).show()
        return
    }
    val icon = DrawableIcon.createWithResource(context, R.drawable.ic_launcher_foreground)
    sbm.requestAddTileService(
        ComponentName(context, RotationTileService::class.java),
        context.getString(R.string.tile_rotation),
        icon,
        context.mainExecutor
    ) { _ ->
        sbm.requestAddTileService(
            ComponentName(context, NextWallpaperTileService::class.java),
            context.getString(R.string.tile_next),
            icon,
            context.mainExecutor
        ) { result ->
            val ok = result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
            Toast.makeText(
                context,
                I18n.t(if (ok) "磁贴已添加" else "请在通知栏编辑里手动添加磁贴"),
                Toast.LENGTH_SHORT
            ).show()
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
            hint = I18n.t("v%s 可更新", update.info.versionName)
            highlight = true
        }
        is MainViewModel.UpdateUi.Downloading -> {
            clickable = false
            hint = I18n.t("下载中 %s%%", update.percent)
            highlight = true
        }
        is MainViewModel.UpdateUi.NeedPermission -> {
            clickable = true
            // 不解释"要去系统里允许安装"——点一下就知道了，解决不了的人也走不到这里
            hint = I18n.t("点击安装")
            highlight = true
        }
        MainViewModel.UpdateUi.Checking -> {
            clickable = false
            hint = I18n.t("检查中…")
            highlight = false
        }
        MainViewModel.UpdateUi.Latest -> {
            clickable = true
            hint = I18n.t("已是最新")
            highlight = false
        }
        MainViewModel.UpdateUi.Failed -> {
            clickable = true
            hint = I18n.t("检查失败，点此重试")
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
        Text(I18n.t("检查更新"), fontSize = 15.sp, color = textColor)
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
    if (ms <= 0L) return I18n.t("点此检查")
    val diff = System.currentTimeMillis() - ms
    return when {
        diff < 0 -> I18n.t("点此检查")
        diff < 60_000L -> I18n.t("刚刚检查过")
        diff < 3_600_000L -> I18n.t("%s 分钟前检查过", diff / 60_000L)
        diff < 86_400_000L -> I18n.t("%s 小时前检查过", diff / 3_600_000L)
        else -> I18n.t("%s 天前检查过", diff / 86_400_000L)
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
        Text(I18n.t("主题配色"), fontSize = 15.sp, color = textColor)
        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier.width(180.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SegmentChip(
                label = I18n.t("手动"),
                selected = !state.followsWallpaper,
                dark = dark,
                modifier = Modifier.weight(1f),
                onClick = { vm.setThemeMode(Prefs.THEME_MANUAL) }
            )
            SegmentChip(
                label = I18n.t("跟随壁纸"),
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
            Text(I18n.t("色相"), fontSize = 13.sp, color = textColor.copy(alpha = 0.7f))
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
            Text(I18n.t("饱和度"), fontSize = 13.sp, color = textColor.copy(alpha = 0.7f))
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
                I18n.t("取当前壁纸的主色"),
                fontSize = 13.sp,
                color = textColor.copy(alpha = 0.7f)
            )
        }
        Spacer(Modifier.height(8.dp))
        HintText(I18n.t("换壁纸时取一次，最多 5 分钟一次；失败保持原色"), dark)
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

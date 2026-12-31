// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.util.lerp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.litejokee.wallrotator.data.ImageItem
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 主界面（液态玻璃风格）。
 *
 * 这一版针对用户反馈的改动：
 * - 网格按「收藏 → 未轮到 → 已轮到」分层，颜色/顺序一眼看出进度
 * - 长按缩略图收藏，预览页也能收藏
 * - 背景切换改成 350ms 交叉淡入，不再跳变
 * - 换壁纸成功有触感反馈
 * - 强调色跟着主题设置走（预设 / 取色器 / 跟随壁纸）
 */
@Composable
fun MainScreen(
    vm: MainViewModel,
    onPickFolder: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestWriteGrant: () -> Unit = {},
    onImportImages: () -> Unit = {}
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val images by vm.orderedImages.collectAsStateWithLifecycle()
    val watched by vm.watchedUris.collectAsStateWithLifecycle()
    val favorites by vm.favoriteUris.collectAsStateWithLifecycle()
    val excluded by vm.excludedUris.collectAsStateWithLifecycle()
    val scanning by vm.scanning.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val pulse by vm.switchPulse.collectAsStateWithLifecycle()

    val dark = isSystemInDarkTheme()
    val accent = LocalAccent.current
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val gridState = rememberLazyGridState()

    // 全屏预览的索引，-1 = 关闭
    var previewIndex by rememberSaveable { mutableStateOf(-1) }
    // 打开预览时那一格在屏幕上的位置。返回时就从这里「缩回去」，
    // 所以 clip 到格子、缩放、位移都能对上，观感是「从哪来回哪去」。
    var previewOrigin by remember { mutableStateOf<Rect?>(null) }
    // 预览用的列表快照放在 ViewModel 里：MIUI 换壁纸会重建 Activity，
    // 放 remember 里一重建就丢，预览会直接消失（用户报的「闪没了」）。
    val previewList = vm.previewList() ?: emptyList()
    // 可见格子当前的窗口矩形，按 Uri 存（滚动/重排都会更新）
    val cellRects = remember { mutableStateMapOf<String, Rect>() }

    // ---- 照片管理（多选删除）----
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    // 待确认删除的图（来自多选或预览页）
    var confirmDelete by remember { mutableStateOf<List<ImageItem>>(emptyList()) }
    val deleteUi by vm.deleteUi.collectAsStateWithLifecycle()

    // 删除结束（成功 / 失败）都退出多选；需授权的情况走下面的 NeedWrite 弹窗
    LaunchedEffect(deleteUi) {
        if (deleteUi is MainViewModel.DeleteUi.Finished) {
            selecting = false
            selected = emptySet()
            vm.consumeDelete()
        }
    }

    // 导入结果只用来复位状态；提示消息走 Snackbar（vm.message）
    val importUi by vm.importUi.collectAsStateWithLifecycle()
    LaunchedEffect(importUi) {
        if (importUi is MainViewModel.ImportUi.Finished) vm.consumeImport()
    }


    // 当前壁纸在网格里的位置（只用于展示「第几张」）
    val currentPosition = remember(images, state.currentImageUri) {
        if (state.currentImageUri == null) -1
        else images.indexOfFirst { it.uriString == state.currentImageUri }
    }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearMessage()
        }
    }

    // 壁纸真的换上了才震 —— 失败也震会让人以为成功了
    var lastPulse by remember { mutableIntStateOf(pulse) }
    LaunchedEffect(pulse) {
        if (pulse != lastPulse) {
            lastPulse = pulse
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    // 滚到底自动加载更多（当前是全量加载，保留以兼容未来分页）
    LaunchedEffect(gridState) {
        snapshotFlow {
            val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val loaded = vm.images.value.size
            last >= loaded - 12 && loaded < state.imageCount
        }
            .distinctUntilChanged()
            .collect { needMore -> if (needMore) vm.loadMore() }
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
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(Modifier.height(8.dp))

                if (selecting) {
                    // 多选模式：顶栏让位给「已选 N 张」，状态卡和按钮暂时收起，网格更大
                    SelectTopBar(
                        dark = dark,
                        selectedCount = selected.size,
                        allSelected = images.isNotEmpty() && selected.size == images.size,
                        onClose = {
                            selecting = false
                            selected = emptySet()
                        },
                        onToggleAll = {
                            selected = if (images.isNotEmpty() && selected.size == images.size) {
                                emptySet()
                            } else {
                                images.map { it.uriString }.toSet()
                            }
                        }
                    )
                    Spacer(Modifier.height(14.dp))
                } else {
                    TopBar(
                        dark = dark,
                        scanning = scanning,
                        canImport = state.hasFolder,
                        onImport = onImportImages,
                        canManage = images.isNotEmpty(),
                        onManage = {
                            selecting = true
                            selected = emptySet()
                        },
                        onRefresh = { vm.refresh() },
                        onOpenSettings = onOpenSettings
                    )

                    Spacer(Modifier.height(14.dp))

                    StatusCard(
                        dark = dark,
                        enabled = state.enabled,
                        imageCount = state.imageCount,
                        unwatchedCount = state.unwatchedCount,
                        favoriteCount = state.favoriteCount,
                        intervalSeconds = state.intervalSeconds,
                        isRandom = state.isRandom,
                        currentPosition = currentPosition,
                        hasFolder = state.hasFolder,
                        onToggle = { vm.setEnabled(it) }
                    )

                    Spacer(Modifier.height(12.dp))

                    ActionBar(
                        dark = dark,
                        hasFolder = state.hasFolder,
                        canSwitch = state.imageCount > 0,
                        canRevert = state.canRevert,
                        maxIndex = images.size,
                        onPickFolder = onPickFolder,
                        onSwitchNow = { vm.switchNow() },
                        onRevert = { vm.revertPrevious() },
                        onJump = { n -> images.getOrNull(n - 1)?.let { vm.setWallpaper(it) } }
                    )

                    Spacer(Modifier.height(14.dp))
                }

                if (images.isEmpty()) {
                    EmptyHint(
                        dark = dark,
                        hasFolder = state.hasFolder,
                        scanning = scanning,
                        onPickFolder = onPickFolder,
                        onImport = onImportImages
                    )
                } else {
                    // 用 Row 而不是 overlay：overlay 方案里滚动条盖在 grid 上，
                    // 命中测试时不时被 grid 的滚动容器抢走。
                    Row(modifier = Modifier.weight(1f)) {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 104.dp),
                            state = gridState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentPadding = PaddingValues(bottom = 16.dp, end = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(images, key = { _, it -> it.uriString }) { index, item ->
                                ImageCell(
                                    item = item,
                                    isCurrent = item.uriString == state.currentImageUri,
                                    isFavorite = item.uriString in favorites,
                                    isWatched = item.uriString in watched,
                                    isExcluded = item.uriString in excluded,
                                    selecting = selecting,
                                    selected = item.uriString in selected,
                                    dark = dark,
                                    accent = accent,
                                    // 轮换把刚用过的那张沉到底时，整格平滑滑过去，
                                    // 而不是「啪」地一下整屏换位
                                    modifier = Modifier.animateItem(),
                                    // 每个可见格子都把自己的窗口矩形报上来。
                                    // 轮换会让网格重排，「返回时缩到哪」必须现查，
                                    // 不能用打开预览时记下的那个位置。
                                    onRect = { r -> cellRects[item.uriString] = r },
                                    onRectGone = { cellRects.remove(item.uriString) },
                                    onClick = { rect ->
                                        if (selecting) {
                                            selected = if (item.uriString in selected) {
                                                selected - item.uriString
                                            } else {
                                                selected + item.uriString
                                            }
                                        } else {
                                            cellRects[item.uriString] = rect
                                            previewOrigin = rect
                                            // 冻结一份列表：轮换会让 orderedImages 重排，
                                            // 不冻的话 pager 里正在看的那张会被换成别人
                                            vm.beginPreview(images)
                                            previewIndex = index
                                        }
                                    },
                                    onToggleFavorite = { vm.toggleFavorite(item) }
                                )
                            }
                        }

                        ThumbScrollBar(
                            state = gridState,
                            totalItems = images.size,
                            dark = dark,
                            accent = accent,
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .width(18.dp)
                                        .padding(vertical = 4.dp)
                        )
                    }
                }

                // 多选模式底部：删除按钮
                if (selecting) {
                    Spacer(Modifier.height(10.dp))
                    val canDelete = selected.isNotEmpty()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (canDelete) Color(0xFFE5484D)
                                else Color(0xFF9CA3AF).copy(alpha = if (dark) 0.28f else 0.45f)
                            )
                            .clickable(enabled = canDelete) {
                                confirmDelete = images.filter { it.uriString in selected }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (canDelete) I18n.t("删除（%s）", selected.size) else I18n.t("删除"),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = if (canDelete) 1f else 0.7f)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
            )
        }

        // ---- 全屏预览 ----
        if (previewIndex >= 0 && previewList.isNotEmpty()) {
            ImagePagerOverlay(
                images = previewList,
                startIndex = previewIndex,
                total = state.imageCount,
                favorites = favorites,
                // 压暗程度按「关闭那一刻这张图」的状态算，不按打开时算
                watched = watched,
                currentWallpaperUri = state.currentImageUri,
                origin = previewOrigin,
                // 关闭时现查：这张图现在在网格的哪一格（可能已经被轮换挤到别处）
                rectOf = { uri -> cellRects[uri] },
                // 关掉时不在这里立刻置 -1：要让预览自己先飞回缩略图，
                // 动画结束的回调才是 onClose
                onClose = {
                    vm.endPreview()
                    previewIndex = -1
                },
                onSetWallpaper = { item -> vm.setWallpaper(item) },
                onToggleFavorite = { vm.toggleFavorite(it) },
                excluded = excluded,
                onToggleExclude = { vm.toggleExcluded(it) },
                onDelete = { item -> vm.deleteImages(listOf(item)) },
                onNeedMore = { vm.loadAllForPreview() }
            )
        }

        // 删除确认（多选删除走这里；预览页里的单张删除在预览层内确认）
        if (confirmDelete.isNotEmpty()) {
            val n = confirmDelete.size
            val dialogText = if (dark) Color.White else Color(0xFF10131A)
            AlertDialog(
                onDismissRequest = { confirmDelete = emptyList() },
                containerColor = if (dark) Color(0xFF171A21) else Color(0xFFF7F8FB),
                titleContentColor = dialogText,
                textContentColor = dialogText.copy(alpha = 0.72f),
                title = {
                    Text(
                        if (n == 1) I18n.t("删除这张照片？") else I18n.t("删除 %s 张照片？", n),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                text = {
                    Text(I18n.t("文件将从文件夹中永久删除，无法恢复。"), fontSize = 13.sp, lineHeight = 20.sp)
                },
                confirmButton = {
                    TextButton(onClick = {
                        val items = confirmDelete
                        confirmDelete = emptyList()
                        vm.deleteImages(items)
                    }) {
                        Text(I18n.t("删除"), color = Color(0xFFE5484D), fontWeight = FontWeight.Medium)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDelete = emptyList() }) {
                        Text(I18n.t("取消"), color = dialogText.copy(alpha = 0.6f))
                    }
                }
            )
        }

        // 文件夹只授了读权限：引导重新选一次拿写权限后自动继续删
        val needWrite = deleteUi as? MainViewModel.DeleteUi.NeedWrite
        if (needWrite != null) {
            val dialogText = if (dark) Color.White else Color(0xFF10131A)
            AlertDialog(
                onDismissRequest = { vm.cancelDelete() },
                containerColor = if (dark) Color(0xFF171A21) else Color(0xFFF7F8FB),
                titleContentColor = dialogText,
                textContentColor = dialogText.copy(alpha = 0.72f),
                title = {
                    Text(I18n.t("需要重新授权"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                },
                text = {
                    Text(
                        I18n.t("这个文件夹当初只授权了读取，删除需要重新选择它并允许管理文件。"),
                        fontSize = 13.sp,
                        lineHeight = 20.sp
                    )
                },
                confirmButton = {
                    TextButton(onClick = { onRequestWriteGrant() }) {
                        Text(I18n.t("去授权"), color = accent.base, fontWeight = FontWeight.Medium)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { vm.cancelDelete() }) {
                        Text(I18n.t("取消"), color = dialogText.copy(alpha = 0.6f))
                    }
                }
            )
        }

        // 导入时发现第一个图源只有读权限：同样重新授权后自动继续
        val needWriteImport = importUi as? MainViewModel.ImportUi.NeedWrite
        if (needWriteImport != null) {
            val dialogText = if (dark) Color.White else Color(0xFF10131A)
            AlertDialog(
                onDismissRequest = { vm.cancelImport() },
                containerColor = if (dark) Color(0xFF171A21) else Color(0xFFF7F8FB),
                titleContentColor = dialogText,
                textContentColor = dialogText.copy(alpha = 0.72f),
                title = {
                    Text(I18n.t("需要重新授权"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                },
                text = {
                    Text(
                        I18n.t("这个文件夹当初只授权了读取，导入需要重新选择它并允许管理文件。"),
                        fontSize = 13.sp,
                        lineHeight = 20.sp
                    )
                },
                confirmButton = {
                    TextButton(onClick = { onRequestWriteGrant() }) {
                        Text(I18n.t("去授权"), color = accent.base, fontWeight = FontWeight.Medium)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { vm.cancelImport() }) {
                        Text(I18n.t("取消"), color = dialogText.copy(alpha = 0.6f))
                    }
                }
            )
        }

        // 取色失败的提示框统一放在 AppRoot（设置页也要能弹），这里不再处理
    }
}

// ============================ 顶栏 ============================

@Composable
private fun TopBar(
    dark: Boolean,
    scanning: Boolean,
    canImport: Boolean,
    onImport: () -> Unit,
    canManage: Boolean,
    onManage: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = I18n.t("壁纸轮换"),
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (dark) Color.White else Color(0xFF10131A)
            )
            Text(
                text = I18n.t("私密 · 本地 · 不上传"),
                fontSize = 12.sp,
                color = if (dark) Color.White.copy(alpha = 0.55f) else Color(0xFF10131A).copy(alpha = 0.5f)
            )
        }

        if (canImport) {
            GlassIconButton(dark = dark, onClick = onImport) {
                Icon(Icons.Default.Add, I18n.t("导入图片"), tint = if (dark) Color.White else Color(0xFF10131A))
            }
            Spacer(Modifier.width(10.dp))
        }
        if (canManage) {
            GlassIconButton(dark = dark, onClick = onManage) {
                Icon(Icons.Default.Edit, I18n.t("管理照片"), tint = if (dark) Color.White else Color(0xFF10131A))
            }
            Spacer(Modifier.width(10.dp))
        }
        GlassIconButton(dark = dark, enabled = !scanning, onClick = onRefresh) {
            if (scanning) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = if (dark) Color.White else Color(0xFF10131A)
                )
            } else {
                Icon(Icons.Default.Refresh, I18n.t("刷新"), tint = if (dark) Color.White else Color(0xFF10131A))
            }
        }
        Spacer(Modifier.width(10.dp))
        GlassIconButton(dark = dark, onClick = onOpenSettings) {
            Icon(Icons.Default.Settings, I18n.t("设置"), tint = if (dark) Color.White else Color(0xFF10131A))
        }
    }
}

/** 多选模式顶栏：关闭 + 已选数量 + 全选 */
@Composable
private fun SelectTopBar(
    dark: Boolean,
    selectedCount: Int,
    allSelected: Boolean,
    onClose: () -> Unit,
    onToggleAll: () -> Unit
) {
    val textColor = if (dark) Color.White else Color(0xFF10131A)
    val accent = LocalAccent.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlassIconButton(dark = dark, onClick = onClose) {
            Icon(Icons.Default.Close, I18n.t("取消"), tint = textColor)
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = if (selectedCount == 0) I18n.t("选择照片") else I18n.t("已选 %s 张", selectedCount),
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = if (allSelected) I18n.t("取消全选") else I18n.t("全选"),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = accent.base,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onToggleAll)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun GlassIconButton(
    dark: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(shape)
            .background(Glass.surfaceBrush(dark, 0.22f), shape)
            .border(Glass.border(dark), shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

// ============================ 状态卡 ============================

@Composable
private fun StatusCard(
    dark: Boolean,
    enabled: Boolean,
    imageCount: Int,
    unwatchedCount: Int,
    favoriteCount: Int,
    intervalSeconds: Int,
    isRandom: Boolean,
    currentPosition: Int,
    hasFolder: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val accent = LocalAccent.current
    GlassCard(dark = dark, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (enabled) Color(0xFF34D399) else Color(0xFF9CA3AF))
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (enabled) I18n.t("轮换进行中") else I18n.t("轮换已停止"),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (dark) Color.White else Color(0xFF10131A)
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = when {
                        !hasFolder -> I18n.t("尚未选择图片文件夹")
                        imageCount == 0 -> I18n.t("文件夹里没有可用图片")
                        else -> I18n.t(
                            "共 %s 张 · 每 %s · %s",
                            imageCount,
                            formatInterval(intervalSeconds),
                            if (isRandom) I18n.t("随机") else I18n.t("顺序")
                        )
                    },
                    fontSize = 12.sp,
                    color = if (dark) Color.White.copy(alpha = 0.6f) else Color(0xFF10131A).copy(alpha = 0.55f)
                )
                if (hasFolder && imageCount > 0) {
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // 还剩多少没轮到 —— 用户最想看到的数字
                        Text(
                            text = if (unwatchedCount > 0) I18n.t("还剩 %s 张未轮到", unwatchedCount) else I18n.t("全部轮过了"),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = accent.base.copy(alpha = 0.9f)
                        )
                        if (favoriteCount > 0) {
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                Icons.Rounded.Star,
                                null,
                                Modifier.size(11.dp),
                                tint = Color(0xFFF5B831)
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                "$favoriteCount",
                                fontSize = 11.sp,
                                color = if (dark) Color.White.copy(alpha = 0.5f) else Color(0xFF10131A).copy(alpha = 0.45f)
                            )
                        }
                    }
                    if (currentPosition >= 0) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = I18n.t("当前列表第 %s 张", currentPosition + 1),
                            fontSize = 11.sp,
                            color = if (dark) Color.White.copy(alpha = 0.4f) else Color(0xFF10131A).copy(alpha = 0.4f)
                        )
                    }
                }
            }
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                enabled = hasFolder,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = accent.base
                )
            )
        }
    }
}

// ============================ 操作区 ============================

@Composable
private fun ActionBar(
    dark: Boolean,
    hasFolder: Boolean,
    canSwitch: Boolean,
    canRevert: Boolean,
    maxIndex: Int,
    onPickFolder: () -> Unit,
    onSwitchNow: () -> Unit,
    onRevert: () -> Unit,
    onJump: (Int) -> Unit
) {
    var jumpText by rememberSaveable { mutableStateOf("") }
    val accent = LocalAccent.current
    val textColor = if (dark) Color.White else Color(0xFF10131A)

    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val shape = RoundedCornerShape(16.dp)
            // 次按钮：选文件夹
            Box(
                modifier = Modifier
                    .weight(1.05f)
                    .height(48.dp)
                    .clip(shape)
                    .background(Glass.surfaceBrush(dark, 0.2f), shape)
                    .border(Glass.border(dark), shape)
                    .clickable(onClick = onPickFolder),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Folder, null, Modifier.size(16.dp), tint = textColor)
                    Spacer(Modifier.width(5.dp))
                    Text(I18n.t("选择文件夹"), fontSize = 13.sp, color = textColor, maxLines = 1)
                }
            }

            // 回退一张：没有历史时压暗但仍占位，避免行宽跳动
            Box(
                modifier = Modifier
                    .weight(0.8f)
                    .height(48.dp)
                    .clip(shape)
                    .background(Glass.surfaceBrush(dark, 0.2f), shape)
                    .border(Glass.border(dark), shape)
                    .clickable(enabled = canRevert, onClick = onRevert),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Undo, null, Modifier.size(16.dp),
                        tint = textColor.copy(alpha = if (canRevert) 1f else 0.35f)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        I18n.t("上一张"), fontSize = 13.sp,
                        color = textColor.copy(alpha = if (canRevert) 1f else 0.35f),
                        maxLines = 1
                    )
                }
            }

            // 主按钮：主题色渐变 + 亮边
            Box(
                modifier = Modifier
                    .weight(1.15f)
                    .height(48.dp)
                    .clip(shape)
                    .background(accent.gradient)
                    .border(1.dp, Color.White.copy(alpha = 0.35f), shape)
                    .clickable(enabled = canSwitch, onClick = onSwitchNow),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.SkipNext, null, Modifier.size(16.dp), tint = Color.White)
                    Spacer(Modifier.width(5.dp))
                    Text(
                        I18n.t("立即换一张"),
                        fontSize = 13.sp,
                        color = Color.White.copy(alpha = if (canSwitch) 1f else 0.5f),
                        maxLines = 1
                    )
                }
            }
        }

        if (hasFolder && maxIndex > 0) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = jumpText,
                    onValueChange = { v -> jumpText = v.filter { it.isDigit() }.take(6) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = {
                        Text(
                            I18n.t("跳到第几张（1 ~ %s）", maxIndex),
                            fontSize = 13.sp,
                            color = textColor.copy(alpha = 0.4f)
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = textColor,
                        unfocusedTextColor = textColor,
                        focusedBorderColor = accent.base.copy(alpha = 0.85f),
                        unfocusedBorderColor = textColor.copy(alpha = 0.18f),
                        focusedContainerColor = if (dark) Color.Black.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.62f),
                        unfocusedContainerColor = if (dark) Color.Black.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.52f)
                    )
                )
                Spacer(Modifier.width(8.dp))
                val jumpShape = RoundedCornerShape(14.dp)
                Box(
                    modifier = Modifier
                        .height(54.dp)
                        .clip(jumpShape)
                        .background(Glass.surfaceBrush(dark, 0.24f), jumpShape)
                        .border(Glass.border(dark), jumpShape)
                        .clickable(enabled = jumpText.isNotBlank()) {
                            jumpText.toIntOrNull()?.let { n ->
                                onJump((n - 1).coerceIn(0, maxIndex - 1))
                            }
                        }
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(I18n.t("跳转"), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = textColor)
                }
            }
        }
    }
}

// ============================ 滚动条 ============================
/**
 * 竖向快速滚动条（行为与坑位说明见 git 历史）。
 *
 * 1. 外层节点绝对不能挂 Modifier.alpha —— 0 会被摘出命中测试。
 * 2. 不能贴屏幕最右边缘 —— 那里是系统返回手势热区。
 */
@Composable
private fun ThumbScrollBar(
    state: LazyGridState,
    totalItems: Int,
    dark: Boolean,
    accent: Accent,
    modifier: Modifier = Modifier
) {
    if (totalItems <= 12) return

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var trackHeightPx by remember { mutableIntStateOf(0) }
    var visible by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }

    val scrolling by remember { derivedStateOf { state.isScrollInProgress } }

    LaunchedEffect(scrolling, dragging) {
        if (scrolling || dragging) {
            visible = true
        } else {
            delay(1200)
            visible = false
        }
    }

    val progress by remember {
        derivedStateOf {
            if (totalItems <= 1) 0f
            else (state.firstVisibleItemIndex.toFloat() / (totalItems - 1).toFloat())
                .coerceIn(0f, 1f)
        }
    }

    val trackHeightState by rememberUpdatedState(trackHeightPx)
    val progressState by rememberUpdatedState(progress)

    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(220),
        label = "scrollbarAlpha"
    )

    val thumbTrackColor = if (dark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.06f)
    val thumbColor = accent.base.copy(alpha = if (dark) 0.75f else 0.65f)

    fun computeRatio(): Float {
        val visibleCount = state.layoutInfo.visibleItemsInfo.size
        return if (visibleCount <= 0) 0.06f
        else (visibleCount.toFloat() / totalItems.toFloat()).coerceIn(0.02f, 0.5f)
    }

    fun thumbHeightPx(): Float {
        if (trackHeightPx <= 0) return 0f
        val minThumb = with(density) { 40.dp.toPx() }
        return (trackHeightPx * computeRatio()).coerceIn(
            minThumb.coerceAtMost(trackHeightPx.toFloat()),
            trackHeightPx.toFloat()
        )
    }

    Box(
        modifier = modifier
            .width(18.dp)
            .onSizeChanged { trackHeightPx = it.height }
            .pointerInput(totalItems) {
                // key 只留 totalItems：其余值随滚动变化，放进 key 会中断手势
                detectVerticalDragGestures(
                    onDragStart = {
                        dragging = true
                        dragProgress = progressState
                    },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false }
                ) { change, dragAmount ->
                    val track = trackHeightState
                    if (track <= 0 || totalItems <= 1) return@detectVerticalDragGestures
                    change.consume()

                    val minThumb = with(density) { 40.dp.toPx() }
                    val thumbPx = (track * computeRatio()).coerceIn(
                        minThumb.coerceAtMost(track.toFloat()),
                        track.toFloat()
                    )
                    // onSizeChanged 给的是 px，dragAmount 是 dp，必须换单位
                    val usableDp = ((track - thumbPx).coerceAtLeast(1f)) / density.density

                    dragProgress = (dragProgress + dragAmount / usableDp).coerceIn(0f, 1f)
                    val target = (dragProgress * (totalItems - 1)).roundToInt()
                        .coerceIn(0, totalItems - 1)
                    scope.launch { state.scrollToItem(target) }
                }
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(alpha)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(3.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(thumbTrackColor)
            )

            if (trackHeightPx > 0) {
                val thumbPx = thumbHeightPx()
                val usable = (trackHeightPx - thumbPx).coerceAtLeast(0f)
                val thumbOffsetPx = usable * progress

                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .width(if (dragging) 8.dp else 5.dp)
                        .height(with(density) { thumbPx.toDp() })
                        .offset { IntOffset(0, thumbOffsetPx.roundToInt()) }
                        .clip(RoundedCornerShape(50))
                        .background(thumbColor)
                )
            }
        }
    }
}

// ============================ 图片格子 ============================

/** 缩略图解码边长（px）。屏幕卡片约 110dp 宽，2x 屏 220px，360 足够清晰 */
private const val THUMB_PX = 360

/**
 * 图片格子，三层视觉：
 * - 收藏：金色实心星，排最前
 * - 未轮到：正常亮度
 * - 已轮到：整体压暗（alpha 0.62），排最后
 * - 当前壁纸：主题色描边 + 「当前」角标
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ImageCell(
    item: ImageItem,
    isCurrent: Boolean,
    isFavorite: Boolean,
    isWatched: Boolean,
    isExcluded: Boolean = false,
    selecting: Boolean = false,
    selected: Boolean = false,
    dark: Boolean,
    accent: Accent,
    modifier: Modifier = Modifier,
    /** 本格当前的窗口矩形，交给上层按 Uri 记账（返回动画要用） */
    onRect: (Rect) -> Unit = {},
    /** 本格被回收时清掉记账，免得返回时飞到一个早就滑出屏幕的位置 */
    onRectGone: () -> Unit = {},
    onClick: (Rect) -> Unit,
    onToggleFavorite: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 900f),
        label = "cellScale"
    )

    // 自己当前在屏幕上的位置。打开预览时交给上层，返回动画才能缩回这一格。
    // 只有可见的几个格子会回调，随便一个 layout 回调，开销可以忽略。
    var cellRect by remember { mutableStateOf(Rect.Zero) }

    // 滑出屏幕时把自己从记账里去掉：否则返回动画会飞到一个早就不在屏幕上的位置
    DisposableEffect(item.uriString) {
        onDispose { onRectGone() }
    }

    val border = when {
        selecting && selected -> BorderStroke(2.dp, accent.base)
        selecting -> Glass.border(dark)
        isCurrent -> BorderStroke(2.dp, accent.base)
        isFavorite -> BorderStroke(1.5.dp, Color(0xFFF5B831).copy(alpha = 0.8f))
        else -> Glass.border(dark)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(0.62f)
            .onGloballyPositioned {
                cellRect = it.boundsInWindow()
                onRect(cellRect)
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(Glass.surfaceBrush(dark, 0.16f), shape)
            .border(border, shape)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = { onClick(cellRect) },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    // 多选模式下长按不切收藏，避免误操作
                    if (!selecting) onToggleFavorite()
                }
            )
    ) {
        // 缩略图限死解码尺寸，否则 Coil 按原图分辨率解码（一张 33MB）
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(item.uri)
                .size(THUMB_PX)
                .crossfade(200)
                .build(),
            contentDescription = item.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // 多选模式下未选中的格子压暗一点，选中的更醒目
        if (selecting && !selected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
            )
        }

        if (selecting) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) accent.base else Color.Black.copy(alpha = 0.35f))
                    .border(1.5.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(50)),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(Icons.Default.Check, null, Modifier.size(14.dp), tint = Color.White)
                }
            }
        }

        // 已轮过：压一层半透明黑。
        // 之前用 Modifier.alpha(0.6) 去压，结果在浅色主题下是「变亮」而不是变暗
        // ——底下是白色玻璃底，alpha 一降反而更白。叠黑才是两种主题都成立的「变暗」。
        if (isWatched && !isCurrent && !selecting) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
            )
        }

        if (isCurrent && !selecting) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(accent.base)
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(I18n.t("当前"), fontSize = 10.sp, color = Color.White)
            }
        }

        if (isFavorite) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(20.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Star,
                    I18n.t("已收藏"),
                    Modifier.size(14.dp),
                    tint = Color(0xFFF5B831)
                )
            }
        }

        // 被排除的图：左下角压一个「眼睛划掉」小标，一眼看出它不会参与轮换
        if (isExcluded) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .size(20.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.VisibilityOff,
                    I18n.t("已排除"),
                    Modifier.size(13.dp),
                    tint = Color.White.copy(alpha = 0.9f)
                )
            }
        }
    }
}

// ============================ 全屏预览 ============================

@Composable
private fun ImagePagerOverlay(
    images: List<ImageItem>,
    startIndex: Int,
    total: Int,
    favorites: Set<String>,
    /** 打开时那一格在窗口里的矩形；返回时缩回这里 */
    origin: Rect?,
    /** 网格里已轮过的 Uri 集合 —— 退回时要同步压暗 */
    watched: Set<String>,
    /** 当前壁纸的 Uri（那张在网格里不压暗） */
    currentWallpaperUri: String?,
    /**
     * 现查「这张图此刻在网格的哪一格」。
     *
     * 不能只用打开时的 origin：轮换一触发，已轮过的图会沉到列表尾部，
     * 网格整块重排，原位置早就不属于它了。按 Uri 现查才是「回到它现在该在的地方」。
     * 返回 null = 它已经不在可见区域（或翻过页了），退化成原地淡出。
     */
    rectOf: (String) -> Rect?,
    onClose: () -> Unit,
    onSetWallpaper: (ImageItem) -> Unit,
    onToggleFavorite: (ImageItem) -> Unit,
    excluded: Set<String> = emptySet(),
    onToggleExclude: (ImageItem) -> Unit = {},
    onDelete: (ImageItem) -> Unit = {},
    onNeedMore: () -> Unit
) {
    LaunchedEffect(Unit) { onNeedMore() }

    val accent = LocalAccent.current
    val density = LocalDensity.current
    val windowSize = LocalWindowInfo.current.containerSize
    val scope = rememberCoroutineScope()

    val pagerState = rememberPagerState(
        initialPage = startIndex.coerceIn(0, (images.size - 1).coerceAtLeast(0)),
        pageCount = { images.size.coerceAtLeast(1) }
    )
    val currentIndex = pagerState.currentPage
    val current = images.getOrNull(currentIndex)
    val isFavorite = current != null && current.uriString in favorites
    val isExcluded = current != null && current.uriString in excluded

    /**
     * 0 = 还贴在原来那一格上（尺寸、位置、圆角都等于那张缩略图）
     * 1 = 全屏
     *
     * 打开和返回都在这一个值上补间，所以「从哪来回哪去」用的是同一条曲线，
     * 手感是同一个动作的正反两次，不会有第二种动画。
     */
    // origin 为空通常意味着 Activity 刚被系统重建过（MIUI 换壁纸会这样），
    // 这时候没有「从那格展开」的起点，直接以满屏状态出现，别重放一遍动画
    val expand = remember { Animatable(if (origin == null) 1f else 0f) }
    var closing by remember { mutableStateOf(false) }
    // 预览页删除确认
    var askDelete by remember { mutableStateOf(false) }

    // 双指缩放时立刻把翻页关掉。
    //
    // 【为什么必须这么做】两根手指不是同时到达的：先落下的那根会被 HorizontalPager
    // 当成单指滑动，位移一过 touchSlop 它就开始翻页。等第二根手指到了，我们再 consume
    // 也没用——pager 的拖拽已经接管了，手指抬起就翻走一张。
    // 把 userScrollEnabled 置 false 会让 pager 的 pointerInput 以新的 key 重启，
    // 正在进行的拖拽随之取消并回弹，比事后补救可靠。
    var pinching by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (origin != null) expand.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
    }

    // 关闭时「目标格在哪」是那一刻现查的：轮换随时可能让网格重排。
    var closeTarget by remember { mutableStateOf<Rect?>(null) }

    val close: () -> Unit = {
        if (!closing) {
            closing = true
            closeTarget = current?.uriString?.let(rectOf)
            scope.launch {
                expand.animateTo(0f, tween(280, easing = FastOutSlowInEasing))
                onClose()
            }
        }
    }

    BackHandler(enabled = true) { close() }

    // 满屏黑底上，系统状态栏/导航栏图标要转成浅色，否则看不见
    ImmersiveBarIcons()

    val p = expand.value
    // 打开时用 origin（就是被点的那一格）；
    // 关闭时用现查的矩形 —— 返回时这张图可能已经因为一次轮换换了位置
    val flyRect = if (closing) closeTarget else origin
    val target = if (flyRect != null && !flyRect.isEmpty) flyRect else null
    // 没有落点（图被挤到列表另一头、或已经翻过页）：原地缩小淡出，
    // 别像以前那样缩到 92% 就「啪」地消失
    val hasTarget = target != null
    val contentAlpha = if (closing && !hasTarget) p else 1f
    val w = windowSize.width.toFloat().coerceAtLeast(1f)
    val h = windowSize.height.toFloat().coerceAtLeast(1f)
    // 当前这张图的长宽比，由 ZoomableImage 解码完报上来。
    // 没有它就算不出「要放大多少才能和缩略图的 Crop 对齐」。
    var photoAspect by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(currentIndex) { photoAspect = 0f }

    // 缩略图格子的长宽比（0.62 左右）
    val cellAspect = if (target != null && target.height > 0f) {
        target.width / target.height
    } else 0f

    // Fit 的图要放大到 cover 才能铺满格子。两个方向取大者：
    // 图比格子宽 -> 按宽度铺满，图比格子窄 -> 按高度铺满。
    // p=0 时用这个倍数，p=1 时回到 1（整张可见），中间连续过渡。
    val inner = if (cellAspect > 0f && photoAspect > 0f) {
        val cover = maxOf(photoAspect / cellAspect, cellAspect / photoAspect)
        lerp(cover, 1f, p)
    } else 1f
    // 圆角从缩略图的 16dp 收到 0，边缘不会在整个过程中变成一个生硬的方块
    val cornerPx = lerp(with(density) { 16.dp.toPx() }, 0f, p)

    // 【为什么不用 Dialog】
    // Dialog 是另一个窗口，坐标体系和主界面不共享，拿不到格子的窗口矩形，
    // 「缩回原处」就只能靠猜。改成同一个 Box 里的覆盖层后，格子给的是
    // boundsInWindow()，两块坐标完全一致，动画才敢做「精确回到那一格」。
    Box(modifier = Modifier.fillMaxSize()) {
        // 遮罩单独一层：黑底跟着进度淡入，内容层负责缩放位移
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = p))
        )

        // 内容层：**尺寸和位置是真的在变**，不是拿一个满屏层去缩放。
        //
        // 之前用 graphicsLayer 的 scaleX/scaleY 把 1200x2670 的满屏层压成格子的
        // 332x535：两个方向的缩放比差了 30% 以上，图在整个过程中是被拉扁的；
        // 而且层里是 ContentScale.Fit（整张可见）、缩略图是 Crop（裁满），
        // 所以缩到最后那一帧必然「跳」一下。
        //
        // 改成真实尺寸后，内部的 ContentScale 每帧都按当前长宽比重新裁剪，
        // 收到底就是缩略图本身的样子，换的那一帧看不出差别。
        val curLeft: Float
        val curTop: Float
        val curW: Float
        val curH: Float
        if (target != null) {
            curLeft = lerp(target.left, 0f, p)
            curTop = lerp(target.top, 0f, p)
            curW = lerp(target.width, w, p)
            curH = lerp(target.height, h, p)
        } else {
            // 没有落点：原地缩到 94% 再淡出，比「缩到 92% 然后突然消失」自然
            curW = lerp(w * 0.94f, w, p)
            curH = lerp(h * 0.94f, h, p)
            curLeft = (w - curW) / 2f
            curTop = (h - curH) / 2f
        }

        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(curLeft.roundToInt(), curTop.roundToInt()) }
                    .size(with(density) { curW.toDp() }, with(density) { curH.toDp() })
                    .alpha(contentAlpha)
                    .graphicsLayer {
                        shape = RoundedCornerShape(cornerPx.toDp())
                        clip = true
                    }
            ) {
                // 内层**均匀**放大：p=0 时正好放大到「铺满格子」的那个倍数，
                // 于是第一帧和缩略图重合、最后一帧也重合。均匀缩放不会把图压扁。
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = inner
                            scaleY = inner
                        }
                ) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        beyondViewportPageCount = 1,
                        userScrollEnabled = !pinching
                    ) { page ->
                        val item = images.getOrNull(page) ?: return@HorizontalPager
                        // 裁到本页边界：pager 不会自动裁子项，图一放大就会把相邻页
                        // 顶进视野（左侧那条门/墙就是隔壁那张图）。相册里放大从不漏邻居。
                        Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
                            ZoomableImage(
                                item = item,
                                isActive = page == currentIndex,
                                onPinch = { pinching = it },
                                // 还原进度比容器收缩**更快**（前 55% 走完）：
                                // 两者等速的话，中间帧永远是「放大的局部被裁在小框里」，
                                // 看起来就像图直接消失。先把整张归位，再整体缩回格子。
                                zoomReset = {
                                    if (closing) {
                                        ((1f - expand.value) / 0.55f).coerceIn(0f, 1f)
                                    } else 0f
                                },
                                onIntrinsicAspect = { if (page == currentIndex) photoAspect = it }
                            )
                        }
                    }
                }

                // 网格里「已轮过」的缩略图压着一层 42% 黑。预览是原亮度，
                // 退回去不补这一层，最后一帧会突然暗一下——同样是「跳」。
                // 用当前这张图的状态算，不用户打开预览时的状态：中途可能刚被轮过。
                val curUri = current?.uriString
                val dim = if (curUri != null && curUri in watched && curUri != currentWallpaperUri) {
                    0.42f
                } else 0f
                if (dim > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = dim * (1f - p)))
                    )
                }
            }

            // 顶栏 / 底栏不参与缩放，只跟着进度淡出，
            // 否则容器缩小时会把工具栏挤成一团
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(p)
            ) {
                // 顶部：序号 + 收藏 + 关闭
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .alpha(p)
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.45f))
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            I18n.t("第 %s / %s 张", currentIndex + 1, maxOf(total, images.size)),
                            fontSize = 13.sp,
                            color = Color.White
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    // 排除 / 恢复：被排除的图不进轮换池
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.45f))
                            .clickable { current?.let(onToggleExclude) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (isExcluded) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            if (isExcluded) I18n.t("恢复") else I18n.t("排除"),
                            tint = if (isExcluded) accent.base else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    // 收藏：预览页里最自然的入口
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.45f))
                            .clickable { current?.let(onToggleFavorite) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            if (isFavorite) I18n.t("取消收藏") else I18n.t("收藏"),
                            tint = if (isFavorite) Color(0xFFF5B831) else Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    // 删除这张：确认后缩回去并删文件（含私密后缀）
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.45f))
                            .clickable { if (current != null) askDelete = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            I18n.t("删除"),
                            tint = Color(0xFFFF8A80),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.45f))
                            .clickable(onClick = close),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Close, I18n.t("关闭"), tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }

                // 底部：文件名 + 进度 + 操作
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .alpha(p)
                        .navigationBarsPadding()
                        .padding(16.dp)
                ) {
                    Text(
                        text = current?.displayName.orEmpty(),
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.6f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    LinearProgressIndicator(
                        progress = { (currentIndex + 1f) / maxOf(images.size, 1) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .padding(bottom = 10.dp),
                        color = accent.base,
                        trackColor = Color.White.copy(alpha = 0.18f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        // 收藏
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.16f))
                                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                                .clickable { current?.let(onToggleFavorite) },
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    null,
                                    Modifier.size(16.dp),
                                    tint = if (isFavorite) Color(0xFFF5B831) else Color.White
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (isFavorite) I18n.t("已收藏") else I18n.t("收藏"),
                                    fontSize = 14.sp,
                                    color = if (isFavorite) Color(0xFFF5B831) else Color.White
                                )
                            }
                        }
                        // 设为壁纸
                        Box(
                            modifier = Modifier
                                .weight(1.3f)
                                .height(50.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(accent.gradient)
                                .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                .clickable {
                                    current?.let { item ->
                                        // 先播完「缩回去」再真的关，不然会瞬间消失
                                        close()
                                        onSetWallpaper(item)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                I18n.t("设为壁纸"),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }

    // 删单张的确认框（深色预览层上用深色底）
    if (askDelete && current != null) {
        AlertDialog(
            onDismissRequest = { askDelete = false },
            containerColor = Color(0xFF171A21),
            titleContentColor = Color.White,
            textContentColor = Color.White.copy(alpha = 0.72f),
            title = {
                Text(
                    I18n.t("删除这张照片？"),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    I18n.t("文件将从文件夹中永久删除，无法恢复。"),
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    askDelete = false
                    val item = current
                    if (item != null) {
                        close()
                        onDelete(item)
                    }
                }) {
                    Text(I18n.t("删除"), color = Color(0xFFE5484D), fontWeight = FontWeight.Medium)
                }
            },
            dismissButton = {
                TextButton(onClick = { askDelete = false }) {
                    Text(I18n.t("取消"), color = Color.White.copy(alpha = 0.6f))
                }
            }
        )
    }
}

/**
 * 预览层是满屏黑底，系统状态栏/导航栏的图标必须转成浅色才看得见。
 * 退出预览时（onDispose）恢复原样，别把首页的图标颜色一起改掉。
 */
@Composable
private fun ImmersiveBarIcons() {
    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = view.context.findActivity()?.window
        if (window == null) return@DisposableEffect onDispose { }

        val controller = WindowCompat.getInsetsController(window, view)
        val prevStatus = controller.isAppearanceLightStatusBars
        val prevNav = controller.isAppearanceLightNavigationBars
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false

        onDispose {
            controller.isAppearanceLightStatusBars = prevStatus
            controller.isAppearanceLightNavigationBars = prevNav
        }
    }
}

/** Compose 里拿到的 Context 常常被包了几层主题包装，得剥到 Activity 才拿得到 window */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * 单张可缩放图片。
 *
 * 不能无脑用 detectTransformGestures —— 它会把单指横拖也消费掉，
 * 外层 HorizontalPager 就永远收不到翻页事件。
 */
/**
 * 放大后不允许把图拖出空白。
 *
 * 位移上限就是「缩放比多出来的那一半」：scale=2.5 时最多能往左右各推
 * (w*1.5)/2。不加这个限制，双击放大后贴着边拖一下，另一侧就会露出一条黑边。
 */
private fun clampPan(scale: Float, x: Float, y: Float, w: Float, h: Float): Pair<Float, Float> {
    if (scale <= 1.001f) return 0f to 0f
    val maxX = w * (scale - 1f) / 2f
    val maxY = h * (scale - 1f) / 2f
    return x.coerceIn(-maxX, maxX) to y.coerceIn(-maxY, maxY)
}

@Composable
private fun ZoomableImage(
    item: ImageItem,
    isActive: Boolean,
    /**
     * 收起动画期间把「放大 + 拖动」还原到 Fit 的进度：0 = 不动，1 = 完全还原。
     *
     * 不还原的话，返回时外框在缩、图还是 2.5 倍，缩到格子那一帧画面内容对不上，
     * 观感就是「动画跑到一半图突然没了」。用 lambda 传是为了在绘制阶段读值，
     * 240ms 里不需要重组这一页。
     */
    zoomReset: () -> Float = { 0f },
    /** 进入/离开双指手势时上报，用来临时关掉外层 pager 的翻页 */
    onPinch: (Boolean) -> Unit = {},
    /** 解码完成后把宽高比报上去 —— 收起动画要靠它算出「放大多少才等于缩略图的 Crop」 */
    onIntrinsicAspect: (Float) -> Unit = {}
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    val scope = rememberCoroutineScope()
    // 双击缩放用一条真实的动画曲线推进（0 → 1 的进度驱动三个值），而不是直接赋值。
    // 用 Job 持有是为了 pinche 按下时能 cancel —— awaitEachGesture 是受限协程作用域，
    // 里面调不了 Animatable.stop() 这类普通 suspend 函数。
    var zoomJob by remember { mutableStateOf<Job?>(null) }

    val previewPx = with(LocalDensity.current) {
        LocalConfiguration.current.screenWidthDp.dp.toPx().toInt()
    }

    val painter = rememberAsyncImagePainter(
        model = ImageRequest.Builder(LocalContext.current)
            .data(item.uri)
            .size(previewPx, previewPx * 3)
            .crossfade(120)
            .build()
    )

    // 只有当前页的长宽比有意义；旁边的页面也会被预加载，别让它覆盖掉
    val intrinsic = painter.intrinsicSize
    LaunchedEffect(isActive, intrinsic) {
        if (isActive && intrinsic.isSpecified && intrinsic.width > 0f && intrinsic.height > 0f) {
            onIntrinsicAspect(intrinsic.width / intrinsic.height)
        }
    }

    Image(
        painter = painter,
        contentDescription = item.displayName,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(isActive) {
                if (!isActive) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var pinchingNow = false
                    try {
                        // 单指是否已经「真的拖起来」。
                        // 不能一按下就接管：放大状态下 scale>1.01 恒成立，如果无条件 consume，
                        // 轻点会被吃掉，detectTapGestures 就永远收不到双击 —— 双击缩不回去。
                        // 必须等位移超过触摸 slop 才算拖动。
                        var panning = false
                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            val zoomDelta = event.calculateZoom()
                            val panDelta = event.calculatePan()

                            val multiTouch = pressed > 1
                            // 第二根手指一落下就通知外层禁翻页，别等它产生位移
                            if (multiTouch && !pinchingNow) {
                                pinchingNow = true
                                onPinch(true)
                            }
                            if (!multiTouch && scale > 1.01f && !panning &&
                                panDelta.getDistance() > viewConfiguration.touchSlop
                            ) {
                                panning = true
                            }

                            if (multiTouch || panning) {
                                // 手指接管：立刻掐掉可能还在跑的双击动画，
                                // 否则动画每帧都在写 scale，会跟手势互相抢
                                zoomJob?.cancel()

                                val newScale = (scale * zoomDelta).coerceIn(1f, 6f)
                                val (nx, ny) = if (newScale > 1.001f) {
                                    clampPan(
                                        newScale,
                                        offsetX + panDelta.x,
                                        offsetY + panDelta.y,
                                        size.width.toFloat(),
                                        size.height.toFloat()
                                    )
                                } else {
                                    0f to 0f
                                }
                                scale = newScale
                                offsetX = nx
                                offsetY = ny
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    } finally {
                        // 手指全抬起（或手势被取消）才恢复翻页
                        if (pinchingNow) onPinch(false)
                    }
                }
            }
            .pointerInput(isActive) {
                if (!isActive) return@pointerInput
                detectTapGestures(
                    onDoubleTap = { tap ->
                        // 以双击点为中心缩放（相册的通用行为）：
                        //   缩放前该点在屏幕上的位置 = p
                        //   缩放后 = p * target + d
                        //   两者相等 ⇒ d = p * (1 - target)
                        // 用画面中心做原点的话，被点的那一块会往屏幕中心飞，观感很怪。
                        val target = if (scale > 1.2f) 1f else 2.5f
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val (tx, ty) = if (target == 1f) {
                            0f to 0f
                        } else {
                            clampPan(
                                target,
                                (tap.x - w / 2f) * (1f - target),
                                (tap.y - h / 2f) * (1f - target),
                                w,
                                h
                            )
                        }

                        val fromScale = scale
                        val fromX = offsetX
                        val fromY = offsetY
                        // 320ms + 和页面转场同一套缓动，全应用手感统一
                        zoomJob?.cancel()
                        zoomJob = scope.launch {
                            animate(
                                initialValue = 0f,
                                targetValue = 1f,
                                animationSpec = tween(320, easing = FastOutSlowInEasing)
                            ) { v, _ ->
                                scale = lerp(fromScale, target, v)
                                offsetX = lerp(fromX, tx, v)
                                offsetY = lerp(fromY, ty, v)
                            }
                        }
                    }
                )
            }
            // 用 lambda 版本读值：动画每帧只在绘制阶段生效，不触发重组，
            // 322ms 里撑满 60/120fps 也不会掉帧
            .graphicsLayer {
                // 收起动画期间：2.5 倍 → 1 倍，位移 → 0，和容器缩回格子同步进行
                val r = zoomReset().coerceIn(0f, 1f)
                val s = lerp(scale, 1f, r)
                scaleX = s
                scaleY = s
                translationX = offsetX * (1f - r)
                translationY = offsetY * (1f - r)
            }
    )
}

// ============================ 空状态 ============================

@Composable
private fun EmptyHint(
    dark: Boolean,
    hasFolder: Boolean,
    scanning: Boolean,
    onPickFolder: () -> Unit,
    onImport: () -> Unit = {}
) {
    val accent = LocalAccent.current
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (scanning) {
            CircularProgressIndicator(color = accent.base)
            Text(
                I18n.t("正在扫描…"),
                fontSize = 14.sp,
                color = if (dark) Color.White.copy(alpha = 0.7f) else Color(0xFF10131A).copy(alpha = 0.6f)
            )
        } else {
            Text(
                text = if (hasFolder) I18n.t("这个文件夹里没有可用图片") else I18n.t("还没有选择图片文件夹"),
                fontSize = 15.sp,
                color = if (dark) Color.White else Color(0xFF10131A)
            )
            Text(
                text = I18n.t("支持 jpg/png/webp/bmp/heic，以及私密后缀 wpr/prv/sec/wprimg"),
                fontSize = 12.sp,
                color = if (dark) Color.White.copy(alpha = 0.5f) else Color(0xFF10131A).copy(alpha = 0.45f)
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onPickFolder,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent.base)
            ) {
                Icon(Icons.Default.Folder, null, Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text(I18n.t("选择文件夹"))
            }
            if (hasFolder) {
                Text(
                    I18n.t("导入图片"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = accent.base,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onImport)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

/** 把秒数格式化成易读文本 */
internal fun formatInterval(seconds: Int): String = when {
    seconds < 60 -> I18n.t("%d 秒", seconds)
    seconds < 3600 -> I18n.t("%d 分钟", seconds / 60)
    seconds % 3600 == 0 -> I18n.t("%d 小时", seconds / 3600)
    else -> I18n.t("%d 小时 %d 分", seconds / 3600, (seconds % 3600) / 60)
}

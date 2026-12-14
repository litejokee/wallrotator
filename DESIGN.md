# 壁纸轮换 · 设计文档

> 包名 `com.litejokee.wallrotator` · 作者 litejokee · https://github.com/litejokee
>
> 这份文档的目标：**不依赖任何对话历史**，任何人（或别的 AI 工具）拿走后能独立继续维护。
> 变更记录看 [`CHANGELOG.md`](./CHANGELOG.md)，本文只讲「现在是什么样、为什么是这样」。
>
> 最后更新：v1.2.7（2026-12-14）

仓库：<https://github.com/litejokee/wallrotator> · 推送方式见 §18（本机 `github.com` 不通，走 API）

---

## 1. 一句话定位

一个**纯本地、只读**的 Android 壁纸轮换工具：从用户自选的文件夹里按顺序/随机挑图设为桌面+锁屏壁纸，
支持定时、解锁、亮屏三种触发，带「轮换进度追踪」「收藏加权」「主题色跟随壁纸」。

**产品铁律（改动时不要破坏）**

| 铁律 | 含义 |
|---|---|
| 只读 | 从不修改、移动、复制用户图片文件。进度和收藏只存 Uri 字符串 |
| 不联网 | 刻意**不申请 INTERNET 权限**，代码里没有任何网络调用 |
| 不上传 | 无统计、无崩溃上报、无广告 SDK |
| 精选权限 | 图片靠 SAF（Storage Access Framework）授权读取，不申请 `READ_MEDIA_IMAGES` |

> 未来若做「在线图源」，必须先改这条铁律为「默认不联网，仅当用户主动开启在线源时访问其填写的地址」，
> 见 §16 待办。

---

## 2. 构建与运行环境

| 项 | 值 |
|---|---|
| 语言/UI | Kotlin 2.5.0 + Jetpack Compose（BOM 2026.11.01 / Compose 1.13.0） |
| compileSdk / targetSdk | 37 / 37（`compileSdkMinor = 2`） |
| minSdk | 26（Android 8.0） |
| JDK | 17（`D:/Program Files (x86)/java/jdk-17`） |
| Android SDK | `D:/Android/Sdk` |
| 依赖 | Compose、Material3、DataStore-Preferences 1.2.0、WorkManager 2.11.0、Coil 2.7.0、Coroutines 1.11.0 |
| 架构 | 单 Activity + Compose，**手写 DI**（Application 持有协程作用域 + Prefs 按需 new），没有 Hilt/Koin |
| 混淆 | release 开 `isMinifyEnabled` + `isShrinkResources`，产物约 2.1MB |

**编译命令**

```bash
cd D:/WorkSpeace/wallrotator
JAVA_HOME="D:/Program Files (x86)/java/jdk-17" ./gradlew.bat assembleRelease
```

**签名**：release 从根目录 `keystore.properties` 读取证书路径与口令（**该文件与 `.jks` 都不入版本库**，
见 `.gitignore`）。缺少它们时只会产出未签名包，编译本身不会失败。

> 口令与密钥文件**只在本机保留**，不进 git、不写文档、不贴聊天。
> 需要迁移机器时，从自己的密码管理器里取，不要从仓库里找。

**调试设备**：小米 23127PN0CC / HyperOS / 1200×2670 @480dpi。

**两个包名不能混**

| 变体 | applicationId | 说明 |
|---|---|---|
| release | `com.litejokee.wallrotator` | 用户装的 |
| debug | `com.litejokee.wallrotator.debug` | 独立应用，SAF 授权/配置**不互通** |

**Git Bash 路径坑（每次调试都会遇到）**

- Android 设备内路径要 `MSYS_NO_PATHCONV=1`，否则 `/sdcard/x` 会被改写成 `D:/Program Files/...`
- 本地 Windows 路径反而**不能**加这个变量，用 `D:/...` 正斜杠形式

---

## 3. 架构总览

```
┌───────────────────────────── UI 层（Compose）─────────────────────────────┐
│  MainActivity                                                            │
│    └ AppRoot：首页常驻 + 设置页推入（自绘转场，非 NavHost）                 │
│  MainScreen            MainViewModel                  SettingsScreen      │
│   ├ 玻璃状态卡          ├ uiState（combine prefs+计数）  ├ 5 个分组        │
│   ├ 网格（三段排序）     ├ orderedImages（收藏/未轮/已轮）  └ 开关即时落盘    │
│   ├ ThumbScrollBar      ├ 轮换进度/收藏                  Theme.kt        │
│   └ ImagePagerOverlay   └ 取色节流调度                  （LocalAccent）    │
│      （飞回动画）                                                        │
└───────────────┬──────────────────────────────┬─────────────────────────┘
                │ 读：Prefs.flow                │ 写：ViewModel 调 Prefs setter
┌───────────────▼──────────────────────────────▼─────────────────────────┐
│ 数据层  Prefs（DataStore）· FolderScanner（SAF）· Rotation（选图纯函数）    │
│        ThemeExtractor（直方图取色）· ImageItem（Uri + name）              │
└───────────────┬────────────────────────────────────────────────────────┘
                │ 唯一执行入口
┌───────────────▼────────────────────────────────────────────────────────┐
│ 执行层  RotateEngine.rotate(context, force, byTimer)                     │
│         ├ 节流/防抖  ├ 息屏判断  ├ 前台判断  ├ Rotation.decide          │
│         └ WallpaperSetter.setWallpaper（解码→裁剪→写 FLAG_SYSTEM/LOCK）   │
└───────────────┬────────────────────────────────────────────────────────┘
                │ 被谁调用
┌───────────────▼────────────────────────────────────────────────────────┐
│ 触发层                                                                  │
│  AlarmManager 链式精确闹钟 → AlarmReceiver → WorkManager → RotateWorker   │
│  前台服务 ScreenMonitorService（SCREEN_ON / USER_PRESENT 动态注册 + 补偿） │
│  UnlockReceiver（静态，只负责 BOOT_COMPLETED 重启服务）                   │
│  MainViewModel.switchNow（用户点「立即换一张」）                          │
└────────────────────────────────────────────────────────────────────────┘
```

**关键分层原则**：所有换壁纸动作都必须经过 `RotateEngine.rotate()`，
不要在别处直接调 `WallpaperSetter`——否则会绕过互斥锁、节流和进度记录，导致连换多张或进度错乱。

---

## 4. 文件地图

| 文件 | 职责 | 改动频率 |
|---|---|---|
| `MainActivity.kt` | 单 Activity、edge-to-edge、SAF 选择器、自绘页面转场、权限跳转 | 低 |
| `WallRotatorApp.kt` | Application：`appScope` + 启动时恢复调度 | 极低 |
| `ui/MainScreen.kt` | 首页全部 UI + 预览层 + 手势（**最大的文件，约 1500 行**） | 高 |
| `ui/MainViewModel.kt` | 状态聚合、扫描、进度/收藏、取色调度、`beginPreview/endPreview`、`syncTriggerService` | 高 |
| `ui/SettingsScreen.kt` | 设置页 5 组，统一行组件 `SettingRow` / `SwitchRow` / `HintText` | 中 |
| `ui/Glass.kt` | 液态玻璃：`Glass` 画刷/描边、`GlassCard`、`WallpaperBackdrop` | 中 |
| `ui/Theme.kt` | `Accent(base/alt/soft)`、`LocalAccent`、8 个预设 `AccentPresets` | 低 |
| `data/Prefs.kt` | DataStore 全部读写，**唯一配置来源**，含 `snapshotOnce()` | 中 |
| `data/RotateGate.kt` | **轮换门禁纯函数**（总开关/文件夹/写入目标），可单测 | 低 |
| `data/FolderScanner.kt` | SAF 扫描（分页 200，支持 count / signature） | 低 |
| `data/Rotation.kt` | 选图纯函数（顺序取池首 / 随机加权不放回） | 低 |
| `data/ImageItem.kt` | `uriString` + `name`，`displayName` 按需解析 | 极低 |
| `data/ThemeExtractor.kt` | 直方图取主色，长边 ≤96px，失败重试 | 低 |
| `util/ColorUtils.kt` | HSV 互转、`shiftHue`、`harmonize` | 极低 |
| `util/Foreground.kt` | 息屏判断、使用情况权限、前台包名、可轮换判定 | 低 |
| `wallpaper/WallpaperSetter.kt` | 解码→centerCrop→分别写桌面/锁屏 | 低 |
| `work/RotateEngine.kt` | **唯一自动换壁纸入口**，门禁/节流/判断/选图/记录 | 中 |
| `work/RotateWorker.kt` | 薄壳，把 inputData 翻译成 `RotateEngine` 调用 | 极低 |
| `work/AlarmScheduler.kt` | 精确 alarm 登记（周期链 / 一次性） | 低 |
| `work/AlarmReceiver.kt` | 收到 alarm → **先重登记下一次** → 再入队 Worker | 低 |
| `work/WorkScheduler.kt` | ≥15 分钟走 WorkManager 周期任务 | 低 |
| `work/ScreenMonitorService.kt` | 前台服务：亮屏/解锁触发 + 待补轮换的补偿 | 中 |
| `work/UnlockReceiver.kt` | 静态 receiver，仅 BOOT_COMPLETED 重启服务 | 极低 |
| `app/src/test/.../RotateGateTest.kt` | 门禁真值表（JUnit，纯 JVM） | 低 |
| `tools/audit-rotate-gates.sh` | **静态审计**：所有自动触发路径是否都受总开关约束 | 低 |

---

## 5. 数据模型（DataStore）

全部键定义在 `data/Prefs.kt` 的 `Keys` 对象里。`snapshotOnce()` = `flow.first()` 返回整份 Preferences，
热路径（解锁/定时）**必须用它**，不要连着调 7 次 `getXxxOnce()`（原来是串行读，白送几百毫秒）。

### 5.1 文件夹与扫描

| 键 | 类型 | 语义 |
|---|---|---|
| `folder_uri` | String | SAF 目录 Uri（`content://.../tree/...`） |
| `extensions` | StringSet | 认可的扩展名，含私密后缀 `wpr/prv/sec/wprimg` |
| `scan_signature` | String | 目录签名（数量+时间来判缓存是否失效） |

### 5.2 轮换规则

| 键 | 类型 | 默认 | 语义 |
|---|---|---|---|
| `enabled` | Boolean | false | **轮换总开关**。关掉后所有自动触发（定时/解锁/亮屏/补偿）全部停止，前台服务也随之销毁。只有 UI 上「立即换一张」「设为壁纸」这种主动动作不受影响 |
| `interval_seconds` | Int | 3600 | 周期。**< 15 分钟**走 AlarmManager，≥ 15 分钟走 WorkManager |
| `order_mode` | String | `sequential` | `sequential` / `random` |
| `change_home` | Boolean | true | 写桌面壁纸 |
| `change_lock` | Boolean | true | 写锁屏壁纸 |

### 5.3 触发

| 键 | 类型 | 默认 | 语义 |
|---|---|---|---|
| `unlock_trigger` | Boolean | false | 解锁（USER_PRESENT）时换 |
| `screen_on_trigger` | Boolean | false | 亮屏（SCREEN_ON）时换 |
| `unlock_delay_ms` | Long | 500 | 触发后延迟再换（0~2000） |
| `foreground_only` | Boolean | false | 别的应用在前台时暂停（需使用情况访问权限） |
| `pending_rotation` | Boolean | false | 「这次该换但被推迟了」的落盘标记 |
| `last_timer_run` | Long | 0 | 上次**定时任务开始**的时刻（防堆积，见 §7.3） |

### 5.4 进度与收藏

| 键 | 类型 | 语义 |
|---|---|---|
| `watched_uris` | StringSet | 已轮过的图片 Uri。**按 Uri 存**，换文件夹/增删文件都不失效 |
| `favorite_uris` | StringSet | 收藏的 Uri |
| `current_image_uri` | String | 最后成功设上的那张。UI 背景用它（比 `WallpaperManager.getDrawable()` 可靠） |
| `current_index` | Int | 旧字段，仅兼容保留，选图已不再依赖索引 |
| `last_switch_time` | Long | 上次**切换成功**的结束时刻（节流用） |

> **进度按 Uri 存而不是按索引**：索引会随「收藏沉底/已轮过沉底」的重排而失效，
> 也会随用户往文件夹里加删图而错位。Uri 是稳定的身份标识。

### 5.5 外观

| 键 | 类型 | 默认 | 语义 |
|---|---|---|---|
| `bg_opacity` | Int | 60 | 壁纸背景遮罩强度 |
| `use_wallpaper_bg` | Boolean | true | 用当前壁纸做界面背景 |
| `theme_mode` | String | `manual` | `manual` / `wallpaper` |
| `theme_manual_color` | Int | 预设 | 手动主题色 ARGB |
| `theme_auto_color` | Int | — | 从壁纸提取的颜色（已 harmonize） |
| `theme_auto_uri` | String | — | 提取来源 Uri（同一张不重复提取） |
| `theme_auto_time` | Long | — | 上次提取时刻（5 分钟节流） |

---

## 6. 轮换算法（`data/Rotation.kt`）

### 6.1 为什么不用「上张索引 +1」

网格按 **收藏 → 未轮到 → 已轮到** 三段排序，每换一次壁纸，被换的那张就从「未轮到」沉到「已轮到」，
列表整块重排。**索引完全不稳定**，按索引 +1 会跳图、重复、漏图。

### 6.2 现算法

```
pool = items - watched            // 还没轮过的池子
if (pool 为空) { pool = items; reset = true }   // 一轮走完，自动开第二轮

顺序模式：取 pool.first()         // 即网格里「未轮到」区最上面那张
随机模式：pool 内加权随机（收藏权重 3，其它 1）
```

- 两种模式都是**不放回**：抽中即标记 `watched`，所以「还剩 N 张未轮到」永远是真话
- `items` 必须是**基准顺序**（按文件名排序），不能传网格重排后的顺序
- 返回 `Decision(target, reset)`；`reset=true` 时调用方先 `resetWatched()` 再继续

### 6.3 网格排序（`MainViewModel.orderedImages`）

```
收藏(金色实心星+金边) → 未轮到(正常) → 已轮到(压暗 42%)   当前壁纸那一张不压暗
```

已轮过的压暗用**叠半透明黑**而不是 `alpha`：浅色主题下降 alpha 会让图**变亮**，与「用过了」的语义相反。

---

## 7. 执行链路

### 7.1 四条触发路径

| 路径 | 入口 | 形态 | 特点 |
|---|---|---|---|
| 定时 | AlarmManager（<15min）或 WorkManager（≥15min） | 后台 | 受全部节流 + 息屏/前台判断 |
| 解锁 | 前台服务动态注册 `USER_PRESENT` | 服务内协程 | 延迟 `unlock_delay_ms` 后直接执行 |
| 亮屏 | 前台服务动态注册 `SCREEN_ON` | 服务内协程 | 同上，与解锁去重 |
| 手动 | `MainViewModel.switchNow()` | 前台 | 立即执行，不判断 |

> **为什么解锁/亮屏必须用前台服务动态注册**：`USER_PRESENT` 不在 Android 8+ 隐式广播豁免名单里，
> 静态注册会被 `Background execution not allowed` 拦掉。日志里能直接看到 `skipped by policy at enqueue`。

> **为什么不用「广播 → Alarm(1.5s) → Receiver → WorkManager → Worker」**：实测这条链要 **9 秒**才设上壁纸
> （alarm 被 MIUI 拉长到 5 秒 + WorkManager 启动开销）。现在服务内 `delay()` 后直接调引擎，
> 只剩 1s 解码 + 2.5s MIUI 写壁纸，**约 3.6 秒**。

### 7.2 门禁与节流（都在 `RotateEngine` 里）

**第 0 层：门禁（`RotateGate.check`，纯函数）**

| 判据 | 结果 |
|---|---|
| `enabled != true`（关掉或字段缺失） | 跳过，不推进任何进度 |
| 未选文件夹 | 跳过 |
| `changeHome == false && changeLock == false` | 跳过（否则白扫文件夹，且这张图会被记为已轮过、进度凭空减少） |

> **必须放在引擎里**：四条自动路径（定时/解锁/亮屏/补偿）各自写检查，早晚会漏一条。
> 判断集中到 `RotateGate`、由引擎唯一入口调用，新增触发方式自动受约束。
> v1.2.7 修的严重 bug（关总开关仍换壁纸）就是「路径各写各的」导致的。

**接下来三层节流**

| 层 | 判据 | 目的 |
|---|---|---|
| 互斥锁 | `mutex.tryLock()` | 并发触发直接丢弃后到的那次（亮屏+解锁常同时到） |
| 基础节流 | `!force && 距 last_switch_time < 5s` | 挡住连点、连续解锁 |
| 堆积防抖 | `byTimer && 距 last_timer_run < max(interval/2, 4s)` | 挡住息屏期堆积任务在唤醒后连跑 |

> **堆积防抖的判据必须是「距上次定时任务开始」，不能是「距上次切换成功」**：
> 一次切换要 3.5 秒，`last_switch_time` 记的是**结束**时刻。10 秒周期下下次触发时只剩 6.5 秒，
> 用「间隔的 80%」当阈值会把正常周期判掉一半 → **实际周期翻倍**（v1.2.0~1.2.2 的真实 bug）。
> 现在用独立的 `last_timer_run` + 间隔 50%，与切换耗时彻底解耦。

### 7.3 只拦「定时」这一条

`byTimer=true` 时才做息屏/前台判断。解锁、亮屏、手动换是用户**当场要看到结果**的动作，不拦。

### 7.4 推迟与补偿

定时到点但条件不满足时：

```
prefs.setPendingRotation(true)   // 落盘，进程被杀也不丢
return false
```

`ScreenMonitorService.observePendingRotation()` 观察到标记后：
- 亮屏完成 → `RESUME_DELAY_MS(1.5s)` 后补一次
- 回到桌面 → 每 `POLL_MS(1.5s)` 查前台包名，判定可轮换后延迟 1.5s 补一次
- 只补一次，补完清标记

### 7.5 前台判断（`util/Foreground.kt`）

```kotlin
fun isOkToRotate(context, pkg) =
    pkg == 自己 || pkg == "com.android.systemui" || pkg == 桌面包名(问系统要)
```

- 桌面包名**不写死**（MIUI 是 `com.miui.home`，原生是 `com.android.launcher3`），用 PackageManager 查
- **本应用自己也算「不可轮换」**：MIUI 每换一次壁纸都会重建 Activity（按新壁纸重新生成动态图标/主题资源），
  在应用内换壁纸会导致预览层被销毁。这条是实测得出的，不要改回去
- 没授「使用情况访问」权限时**自动降级**成不判断前台，行为与旧版一致

> **查询窗口要递进**：`MOVE_TO_FOREGROUND` 只在切前台那一刻产生。只查最近 15 秒，
> 在一个应用里待久了窗口内一条事件都没有 → 返回 null → 误判成「没前台应用」而放行。
> 现在是 15s → 10min → 6h 递进查询，任一窗口拿到就用。

### 7.6 总开关的完整闭环（改这块之前务必读完）

关掉「轮换」必须让**整条链**停下来，一共五处，缺一处就会「关了还在换」：

| # | 位置 | 作用 |
|---|---|---|
| 1 | `RotateGate.check`（引擎内） | 最后防线，任何路径都过不去 |
| 2 | `RotateWorker.doWork` | 定时/旧触发式任务，提前返回不启进程 |
| 3 | `ScreenMonitorService.handleTrigger` | 解锁/亮屏，省掉一次 3.5 秒的解码+写入 |
| 4 | `ScreenMonitorService.resumePending` / `startResumeWatcher` | 补偿路径，同时清掉 `pending_rotation` |
| 5 | `MainViewModel.syncTriggerService` | `need = enabled && (…)`，关掉时**停服务**；`init` 与 `setEnabled` 都会调 |

另有两处配套：
- `setEnabled(false)` 里 `prefs.setPendingRotation(false)` —— 不清的话补偿逻辑会再补一次
- `ScreenMonitorService.onStartCommand` 自检：`enabled=false` 就 `stopSelf()`
  （兜住「刚关掉 stop 还在路上」「系统按 START_STICKY 重启」「旧进程残留」）

**不要**在解锁/亮屏路径上写「只看自己的触发开关、不看总开关」。
历史注释里留过这句话，那是在修另一个 bug（USER_PRESENT 被后台限制拦掉）时误归因，
后来直接导致本次事故。**总开关就是总闸**：关掉后没有任何自动轮换。

**UI 上的主动动作不归它管**：「立即换一张」`switchNow()`、「设为壁纸」`setWallpaper(item)`
走 `MainViewModel.applyNextInternal/applyItem`，不经过引擎，总开关关着也能用。

---

## 8. 设壁纸（`wallpaper/WallpaperSetter.kt`）

流程：`decodeSampled`（按目标尺寸采样）→ `centerCrop` → `setBitmap`。

**两个必须记住的实现点**

1. **桌面和锁屏必须分开调**
   ```kotlin
   wm.setBitmap(bmp, null, true, WallpaperManager.FLAG_SYSTEM)  // 桌面
   wm.setBitmap(bmp, null, true, WallpaperManager.FLAG_LOCK)    // 锁屏
   ```
   三参数重载 `setBitmap(bmp, null, true)` **只写 FLAG_SYSTEM**，这就是「锁屏壁纸一直不生效」的根因。
   两次各自 `runCatching`，不要短路（一个失败不影响另一个）。
   验证方法：`adb shell dumpsys wallpaper | grep mWhich`，应出现 `mWhich=1` 与 `mWhich=2` 两条。

2. **解码要防 `inJustDecodeBounds` 陷阱**
   ```kotlin
   val ok = resolver.openInputStream(uri)?.use {
       BitmapFactory.decodeStream(it, null, bounds)
   } ?: return null
   ```
   `use { }` 返回的是 lambda 的值，`inJustDecodeBounds=true` 时 `decodeStream` 必然返回 null，
   写成 `?: return null` 会直接退出。先试 `RGB_565`（省一半内存），失败回退 `ARGB_8888`。

**性能基线**（release，1200×2670）

| 指标 | 值 |
|---|---|
| 一次切换耗时 | ~3.6s（1s 解码 + 2.5s MIUI setBitmap） |
| APK | 2.1MB |
| PSS | ~59MB |
| 冷启动 | ~189ms |

---

## 9. UI 层

### 9.1 状态流

```
Prefs.flow ─┐
_imageCount ├→ combine → UiState（不可变 data class）
_batteryExempt ┘
_images + prefs.flow → orderedImages（三段排序）
switchPulse：每成功一次 +1，UI 用来触发触感
```

> `combine` 里**不要**再读 `_xxx.value`，那是快照，不会触发更新。
> 早期 bug：`map{}` 里读 `_imageCount.value` → 图片数量变化后 UI 不刷新。

### 9.2 页面转场（`MainActivity.AppRoot`）

**首页常驻最底层**，设置页整页推入：

| 元素 | 效果 |
|---|---|
| 首页 | 缩放到 0.96 + 22dp 圆角 + 压 42% 黑（`drawBehind` 绘制阶段读值，不重组） |
| 设置页 | `slideInHorizontally` 整屏宽度位移，**不做淡入** |
| 时长 | 进 300ms / 出 260ms，`FastOutSlowInEasing` |

**为什么不做淡入淡出**：两页同时半透明时，alpha 之和 < 1，透出窗口 `windowBackground`（浅色主题纯白）
→ 视觉上是「白光闪一下」。另外设置页是满屏文字，半透明叠在图片网格上会糊成一片。

**为什么不用 `AnimatedContent`**：它会销毁/重建页面，每次进设置都重新组合、重新解码背景和缩略图。
首页常驻后这些开销全没了。

### 9.3 动画参数总表（改之前先看这张）

| 动画 | 时长 | 曲线 |
|---|---|---|
| 首页↔设置 推入 | 300ms | FastOutSlowInEasing |
| 首页↔设置 退出 | 260ms | FastOutSlowInEasing |
| 预览展开（从缩略图） | 300ms | FastOutSlowInEasing |
| 预览收起（飞回缩略图） | **280ms** | FastOutSlowInEasing |
| 双击缩放 | 320ms | FastOutSlowInEasing |
| 背景换壁纸交叉淡入 | 350ms | tween |
| 缩略图 Coil crossfade | 200ms | — |
| 网格条目换位 | `animateItem()` 默认 | — |

> 调试动画时临时改时长，**必须加 `DEBUG-` 注释**，交付前 `grep DEBUG-` 扫干净。
> 历史事故：进场临时改 1600ms 抓帧，还原时只改了进场没改退场，用户拿到「返回要 1.6 秒」的版本。

### 9.4 预览层（`ImagePagerOverlay`）

**不用 Dialog**。Dialog 是独立窗口，坐标体系和主界面不共享，拿不到缩略图的窗口矩形，
「缩回原处」只能靠猜。现在它是 AppRoot 同一个 `Box` 里的覆盖层，格子通过 `boundsInWindow()` 上报矩形，
两者坐标系完全一致。

**飞回动画的实现（三层协同）**

```
一个 0→1 的 Animatable(expand) 同时驱动：
  外框：offset + size 真实变化（不是缩放满屏层）
  圆角：16dp → 0
  黑底：alpha = p
  内部图：zoomReset 把 2.5 倍放大和位移还原到 1 倍 / 0
```

- **必须用真实尺寸变化，不能缩放满屏层**：1200×2670 压成 332×535 时 x/y 缩放比差 38%，图会被拉扁；
  而且层内 `Fit`（看全图）vs 缩略图 `Crop`（裁满），最后一帧必然对不上 → 「跳一下」
- **内层均匀放大 `cover`**：`max(图比例/格子比例, 格子比例/图比例)`，p=0 时正好等于「裁到格子比例」，
  首帧和末帧都与缩略图重合。图比例由 `ZoomableImage` 用 `onIntrinsicAspect` 上报
- **`zoomReset` 要比外框收缩更快**：`r = (1-p)/0.55`，前 55% 时间就走完。
  等速的话中间帧永远是「放大的局部被裁在小框里」，看起来像图直接消失
- **返回目标按 Uri 现查**：`cellRects` 记每个可见格子的矩形（滑出即注销），关闭那一刻查
  「这张图现在在哪一格」。轮换会让网格重排，用打开时的 origin 会飞错位置；查不到就原地缩小淡出
- **顶/底栏移出容器**：改成满屏层 + `alpha(p)`，否则容器缩小时工具栏被挤成一团
- **列表快照放 ViewModel**：`vm.beginPreview/endPreview`。放 `remember` 里，MIUI 换壁纸重建 Activity 就丢了
- **origin 为 null**（刚被重建）：初始 `expand=1f`，直接满屏出现，不重放展开动画

### 9.5 手势（`ZoomableImage`）

两个 `pointerInput` 并行：手势区（pinch/拖动）+ `detectTapGestures`（双击）。

```kotlin
var panning = false
if (!multiTouch && scale > 1.01f && !panning &&
    panDelta.getDistance() > viewConfiguration.touchSlop) panning = true
if (multiTouch || panning) { ...consume() }
```

> **单指必须过了 touch slop 才接管**。判据如果写成 `多指 || scale > 1.01f`，放大状态下恒为真，
> 单指轻点也会被 consume，`detectTapGestures` 收不到 down/up → **双击缩不回去**。

- 双击缩放：以**双击点**为中心，`d = p × (1 - target)`。用画面中心做原点的话，被点的那块会朝中心飞
- 动画用 `animate(0f→1f)` 驱动三个值；手指按下即 `zoomJob.cancel()`
- `awaitEachGesture` 是**受限协程作用域**，里面调不了 `Animatable.stop()`（编译报
  `Restricted suspending functions`）→ 必须用 `Job.cancel()`
- `graphicsLayer` 用 **lambda 版本**读值，动画帧只在绘制阶段生效，不触发重组
- `clampPan`：位移上限 `尺寸 × (scale-1) / 2`，放大后拖到边不露黑边
- pager 每页 `clipToBounds()`：pager 不自动裁子项，放大 2.5 倍会把相邻页顶进视野

### 9.6 两列网格 + 滚动条（`ThumbScrollBar`）

布局是 `Row { LazyVerticalGrid(weight 1f); ThumbScrollBar(width 18.dp) }`，**不用 overlay 叠在网格上**。

踩过的五个坑（都表现为「完全拖不动」或「一拉就到底」）：

1. `Modifier.alpha(0f)` 挂在可交互节点上 → Compose 从命中测试里摘掉 → 视觉淡出要放内层
2. 贴屏幕最右边缘 → 落进系统返回手势热区 → `padding(end)`
3. `pointerInput` 的 key 含 `visibleRatio` → 滚动时反复取消重启 → key 只留 `totalItems`，其余用
   `rememberUpdatedState`
4. `onSizeChanged` 给的是 px，`dragAmount` 是 dp → 差一个 density 倍
5. thumb 比例读到布局未算好的默认 `1f` → usable 趋近 0 → 「一拉就到底」；
   改为实时读 `state.layoutInfo.visibleItemsInfo.size`，上限 0.5

### 9.7 液态玻璃（`ui/Glass.kt`）

`Glass.surfaceBrush`（半透明渐变）+ `Glass.edgeBrush`（渐变描边，**这是玻璃感的关键**）+
`Glass.border`。`WallpaperBackdrop` 负责背景：

- 壁纸图 `AsyncImage(size=420)` + `blur(28dp)`，上面压色调层
- **渐变兜底常驻最底层**（`Crossfade` 的 null 分支用 `Spacer`），图盖在上面显影。
  否则有壁纸时首几帧是透明的，会露出窗口底色
- 浅色模式色调层强度是深色的 45%（白色叠 60% 会把图糊成一片白）

### 9.8 图标

两张扇形叠放的相片卡片，前层用 `<group android:rotation="-7">`（**不是 `android.rotate`**），
`evenOdd` 镂空山+太阳，渐变 `#4F8BFF → #6F6BFF → #8F5BFF`，含 monochrome 层。
内容须留在 108 视口中心 72dp 安全区（26~84）。**MIUI 图标缓存要重启手机才刷新**。

---

## 10. 主题色

三种模式互斥：`manual`（8 预设 + 取色器）/ `wallpaper`（跟随壁纸）。

`Accent(base, alt, soft)`，`alt` = base 色相后移 24°；通过 `LocalAccent`（`staticCompositionLocalOf`）下发。

> Provider 里必须 `remember(state.accentColor) { Accent.from(...) }`。
> `staticCompositionLocalOf` 每次重组都会让全体读取者失效，每次新建等于全树重绘。

**取色算法（`ThemeExtractor`）**：不依赖 androidx.palette。解码长边 ≤96px，
32³ 颜色桶直方图 + 饱和度加权取主色，最后 `harmonize`（只夹取色结果的饱和度，不夹用户手选的颜色）。

**节流 5 分钟**，规则：
- 同一张图不重复提取（`theme_auto_uri`）
- 不足 5 分钟**不丢弃**而是 `delay` 等到期满再取——否则连续换图时颜色永远停在 5 分钟前那张
- 只维护**一个常驻任务**，新任务先取消旧任务。每次变化都起 delay 任务的话，
  切换快于 5 分钟时后一个会不停取消前一个，颜色永久卡住
- 提取失败：**颜色不动 + 弹框提示**，且记下「这张试过了」避免同一张反复重试

> 刚 `setBitmap` 完立刻 `openInputStream` 会被 MediaProvider 返回 null，失败路径里有 250ms × 3 重试。

---

## 11. 权限与隐私

| 权限 | 用途 | 备注 |
|---|---|---|
| `SET_WALLPAPER` | 设壁纸 | 核心 |
| `RECEIVE_BOOT_COMPLETED` | 开机恢复服务 | |
| `POST_NOTIFICATIONS` | 前台服务静默通知 | |
| `PACKAGE_USAGE_STATS` | 判断前台是不是桌面 | 特殊权限，需用户手动授；未授自动降级 |
| `SCHEDULE_EXACT_ALARM` / `USE_EXACT_ALARM` | 短间隔精确闹钟 | Android 12+ 需用户授权「闹钟和提醒」 |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | 防国产 ROM 冻结进程 | 不豁免就会「必须点开 App 才生效」 |
| `FOREGROUND_SERVICE` + `_SPECIAL_USE` | 亮屏/解锁监听 | Android 14+ 要求声明 subtype |

**故意不申请的**：`INTERNET`、`READ_MEDIA_IMAGES`、`READ_EXTERNAL_STORAGE`。

**私密性**：把后缀改成 `.wpr / .prv / .sec / .wprimg` 后，MediaStore 不索引，
图库和其他应用读不到，只有本应用通过 SAF 目录授权能读。

**国产 ROM 部署提醒**（代码改不了，只能引导用户）：
自启动/后台运行需手动开；电池优化豁免走 `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`。

---

## 12. 调试手册（真机验证手法）

这些手法都是从坑里攒出来的，比读代码快得多。

### 12.1 看界面元素坐标

```bash
export MSYS_NO_PATHCONV=1
adb shell uiautomator dump /sdcard/u.xml && adb pull /sdcard/u.xml D:/WorkSpeace/output/u.xml
python -c "..."   # 解析 content-desc / text + bounds
```

`screencap` 是 1200×2670，若截图被缩放到 500 宽，tap 坐标要 **×2.4**。
最可靠是 `uiautomator` 拿 bounds，别靠肉眼估。

### 12.2 抓动画中间帧

`screencap` 单次 200~300ms，抓不到 240~320ms 动画的中段。两种办法：

1. **临时拉长时长**（改 `tween` 到 1500~2000）+ 连拍，验完必须还原，并 `grep DEBUG-` 检查
2. **冻结在终点**（注释掉 `onClose()`，让动画停在 p=0 或 0.5）→ 截图 → 与目标态逐像素对比。
   v1.2.2 就是这样确认落地帧与缩略图结构相关度 0.9911、亮度差 1/255

### 12.3 判断「动画到底有没有跑」

用帧统计，不要靠眼睛：

```bash
adb shell dumpsys gfxinfo com.litejokee.wallrotator reset
# 触发动作
adb shell dumpsys gfxinfo com.litejokee.wallrotator | grep -E "Total frames|Janky"
```

- 瞬间赋值：**2~4 帧**
- 320ms 真动画：**约 78 帧**（120Hz 屏），Janky < 2%

### 12.4 日志过滤

```bash
adb logcat -d -s RotateEngine:I RotateEngine:D AlarmReceiver:D WallSetter:I ScreenMonitor:I
```

调试点：`RotateEngine`（决策/推迟原因）、`FlyBack`（预览关闭，仅调试期加）、`ThemeExtractor`。

### 12.5 触发调试的坑

- `adb shell input tap` 每次都要启动一个进程，**两次间隔 > 300ms**，触发不了双击。
  要测双击，用「临时把初始 scale 设成 2.5」这类可控手段，别硬怼 adb
- `input swipe` 太快（< 250ms）不会被识别成滑动，翻页测试用 600ms
- 屏幕休眠会中断测试：`adb shell svc power stayon true`，用完 `false`。
  改过 `screen_off_timeout` 记得还原
- 息屏/解锁测试需要用户真实操作（指纹），不要试图绕过锁屏

### 12.6 没有手机时的本地自测

真机不在手边（或只是改了纯逻辑）时，这两条能覆盖大部分回归：

```bash
# 1) 门禁真值表：纯 JVM，不需要设备
./gradlew.bat testDebugUnitTest
#    报告：app/build/test-results/testDebugUnitTest/*.xml

# 2) 静态审计：所有自动触发路径是否都受总开关约束
bash tools/audit-rotate-gates.sh   # 输出 PASS/FAIL，退出码非 0 表示有路径漏了门禁
```

- 用例在 `app/src/test/.../RotateGateTest.kt`。**增加门禁条件时先加用例再改代码**
- 审计脚本检查的是「调用链有没有绕过」：引擎是否调 `RotateGate`、Worker/服务/receiver
  是否各自检查、`syncTriggerService` 的判据、以及「写壁纸的调用点是否仍是 2 处」
- 这两条**不能**替代真机验证（广播注册、前台服务、MIUI 行为只能实测），
  但能保证「逻辑正确 + 没有路径绕过」这两件事

---

## 13. 发布流程

每次改动完成后按顺序做，不要跳：

1. `JAVA_HOME=... ./gradlew.bat assembleRelease`
2. `adb install -r app/build/outputs/apk/release/app-release.apk`，真机验证
3. **门禁相关改动额外跑**：`./gradlew.bat testDebugUnitTest` + `bash tools/audit-rotate-gates.sh`
   （没有设备时必须跑这两条，见 §12.6）
4. `app/build.gradle.kts` 升 `versionCode` + `versionName`
5. 复制产物到根目录：`wallrotator-<版本>-release.apk`，删掉旧版本文件
6. `./gradlew.bat clean && rm -rf app/build`（项目目录稳定在 ~18MB）
7. 往 `CHANGELOG.md` 追加一条：**版本 / 日期 / 改了什么 / 为什么**
8. 清理测试截图（`D:/WorkSpeace/output/*.png`、`ui.xml`）
9. `grep -rn "DEBUG-\|TODO-TEMP"` 确认没有调试残留
10. 推到 GitHub 并发 Release（见 §18）：`python tools/push-via-api.py` + 上传 APK

版本号规则：修 bug +0.0.1，加功能 +0.1.0。

---

## 14. 代码约定

- **单一执行入口**：换壁纸只走 `RotateEngine.rotate()`
- **单一配置来源**：所有持久化都在 `Prefs`，别在别处用 SharedPreferences
- **热路径读快照**：`prefs.snapshotOnce()` 一次读全，不要串行 `getXxxOnce()`
- **状态用不可变 data class**，`combine` 里不读 `.value`
- **动画值用 `graphicsLayer` lambda 读**，避免每帧重组
- **`staticCompositionLocalOf` 的 value 必须 `remember`**
- **注释写「为什么」不写「是什么」**；有坑的地方必须写清踩坑过程，否则下次一定重踩
- 每个 `.kt` 文件头有版权声明，新增文件请保持一致

---

## 15. 已知限制

| 限制 | 原因 | 绕法 |
|---|---|---|
| 应用在前台时不轮换 | MIUI 换壁纸会重建 Activity（见 §7.5） | 回桌面 1.5 秒后自动补一次 |
| 换一次壁纸 MIUI 侧固定 2.5s | 系统实现，无法优化 | 已尽量提前判断、减少重复执行 |
| 短间隔耗电 | 10 秒周期要 `setExactAndAllowWhileIdle` | 用户自己选的间隔，已在 UI 说明 |
| 需要常驻通知 | 亮屏/解锁监听、前台判断都依赖前台服务 | 静默通知，设置页已注明 |
| 锁屏壁纸在部分 ROM 上不生效 | 厂商限制 `FLAG_LOCK` | 代码已分别写两个 FLAG |
| MIUI 图标缓存 | 系统缓存，重启才刷新 | 无法用代码解决 |

---

## 16. 待办

### 16.1 在线图源（用户提出，尚未开工）

需求背景：开源给别人用时，对方可能没有本地图库、内存也有限，联网抓图是更现实的方案。

**必守的隐私改动**：现在是「不联网」，加这个功能后必须改成
**「默认不联网；只有用户主动开启某个在线源时，才访问该源填写的地址」**，按源独立开关。

**技术方案（分层，改动可控）**

1. 抽象 `ImageSource`，让 `RotateEngine` 只依赖「给我下一张的 Uri」，不关心来源
2. 在线源本质是**先下载到缓存目录**得到本地 `file://` Uri，再交给现有 `WallpaperSetter`，
   解码→裁剪→设壁纸这条链一行不用改
3. 必须同时做：缓存配额 + LRU 清理（4K 图很快吃满存储）、失败回退本地源、只允许 HTTPS

**接入形态建议**（用户倾向第二种）

- 绑定服务商（Wallhaven/Unsplash/Bing）：要 API key，开源体验差
- **通用型**：用户填「随机图片 URL」或「JSON 列表 URL」，不绑供应商、不需要 key

### 16.2 内置检查更新（用户已定方案，尚未开工）

需求：App 里能检查新版本，发现新版直接下载安装。

**方案 A —— 已选**：仓库公开，App 匿名请求
`https://api.github.com/repos/litejokee/wallrotator/releases/latest`，
取 `tag_name` 比 `BuildConfig.VERSION_NAME`，从 `assets[0].browser_download_url` 下载 APK。
零成本、无需 key。未认证请求限 60 次/小时（按 IP），一天查一次远够用。

**开工时必须一起做的三件事**（少一件都是坑）

1. **权限**：加 `INTERNET`，并把 §11 与 README 的「不联网」文案改成
   **「仅检查更新时访问 GitHub 指定地址，不上传任何数据」**；仍需 `REQUEST_INSTALL_PACKAGES`
   + `FileProvider` + 系统安装器 Intent（Android 8+ 必须走 `PackageInstaller` 或 `ACTION_INSTALL_PACKAGE`）
2. **签名校验**：下载完**先验签**再弹安装。比对 `PackageManager.getPackageArchiveInfo()`
   的 `signatures` 与自身 `signingInfo`（API 28+ 用 `apkContentsSigners`，多签名取交集），
   不一致直接删文件并提示「非官方包」。没有这一步，更新通道等于给人送后门
3. **失败静默**：检查更新失败（无网/被墙/Rate limit）绝不能弹窗打断，只在设置页显示上次检查时间

**网络现实**：本机 `github.com` 不通、`api.github.com` 通（见 §18.1）。手机侧通常没问题，
但「检查更新」仍要能优雅失败，不能卡住 UI。

### 16.3 其他候选

- APK 签名校验：启动时比对证书，非官方签名在首页显示「非官方修改版」横幅
- 设置项导出/导入（JSON），方便换机
- 锁屏壁纸单独选择（目前桌面/锁屏同一张）

---

## 17. 变更历史摘要

| 版本 | 主要内容 |
|---|---|
| 1.0.0 | 初版：SAF 扫描、定时/解锁/亮屏触发、玻璃 UI |
| 1.1.0 | 轮换进度、收藏、主题色三合一、预览飞回、设置页重构、作者署名 |
| 1.1.1 | 修页面切换「白光闪一下」（转场去 alpha） |
| 1.1.2 | 修预览退回「跳一下」（真实尺寸 + cover + 压暗同步） |
| 1.2.0 | 看不见时不轮换（息屏/前台判断 + 待补补偿） |
| 1.2.1 | 转场改推动式；修「返回闪没」（MIUI 重建 Activity，快照入 ViewModel） |
| 1.2.2 | 修返回动画残留 1600ms |
| 1.2.3 | 修定时周期翻倍（防抖判据用错时间点） |
| 1.2.4 | 双击缩放加动画；修放大后双击无效 |
| 1.2.5 | 修放大状态返回动画失效（zoomReset + 页内裁剪） |
| 1.2.6 | 收起动画 240 → 280ms；新增本文档 |
| 1.2.7 | **修严重 bug：关掉轮换总开关后壁纸仍在换**。门禁抽成 `RotateGate`，四条自动路径 + 服务生命周期全部收口 |

详细过程见 [`CHANGELOG.md`](./CHANGELOG.md)。

---

## 18. 远程仓库与发布

仓库：<https://github.com/litejokee/wallrotator>（公开）· 主分支 `main` · tag 与版本号同名（`v1.2.7`）

### 18.1 本机网络的坑（先看这条，省半小时）

2026-12 实测：本机 **`github.com` 的 443 直连与本地代理都不通**，`git push` / `clone` / `fetch`
全部失败。但 API 域名正常：

| 域名 | 状态 | 用途 |
|---|---|---|
| `api.github.com` | 通 | 建仓库、建 commit、建 release |
| `uploads.github.com` | 通 | 上传 Release 附件 |
| `objects.githubusercontent.com` | 通 | 下载附件 |
| `github.com` | **不通** | git push / clone / fetch 全部失败 |

试过但没用的：`curl --resolve` 钉 IP（`20.27.177.113` 偶尔成功、随即超时）、
`ssh.github.com:443`、写 hosts 指向可用 IP（沙箱内没有管理员权限）、
本地 CONNECT 代理转发（能通的时间窗口太短）。

**结论：推送代码走 Git Data API，不用 `git push`。**

### 18.2 推送代码：`tools/push-via-api.py`

原理三步：① 一次请求建 tree（所有文件 base64 内嵌）② 建 commit（parent = 远端 `main`）
③ 更新 ref。

```bash
export GH_TOKEN=ghp_xxx          # 只放环境变量，不要落盘
python tools/push-via-api.py     # 默认仓库 litejokee/wallrotator
```

- 远端树与本地一致时**空转**，可以无脑重复执行
- 提交信息取本地 `git log -1` 的标题
- **限制**：远端只保留「快照式」提交，本地多条提交会被压成一条（单人项目够用）；
  因此本地 git 与远端会分叉，别在本地 `git pull`（本来也拉不动）
- **空仓库的坑**：`POST /git/trees` 在空仓库返回 `409 Git Repository is empty`，
  必须先 `PUT /contents/<path>` 建第一个文件初始化，之后脚本才能用

### 18.3 发 Release + 挂 APK

```bash
# 1) 建 release（tag 自动创建，指向 main）
POST https://api.github.com/repos/litejokee/wallrotator/releases
     {"tag_name":"v1.2.8","name":"...","body":"<markdown>","draft":false,"prerelease":false}

# 2) 传附件（注意域名是 uploads，不是 api）
POST https://uploads.github.com/repos/litejokee/wallrotator/releases/<id>/assets?name=wallrotator-1.2.8-release.apk
     Content-Type: application/vnd.android.package-archive   body=APK 二进制
```

2MB 二进制用 `curl --data-binary @file` 也行，用 python `urllib` 更稳（避免 shell 处理）。
Release 正文模板见 v1.2.7：问题 → 原因 → 修法 → 验证 → 安装说明，别整段贴 CHANGELOG。

### 18.4 token 与安全

- classic PAT，勾 `repo`，设过期时间，**用完即 revoke**
- 只经环境变量传递；`.gitignore` 已排除 `keystore.properties`、`*.jks`、`local.properties`、`*.apk`
- 签名口令不要写进任何随仓库分发的文件（历史版本出现过，已删）

### 18.5 v1.2.7 首发实况（参考）

| 项 | 值 |
|---|---|
| 仓库初始化 | `PUT contents/README.md` → commit `468a73a` |
| 全量快照 | 51 文件 → commit `a260fce` |
| Release | id `481604657`，tag `v1.2.7` |
| APK | 2,117,183 bytes，sha256 `1e6a206afa154afe5405435b2a90b01260ace7056daa50e83b0d0209b7d9a089` |

README 是逐条对着代码写的（设置页五个分组、权限表、构建步骤），改功能时记得同步它。

# 壁纸轮换 · WallRotator

一个轻量的 Android 壁纸轮换工具。选定一个本地文件夹，按间隔自动换壁纸，并从每张图里取主色，
让整个界面的强调色跟着壁纸一起变。

Kotlin + Jetpack Compose，单 Activity，手写依赖注入，无第三方 DI / 无网络请求 / 无广告 / 不收集任何数据。

- 包名 `com.litejokee.wallrotator` · 最低 Android 8.0（API 26）
- 作者 [litejokee](https://github.com/litejokee)

---

## 功能

**轮换**

- 从指定文件夹读取图片，按「定时间隔」自动更换
- 顺序轮换（按文件名）或随机抽取（不放回，收藏的图权重 ×3）
- 桌面壁纸、锁屏壁纸可分别开关
- 首页可手动「立即切换」、上滑预览大图、长按收藏

**触发时机**

- 解锁时切换：解锁屏幕后立即（或延迟若干毫秒）更换
- 亮屏时切换：亮屏即换（需常驻一条静默通知，Android 要求）
- 别的前台时暂停：检测到其他应用在前台时不换，回到桌面约 1 秒后继续
- 息屏超过一段时间后暂停，避免无意义唤醒

**外观**

- 界面强调色可手动指定色相 / 饱和度，也可跟随当前壁纸自动取色（长边采样到 96px 的直方图，
  失败时保留上一个颜色）
- 背景跟随壁纸并叠加可调遮罩
- 液态玻璃质感的卡片与按钮，深浅色均适配

**其他**

- 图片预览从缩略图原位放大、返回原位归位；双击以点击点为中心缩放
- 壁纸切换后系统会重建 Activity，本应用对此做了状态恢复处理，预览不会「闪没」

---

## 安装

从 [Releases](https://github.com/litejokee/wallrotator/releases) 下载最新的
`wallrotator-<版本>-release.apk`，在手机上安装即可（需要允许「安装未知来源应用」）。

首次使用需要授予以下权限，App 里都有对应入口：

| 权限 | 用途 | 不授予的后果 |
|---|---|---|
| 通知 | 亮屏触发需要一条常驻通知 | 亮屏触发不可用 |
| 使用情况访问 | 判断前台是不是别的应用 | 「别的前台时暂停」不可用 |
| 精确闹钟 | 定时轮换更准时 | 定时会被系统合并、不准 |
| 忽略电池优化 | 锁屏后不被系统冻结 | 后台轮换会停 |
| 自启动 | 开机后恢复轮换 | 重启手机后需手动打开一次 |

图片只从本机文件夹读取，全部处理在本地完成，App 不联网。

---

## 从源码构建

需要 JDK 17 与 Android SDK（compileSdk 37）。

```bash
./gradlew.bat assembleRelease      # 产物在 app/build/outputs/apk/release/
./gradlew.bat testDebugUnitTest    # 单元测试（轮换门禁的 6 个用例）
```

签名配置放在项目根目录的 `keystore.properties`（**已被 .gitignore 排除**，不随仓库分发），
内容形如：

```properties
storeFile=wallrotator.jks
storePassword=...
keyAlias=...
keyPassword=...
```

没有该文件时 release 变体使用调试签名，仅用于本地验证。

---

## 文档

- [DESIGN.md](DESIGN.md) — 架构、模块职责、关键实现取舍，以及每个已修 bug 的根因与修法。
  改动过这个项目的人（或未来的自己）先看它。
- [CHANGELOG.md](CHANGELOG.md) — 逐版本改动记录，只追加。
- [LICENSE](LICENSE) — 使用条款。

---

## 许可

个人原创作品。允许个人安装自用、原样分享安装包（须完整保留 `LICENSE`，
且不得删除或隐藏 App「设置 → 关于」中的开发者署名）。
完整条款见 [LICENSE](LICENSE)。

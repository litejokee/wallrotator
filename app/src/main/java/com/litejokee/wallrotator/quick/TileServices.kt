// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.quick

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.litejokee.wallrotator.R
import com.litejokee.wallrotator.data.Prefs
import com.litejokee.wallrotator.work.RotateEngine
import com.litejokee.wallrotator.work.RotationSwitch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 快捷设置磁贴：轮换总开关。
 *
 * 点击切换与首页开关走同一套 [RotationSwitch]（调度 + 待补清理 + 前台服务），
 * 不在磁贴里另写一份 —— 否则会出现「磁贴关了但服务还活着，壁纸继续换」。
 *
 * TileService 不是 LifecycleService，没有 lifecycleScope，所以自己建一个 scope，
 * 在 onDestroy 里取消。
 */
class RotationTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        scope.launch {
            updateTile(Prefs(applicationContext).getEnabledOnce())
        }
    }

    override fun onClick() {
        super.onClick()
        scope.launch {
            val app = applicationContext
            val prefs = Prefs(app)
            val next = !prefs.getEnabledOnce()
            withContext(Dispatchers.IO) { RotationSwitch.setEnabled(app, prefs, next) }
            updateTile(next)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun updateTile(enabled: Boolean) {
        val tile: Tile = qsTile ?: return
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_rotation)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = getString(if (enabled) R.string.tile_on else R.string.tile_off)
        }
        tile.updateTile()
    }
}

/**
 * 快捷设置磁贴：立即换一张。
 *
 * 走 RotateEngine 的 manual 分支（不看总开关，和首页按钮同语义），
 * 这样总开关关着也能用磁贴手动换。
 */
class NextWallpaperTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        scope.launch {
            val app = applicationContext
            val ok = withContext(Dispatchers.IO) {
                RotateEngine.rotate(app, force = true, manual = true)
            }
            Toast.makeText(
                app,
                app.getString(if (ok) R.string.tile_switched else R.string.tile_switch_failed),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun updateTile() {
        val tile: Tile = qsTile ?: return
        tile.state = Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_next)
        tile.updateTile()
    }
}

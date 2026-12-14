// Copyright (c) 2026 litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.data

import com.litejokee.wallrotator.data.RotateGate.Skip
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 门禁真值表。纯 JVM，不需要手机。
 *
 * 跑法：`./gradlew.bat testDebugUnitTest`
 *
 * 覆盖的核心场景是 v1.2.7 修的那个严重 bug：
 * **关掉「轮换」总开关后，解锁/亮屏仍会换壁纸**。判断本身没错，问题在于
 * 以前引擎根本不看总开关，各触发路径也没统一门禁。
 */
class RotateGateTest {

    private val folder = "content://com.android.externalstorage.documents/tree/primary%3APictures"

    @Test
    fun `总开关关闭时一律拦住（用户报的场景）`() {
        // 桌面、锁屏两个写入都开着，但总开关是关的 —— 必须拦住
        assertEquals(
            Skip.DISABLED,
            RotateGate.check(enabled = false, changeHome = true, changeLock = true, folderUri = folder)
        )
    }

    @Test
    fun `总开关字段缺失时按关闭处理`() {
        assertEquals(
            Skip.DISABLED,
            RotateGate.check(enabled = null, changeHome = true, changeLock = true, folderUri = folder)
        )
    }

    @Test
    fun `总开关优先于其它条件`() {
        // 没选文件夹 + 总开关关
        assertEquals(
            Skip.DISABLED,
            RotateGate.check(enabled = false, changeHome = true, changeLock = true, folderUri = null)
        )
        // 两个写入都关 + 总开关关
        assertEquals(
            Skip.DISABLED,
            RotateGate.check(enabled = false, changeHome = false, changeLock = false, folderUri = null)
        )
    }

    @Test
    fun `打开但没选文件夹`() {
        assertEquals(
            Skip.NO_FOLDER,
            RotateGate.check(enabled = true, changeHome = true, changeLock = true, folderUri = "")
        )
        assertEquals(
            Skip.NO_FOLDER,
            RotateGate.check(enabled = true, changeHome = true, changeLock = true, folderUri = null)
        )
    }

    @Test
    fun `两个写入目标都关时跳过（否则白扫文件夹并吃掉进度）`() {
        assertEquals(
            Skip.NO_TARGET,
            RotateGate.check(enabled = true, changeHome = false, changeLock = false, folderUri = folder)
        )
    }

    @Test
    fun `正常情况放行`() {
        assertEquals(
            null,
            RotateGate.check(enabled = true, changeHome = true, changeLock = true, folderUri = folder)
        )
        assertEquals(
            null,
            RotateGate.check(enabled = true, changeHome = true, changeLock = false, folderUri = folder)
        )
        assertEquals(
            null,
            RotateGate.check(enabled = true, changeHome = false, changeLock = true, folderUri = folder)
        )
    }
}

// Copyright (c) 2026 litejokee · https://github.com/litejokee
// 原创作品；转载或二次分发请保留本署名与 App「设置 → 关于」页的开发者信息。

package com.litejokee.wallrotator.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * 下载、验签、拉起系统安装器。
 *
 * 【为什么不静默安装】
 * 非 root 应用无法静默装包（`PackageInstaller` 也仍需用户确认）。
 * 这里只负责把 APK 备好、验好，然后交给系统安装器，用户点一下确认。
 *
 * 【验签是硬要求】
 * 更新通道如果不验签，等于谁都能推一个同包名的包进来。下载完必须先比对签名证书
 * 与本机安装的这份完全一致，不一致立刻删文件。这一步不能因为"麻烦"跳过。
 */
object ApkInstaller {

    private const val APK_MIME = "application/vnd.android.package-archive"

    fun cacheTarget(context: Context, versionName: String): File {
        val dir = File(context.cacheDir, "update").apply { mkdirs() }
        // 每次下载先清掉旧包，避免多个版本堆在 cache 里
        dir.listFiles()?.forEach { it.delete() }
        return File(dir, "wallrotator-$versionName.apk")
    }

    /**
     * 下载到本地。GitHub 的 release 下载会 302 到 objects.githubusercontent.com，
     * 必须手动跟随（HttpURLConnection 对跨主机的 302 并不总是自动跟）。
     */
    suspend fun download(
        url: String,
        target: File,
        onProgress: (Int) -> Unit
    ): File = withContext(Dispatchers.IO) {
        var current = url
        var hops = 0
        while (hops <= 5) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "WallRotator-Android")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                        ?: throw IllegalStateException("重定向缺少 Location")
                    current = location
                    hops++
                    continue
                }
                if (code != 200) throw IllegalStateException("HTTP $code")

                val total = conn.contentLengthLong
                conn.inputStream.use { input ->
                    target.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        var lastPct = -1
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (total > 0) {
                                val pct = (done * 100 / total).toInt().coerceIn(0, 100)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    onProgress(pct)
                                }
                            }
                        }
                    }
                }
                onProgress(100)
                return@withContext target
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("重定向过多")
    }

    /** 下载包的签名证书是否与本机这份完全一致（同时校验包名） */
    fun verifySignature(context: Context, apk: File): Boolean {
        if (!apk.isFile || apk.length() <= 0L) return false
        val pm = context.packageManager
        val flags = signatureFlags()

        val archive: PackageInfo = pm.getPackageArchiveInfo(apk.absolutePath, flags) ?: return false
        if (archive.packageName != context.packageName) return false

        val theirs = certSet(archive) ?: return false
        val mine = certSet(pm.getPackageInfo(context.packageName, flags)) ?: return false
        return mine.isNotEmpty() && mine == theirs
    }

    fun canInstall(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    /** 打开「允许安装未知应用」的系统设置页 */
    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    /** 交给系统安装器。需要 FileProvider 已声明 + 授予读权限 */
    fun install(context: Context, apk: File) {
        apk.setReadable(true, false)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk
        )
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, APK_MIME)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    @Suppress("DEPRECATION")
    private fun signatureFlags(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }

    @Suppress("DEPRECATION")
    private fun certSet(info: PackageInfo?): Set<String>? {
        info ?: return null
        val certs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
        } else {
            info.signatures
        } ?: return null
        if (certs.isEmpty()) return null
        return certs.mapTo(HashSet()) { sha256(it.toByteArray()) }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") {
            "%02x".format(it)
        }
}

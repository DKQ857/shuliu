package com.apichat.app.data

import android.content.Context
import org.json.JSONObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val url: String,
    val pageUrl: String,
    val notes: String,
    val mirrorUrl: String = ""
)

/**
 * 更新检查：优先读 Gitee 仓库里的 version.json，失败再试 GitHub。
 * 只做 HTTP 拉取，安装动作由界面层交给系统安装器。
 */
object UpdateChecker {

    private val manifestUrls = listOf(
        "https://gitee.com/authdkq/shuliu/raw/main/version.json",
        "https://raw.githubusercontent.com/DKQ857/shuliu/main/version.json"
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    fun check(): UpdateInfo? {
        val stamp = System.currentTimeMillis()
        manifestUrls.forEach { manifestUrl ->
            val info = runCatching {
                // Gitee / GitHub 的 raw 都有 CDN 缓存，必须带时间戳并禁用本地与中间缓存，
                // 否则发版后应用会一直读到旧的 version.json，检测不到新版本
                val request = Request.Builder()
                    .url("$manifestUrl?t=$stamp")
                    .addHeader("Accept", "application/json")
                    .addHeader("Cache-Control", "no-cache, no-store")
                    .addHeader("Pragma", "no-cache")
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val body = response.body?.string() ?: return@use null
                    val json = JSONObject(body)
                    UpdateInfo(
                        versionCode = json.optInt("versionCode"),
                        versionName = json.optString("versionName"),
                        url = json.optString("url"),
                        pageUrl = json.optString("pageUrl"),
                        notes = json.optString("notes"),
                        mirrorUrl = json.optString("giteeUrl")
                    )
                }
            }.getOrNull()
            if (info != null && info.versionCode > 0 && info.url.isNotBlank()) return info
        }
        return null
    }

    fun download(
        url: String,
        target: File,
        mirror: String = "",
        onProgress: (Long, Long) -> Unit
    ): File {
        var lastError: Exception? = null
        candidates(url, mirror).forEach { candidate ->
            try {
                if (target.exists()) target.delete()
                downloadOnce(candidate, target, onProgress)
                return target
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IOException("下载失败")
    }

    /** 下载顺序：Gitee 附件直链（国内最快）→ GitHub 镜像 → GitHub 直连 */
    private fun candidates(url: String, mirror: String): List<String> {
        val list = mutableListOf<String>()
        if (mirror.isNotBlank()) list += mirror
        if (url.contains("github.com/")) {
            list += "https://ghproxy.net/$url"
            list += "https://gh-proxy.com/$url"
        }
        list += url
        return list.distinct()
    }

    private fun downloadOnce(url: String, target: File, onProgress: (Long, Long) -> Unit) {
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val body = response.body ?: throw IOException("空响应")
            val total = body.contentLength()
            body.byteStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var read = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count <= 0) break
                        output.write(buffer, 0, count)
                        read += count
                        onProgress(read, total)
                    }
                }
            }
        }
        if (target.length() <= 0L) throw IOException("下载内容为空")
    }
}

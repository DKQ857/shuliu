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
    val notes: String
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
        manifestUrls.forEach { manifestUrl ->
            val info = runCatching {
                val request = Request.Builder()
                    .url(manifestUrl)
                    .addHeader("Accept", "application/json")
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
                        notes = json.optString("notes")
                    )
                }
            }.getOrNull()
            if (info != null && info.versionCode > 0 && info.url.isNotBlank()) return info
        }
        return null
    }

    fun download(url: String, target: File, onProgress: (Long, Long) -> Unit): File {
        var lastError: Exception? = null
        candidates(url).forEach { candidate ->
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

    /** GitHub 资源在部分网络下不可达，优先走镜像，最后回退直连 */
    private fun candidates(url: String): List<String> {
        if (!url.contains("github.com/")) return listOf(url)
        return listOf(
            "https://ghproxy.net/$url",
            "https://gh-proxy.com/$url",
            url
        )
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

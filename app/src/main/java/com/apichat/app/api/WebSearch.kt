package com.apichat.app.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 联网搜索：把一个搜索服务的结果整理成纯文本，作为工具结果交还给模型。
 * 目前支持博查（Bocha）与 Tavily 两家。
 */
object WebSearch {

    const val PROVIDER_BOCHA = "bocha"
    const val PROVIDER_TAVILY = "tavily"

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun search(provider: String, apiKey: String, query: String): String =
        withContext(Dispatchers.IO) {
            when (provider) {
                PROVIDER_TAVILY -> tavily(apiKey, query)
                else -> bocha(apiKey, query)
            }
        }

    private fun bocha(apiKey: String, query: String): String {
        val body = JSONObject().apply {
            put("query", query)
            put("summary", true)
            put("count", 5)
        }
        val request = Request.Builder()
            .url("https://api.bochaai.com/v1/web-search")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(body.toString().toRequestBody(jsonMediaType))
            .build()

        val json = execute(request, "博查")
        val code = json.optInt("code", 0)
        if (code != 0 && code != 200) {
            val message = json.optString("msg").ifBlank { json.optString("message") }
            throw IOException("博查搜索失败：${message.ifBlank { "错误码 $code" }}")
        }
        val pages = json.optJSONObject("data")
            ?.optJSONObject("webPages")
            ?.optJSONArray("value")
            ?: return "没有找到相关网页。"

        val builder = StringBuilder()
        for (i in 0 until pages.length()) {
            val page = pages.optJSONObject(i) ?: continue
            val title = page.optString("name").ifBlank { page.optString("title") }
            val url = page.optString("url")
            val summary = page.optString("summary").ifBlank { page.optString("snippet") }
                .replace(Regex("\\s+"), " ")
                .trim()
            if (title.isBlank() && summary.isBlank()) continue
            builder.append("【").append(title.ifBlank { url }).append("】\n")
            if (url.isNotBlank()) builder.append(url).append("\n")
            builder.append(summary.take(800)).append("\n\n")
            if (builder.length > 5000) break
        }
        return builder.toString().trim().ifBlank { "没有找到相关网页。" }
    }

    private fun tavily(apiKey: String, query: String): String {
        val body = JSONObject().apply {
            put("api_key", apiKey)
            put("query", query)
            put("max_results", 5)
            put("include_answer", true)
            put("search_depth", "basic")
        }
        val request = Request.Builder()
            .url("https://api.tavily.com/search")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(body.toString().toRequestBody(jsonMediaType))
            .build()

        val json = execute(request, "Tavily")
        val builder = StringBuilder()
        val answer = json.optString("answer").trim()
        if (answer.isNotBlank()) builder.append("搜索结果摘要：").append(answer).append("\n\n")

        val results = json.optJSONArray("results")
        if (results != null) {
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val title = item.optString("title")
                val url = item.optString("url")
                val content = item.optString("content")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                if (title.isBlank() && content.isBlank()) continue
                builder.append("【").append(title.ifBlank { url }).append("】\n")
                if (url.isNotBlank()) builder.append(url).append("\n")
                builder.append(content.take(800)).append("\n\n")
                if (builder.length > 5000) break
            }
        }
        return builder.toString().trim().ifBlank { "没有找到相关网页。" }
    }

    private fun execute(request: Request, name: String): JSONObject {
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val detail = text.replace(Regex("\\s+"), " ").take(160)
                val hint = when (response.code) {
                    401, 403 -> "Key 无效、没开通或余额为 0"
                    429 -> "调用太频繁或额度用尽"
                    else -> "服务端拒绝了请求"
                }
                throw IOException("$name 搜索失败（HTTP ${response.code}，$hint）${if (detail.isBlank()) "" else "：$detail"}")
            }
            return runCatching { JSONObject(text) }
                .getOrElse { throw IOException("$name 返回了无法解析的内容") }
        }
    }
}

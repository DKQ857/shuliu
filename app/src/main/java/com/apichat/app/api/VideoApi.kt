package com.apichat.app.api

import com.apichat.app.data.Provider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

sealed interface VideoEvent {
    /** 任务创建成功，拿到 taskId */
    data class Submitted(val taskId: String) : VideoEvent

    /** 仍在排队或生成中 */
    data class Progress(val status: String) : VideoEvent

    /** 生成完成，拿到视频地址 */
    data class Done(val videoUrl: String) : VideoEvent

    data class Failed(val message: String) : VideoEvent
}

data class VideoRequest(
    val model: String,
    val prompt: String,
    val durationSeconds: Int = 5,
    val ratio: String = "16:9",
    val resolution: String = "720p",
    val size: String = "1280*720"
)

private enum class TaskKind { RUNNING, DONE, FAILED }

private data class TaskState(
    val kind: TaskKind,
    val status: String = "",
    val videoUrl: String = "",
    val message: String = ""
)

/**
 * 文生视频统一入口，支持：
 * - 火山引擎方舟 Seedance（异步任务 + 轮询）
 * - 阿里云百炼通义万相（DashScope 异步任务 + 轮询）
 */
object VideoApi {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private const val POLL_INTERVAL_MS = 4_000L
    private const val MAX_WAIT_MS = 15 * 60 * 1000L

    fun generate(provider: Provider, request: VideoRequest): Flow<VideoEvent> = flow {
        val taskId = when (provider.protocol) {
            Provider.PROTOCOL_WANX_VIDEO -> createWanxTask(provider, request)
            else -> createVolcTask(provider, request)
        }
        emit(VideoEvent.Submitted(taskId))

        val startedAt = System.currentTimeMillis()
        while (currentCoroutineContext().isActive) {
            delay(POLL_INTERVAL_MS)
            if (System.currentTimeMillis() - startedAt > MAX_WAIT_MS) {
                emit(VideoEvent.Failed("视频生成超时（已等待 15 分钟），请稍后在历史记录里重试"))
                return@flow
            }
            val state = when (provider.protocol) {
                Provider.PROTOCOL_WANX_VIDEO -> queryWanx(provider, taskId)
                else -> queryVolc(provider, taskId)
            }
            when (state.kind) {
                TaskKind.RUNNING -> emit(VideoEvent.Progress(state.status))
                TaskKind.DONE -> {
                    if (state.videoUrl.isBlank()) {
                        emit(VideoEvent.Failed("任务已完成，但服务端没有返回视频地址"))
                    } else {
                        emit(VideoEvent.Done(state.videoUrl))
                    }
                    return@flow
                }
                TaskKind.FAILED -> {
                    emit(
                        VideoEvent.Failed(
                            state.message.ifBlank { "视频生成失败（${state.status.ifBlank { "未知状态" }}）" }
                        )
                    )
                    return@flow
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    // ------------------------------------------------------------ 火山方舟

    private fun createVolcTask(provider: Provider, request: VideoRequest): String {
        val payload = JSONObject().apply {
            put("model", request.model)
            put(
                "content",
                JSONArray().put(JSONObject().put("type", "text").put("text", request.prompt))
            )
            put("resolution", request.resolution)
            put("ratio", request.ratio)
            put("duration", request.durationSeconds)
            put("watermark", false)
        }
        val httpRequest = Request.Builder()
            .url(joinUrl(provider.baseUrl, "contents/generations/tasks"))
            .addHeader("Authorization", "Bearer ${provider.apiKey}")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        execute(httpRequest).use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException(httpError(resp.code, body))
            val json = parseJson(body)
            json.optJSONObject("error")?.let { throw IOException(errorMessage(it)) }
            val id = json.optString("id").ifBlank { json.optString("task_id") }
            if (id.isBlank()) throw IOException("未获取到任务 ID：${body.take(160)}")
            return id
        }
    }

    private fun queryVolc(provider: Provider, taskId: String): TaskState {
        val httpRequest = Request.Builder()
            .url(joinUrl(provider.baseUrl, "contents/generations/tasks/$taskId"))
            .addHeader("Authorization", "Bearer ${provider.apiKey}")
            .get()
            .build()

        execute(httpRequest).use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException(httpError(resp.code, body))
            val json = parseJson(body)
            val status = json.optString("status").lowercase()
            return when (status) {
                "succeeded" -> TaskState(TaskKind.DONE, status, videoUrl = volcVideoUrl(json))
                "failed", "cancelled", "canceled", "expired" -> TaskState(
                    kind = TaskKind.FAILED,
                    status = status,
                    message = json.optJSONObject("error")?.let { errorMessage(it) }.orEmpty()
                )
                else -> TaskState(TaskKind.RUNNING, status.ifBlank { "queued" })
            }
        }
    }

    private fun volcVideoUrl(json: JSONObject): String {
        json.optString("video_url").takeIf { it.isNotBlank() }?.let { return it }
        json.optJSONObject("content")?.optString("video_url")?.takeIf { it.isNotBlank() }?.let { return it }
        val array = json.optJSONArray("content")
        if (array != null) {
            for (i in 0 until array.length()) {
                val url = array.optJSONObject(i)?.optString("video_url").orEmpty()
                if (url.isNotBlank()) return url
            }
        }
        return ""
    }

    // ------------------------------------------------------------ 通义万相

    private fun createWanxTask(provider: Provider, request: VideoRequest): String {
        val payload = JSONObject().apply {
            put("model", request.model)
            put("input", JSONObject().put("prompt", request.prompt))
            put("parameters", JSONObject().apply {
                put("size", request.size)
                put("duration", request.durationSeconds)
                put("prompt_extend", true)
            })
        }
        val httpRequest = Request.Builder()
            .url(joinUrl(provider.baseUrl, "services/aigc/video-generation/video-synthesis"))
            .addHeader("Authorization", "Bearer ${provider.apiKey}")
            .addHeader("X-DashScope-Async", "enable")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        execute(httpRequest).use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException(httpError(resp.code, body))
            val json = parseJson(body)
            val output = json.optJSONObject("output")
            val id = output?.optString("task_id").orEmpty()
            if (id.isBlank()) {
                val message = output?.optString("message").orEmpty().ifBlank {
                    json.optString("message").ifBlank { body.take(160) }
                }
                throw IOException(message.ifBlank { "未获取到任务 ID" })
            }
            return id
        }
    }

    private fun queryWanx(provider: Provider, taskId: String): TaskState {
        val httpRequest = Request.Builder()
            .url(joinUrl(provider.baseUrl, "tasks/$taskId"))
            .addHeader("Authorization", "Bearer ${provider.apiKey}")
            .get()
            .build()

        execute(httpRequest).use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException(httpError(resp.code, body))
            val json = parseJson(body)
            val output = json.optJSONObject("output")
            val status = output?.optString("task_status").orEmpty().uppercase()
            return when (status) {
                "SUCCEEDED" -> TaskState(
                    TaskKind.DONE,
                    status,
                    videoUrl = output?.optString("video_url").orEmpty()
                )
                "FAILED", "CANCELED", "CANCELLED", "UNKNOWN" -> TaskState(
                    kind = TaskKind.FAILED,
                    status = status,
                    message = output?.optString("message").orEmpty()
                )
                else -> TaskState(TaskKind.RUNNING, status.ifBlank { "PENDING" })
            }
        }
    }

    // ------------------------------------------------------------ 工具方法

    private fun execute(request: Request) = try {
        client.newCall(request).execute()
    } catch (e: UnknownHostException) {
        throw IOException("网络连接失败，请检查网络设置")
    } catch (e: SocketTimeoutException) {
        throw IOException("请求超时，请稍后重试")
    } catch (e: SSLException) {
        throw IOException("安全连接失败：${e.message ?: "证书异常"}")
    }

    private fun parseJson(body: String): JSONObject =
        try {
            JSONObject(body)
        } catch (_: Exception) {
            throw IOException("服务端返回了无法解析的内容：${body.take(120)}")
        }

    private fun errorMessage(error: JSONObject): String {
        val message = error.optString("message")
        val code = error.optString("code")
        val type = error.optString("type")
        return message.ifBlank { code.ifBlank { type.ifBlank { "服务端返回错误" } } }
    }

    private fun httpError(code: Int, body: String): String {
        val parsed = runCatching {
            val json = JSONObject(body)
            json.optJSONObject("error")?.let { errorMessage(it) }
                ?: json.optJSONObject("output")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: json.optString("message").takeIf { it.isNotBlank() }
                ?: json.optString("code").takeIf { it.isNotBlank() }
        }.getOrNull()
        return parsed?.takeIf { it.isNotBlank() } ?: "请求失败（HTTP $code）"
    }

    private fun joinUrl(base: String, path: String): String =
        base.trimEnd('/') + "/" + path.trimStart('/')
}

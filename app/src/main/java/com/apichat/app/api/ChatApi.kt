package com.apichat.app.api

import com.apichat.app.data.Provider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

data class ApiImage(val mime: String, val base64: String)

/** 音频输入：OpenAI 兼容协议用 input_audio 段落 */
data class ApiAudio(val mime: String, val base64: String)

/** 原生视频输入：OpenAI 兼容协议用 video_url 段落（仅部分供应商/模型支持） */
data class ApiVideo(val mime: String, val base64: String)

data class ApiMessage(
    val role: String,
    val content: String,
    val images: List<ApiImage> = emptyList(),
    val audios: List<ApiAudio> = emptyList(),
    val videos: List<ApiVideo> = emptyList()
)

/** 提供给模型的工具定义，parameters 为 JSON Schema */
data class ApiTool(
    val name: String,
    val description: String,
    val parameters: JSONObject
)

/** 模型发起的一次工具调用 */
data class ApiToolCall(
    val name: String,
    val arguments: String
)

data class ChatParams(
    val model: String,
    val messages: List<ApiMessage>,
    val systemPrompt: String = "",
    val temperature: Float = 0.7f,
    val maxTokens: Int = 2048,
    val reasoningEffort: String = "",
    /** 速度档位：非空时按 service_tier 发送，Fast 传 priority */
    val serviceTier: String = "",
    /** 显式关闭火山方舟豆包等推理模型的深度思考，避免思考占满输出额度 */
    val disableThinking: Boolean = false,
    /** 允许模型调用的工具；为空表示不启用工具调用 */
    val tools: List<ApiTool> = emptyList(),
    /** 执行工具调用，返回给模型的工具结果文本 */
    val executeTool: (suspend (ApiToolCall) -> String)? = null
)

sealed interface StreamEvent {
    data class Delta(val text: String) : StreamEvent
    data class Reasoning(val text: String) : StreamEvent
    data class Status(val text: String) : StreamEvent
    data class Failed(val message: String, val retryable: Boolean = false) : StreamEvent
    data object Completed : StreamEvent
}

/**
 * 统一的流式聊天请求入口，支持 OpenAI 兼容协议与 Anthropic 协议。
 * 当提供 tools + executeTool 时，会自动处理「模型请求工具 → 本地执行 → 继续对话」的多轮流程。
 */
object ChatApi {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .writeTimeout(180, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    /** 一次回答中最多允许的连续工具调用轮数，避免模型反复搜索 */
    private const val MAX_TOOL_ROUNDS = 3

    private class ToolCallBuilder {
        var id: String = ""
        var name: String = ""
        val arguments = StringBuilder()
    }

    private class RoundState {
        var failed = false
        var finishReason = ""
        val toolCalls = sortedMapOf<Int, ToolCallBuilder>()

        val calls: List<ToolCallBuilder>
            get() = toolCalls.values.filter { it.name.isNotBlank() }
    }

    fun stream(provider: Provider, params: ChatParams): Flow<StreamEvent> =
        when (provider.protocol) {
            Provider.PROTOCOL_ANTHROPIC -> anthropicStream(provider, params)
            Provider.PROTOCOL_RESPONSES -> responsesStream(provider, params)
            else -> openAiStream(provider, params)
        }

    /** 拉取 OpenAI 兼容接口的模型列表，失败抛出异常 */
    suspend fun fetchModels(baseUrl: String, apiKey: String): List<String> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(joinUrl(baseUrl, "models"))
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Accept", "application/json")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val data = JSONObject(body).optJSONArray("data") ?: JSONArray()
            val ids = LinkedHashSet<String>()
            for (i in 0 until data.length()) {
                val id = data.optJSONObject(i)?.optString("id").orEmpty()
                if (id.isNotBlank()) ids.add(id)
            }
            ids.sorted()
        }
    }

    // ---------------------------------------------------------------- OpenAI

    private fun openAiStream(provider: Provider, params: ChatParams): Flow<StreamEvent> = flow {
        val messages = buildOpenAiMessages(params)
        var rounds = 0
        while (true) {
            val state = RoundState()
            val roundText = StringBuilder()
            openAiRound(provider, params, messages, state).collect { event ->
                when (event) {
                    is StreamEvent.Delta -> {
                        roundText.append(event.text)
                        emit(event)
                    }
                    is StreamEvent.Reasoning -> emit(event)
                    is StreamEvent.Failed -> {
                        state.failed = true
                        emit(event)
                    }
                    is StreamEvent.Status -> emit(event)
                    StreamEvent.Completed -> Unit
                }
            }
            if (state.failed) return@flow

            val calls = state.calls
            val executor = params.executeTool
            if (calls.isEmpty() || executor == null || rounds >= MAX_TOOL_ROUNDS) break

            val ids = calls.mapIndexed { index, call ->
                call.id.ifBlank { "call_${System.currentTimeMillis()}_$index" }.also { call.id = it }
            }
            messages.put(JSONObject().apply {
                put("role", "assistant")
                put("content", if (roundText.isBlank()) JSONObject.NULL else roundText.toString())
                put("tool_calls", JSONArray().apply {
                    calls.forEachIndexed { index, call ->
                        put(JSONObject().apply {
                            put("id", ids[index])
                            put("type", "function")
                            put("function", JSONObject()
                                .put("name", call.name)
                                .put("arguments", call.arguments.toString().ifBlank { "{}" }))
                        })
                    }
                })
            })

            calls.forEachIndexed { index, call ->
                val argsText = call.arguments.toString()
                val query = runCatching { JSONObject(argsText).optString("query") }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: argsText
                emit(StreamEvent.Status("正在联网搜索：$query"))
                val result = try {
                    executor(ApiToolCall(call.name, argsText))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    "搜索失败：${e.message ?: "未知错误"}"
                }
                messages.put(JSONObject().apply {
                    put("role", "tool")
                    put("tool_call_id", ids[index])
                    put("content", result)
                })
            }
            rounds++
        }
        emit(StreamEvent.Completed)
    }.flowOn(Dispatchers.IO)

    private fun buildOpenAiMessages(params: ChatParams): JSONArray = JSONArray().apply {
        if (params.systemPrompt.isNotBlank()) {
            put(JSONObject().put("role", "system").put("content", params.systemPrompt))
        }
        params.messages.forEach { message ->
            val content: Any = if (
                message.images.isEmpty() && message.audios.isEmpty() && message.videos.isEmpty()
            ) {
                message.content
            } else {
                JSONArray().apply {
                    if (message.content.isNotBlank()) {
                        put(JSONObject().put("type", "text").put("text", message.content))
                    }
                    message.images.forEach { image ->
                        put(
                            JSONObject()
                                .put("type", "image_url")
                                .put(
                                    "image_url",
                                    JSONObject().put(
                                        "url",
                                        "data:${image.mime};base64,${image.base64}"
                                    )
                                )
                        )
                    }
                    message.audios.forEach { audio ->
                        put(
                            JSONObject()
                                .put("type", "input_audio")
                                .put(
                                    "input_audio",
                                    JSONObject()
                                        .put("data", audio.base64)
                                        .put("format", audioFormat(audio.mime))
                                )
                        )
                    }
                    message.videos.forEach { video ->
                        put(
                            JSONObject()
                                .put("type", "video_url")
                                .put(
                                    "video_url",
                                    JSONObject().put(
                                        "url",
                                        "data:${video.mime};base64,${video.base64}"
                                    )
                                )
                        )
                    }
                }
            }
            put(JSONObject().put("role", message.role).put("content", content))
        }
    }

    /** input_audio 只认 wav / mp3 两种格式，其他按 mp3 兜底 */
    private fun audioFormat(mime: String): String =
        if (mime.contains("wav", ignoreCase = true) || mime.contains("wave", ignoreCase = true)) {
            "wav"
        } else {
            "mp3"
        }

    private fun openAiRound(
        provider: Provider,
        params: ChatParams,
        messages: JSONArray,
        state: RoundState
    ): Flow<StreamEvent> = callbackFlow {
        val payload = JSONObject().apply {
            put("model", params.model)
            put("stream", true)
            put("temperature", params.temperature.toDouble())
            put("max_tokens", params.maxTokens)
            if (params.reasoningEffort.isNotBlank()) {
                put("reasoning_effort", params.reasoningEffort)
            }
            if (params.serviceTier.isNotBlank()) {
                put("service_tier", params.serviceTier)
            }
            if (params.disableThinking && provider.baseUrl.contains("volces", ignoreCase = true)) {
                put("thinking", JSONObject().put("type", "disabled"))
            }
            put("messages", messages)
            if (params.tools.isNotEmpty() && params.executeTool != null) {
                put("tools", JSONArray().apply {
                    params.tools.forEach { tool ->
                        put(JSONObject().apply {
                            put("type", "function")
                            put("function", JSONObject().apply {
                                put("name", tool.name)
                                put("description", tool.description)
                                put("parameters", tool.parameters)
                            })
                        })
                    }
                })
                put("tool_choice", "auto")
            }
        }

        val request = Request.Builder()
            .url(joinUrl(provider.baseUrl, "chat/completions"))
            .addHeader("Authorization", "Bearer ${provider.apiKey}")
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val call = client.newCall(request)
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!call.isCanceled()) trySend(StreamEvent.Failed(describeNetworkError(e), retryable = true))
                close()
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { resp ->
                    if (!resp.isSuccessful) {
                        trySend(StreamEvent.Failed(
                            httpError(resp.code, resp.body?.string().orEmpty()),
                            retryable = resp.code == 408 || resp.code == 429 || resp.code >= 500
                        ))
                        close()
                        return
                    }
                    val source = resp.body?.source()
                    if (source == null) {
                        trySend(StreamEvent.Failed("服务端返回了空响应", retryable = true))
                        close()
                        return
                    }
                    try {
                        while (!source.exhausted()) {
                            val line = source.readUtf8Line() ?: break
                            if (!line.startsWith("data:")) continue
                            val data = line.removePrefix("data:").trim()
                            if (data.isEmpty()) continue
                            if (data == "[DONE]") break
                            parseOpenAiChunk(data, state).forEach { trySend(it) }
                        }
                        trySend(StreamEvent.Completed)
                    } catch (e: Exception) {
                        if (!call.isCanceled()) trySend(StreamEvent.Failed(describeNetworkError(e), retryable = true))
                    } finally {
                        close()
                    }
                }
            }
        })

        awaitClose { call.cancel() }
    }.flowOn(Dispatchers.IO)

    private fun parseOpenAiChunk(data: String, state: RoundState): List<StreamEvent> {
        return try {
            val json = JSONObject(data)
            json.optJSONObject("error")?.let {
                return listOf(StreamEvent.Failed(openAiErrorMessage(it)))
            }
            val choices = json.optJSONArray("choices") ?: return emptyList()
            if (choices.length() == 0) return emptyList()
            val choice = choices.optJSONObject(0) ?: return emptyList()
            val delta = choice.optJSONObject("delta")
            val events = mutableListOf<StreamEvent>()
            if (delta != null) {
                val reasoning = stringOf(delta, "reasoning_content").ifBlank {
                    stringOf(delta, "reasoning")
                }
                if (reasoning.isNotEmpty()) events += StreamEvent.Reasoning(reasoning)
                val content = stringOf(delta, "content")
                if (content.isNotEmpty()) events += StreamEvent.Delta(content)

                delta.optJSONArray("tool_calls")?.let { array ->
                    for (i in 0 until array.length()) {
                        val item = array.optJSONObject(i) ?: continue
                        val index = item.optInt("index", i)
                        val builder = state.toolCalls.getOrPut(index) { ToolCallBuilder() }
                        val id = stringOf(item, "id")
                        if (id.isNotBlank()) builder.id = id
                        val function = item.optJSONObject("function")
                        if (function != null) {
                            val name = stringOf(function, "name")
                            if (name.isNotBlank()) builder.name = name
                            val arguments = stringOf(function, "arguments")
                            if (arguments.isNotEmpty()) builder.arguments.append(arguments)
                        }
                    }
                }
            }
            val finish = stringOf(choice, "finish_reason")
            if (finish.isNotBlank()) state.finishReason = finish
            if (finish == "length") {
                events += StreamEvent.Failed("输出额度已用完，回答被截断；请调大最大输出 tokens 或降低推理等级")
            }
            events
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun openAiErrorMessage(error: JSONObject): String {
        val message = stringOf(error, "message")
        val type = stringOf(error, "type")
        return when {
            message.isNotBlank() -> message
            type.isNotBlank() -> type
            else -> "服务端返回错误"
        }
    }

    // ------------------------------------------------------------- Responses API

    /**
     * OpenAI Responses API 通道：
     * - 音频走 input_audio（先传 Files 拿 file_id，比塞 base64 稳）
     * - 视频走 video_read 工具 + input_video_reference（这是 GPT-6.3 唯一的视频入口）
     * - 图片仍然 input_image（可直接 data URL）
     * - 工具调用用 function_call / function_call_output 回填
     */
    private class ResponsesCall {
        var itemId: String = ""
        var callId: String = ""
        var name: String = ""
        val arguments = StringBuilder()
    }

    private class ResponsesState {
        var failed = false
        val calls = mutableListOf<ResponsesCall>()
        val byItem = mutableMapOf<String, ResponsesCall>()
    }

    /** 已上传文件的 file_id 缓存，key 为内容摘要，避免同一张图/同一段音视频反复上传 */
    private val uploadedFiles = HashMap<String, String>()

    private fun responsesStream(provider: Provider, params: ChatParams): Flow<StreamEvent> =
        flow {
            val uploadErrors = mutableListOf<String>()
            val input = buildResponsesInput(provider, params, uploadErrors)
            val hasVideo = params.messages.any { it.videos.isNotEmpty() }
            // 素材没传上去（多为中转未开放 /files）：直接报出真实原因，交给上层回退关键帧
            if (uploadErrors.isNotEmpty()) {
                emit(StreamEvent.Failed(uploadErrors.first()))
                return@flow
            }
            var rounds = 0
            while (true) {
                val state = ResponsesState()
                val roundText = StringBuilder()
                responsesRound(provider, params, input, hasVideo, state).collect { event ->
                    when (event) {
                        is StreamEvent.Delta -> {
                            roundText.append(event.text)
                            emit(event)
                        }
                        is StreamEvent.Reasoning -> emit(event)
                        is StreamEvent.Failed -> {
                            state.failed = true
                            emit(event)
                        }
                        is StreamEvent.Status -> emit(event)
                        StreamEvent.Completed -> Unit
                    }
                }
                if (state.failed) return@flow

                val calls = state.calls.filter { it.name.isNotBlank() }
                val executor = params.executeTool
                if (calls.isEmpty() || executor == null || rounds >= MAX_TOOL_ROUNDS) break

                if (roundText.isNotBlank()) {
                    input.put(
                        JSONObject().put("role", "assistant").put("content", roundText.toString())
                    )
                }
                calls.forEachIndexed { index, call ->
                    val callId = call.callId.ifBlank { "call_${System.currentTimeMillis()}_$index" }
                    call.callId = callId
                    input.put(
                        JSONObject().apply {
                            put("type", "function_call")
                            put("call_id", callId)
                            put("name", call.name)
                            put("arguments", call.arguments.toString())
                        }
                    )
                }
                calls.forEach { call ->
                    val argsText = call.arguments.toString()
                    val query = runCatching { JSONObject(argsText).optString("query") }
                        .getOrNull()
                        ?.takeIf { it.isNotBlank() }
                    emit(
                        StreamEvent.Status(
                            if (query != null) "正在联网搜索：$query" else "正在执行 ${call.name}"
                        )
                    )
                    val result = try {
                        executor(ApiToolCall(call.name, argsText))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        "工具执行失败：${e.message ?: "未知错误"}"
                    }
                    input.put(
                        JSONObject().apply {
                            put("type", "function_call_output")
                            put("call_id", call.callId)
                            put("output", result)
                        }
                    )
                }
                rounds++
            }
            emit(StreamEvent.Completed)
        }.flowOn(Dispatchers.IO)

    private suspend fun buildResponsesInput(
        provider: Provider,
        params: ChatParams,
        errors: MutableList<String> = mutableListOf()
    ): JSONArray {
        val input = JSONArray()
        params.messages.forEach { message ->
            if (message.role == "assistant") {
                if (message.content.isNotBlank()) {
                    input.put(JSONObject().put("role", "assistant").put("content", message.content))
                }
                return@forEach
            }

            val content = JSONArray()
            if (message.content.isNotBlank()) {
                content.put(JSONObject().put("type", "input_text").put("text", message.content))
            }
            message.images.forEach { image ->
                content.put(
                    JSONObject()
                        .put("type", "input_image")
                        .put("image_url", "data:${image.mime};base64,${image.base64}")
                )
            }
            message.audios.forEach { audio ->
                val fileId = runCatching {
                    uploadToFiles(provider, audio.base64, fileNameFor(audio.mime, "mp3"))
                }.onFailure { errors += "音频上传失败：${it.message}" }.getOrNull()
                if (fileId != null) {
                    content.put(
                        JSONObject().put("type", "input_audio").put("file_id", fileId)
                    )
                }
            }
            message.videos.forEach { video ->
                val fileId = runCatching {
                    uploadToFiles(provider, video.base64, fileNameFor(video.mime, "mp4"))
                }.onFailure { errors += "视频上传失败：${it.message}" }.getOrNull()
                if (fileId != null) {
                    content.put(
                        JSONObject().apply {
                            put("type", "input_video_reference")
                            put("execution", "server")
                            put("file_id", fileId)
                        }
                    )
                }
            }
            if (content.length() > 0) {
                input.put(JSONObject().put("role", "user").put("content", content))
            }
        }
        return input
    }

    private fun fileNameFor(mime: String, fallbackExt: String): String {
        val ext = when {
            mime.contains("mpeg", true) || mime.contains("mp3", true) -> "mp3"
            mime.contains("wav", true) -> "wav"
            mime.contains("m4a", true) || mime.contains("mp4a", true) -> "m4a"
            mime.contains("webm", true) -> "webm"
            mime.contains("ogg", true) -> "ogg"
            mime.contains("quicktime", true) || mime.contains("mov", true) -> "mov"
            mime.contains("mp4", true) -> "mp4"
            mime.contains("png", true) -> "png"
            mime.contains("jpeg", true) || mime.contains("jpg", true) -> "jpg"
            else -> fallbackExt
        }
        return "upload.$ext"
    }

    /** 上传 base64 内容到 /files（purpose=user_data），返回 file_id */
    private fun uploadToFiles(
        provider: Provider,
        base64: String,
        fileName: String
    ): String? {
        val bytes = android.util.Base64.decode(base64, android.util.Base64.DEFAULT)
        val key = "${provider.baseUrl}|$fileName|${bytes.size}|${bytes.contentHashCode()}"
        uploadedFiles[key]?.let { return it }

        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("purpose", "user_data")
            .addFormDataPart(
                "file",
                fileName,
                bytes.toRequestBody("application/octet-stream".toMediaType())
            )
            .build()
        val request = Request.Builder()
            .url(joinUrl(provider.baseUrl, "files"))
            .addHeader("Authorization", "Bearer ${provider.apiKey}")
            .post(body)
            .build()
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("上传失败 HTTP ${response.code}：${text.take(200)}")
            }
            val id = JSONObject(text).optString("id")
            if (id.isBlank()) throw IOException("上传没有返回 file_id")
            uploadedFiles[key] = id
            return id
        }
    }

    private fun responsesRound(
        provider: Provider,
        params: ChatParams,
        input: JSONArray,
        hasVideo: Boolean,
        state: ResponsesState
    ): Flow<StreamEvent> = callbackFlow {
        val payload = JSONObject().apply {
            put("model", params.model)
            put("stream", true)
            // 不落服务端存储，纯客户端会话
            put("store", false)
            if (params.systemPrompt.isNotBlank()) put("instructions", params.systemPrompt)
            if (params.maxTokens > 0) put("max_output_tokens", params.maxTokens)
            if (params.reasoningEffort.isNotBlank()) {
                put("reasoning", JSONObject().put("effort", params.reasoningEffort))
            }
            if (params.serviceTier.isNotBlank()) put("service_tier", params.serviceTier)
            put("input", input)

            val tools = JSONArray()
            if (hasVideo) {
                tools.put(
                    JSONObject().put("type", "video_read").put("execution", "server")
                )
            }
            if (params.tools.isNotEmpty() && params.executeTool != null) {
                params.tools.forEach { tool ->
                    tools.put(
                        JSONObject().apply {
                            put("type", "function")
                            put("name", tool.name)
                            put("description", tool.description)
                            put("parameters", tool.parameters)
                        }
                    )
                }
            }
            if (tools.length() > 0) put("tools", tools)
        }

        val request = Request.Builder()
            .url(joinUrl(provider.baseUrl, "responses"))
            .addHeader("Authorization", "Bearer ${provider.apiKey}")
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val call = client.newCall(request)
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!call.isCanceled()) {
                    trySend(StreamEvent.Failed(describeNetworkError(e), retryable = true))
                }
                close()
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { resp ->
                    if (!resp.isSuccessful) {
                        trySend(
                            StreamEvent.Failed(
                                httpError(resp.code, resp.body?.string().orEmpty()),
                                retryable = resp.code == 408 || resp.code == 429 || resp.code >= 500
                            )
                        )
                        close()
                        return
                    }
                    val source = resp.body?.source()
                    if (source == null) {
                        trySend(StreamEvent.Failed("服务端返回了空响应", retryable = true))
                        close()
                        return
                    }
                    try {
                        while (!source.exhausted()) {
                            val line = source.readUtf8Line() ?: break
                            if (!line.startsWith("data:")) continue
                            val data = line.removePrefix("data:").trim()
                            if (data.isEmpty() || data == "[DONE]") continue
                            parseResponsesChunk(data, state).forEach { trySend(it) }
                        }
                        trySend(StreamEvent.Completed)
                    } catch (e: Exception) {
                        if (!call.isCanceled()) {
                            trySend(StreamEvent.Failed(describeNetworkError(e), retryable = true))
                        }
                    } finally {
                        close()
                    }
                }
            }
        })

        awaitClose { call.cancel() }
    }.flowOn(Dispatchers.IO)

    private fun parseResponsesChunk(data: String, state: ResponsesState): List<StreamEvent> {
        val json = runCatching { JSONObject(data) }.getOrNull() ?: return emptyList()
        val events = mutableListOf<StreamEvent>()
        when (json.optString("type")) {
            "response.output_text.delta" -> {
                val delta = json.optString("delta")
                if (delta.isNotEmpty()) events += StreamEvent.Delta(delta)
            }

            "response.reasoning_summary_text.delta",
            "response.reasoning_text.delta" -> {
                val delta = json.optString("delta")
                if (delta.isNotEmpty()) events += StreamEvent.Reasoning(delta)
            }

            "response.output_item.added" -> {
                val item = json.optJSONObject("item") ?: return emptyList()
                if (item.optString("type") == "function_call") {
                    val call = ResponsesCall().apply {
                        itemId = item.optString("id")
                        callId = item.optString("call_id")
                        name = item.optString("name")
                    }
                    state.calls += call
                    if (call.itemId.isNotBlank()) state.byItem[call.itemId] = call
                }
            }

            "response.function_call_arguments.delta" -> {
                val call = state.byItem[json.optString("item_id")] ?: return emptyList()
                val delta = json.optString("delta")
                if (delta.isNotEmpty()) call.arguments.append(delta)
            }

            "response.output_item.done" -> {
                val item = json.optJSONObject("item") ?: return emptyList()
                if (item.optString("type") == "function_call") {
                    val call = state.byItem[item.optString("id")]
                    if (call != null) {
                        if (item.optString("call_id").isNotBlank()) call.callId = item.optString("call_id")
                        if (item.optString("name").isNotBlank()) call.name = item.optString("name")
                        val args = item.optString("arguments")
                        if (args.isNotBlank()) {
                            call.arguments.setLength(0)
                            call.arguments.append(args)
                        }
                    }
                }
            }

            "response.incomplete" -> {
                val reason = json.optJSONObject("response")
                    ?.optJSONObject("incomplete_details")
                    ?.optString("reason")
                    .orEmpty()
                events += StreamEvent.Failed(
                    if (reason.contains("max_output", true) || reason.contains("token", true)) {
                        "输出额度已用完，回答被截断；请调大最大输出 tokens 或降低推理等级"
                    } else {
                        "回答未完成（$reason）"
                    }
                )
            }

            "response.failed" -> {
                val error = json.optJSONObject("response")?.optJSONObject("error")
                val message = error?.optString("message").orEmpty()
                    .ifBlank { "请求失败，请检查模型与接口权限" }
                events += StreamEvent.Failed(message)
            }

            "error" -> {
                val message = json.optString("message").orEmpty()
                    .ifBlank { json.optString("code").orEmpty() }
                    .ifBlank { "服务端返回错误" }
                events += StreamEvent.Failed(message)
            }
        }
        return events
    }

    // ------------------------------------------------------------- Anthropic

    private fun anthropicStream(provider: Provider, params: ChatParams): Flow<StreamEvent> = flow {
        val messages = buildAnthropicMessages(params.messages)
        var rounds = 0
        while (true) {
            val state = RoundState()
            val roundText = StringBuilder()
            anthropicRound(provider, params, messages, state).collect { event ->
                when (event) {
                    is StreamEvent.Delta -> {
                        roundText.append(event.text)
                        emit(event)
                    }
                    is StreamEvent.Reasoning -> emit(event)
                    is StreamEvent.Failed -> {
                        state.failed = true
                        emit(event)
                    }
                    is StreamEvent.Status -> emit(event)
                    StreamEvent.Completed -> Unit
                }
            }
            if (state.failed) return@flow

            val calls = state.calls
            val executor = params.executeTool
            if (calls.isEmpty() || executor == null || rounds >= MAX_TOOL_ROUNDS) break

            val ids = calls.mapIndexed { index, call ->
                call.id.ifBlank { "toolu_${System.currentTimeMillis()}_$index" }.also { call.id = it }
            }
            val assistantContent = JSONArray().apply {
                if (roundText.isNotBlank()) {
                    put(JSONObject().put("type", "text").put("text", roundText.toString()))
                }
                calls.forEachIndexed { index, call ->
                    put(JSONObject().apply {
                        put("type", "tool_use")
                        put("id", ids[index])
                        put("name", call.name)
                        put(
                            "input",
                            runCatching { JSONObject(call.arguments.toString()) }
                                .getOrDefault(JSONObject())
                        )
                    })
                }
            }
            messages.put(JSONObject().put("role", "assistant").put("content", assistantContent))

            val results = JSONArray()
            calls.forEachIndexed { index, call ->
                val argsText = call.arguments.toString()
                val query = runCatching { JSONObject(argsText).optString("query") }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: argsText
                emit(StreamEvent.Status("正在联网搜索：$query"))
                val result = try {
                    executor(ApiToolCall(call.name, argsText))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    "搜索失败：${e.message ?: "未知错误"}"
                }
                results.put(JSONObject().apply {
                    put("type", "tool_result")
                    put("tool_use_id", ids[index])
                    put("content", result)
                })
            }
            messages.put(JSONObject().put("role", "user").put("content", results))
            rounds++
        }
        emit(StreamEvent.Completed)
    }.flowOn(Dispatchers.IO)

    private fun buildAnthropicMessages(messages: List<ApiMessage>): JSONArray {
        val merged = mergeAnthropicMessages(messages)
        return JSONArray().apply {
            merged.forEach { message ->
                val content: Any = if (message.images.isEmpty()) {
                    message.content
                } else {
                    JSONArray().apply {
                        message.images.forEach { image ->
                            put(
                                JSONObject()
                                    .put("type", "image")
                                    .put(
                                        "source",
                                        JSONObject()
                                            .put("type", "base64")
                                            .put("media_type", image.mime)
                                            .put("data", image.base64)
                                    )
                            )
                        }
                        if (message.content.isNotBlank()) {
                            put(JSONObject().put("type", "text").put("text", message.content))
                        }
                    }
                }
                put(JSONObject().put("role", message.role).put("content", content))
            }
        }
    }

    private fun anthropicRound(
        provider: Provider,
        params: ChatParams,
        messages: JSONArray,
        state: RoundState
    ): Flow<StreamEvent> = callbackFlow {
        val payload = JSONObject().apply {
            put("model", params.model)
            put("stream", true)
            put("max_tokens", params.maxTokens)
            put("temperature", params.temperature.coerceIn(0f, 1f).toDouble())
            if (params.systemPrompt.isNotBlank()) put("system", params.systemPrompt)
            put("messages", messages)
            if (params.tools.isNotEmpty() && params.executeTool != null) {
                put("tools", JSONArray().apply {
                    params.tools.forEach { tool ->
                        put(JSONObject().apply {
                            put("name", tool.name)
                            put("description", tool.description)
                            put("input_schema", tool.parameters)
                        })
                    }
                })
            }
        }

        val request = Request.Builder()
            .url(joinUrl(provider.baseUrl, "messages"))
            .addHeader("x-api-key", provider.apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val call = client.newCall(request)
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!call.isCanceled()) trySend(StreamEvent.Failed(describeNetworkError(e), retryable = true))
                close()
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { resp ->
                    if (!resp.isSuccessful) {
                        trySend(StreamEvent.Failed(
                            httpError(resp.code, resp.body?.string().orEmpty()),
                            retryable = resp.code == 408 || resp.code == 429 || resp.code >= 500
                        ))
                        close()
                        return
                    }
                    val source = resp.body?.source()
                    if (source == null) {
                        trySend(StreamEvent.Failed("服务端返回了空响应", retryable = true))
                        close()
                        return
                    }
                    try {
                        while (!source.exhausted()) {
                            val line = source.readUtf8Line() ?: break
                            if (!line.startsWith("data:")) continue
                            val data = line.removePrefix("data:").trim()
                            if (data.isEmpty() || data == "[DONE]") continue
                            parseAnthropicChunk(data, state).forEach { trySend(it) }
                        }
                        trySend(StreamEvent.Completed)
                    } catch (e: Exception) {
                        if (!call.isCanceled()) trySend(StreamEvent.Failed(describeNetworkError(e), retryable = true))
                    } finally {
                        close()
                    }
                }
            }
        })

        awaitClose { call.cancel() }
    }.flowOn(Dispatchers.IO)

    /** Anthropic 要求 user / assistant 交替出现 */
    private fun mergeAnthropicMessages(messages: List<ApiMessage>): List<ApiMessage> {
        val result = mutableListOf<ApiMessage>()
        for (message in messages) {
            if (message.role !in listOf("user", "assistant")) continue
            val last = result.lastOrNull()
            if (last != null && last.role == message.role) {
                result[result.lastIndex] = last.copy(
                    content = listOf(last.content, message.content)
                        .filter { it.isNotBlank() }
                        .joinToString("\n\n"),
                    images = last.images + message.images
                )
            } else {
                result += message
            }
        }
        return result
    }

    private fun parseAnthropicChunk(data: String, state: RoundState): List<StreamEvent> {
        return try {
            val json = JSONObject(data)
            when (stringOf(json, "type")) {
                "content_block_start" -> {
                    val block = json.optJSONObject("content_block")
                    if (block != null && stringOf(block, "type") == "tool_use") {
                        val index = json.optInt("index", 0)
                        val builder = state.toolCalls.getOrPut(index) { ToolCallBuilder() }
                        builder.id = stringOf(block, "id")
                        builder.name = stringOf(block, "name")
                    }
                    emptyList()
                }
                "content_block_delta" -> {
                    val delta = json.optJSONObject("delta") ?: return emptyList()
                    when (stringOf(delta, "type")) {
                        "text_delta" -> {
                            val text = stringOf(delta, "text")
                            if (text.isEmpty()) emptyList() else listOf(StreamEvent.Delta(text))
                        }
                        "thinking_delta" -> {
                            val thinking = stringOf(delta, "thinking")
                            if (thinking.isEmpty()) emptyList() else listOf(StreamEvent.Reasoning(thinking))
                        }
                        "input_json_delta" -> {
                            val index = json.optInt("index", 0)
                            val partial = stringOf(delta, "partial_json")
                            if (partial.isNotEmpty()) {
                                state.toolCalls.getOrPut(index) { ToolCallBuilder() }
                                    .arguments.append(partial)
                            }
                            emptyList()
                        }
                        else -> emptyList()
                    }
                }
                "message_delta" -> {
                    val delta = json.optJSONObject("delta")
                    if (delta != null) {
                        val stop = stringOf(delta, "stop_reason")
                        if (stop.isNotBlank()) state.finishReason = stop
                        if (stop == "max_tokens") {
                            return listOf(
                                StreamEvent.Failed("输出额度已用完，回答被截断；请调大最大输出 tokens 或降低推理等级")
                            )
                        }
                    }
                    emptyList()
                }
                "error" -> {
                    val error = json.optJSONObject("error")
                    val message = error?.let { stringOf(it, "message") }.orEmpty()
                    listOf(StreamEvent.Failed(message.ifBlank { "服务端返回错误" }))
                }
                else -> emptyList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    // --------------------------------------------------------------- helpers

    private fun joinUrl(baseUrl: String, path: String): String {
        val base = baseUrl.trim().trimEnd('/')
        if (base.endsWith("/$path")) return base
        return "$base/$path"
    }

    private fun stringOf(json: JSONObject, key: String): String =
        if (json.isNull(key)) "" else json.optString(key, "")

    private fun describeNetworkError(e: Throwable): String = when (e) {
        is UnknownHostException -> "无法连接网络，或域名解析失败"
        is SocketTimeoutException -> "连接超时，请检查网络或接口地址"
        is SSLException -> "SSL 握手失败，请检查接口地址或网络代理"
        else -> "网络请求失败：${e.message ?: e.javaClass.simpleName}"
    }

    private fun httpError(code: Int, body: String): String {
        val detail = runCatching {
            val json = JSONObject(body)
            json.optJSONObject("error")?.let {
                stringOf(it, "message").ifBlank { stringOf(it, "type") }
            } ?: stringOf(json, "message")
        }.getOrDefault("")
        val base = when (code) {
            400 -> "请求参数有误"
            401 -> "API Key 无效或未授权"
            403 -> "没有访问权限"
            404 -> "接口地址不存在，请检查 Base URL"
            408 -> "请求超时"
            413 -> "请求内容过长"
            422 -> "模型不支持当前参数"
            429 -> "请求过于频繁或额度不足"
            in 500..599 -> "服务端异常"
            else -> "请求失败"
        }
        return buildString {
            append(base)
            append(" (HTTP ")
            append(code)
            append(')')
            if (detail.isNotBlank() && detail.length < 300) {
                append("：")
                append(detail)
            }
        }
    }
}

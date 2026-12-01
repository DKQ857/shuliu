package com.apichat.app.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.apichat.app.BuildConfig
import com.apichat.app.api.ApiImage
import com.apichat.app.api.ApiMessage
import com.apichat.app.api.ChatApi
import com.apichat.app.api.ChatParams
import com.apichat.app.api.StreamEvent
import com.apichat.app.api.VideoApi
import com.apichat.app.api.VideoEvent
import com.apichat.app.api.VideoRequest
import com.apichat.app.data.Attachment
import com.apichat.app.data.AttachmentStore
import com.apichat.app.data.ChatRepository
import com.apichat.app.data.Conversation
import com.apichat.app.data.Memory
import com.apichat.app.data.MemoryEngine
import com.apichat.app.data.Message
import com.apichat.app.data.Provider
import com.apichat.app.data.SettingsStore
import com.apichat.app.data.UpdateChecker
import com.apichat.app.data.UpdateInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val KEEP_RECENT_MESSAGES = 12
/** 每累计约 12 条（≈6 轮）旧消息做一次模型摘要 */
private const val SUMMARY_BATCH = 12
private val IMAGE_HINTS = listOf("图", "照片", "截图", "这张", "那张", "原图", "画面", "图中")

data class UpdateState(
    val checking: Boolean = false,
    val info: UpdateInfo? = null,
    val downloading: Boolean = false,
    val progress: Float = -1f,
    val readyFile: File? = null,
    val message: String? = null,
    val error: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val repository: ChatRepository,
    val settings: SettingsStore
) : ViewModel() {

    val conversations: StateFlow<List<Conversation>> = repository.conversations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val providers: StateFlow<List<Provider>> = repository.providers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val memories: StateFlow<List<Memory>> = repository.memories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _currentId = MutableStateFlow<Long?>(null)
    val currentId: StateFlow<Long?> = _currentId.asStateFlow()

    val currentConversation: StateFlow<Conversation?> =
        combine(conversations, _currentId) { list, id ->
            list.firstOrNull { it.id == id }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val messages: StateFlow<List<Message>> = _currentId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repository.messages(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _input = MutableStateFlow("")
    val input: StateFlow<String> = _input.asStateFlow()

    private val _pendingAttachments = MutableStateFlow<List<Attachment>>(emptyList())
    val pendingAttachments: StateFlow<List<Attachment>> = _pendingAttachments.asStateFlow()

    private val _isStreaming = MutableStateFlow(false)
    val isStreaming: StateFlow<Boolean> = _isStreaming.asStateFlow()

    private val _streamingText = MutableStateFlow("")
    val streamingText: StateFlow<String> = _streamingText.asStateFlow()

    private val _streamingReasoning = MutableStateFlow("")
    val streamingReasoning: StateFlow<String> = _streamingReasoning.asStateFlow()

    private val _notice = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val notice = _notice.asSharedFlow()

    private val _updateState = MutableStateFlow(UpdateState())
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    private var generationJob: Job? = null

    // ------------------------------------------------------------ 会话操作

    fun updateInput(value: String) {
        _input.value = value
    }

    fun appendInput(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        _input.value = if (_input.value.isBlank()) clean else _input.value.trimEnd() + " " + clean
    }

    fun addPendingAttachment(attachment: Attachment) {
        val current = _pendingAttachments.value
        if (current.size >= 12) {
            _notice.tryEmit("最多添加 12 个附件")
            return
        }
        if (attachment.isImage && current.count { it.isImage } >= 9) {
            _notice.tryEmit("最多添加 9 张图片")
            return
        }
        _pendingAttachments.value = current + attachment
    }

    fun removePendingAttachment(path: String) {
        _pendingAttachments.value = _pendingAttachments.value.filterNot { it.path == path }
    }

    fun newConversation() {
        stopGeneration()
        _currentId.value = null
        _input.value = ""
        _pendingAttachments.value = emptyList()
    }

    fun selectConversation(id: Long) {
        if (_currentId.value == id) return
        stopGeneration()
        _currentId.value = id
        _pendingAttachments.value = emptyList()
    }

    fun deleteConversation(id: Long) {
        viewModelScope.launch {
            repository.deleteConversation(id)
            if (_currentId.value == id) _currentId.value = null
        }
    }

    fun renameConversation(id: Long, title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.getConversation(id)?.let { repository.renameConversation(it, clean) }
        }
    }

    fun clearMessages() {
        val id = _currentId.value ?: return
        stopGeneration()
        viewModelScope.launch { repository.deleteAssistantMessages(id) }
    }

    // ------------------------------------------------------------ 发送消息

    fun send() {
        val text = _input.value.trim()
        val attachments = _pendingAttachments.value
        if ((text.isEmpty() && attachments.isEmpty()) || _isStreaming.value) return

        if (attachments.isNotEmpty() && activeModel(currentConversation.value)?.first?.isVideo == true) {
            _notice.tryEmit("视频模型暂不支持附件，请先切换模型")
            return
        }

        _input.value = ""
        _pendingAttachments.value = emptyList()
        viewModelScope.launch {
            val title = text.ifBlank { attachments.firstOrNull()?.name.orEmpty() }
            val conversation = ensureConversation(title)
            repository.addMessage(
                conversationId = conversation.id,
                role = "user",
                content = text,
                attachments = Attachment.encode(attachments)
            )
            startGeneration(conversation.id)
        }
    }

    fun regenerate() {
        val id = _currentId.value ?: return
        if (_isStreaming.value) return
        viewModelScope.launch {
            val all = repository.getMessages(id)
            if (all.none { it.role == "user" }) return@launch
            val last = all.lastOrNull()
            if (last != null && last.role == "assistant") {
                repository.deleteMessage(last.id)
            }
            startGeneration(id)
        }
    }

    fun stopGeneration() {
        generationJob?.cancel()
        generationJob = null
    }

    private suspend fun ensureConversation(firstText: String): Conversation {
        _currentId.value?.let { id ->
            repository.getConversation(id)?.let { return it }
        }
        val selection = defaultSelection()
        val created = repository.createConversation(
            title = titleFrom(firstText),
            providerId = selection?.first?.id,
            model = selection?.second
        )
        _currentId.value = created.id
        return created
    }

    private fun startGeneration(conversationId: Long) {
        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            val conversation = repository.getConversation(conversationId) ?: return@launch
            val provider = resolveProvider(conversation)
            if (provider == null) {
                _notice.tryEmit("请先在“供应商管理”中添加一个 API 供应商")
                return@launch
            }
            if (provider.apiKey.isBlank()) {
                _notice.tryEmit("供应商“${provider.name}”还没有填写 API Key")
                return@launch
            }
            val model = resolveModel(conversation, provider)
            if (model.isBlank()) {
                _notice.tryEmit("请为供应商“${provider.name}”添加至少一个模型")
                return@launch
            }

            if (provider.isVideo) {
                startVideoGeneration(conversationId, provider, model)
                return@launch
            }

            _isStreaming.value = true
            _streamingText.value = ""
            _streamingReasoning.value = ""
            var failure: String? = null
            var cancelled = false

            try {
                val allMessages = withContext(Dispatchers.IO) {
                    repository.getMessages(conversationId)
                        .filter { !it.isError && (it.content.isNotBlank() || it.attachments.isNotBlank()) }
                }
                val history = withContext(Dispatchers.IO) {
                    buildHistory(allMessages, conversation.summarizedUpTo)
                }

                val summaryBlock = conversation.summary.takeIf { it.isNotBlank() }
                    ?.let { "【对话历史摘要】$it" }
                    .orEmpty()

                val latestUserText = allMessages.lastOrNull { it.role == "user" }?.content.orEmpty()
                val recalled = if (settings.memoryEnabled && latestUserText.isNotBlank()) {
                    withContext(Dispatchers.IO) {
                        MemoryEngine.recall(repository.getMemories(), latestUserText)
                    }
                } else {
                    emptyList()
                }
                val memoryBlock = MemoryEngine.contextBlock(recalled.map { it.memory })
                if (recalled.isNotEmpty()) {
                    viewModelScope.launch(Dispatchers.IO) {
                        val now = System.currentTimeMillis()
                        recalled.forEach { scored ->
                            repository.updateMemory(
                                scored.memory.copy(
                                    recallCount = scored.memory.recallCount + 1,
                                    lastRecalledAt = now
                                )
                            )
                        }
                    }
                }

                val params = ChatParams(
                    model = model,
                    messages = history,
                    systemPrompt = listOf(settings.systemPrompt, summaryBlock, memoryBlock)
                        .filter { it.isNotBlank() }
                        .joinToString("\n\n"),
                    temperature = settings.temperature,
                    maxTokens = settings.maxTokens,
                    reasoningEffort = settings.reasoningEffort
                )
                var retried = false
                while (true) {
                    var retry = false
                    ChatApi.stream(provider, params).collect { event ->
                        when (event) {
                            is StreamEvent.Delta -> _streamingText.value += event.text
                            is StreamEvent.Reasoning -> _streamingReasoning.value += event.text
                            is StreamEvent.Failed -> {
                                failure = event.message
                                retry = event.retryable && !retried && _streamingText.value.isBlank()
                            }
                            StreamEvent.Completed -> Unit
                        }
                    }
                    if (!retry) break
                    retried = true
                    failure = null
                    _streamingText.value = ""
                    _streamingReasoning.value = ""
                    _notice.tryEmit("响应中断，正在自动重试…")
                }
                if (failure == null && _streamingText.value.isBlank() && _streamingReasoning.value.isNotBlank()) {
                    failure = "模型只返回了思考过程，可能已用完输出额度；请调大最大输出 tokens 或降低推理等级"
                }
            } catch (e: CancellationException) {
                cancelled = true
                throw e
            } catch (e: Exception) {
                failure = e.message ?: "发生未知错误"
            } finally {
                withContext(NonCancellable) {
                    val content = _streamingText.value
                    val reasoning = _streamingReasoning.value
                    val error = failure.takeIf { !cancelled }
                    val savedContent = content.ifBlank { error.orEmpty() }
                    if (savedContent.isNotBlank() || reasoning.isNotBlank()) {
                        repository.addMessage(
                            conversationId,
                            "assistant",
                            savedContent,
                            reasoning,
                            isError = error != null,
                            model = model
                        )
                    }
                    repository.touch(conversationId)
                    _isStreaming.value = false
                    _streamingText.value = ""
                    _streamingReasoning.value = ""

                    if (!cancelled && failure == null && content.isNotBlank()) {
                        val reply = content
                        viewModelScope.launch(Dispatchers.IO) {
                            if (settings.memoryEnabled && settings.memoryAutoWrite) {
                                val userText = repository.getMessages(conversationId)
                                    .lastOrNull { it.role == "user" }
                                    ?.content
                                    .orEmpty()
                                if (userText.isNotBlank()) {
                                    runCatching {
                                        writeMemories(provider, model, conversationId, userText, reply)
                                    }
                                }
                            }
                            runCatching { maybeSummarize(conversationId, provider, model) }
                        }
                    }
                }
            }

            // 响应结束后异步生成图片描述，供后续对话注入文字、避免重复发送原图
            if (!cancelled) {
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching { generateImageDigests(conversationId, provider, model) }
                }
            }

            if (failure != null && !cancelled) {
                _notice.tryEmit(failure!!)
            }
        }
    }

    /**
     * 省 token 的历史构建：
     * 1. 只保留最近 12 条，更早的消息压成一段摘要；
     * 2. 只有最新一条用户消息里的图片会真的发送原图；
     * 3. 旧图片仅在话题与图片相关时注入已生成的文字描述，否则完全不注入。
     */
    private fun buildHistory(all: List<Message>, summarizedUpTo: Long): List<ApiMessage> {
        if (all.isEmpty()) return emptyList()

        // 已并入摘要的消息不再发送
        val visible = all.filter { it.id > summarizedUpTo }
        if (visible.isEmpty()) return emptyList()

        val latestUser = visible.lastOrNull { it.role == "user" }
        val wantsImage = latestUser?.content?.let { text ->
            IMAGE_HINTS.any { text.contains(it) }
        } == true

        val recent = visible.takeLast(KEEP_RECENT_MESSAGES)
        val older = visible.dropLast(KEEP_RECENT_MESSAGES)
        val result = mutableListOf<ApiMessage>()

        if (older.isNotEmpty()) {
            val digest = older.joinToString("\n") { message ->
                val who = if (message.role == "user") "用户" else "助手"
                "$who：${message.content.replace('\n', ' ').trim().take(120)}"
            }.take(2_000)
            if (digest.isNotBlank()) {
                result += ApiMessage("user", "【早期对话摘要】\n$digest")
            }
        }

        recent.forEach { message ->
            val attachments = Attachment.decode(message.attachments)
            val parts = mutableListOf<String>()
            if (message.content.isNotBlank()) parts += message.content
            val images = mutableListOf<ApiImage>()
            val isLatestUser = message.role == "user" && message.id == latestUser?.id

            attachments.forEach { attachment ->
                if (attachment.isImage) {
                    when {
                        isLatestUser -> AttachmentStore.readBase64(attachment)?.let {
                            images += ApiImage(attachment.mime, it)
                        }
                        wantsImage -> {
                            val content = attachment.digest.ifBlank { "（图片内容未记录）" }
                            parts += "【图片：${attachment.name}】$content"
                        }
                        // 与当前话题无关：不注入，节省 token
                    }
                } else {
                    val content = AttachmentStore.readText(attachment)
                    if (content.isNotBlank()) {
                        val limit = if (isLatestUser) 12_000 else 800
                        parts += "【附件：${attachment.name}】\n" + content.take(limit)
                    }
                }
            }

            if (parts.any { it.isNotBlank() } || images.isNotEmpty()) {
                result += ApiMessage(
                    role = message.role,
                    content = parts.filter { it.isNotBlank() }.joinToString("\n\n"),
                    images = images
                )
            }
        }

        return result
    }

    /** 为最新一条带图消息生成文字描述并落库，后续对话不再重复发送原图 */
    private suspend fun generateImageDigests(
        conversationId: Long,
        provider: Provider,
        model: String
    ) {
        val message = repository.getMessages(conversationId)
            .lastOrNull { it.role == "user" && it.attachments.isNotBlank() }
            ?: return
        val attachments = Attachment.decode(message.attachments)
        if (attachments.none { it.isImage && it.digest.isBlank() }) return

        var changed = false
        val updated = attachments.map { attachment ->
            if (!attachment.isImage || attachment.digest.isNotBlank()) {
                attachment
            } else {
                val base64 = AttachmentStore.readBase64(attachment) ?: return@map attachment
                val caption = describeImage(provider, model, attachment, base64)
                if (caption.isBlank()) {
                    attachment
                } else {
                    changed = true
                    attachment.copy(digest = caption)
                }
            }
        }
        if (changed) {
            repository.updateMessage(message.copy(attachments = Attachment.encode(updated)))
        }
    }

    private suspend fun describeImage(
        provider: Provider,
        model: String,
        attachment: Attachment,
        base64: String
    ): String {
        val params = ChatParams(
            model = model,
            messages = listOf(
                ApiMessage(
                    role = "user",
                    content = "请用中文客观描述这张图片：主体、场景、画面中的文字（OCR）、主色调。120 字以内，不要评价。",
                    images = listOf(ApiImage(attachment.mime, base64))
                )
            ),
            systemPrompt = "你是图像理解助手。",
            temperature = 0.2f,
            maxTokens = 260
        )
        val builder = StringBuilder()
        return runCatching {
            ChatApi.stream(provider, params).collect { event ->
                if (event is StreamEvent.Delta) builder.append(event.text)
            }
            builder.toString().trim()
        }.getOrDefault("")
    }

    /** 提炼并写入长期记忆，内容重合时合并而不是重复插入 */
    private suspend fun writeMemories(
        provider: Provider,
        model: String,
        conversationId: Long,
        userText: String,
        assistantText: String
    ) {
        val drafts = MemoryEngine.extract(provider, model, userText, assistantText)
        if (drafts.isEmpty()) return
        val now = System.currentTimeMillis()
        var existing = repository.getMemories()

        drafts.forEach { draft ->
            val duplicate = MemoryEngine.findDuplicate(existing, draft)
            if (duplicate == null) {
                repository.addMemory(
                    Memory(
                        content = draft.content,
                        tags = draft.tags,
                        kind = draft.kind,
                        importance = draft.importance,
                        conversationId = conversationId,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            } else {
                val mergedTags = (duplicate.tagList + draft.tags.split(','))
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .take(6)
                    .joinToString(",")
                repository.updateMemory(
                    duplicate.copy(
                        content = if (draft.content.length > duplicate.content.length) {
                            draft.content
                        } else {
                            duplicate.content
                        },
                        tags = mergedTags,
                        kind = if (duplicate.kind == Memory.KIND_FACT) draft.kind else duplicate.kind,
                        importance = maxOf(duplicate.importance, draft.importance),
                        updatedAt = now
                    )
                )
            }
            existing = repository.getMemories()
        }
    }

    /**
     * 模型滚动摘要：未摘要的旧消息累计到约 12 条（≈6 轮）时，
     * 把「已有摘要 + 这批旧消息」压成一段新摘要并落库。
     */
    private suspend fun maybeSummarize(
        conversationId: Long,
        provider: Provider,
        model: String
    ) {
        val conversation = repository.getConversation(conversationId) ?: return
        val messages = repository.getMessages(conversationId)
            .filter {
                it.id > conversation.summarizedUpTo && !it.isError &&
                    (it.content.isNotBlank() || it.attachments.isNotBlank())
            }
        if (messages.size <= KEEP_RECENT_MESSAGES + SUMMARY_BATCH) return

        val older = messages.dropLast(KEEP_RECENT_MESSAGES)
        if (older.size < SUMMARY_BATCH) return

        val transcript = older.joinToString("\n") { message ->
            val who = if (message.role == "user") "用户" else "助手"
            "$who：${message.content.replace('\n', ' ').take(300)}"
        }.take(6_000)
        if (transcript.isBlank()) return

        val prompt = buildString {
            if (conversation.summary.isNotBlank()) {
                append("已有摘要：\n").append(conversation.summary).append("\n\n")
            }
            append("新增的早期对话：\n").append(transcript).append("\n\n")
            append("把以上内容压缩成一段不超过 500 字的中文摘要。")
            append("保留：用户身份与偏好、正在做的事、关键结论、约定、未完成事项。只输出摘要正文。")
        }
        val params = ChatParams(
            model = model,
            messages = listOf(ApiMessage("user", prompt)),
            systemPrompt = "你是对话摘要器，只输出摘要正文。",
            temperature = 0.2f,
            maxTokens = 700
        )
        val builder = StringBuilder()
        runCatching {
            ChatApi.stream(provider, params).collect { event ->
                if (event is StreamEvent.Delta) builder.append(event.text)
            }
        }
        val summary = builder.toString().trim()
        if (summary.isBlank()) return

        repository.updateConversation(
            conversation.copy(summary = summary, summarizedUpTo = older.last().id)
        )
    }

    // ------------------------------------------------------------ 应用更新

    /** 检查更新；非手动时每天最多检查一次 */
    fun checkForUpdates(manual: Boolean) {
        val state = _updateState.value
        if (state.checking || state.downloading) return
        if (!manual && System.currentTimeMillis() - settings.lastUpdateCheck < 24 * 60 * 60 * 1000L) {
            return
        }
        viewModelScope.launch {
            _updateState.value = UpdateState(checking = true)
            val info = withContext(Dispatchers.IO) {
                runCatching { UpdateChecker.check() }.getOrNull()
            }
            settings.markUpdateChecked()

            _updateState.value = when {
                info == null -> if (manual) {
                    UpdateState(message = "检查更新失败，请稍后再试")
                } else {
                    UpdateState()
                }
                info.versionCode > BuildConfig.VERSION_CODE -> UpdateState(info = info)
                else -> if (manual) {
                    UpdateState(message = "已是最新版本 v${BuildConfig.VERSION_NAME}")
                } else {
                    UpdateState()
                }
            }
        }
    }

    fun dismissUpdate() {
        _updateState.value = UpdateState()
    }

    fun downloadUpdate(context: Context) {
        val info = _updateState.value.info ?: return
        if (_updateState.value.downloading) return
        val appContext = context.applicationContext
        viewModelScope.launch {
            _updateState.value = UpdateState(info = info, downloading = true)
            val file = withContext(Dispatchers.IO) {
                runCatching {
                    val target = File(appContext.cacheDir, "Shuliu-${info.versionName}.apk")
                    if (target.exists()) target.delete()
                    UpdateChecker.download(info.url, target) { read, total ->
                        if (total > 0) {
                            _updateState.value = _updateState.value.copy(
                                progress = read.toFloat() / total
                            )
                        }
                    }
                }.getOrNull()
            }
            _updateState.value = if (file != null) {
                UpdateState(info = info, progress = 1f, readyFile = file)
            } else {
                UpdateState(info = info, error = "下载失败，可点下方按钮用浏览器打开")
            }
        }
    }

    // ------------------------------------------------------------ 星云记忆管理

    fun addMemory(content: String, tags: String, kind: String, importance: Int) {
        val clean = content.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            repository.addMemory(
                Memory(
                    content = clean,
                    tags = cleanTags(tags),
                    kind = kind,
                    importance = importance.coerceIn(1, 5),
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
    }

    fun updateMemory(memory: Memory, content: String, tags: String, kind: String, importance: Int) {
        val clean = content.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.updateMemory(
                memory.copy(
                    content = clean,
                    tags = cleanTags(tags),
                    kind = kind,
                    importance = importance.coerceIn(1, 5),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun deleteMemory(memory: Memory) {
        viewModelScope.launch { repository.deleteMemory(memory.id) }
    }

    fun toggleMemoryPin(memory: Memory) {
        viewModelScope.launch {
            repository.updateMemory(
                memory.copy(pinned = !memory.pinned, updatedAt = System.currentTimeMillis())
            )
        }
    }

    private fun cleanTags(raw: String): String = raw.split(',', '，')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .take(6)
        .joinToString(",")

    // ------------------------------------------------------------ 视频生成

    private suspend fun startVideoGeneration(
        conversationId: Long,
        provider: Provider,
        model: String
    ) {
        val prompt = repository.getMessages(conversationId)
            .lastOrNull { it.role == "user" }
            ?.content
            .orEmpty()
            .trim()
        if (prompt.isEmpty()) {
            _notice.tryEmit("请先输入想生成的视频描述")
            return
        }

        _isStreaming.value = true
        var message = repository.addMessage(
            conversationId = conversationId,
            role = "assistant",
            content = "正在提交视频生成任务…",
            mediaStatus = Message.MEDIA_QUEUED
        )
        var failure: String? = null

        try {
            VideoApi.generate(provider, VideoRequest(model = model, prompt = prompt)).collect { event ->
                when (event) {
                    is VideoEvent.Submitted -> {
                        message = message.copy(
                            taskId = event.taskId,
                            mediaStatus = Message.MEDIA_QUEUED,
                            content = "视频任务已提交，正在排队…"
                        )
                        repository.updateMessage(message)
                    }
                    is VideoEvent.Progress -> {
                        message = message.copy(
                            mediaStatus = Message.MEDIA_RUNNING,
                            content = "正在生成视频，通常需要 1–3 分钟…"
                        )
                        repository.updateMessage(message)
                    }
                    is VideoEvent.Done -> {
                        message = message.copy(
                            videoUrl = event.videoUrl,
                            mediaStatus = Message.MEDIA_DONE,
                            content = ""
                        )
                        repository.updateMessage(message)
                    }
                    is VideoEvent.Failed -> failure = event.message
                }
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                repository.updateMessage(
                    message.copy(
                        mediaStatus = Message.MEDIA_FAILED,
                        content = "已停止生成视频",
                        isError = true
                    )
                )
                repository.touch(conversationId)
                _isStreaming.value = false
            }
            throw e
        } catch (e: Exception) {
            failure = e.message ?: "视频生成失败"
        } finally {
            withContext(NonCancellable) {
                if (failure != null) {
                    repository.updateMessage(
                        message.copy(
                            mediaStatus = Message.MEDIA_FAILED,
                            content = failure!!,
                            isError = true
                        )
                    )
                }
                repository.touch(conversationId)
                _isStreaming.value = false
            }
        }

        if (failure != null) {
            _notice.tryEmit(failure!!)
        }
    }

    // ------------------------------------------------------------ 模型选择

    fun activeModel(conversation: Conversation?): Pair<Provider, String>? {
        val list = providers.value
        if (list.isEmpty()) return null
        val provider = conversation?.providerId?.let { pid -> list.firstOrNull { it.id == pid } }
            ?: settings.defaultProviderId?.let { pid -> list.firstOrNull { it.id == pid } }
            ?: list.first()
        val storedModel = conversation?.model
        val model = when {
            !storedModel.isNullOrBlank() && storedModel in provider.modelList -> storedModel
            settings.defaultProviderId == provider.id && settings.defaultModel.isNotBlank() ->
                settings.defaultModel
            else -> provider.modelList.firstOrNull().orEmpty()
        }
        return provider to model
    }

    fun selectModel(providerId: Long, model: String) {
        stopGeneration()
        settings.setDefaultModel(providerId, model)
        val conversation = currentConversation.value ?: return
        viewModelScope.launch {
            repository.updateConversation(conversation.copy(providerId = providerId, model = model))
        }
    }

    private fun defaultSelection(): Pair<Provider, String>? {
        val list = providers.value
        if (list.isEmpty()) return null
        val provider = settings.defaultProviderId?.let { pid -> list.firstOrNull { it.id == pid } }
            ?: list.first()
        val model = if (settings.defaultProviderId == provider.id && settings.defaultModel.isNotBlank()) {
            settings.defaultModel
        } else {
            provider.modelList.firstOrNull().orEmpty()
        }
        return provider to model
    }

    private fun resolveProvider(conversation: Conversation): Provider? {
        val list = providers.value
        return conversation.providerId?.let { pid -> list.firstOrNull { it.id == pid } }
            ?: settings.defaultProviderId?.let { pid -> list.firstOrNull { it.id == pid } }
            ?: list.firstOrNull()
    }

    private fun resolveModel(conversation: Conversation, provider: Provider): String {
        val stored = conversation.model
        // 会话里存的模型可能已被删除或改名，失效时回退到默认/第一个，避免请求到不存在的模型
        if (!stored.isNullOrBlank() && stored in provider.modelList) return stored
        if (settings.defaultProviderId == provider.id && settings.defaultModel.isNotBlank()) {
            return settings.defaultModel
        }
        return provider.modelList.firstOrNull().orEmpty()
    }

    // ------------------------------------------------------------ 供应商管理

    fun saveProvider(
        existing: Provider?,
        name: String,
        protocol: String,
        baseUrl: String,
        apiKey: String,
        models: String
    ) {
        viewModelScope.launch {
            if (existing == null) {
                val id = repository.addProvider(
                    Provider(
                        name = name,
                        protocol = protocol,
                        baseUrl = baseUrl,
                        apiKey = apiKey,
                        models = models
                    )
                )
                if (settings.defaultProviderId == null) {
                    val list = providers.value
                    val created = list.firstOrNull { it.id == id }
                    settings.setDefaultModel(id, created?.modelList?.firstOrNull().orEmpty())
                }
            } else {
                repository.updateProvider(
                    existing.copy(
                        name = name,
                        protocol = protocol,
                        baseUrl = baseUrl,
                        apiKey = apiKey,
                        models = models
                    )
                )
            }
        }
    }

    fun deleteProvider(provider: Provider) {
        viewModelScope.launch {
            repository.deleteProvider(provider)
            if (settings.defaultProviderId == provider.id) {
                settings.setDefaultModel(null, "")
            }
        }
    }

    private fun titleFrom(text: String): String {
        val firstLine = text.lineSequence().firstOrNull()?.trim().orEmpty()
        return if (firstLine.length > 24) firstLine.take(24) + "…" else firstLine.ifBlank { "新对话" }
    }

    class Factory(
        private val repository: ChatRepository,
        private val settings: SettingsStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ChatViewModel(repository, settings) as T
        }
    }
}

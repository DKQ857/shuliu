package com.apichat.app.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.apichat.app.BuildConfig
import com.apichat.app.api.ApiAudio
import com.apichat.app.api.ApiVideo
import com.apichat.app.api.MediaCapability
import com.apichat.app.api.ApiImage
import com.apichat.app.api.ApiMessage
import com.apichat.app.api.ApiTool
import com.apichat.app.api.ApiToolCall
import com.apichat.app.api.ChatApi
import com.apichat.app.api.ChatParams
import com.apichat.app.api.ErrorText
import com.apichat.app.api.StreamEvent
import com.apichat.app.api.VideoApi
import com.apichat.app.api.VideoEvent
import com.apichat.app.api.VideoRequest
import com.apichat.app.api.WebSearch
import com.apichat.app.data.Attachment
import com.apichat.app.data.AttachmentStore
import com.apichat.app.data.ChatRepository
import com.apichat.app.data.ChatPreset
import com.apichat.app.data.Conversation
import com.apichat.app.data.FileVault
import com.apichat.app.data.GroupParticipant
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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private const val KEEP_RECENT_MESSAGES = 12
/** 每累计约 12 条（≈6 轮）旧消息做一次模型摘要 */
private const val SUMMARY_BATCH = 12
private val IMAGE_HINTS = listOf("图", "照片", "截图", "这张", "那张", "原图", "画面", "图中")

/** 单次请求最多带几张视频关键帧，避免把上下文撑爆 */
private const val MAX_VIDEO_FRAMES_IN_CONTEXT = 6
/** 生成视频文字描述时用的帧数（越少越快） */
private const val VIDEO_DIGEST_FRAMES = 3

/** 明确告知模型自身能力边界，避免它对控制手机、操作系统等请求编造承诺 */
private const val ABILITY_LIMITS = "你运行在一个聊天客户端里，只能输出文字和调用联网搜索。" +
    "你没有控制手机、打开应用、点击屏幕、读写文件、读取通知或联系人、拨打电话、收发短信、修改系统设置的任何能力，" +
    "也不能替用户执行任何设备操作。遇到这类请求，请直接、简短地说明你无法控制手机、做不到，" +
    "不要假装已经执行，也不要承诺稍后执行或给出虚假的操作结果。"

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

    /** 正在生成回复的模型名，群聊时逐个切换 */
    private val _streamingModel = MutableStateFlow("")
    val streamingModel: StateFlow<String> = _streamingModel.asStateFlow()

    /** 联网搜索等临时状态提示 */
    private val _streamingStatus = MutableStateFlow("")
    val streamingStatus: StateFlow<String> = _streamingStatus.asStateFlow()

    private val _notice = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val notice = _notice.asSharedFlow()

    private val _updateState = MutableStateFlow(UpdateState())
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    private var generationJob: Job? = null

    private val _activePresetId = MutableStateFlow<Long?>(null)

    /** 当前生效的模式预设，null 表示跟随全局设置 */
    val activePresetId: StateFlow<Long?> = _activePresetId.asStateFlow()

    fun selectPreset(id: Long?) {
        _activePresetId.value = id
    }

    fun currentPreset(): ChatPreset? =
        _activePresetId.value?.let { id -> settings.presets.firstOrNull { it.id == id } }

    /** 本条消息的引用块：把 @ 选中的文件内容注入系统提示 */
    private var pendingQuote: String = ""

    private val _quotedNames = MutableStateFlow<List<String>>(emptyList())
    val quotedNames: StateFlow<List<String>> = _quotedNames.asStateFlow()

    fun applyQuotes(names: List<String>) {
        _quotedNames.value = names
        pendingQuote = quoteBlockFor(names)
    }

    fun clearQuotes() {
        _quotedNames.value = emptyList()
        pendingQuote = ""
    }

    /** 可 @ 引用的文件：目前是模型写出的文件产物 */
    fun quoteCandidates(): List<String> =
        runCatching { FileVault.list(settings.appContext).map { it.name } }.getOrDefault(emptyList())

    private fun quoteBlockFor(names: List<String>): String {
        if (names.isEmpty()) return ""
        val context = settings.appContext
        val parts = names.mapNotNull { name ->
            val (content, _) = runCatching { FileVault.read(context, name) }.getOrNull() ?: (null to false)
            if (content.isNullOrBlank()) null else "【引用文件：$name】\n$content"
        }
        return parts.joinToString("\n\n")
    }

    /** 长按发送时临时指定的模型：只作用于紧接着的一次生成，不写回会话 */
    private var pendingModelOverride: Pair<Long, String>? = null

    /** 识图模型失败只提示一次，避免刷屏 */
    private var visionWarned = false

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
        if (attachment.isVideo && current.count { it.isVideo } >= 2) {
            _notice.tryEmit("一次最多添加 2 个视频")
            return
        }
        _pendingAttachments.value = current + attachment
    }

    fun removePendingAttachment(path: String) {
        val removed = _pendingAttachments.value.filter { it.path == path }
        _pendingAttachments.value = _pendingAttachments.value.filterNot { it.path == path }
        // 未发出去的附件直接删掉，避免视频/音频占着空间
        if (removed.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.IO) {
                AttachmentStore.deleteAttachments(removed)
            }
        }
    }

    fun newConversation() {
        stopGeneration()
        _currentId.value = null
        _input.value = ""
        _pendingAttachments.value = emptyList()
    }

    /** 创建一个把多个 AI 拉进同一会话的群聊 */
    fun createGroupConversation(participants: List<GroupParticipant>, name: String = "") {
        val list = participants.distinctBy { it.providerId to it.model }
        if (list.size < 2) {
            _notice.tryEmit("至少选择两个 AI 才能建群")
            return
        }
        stopGeneration()
        viewModelScope.launch {
            val created = repository.createConversation(
                title = name.trim().ifBlank { groupTitle(list) },
                providerId = list.first().providerId,
                model = list.first().model,
                participants = GroupParticipant.encode(list)
            )
            _currentId.value = created.id
            _input.value = ""
            _pendingAttachments.value = emptyList()
        }
    }

    /** 修改当前群聊的名称、成员与各自使用的模型 */
    fun updateGroupParticipants(participants: List<GroupParticipant>, name: String) {
        val conversation = currentConversation.value ?: return
        if (!conversation.isGroup) return
        val list = participants.distinctBy { it.providerId to it.model }
        if (list.size < 2) {
            _notice.tryEmit("至少保留两个 AI 才能继续群聊")
            return
        }
        stopGeneration()
        viewModelScope.launch {
            repository.updateConversation(
                conversation.copy(
                    title = name.trim().ifBlank { groupTitle(list) },
                    participants = GroupParticipant.encode(list),
                    providerId = list.first().providerId,
                    model = list.first().model
                )
            )
        }
    }

    private fun groupTitle(participants: List<GroupParticipant>): String {
        val registry = providers.value
        val names = participants.mapNotNull { participant ->
            registry.firstOrNull { it.id == participant.providerId }?.let {
                val brand = brandOf(participant.model).label
                if (brand == participant.model) participant.model else brand
            }
        }
        return "群聊 " + names.distinct().take(3).joinToString("·").ifBlank { "多 AI" }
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

    /** 长按发送：本条消息临时用另一个模型，不改会话默认模型，历史上下文照常带入 */
    fun sendWithOverride(providerId: Long, model: String) {
        pendingModelOverride = providerId to model
        send()
    }

    fun regenerate() {
        val id = _currentId.value ?: return
        if (_isStreaming.value) return
        viewModelScope.launch {
            val all = repository.getMessages(id)
            if (all.none { it.role == "user" }) return@launch
            val conversation = repository.getConversation(id)
            if (conversation?.isGroup == true) {
                val lastUser = all.lastOrNull { it.role == "user" } ?: return@launch
                repository.deleteAssistantMessagesAfter(id, lastUser.id)
            } else {
                val last = all.lastOrNull()
                if (last != null && last.role == "assistant") {
                    repository.deleteMessage(last.id)
                }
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
            if (conversation.isGroup) {
                startGroupGeneration(conversationId, conversation, conversation.participantList)
                return@launch
            }
            val provider = pendingModelOverride
                ?.let { override -> providers.value.firstOrNull { it.id == override.first } }
                ?: resolveProvider(conversation)
            if (provider == null) {
                pendingModelOverride = null
                _notice.tryEmit("请先在“供应商管理”中添加一个 API 供应商")
                return@launch
            }
            if (provider.apiKey.isBlank()) {
                pendingModelOverride = null
                _notice.tryEmit("供应商“${provider.name}”还没有填写 API Key")
                return@launch
            }
            val model = pendingModelOverride?.second ?: resolveModel(conversation, provider)
            pendingModelOverride = null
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
            _streamingModel.value = model
            _streamingStatus.value = ""
            var failure: String? = null
            var cancelled = false
            var needDigest = false

            try {
                val allMessages = withContext(Dispatchers.IO) {
                    repository.getMessages(conversationId)
                        .filter { !it.isError && (it.content.isNotBlank() || it.attachments.isNotBlank()) }
                }
                val supportsAudio = provider.protocol != Provider.PROTOCOL_ANTHROPIC
                var nativeVideo = MediaCapability.supportsNativeVideo(
                    provider,
                    model,
                    force = settings.videoDirect
                )
                // 视觉优先：当前模型自己会看图就直接发原图，只有它看不了才交给外接视觉模型描述
                val canSeeImage = MediaCapability.supportsNativeImage(provider, model) != false
                var nativeImage = canSeeImage
                val imageMessageCount = allMessages.count { message ->
                    Attachment.decode(message.attachments).any { it.isImage || it.isVideo }
                }
                needDigest = !canSeeImage || imageMessageCount > 1
                if (!nativeImage) {
                    withContext(Dispatchers.IO) {
                        runCatching { generateImageDigests(conversationId, provider, model) }
                    }
                }
                var history = withContext(Dispatchers.IO) {
                    buildHistory(
                        allMessages,
                        conversation.summarizedUpTo,
                        supportsAudio = supportsAudio,
                        nativeVideo = nativeVideo,
                        nativeImage = nativeImage,
                        videoLimitBytes = if (provider.protocol == Provider.PROTOCOL_RESPONSES) {
                            MediaCapability.MAX_RESPONSES_VIDEO_BYTES
                        } else {
                            MediaCapability.MAX_NATIVE_VIDEO_BYTES
                        },
                        videoFramesFallback = settings.videoFramesFallback
                    )
                }

                // 排障：告诉用户这段视频到底是直传还是关键帧，以及为什么
                run {
                    val latestVideo = allMessages.lastOrNull { it.role == "user" }
                        ?.let { message -> Attachment.decode(message.attachments).firstOrNull { it.isVideo } }
                    if (latestVideo != null) {
                        val limit = if (provider.protocol == Provider.PROTOCOL_RESPONSES) {
                            MediaCapability.MAX_RESPONSES_VIDEO_BYTES
                        } else {
                            MediaCapability.MAX_NATIVE_VIDEO_BYTES
                        }
                        val sizeMb = latestVideo.size / 1024.0 / 1024.0
                        val mode = when {
                            !nativeVideo ->
                                "关键帧｜协议 ${provider.protocol} 未启用直传"
                            !MediaCapability.canSendNatively(latestVideo, limit) ->
                                "关键帧｜文件 ${"%.1f".format(sizeMb)}MB 超出 ${limit / 1024 / 1024}MB 上限"
                            else -> "直传｜协议 ${provider.protocol}"
                        }
                        _notice.tryEmit("视频发送方式：$mode")
                    }
                }

                val summaryBlock = conversation.summary.takeIf { it.isNotBlank() }
                    ?.let { "【对话历史摘要】$it" }
                    .orEmpty()

                val latestUserText = allMessages.lastOrNull { it.role == "user" }?.content.orEmpty()

                // 模式预设：提示词 / 温度 / 推理档 / 工具开关整轮生效，不改全局设置
                val preset = currentPreset()
                val presetPrompt = preset?.prompt?.takeIf { it.isNotBlank() }
                    ?.let { "【模式：${preset.name}】\n$it" }
                    .orEmpty()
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

                val (tools, toolExecutor) = toolsConfig(preset?.webSearch, preset?.fileTools)
                var params = ChatParams(
                    model = model,
                    messages = history,
                    systemPrompt = listOf(
                        settings.systemPrompt,
                        presetPrompt,
                        ABILITY_LIMITS,
                        summaryBlock,
                        memoryBlock,
                        pendingQuote
                    )
                        .filter { it.isNotBlank() }
                        .joinToString("\n\n"),
                    temperature = preset?.temperature ?: settings.temperature,
                    maxTokens = settings.maxTokens,
                    reasoningEffort = preset?.effort?.takeIf { it.isNotBlank() }
                        ?: settings.reasoningEffort,
                    serviceTier = if (settings.fastMode) "priority" else "",
                    tools = tools,
                    executeTool = toolExecutor
                )
                pendingQuote = ""
                _quotedNames.value = emptyList()
                var retried = false
                while (true) {
                    var retry = false
                    ChatApi.stream(provider, params).collect { event ->
                        when (event) {
                            is StreamEvent.Delta -> {
                                _streamingStatus.value = ""
                                _streamingText.value += event.text
                            }
                            is StreamEvent.Reasoning -> {
                                _streamingStatus.value = ""
                                _streamingReasoning.value += event.text
                            }
                            is StreamEvent.Status -> _streamingStatus.value = event.text
                            is StreamEvent.Failed -> {
                                failure = event.message
                                retry = event.retryable && !retried && _streamingText.value.isBlank()
                            }
                            StreamEvent.Completed -> Unit
                        }
                    }
                    // 供应商声称支持视频但实际拒收：退回关键帧再试一次
                    val videoInPayload = params.messages.any { it.videos.isNotEmpty() }
                    if (failure != null && nativeVideo && _streamingText.value.isBlank() &&
                        (videoInPayload || MediaCapability.looksLikeVideoRejection(failure!!))
                    ) {
                        nativeVideo = false
                        history = withContext(Dispatchers.IO) {
                            buildHistory(
                                allMessages,
                                conversation.summarizedUpTo,
                                supportsAudio = supportsAudio,
                                nativeVideo = false
                            )
                        }
                        params = params.copy(messages = history)
                        failure = null
                        _streamingText.value = ""
                        _streamingReasoning.value = ""
                        val reason = failure?.replace("\n", " ")?.take(90).orEmpty()
                        _notice.tryEmit(
                            if (reason.isBlank()) "该模型不接受视频直传，已改用关键帧"
                            else "视频直传失败：$reason（已改用关键帧）"
                        )
                        continue
                    }
                    // 模型实际不收图片：改用视觉模型写描述，再以纯文本重发一次
                    if (failure != null && nativeImage && _streamingText.value.isBlank() &&
                        MediaCapability.looksLikeImageRejection(failure!!)
                    ) {
                        nativeImage = false
                        withContext(Dispatchers.IO) {
                            runCatching { generateImageDigests(conversationId, provider, model) }
                        }
                        history = withContext(Dispatchers.IO) {
                            buildHistory(
                                allMessages,
                                conversation.summarizedUpTo,
                                supportsAudio = supportsAudio,
                                nativeVideo = nativeVideo,
                                nativeImage = false
                            )
                        }
                        params = params.copy(messages = history)
                        failure = null
                        _streamingText.value = ""
                        _streamingReasoning.value = ""
                        _notice.tryEmit("该模型不接受图片输入，已改用视觉模型生成描述后重发")
                        continue
                    }
                    // 接口不认 service_tier（Fast）：去掉该字段按 Standard 重发一次
                    if (failure != null && params.serviceTier.isNotBlank() &&
                        _streamingText.value.isBlank() && looksLikeServiceTierRejection(failure!!)
                    ) {
                        params = params.copy(serviceTier = "")
                        failure = null
                        _streamingText.value = ""
                        _streamingReasoning.value = ""
                        _notice.tryEmit("该接口不支持 Fast 加速，已按 Standard 重发")
                        continue
                    }
                    // 接口不支持 tools：去掉工具重发一次，保证对话本身可用
                    if (failure != null && params.tools.isNotEmpty() &&
                        _streamingText.value.isBlank() && looksLikeToolsRejection(failure!!)
                    ) {
                        params = params.copy(tools = emptyList(), executeTool = null)
                        failure = null
                        _streamingText.value = ""
                        _streamingReasoning.value = ""
                        _notice.tryEmit("该接口不支持工具调用，已关闭工具重发")
                        continue
                    }
                    if (!retry) break
                    retried = true
                    failure = null
                    _streamingText.value = ""
                    _streamingReasoning.value = ""
                    _notice.tryEmit("响应中断，正在自动重试…")
                }
                // 豆包等方舟思考模型可能把额度全用在思考上，关掉思考再要一次正文
                if (provider.baseUrl.contains("volces", ignoreCase = true) &&
                    _streamingText.value.isBlank()
                ) {
                    failure = null
                    _streamingText.value = ""
                    _streamingReasoning.value = ""
                    ChatApi.stream(provider, params.copy(disableThinking = true)).collect { event ->
                        when (event) {
                            is StreamEvent.Delta -> {
                                _streamingStatus.value = ""
                                _streamingText.value += event.text
                            }
                            is StreamEvent.Reasoning -> {
                                _streamingStatus.value = ""
                                _streamingReasoning.value += event.text
                            }
                            is StreamEvent.Status -> _streamingStatus.value = event.text
                            is StreamEvent.Failed -> failure = event.message
                            StreamEvent.Completed -> Unit
                        }
                    }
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
                    } else if (!cancelled) {
                        repository.addMessage(
                            conversationId,
                            "assistant",
                            "「$model」没有返回内容，请重试或检查该模型配置",
                            "",
                            isError = true,
                            model = model
                        )
                    }
                    repository.touch(conversationId)
                    _isStreaming.value = false
                    _streamingText.value = ""
                    _streamingReasoning.value = ""
                    _streamingModel.value = ""
                    _streamingStatus.value = ""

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
                            runCatching { maybeAutoTitle(conversationId, provider, model) }
                            runCatching { maybeSummarize(conversationId, provider, model) }
                        }
                    }
                }
            }

            // 响应结束后异步生成图片描述，供后续对话注入文字、避免重复发送原图
            if (!cancelled && needDigest) {
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching { generateImageDigests(conversationId, provider, model) }
                }
            }

            if (failure != null && !cancelled) {
                _notice.tryEmit(ErrorText.friendly(failure))
            }
        }
    }

    /**
     * 群聊：按建群时的成员顺序，逐个模型生成回复。
     * 每个成员都能看到之前成员的发言，最后按各自模型名落库。
     */
    private suspend fun startGroupGeneration(
        conversationId: Long,
        conversation: Conversation,
        participants: List<GroupParticipant>
    ) {
        val registry = providers.value
        val targets = participants.mapNotNull { participant ->
            val provider = registry.firstOrNull { it.id == participant.providerId }
                ?: return@mapNotNull null
            if (provider.apiKey.isBlank() || provider.isVideo) return@mapNotNull null
            val model = participant.model
                .takeIf { it in provider.modelList }
                ?: provider.modelList.firstOrNull().orEmpty()
            if (model.isBlank()) return@mapNotNull null
            provider to model
        }.distinctBy { it.first.id to it.second }

        if (targets.isEmpty()) {
            _notice.tryEmit("群聊成员均不可用，请检查供应商配置")
            return
        }

        _isStreaming.value = true
        var cancelled = false
        var lastFailure: String? = null

        try {
            targets.forEach { (provider, model) ->
                _streamingModel.value = model
                _streamingText.value = ""
                _streamingReasoning.value = ""
                _streamingStatus.value = ""
                var failure: String? = null
                val ark = provider.baseUrl.contains("volces", ignoreCase = true)

                try {
                    val allMessages = withContext(Dispatchers.IO) {
                        repository.getMessages(conversationId)
                            .filter { !it.isError && (it.content.isNotBlank() || it.attachments.isNotBlank()) }
                    }
                    val history = withContext(Dispatchers.IO) {
                        buildHistory(
                            allMessages,
                            conversation.summarizedUpTo,
                            speakerNames = true,
                            supportsAudio = provider.protocol != Provider.PROTOCOL_ANTHROPIC,
                            nativeImage = MediaCapability.supportsNativeImage(provider, model) != false
                        )
                    }
                    val (tools, toolExecutor) = toolsConfig()
                    val params = ChatParams(
                        model = model,
                        messages = history,
                        systemPrompt = listOf(
                            settings.systemPrompt,
                            ABILITY_LIMITS,
                            conversation.summary.takeIf { it.isNotBlank() }
                                ?.let { "【对话历史摘要】$it" }
                                .orEmpty(),
                            "你叫「$model」，正在一个多 AI 群聊中。请直接以你自己的身份回答，" +
                                "不要替其他成员发言，也不要模仿他人。"
                        ).filter { it.isNotBlank() }.joinToString("\n\n"),
                        temperature = settings.temperature,
                        maxTokens = settings.maxTokens,
                        reasoningEffort = settings.reasoningEffort,
                        serviceTier = if (settings.fastMode) "priority" else "",
                        tools = tools,
                        executeTool = toolExecutor
                    )

                    suspend fun streamOnce(disableThinking: Boolean): String? {
                        var result: String? = null
                        var retried = false
                        while (true) {
                            var retry = false
                            ChatApi.stream(provider, params.copy(disableThinking = disableThinking))
                                .collect { event ->
                                    when (event) {
                                        is StreamEvent.Delta -> {
                                            _streamingStatus.value = ""
                                            _streamingText.value += event.text
                                        }
                                        is StreamEvent.Reasoning -> {
                                            _streamingStatus.value = ""
                                            _streamingReasoning.value += event.text
                                        }
                                        is StreamEvent.Status -> _streamingStatus.value = event.text
                                        is StreamEvent.Failed -> {
                                            result = event.message
                                            retry = event.retryable && !retried &&
                                                _streamingText.value.isBlank()
                                        }
                                        StreamEvent.Completed -> Unit
                                    }
                                }
                            if (!retry) break
                            retried = true
                            result = null
                            _streamingText.value = ""
                            _streamingReasoning.value = ""
                        }
                        return result
                    }

                    failure = streamOnce(disableThinking = false)
                    // 豆包等方舟思考模型可能把额度全用在思考上，关掉思考再要一次正文
                    if (ark && _streamingText.value.isBlank()) {
                        _streamingText.value = ""
                        _streamingReasoning.value = ""
                        failure = streamOnce(disableThinking = true)
                    }
                    if (failure == null && _streamingText.value.isBlank() &&
                        _streamingReasoning.value.isNotBlank()
                    ) {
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
                        } else if (!cancelled) {
                            // 完全没有任何输出时也要留一条可见记录，避免成员静默消失
                            repository.addMessage(
                                conversationId,
                                "assistant",
                                "「$model」没有返回内容，请重试或检查该模型配置",
                                "",
                                isError = true,
                                model = model
                            )
                        }
                        repository.touch(conversationId)
                    }
                    if (failure != null) lastFailure = "「$model」$failure"
                }
            }
        } finally {
            withContext(NonCancellable) {
                _isStreaming.value = false
                _streamingText.value = ""
                _streamingReasoning.value = ""
                _streamingModel.value = ""
                _streamingStatus.value = ""
            }
        }

        if (!cancelled) {
            lastFailure?.let { _notice.tryEmit(ErrorText.friendly(it)) }
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { generateImageDigests(conversationId, targets.first().first, targets.first().second) }
            }
        }
    }

    /**
     * 省 token 的历史构建：
     * 1. 只保留最近 12 条，更早的消息压成一段摘要；
     * 2. 只有最新一条用户消息里的图片会真的发送原图；
     * 3. 旧图片仅在话题与图片相关时注入已生成的文字描述，否则完全不注入。
     */
    private fun buildHistory(
        all: List<Message>,
        summarizedUpTo: Long,
        speakerNames: Boolean = false,
        supportsAudio: Boolean = true,
        nativeVideo: Boolean = false,
        nativeImage: Boolean = true,
        videoLimitBytes: Long = MediaCapability.MAX_NATIVE_VIDEO_BYTES,
        videoFramesFallback: Boolean = true
    ): List<ApiMessage> {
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
                val who = if (message.role == "user") {
                    "用户"
                } else if (speakerNames && message.model.isNotBlank()) {
                    message.model
                } else {
                    "助手"
                }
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
            val audios = mutableListOf<ApiAudio>()
            val videos = mutableListOf<ApiVideo>()
            val isLatestUser = message.role == "user" && message.id == latestUser?.id

            attachments.forEach { attachment ->
                when {
                    attachment.isImage -> {
                        when {
                            // 当前模型自己会看图：直接给原图，效果最好、也不额外花描述请求
                            isLatestUser && nativeImage ->
                                AttachmentStore.readBase64(attachment)?.let {
                                    images += ApiImage(attachment.mime, it)
                                }
                            // 当前模型看不了图：用视觉模型生成的描述代替原图
                            isLatestUser -> {
                                val content = attachment.digest.ifBlank {
                                    "（当前模型不支持看图，也没能生成图片描述）"
                                }
                                parts += "【图片：${attachment.name}】$content"
                            }
                            wantsImage -> {
                                val content = attachment.digest.ifBlank { "（图片内容未记录）" }
                                parts += "【图片：${attachment.name}】$content"
                            }
                            // 与当前话题无关：不注入，节省 token
                        }
                    }

                    attachment.isVideo -> {
                        val duration = AttachmentStore.durationText(attachment.durationMs)
                        val header = "【视频：${attachment.name}" +
                            (if (duration.isNotBlank()) "，时长 $duration" else "") + "】"
                        if (isLatestUser && nativeVideo &&
                            MediaCapability.canSendNatively(attachment, videoLimitBytes)
                        ) {
                            val base64 = AttachmentStore.readBase64(attachment.path)
                            if (base64 != null) {
                                videos += ApiVideo(attachment.mime, base64)
                                // 同时附少量关键帧：中转站有可能把 video_url 丢掉却不报错，
                                // 模型就只剩文字、什么都看不到，附几帧至少能看见画面
                                val frames = if (videoFramesFallback) {
                                    AttachmentStore.existingFrames(attachment)
                                        .take(3)
                                        .mapNotNull { AttachmentStore.readBase64(it) }
                                } else {
                                    emptyList()
                                }
                                frames.forEach { images += ApiImage("image/jpeg", it) }
                                parts += if (frames.isEmpty()) {
                                    header + "（视频原文件已随消息上传，含原声音轨；请直接按这段视频作答）"
                                } else {
                                    header + "（视频原文件已随消息上传，含原声音轨，请优先按视频理解；" +
                                        "若你这侧读不到视频，就按随后附上的 ${frames.size} 张关键帧描述画面）"
                                }
                            } else {
                                parts += header + "（视频读取失败）"
                            }
                        } else if (isLatestUser) {
                            val frames = AttachmentStore.existingFrames(attachment)
                            val picked = frames.take(MAX_VIDEO_FRAMES_IN_CONTEXT)
                            picked.forEach { path ->
                                AttachmentStore.readBase64(path)?.let {
                                    images += ApiImage("image/jpeg", it)
                                }
                            }
                            parts += if (picked.isEmpty()) {
                                header + "（未能抽取画面，无法查看内容）"
                            } else {
                                header + "下面 ${picked.size} 张图片是按时间顺序从这段视频里截取的关键帧，" +
                                    "请把它们当作同一段视频的不同时刻来理解，不要当成互不相关的图片。"
                            }
                        } else {
                            val content = attachment.digest.ifBlank { "（视频内容未记录）" }
                            parts += "$header$content"
                        }
                    }

                    attachment.isAudio -> {
                        val duration = AttachmentStore.durationText(attachment.durationMs)
                        val header = "【语音：${attachment.name}" +
                            (if (duration.isNotBlank()) "，时长 $duration" else "") + "】"
                        if (isLatestUser && supportsAudio) {
                            AttachmentStore.readBase64(attachment)?.let {
                                audios += ApiAudio(attachment.mime, it)
                            }
                            parts += header + "（音频内容见随消息附带的音频）"
                        } else {
                            parts += header + if (supportsAudio) {
                                "（历史语音未重复上传，按对话内容理解即可）"
                            } else {
                                "（当前模型不支持音频输入，音频未被解析）"
                            }
                        }
                    }

                    else -> {
                        val content = AttachmentStore.readText(attachment)
                        if (content.isNotBlank()) {
                            val limit = if (isLatestUser) 12_000 else 800
                            parts += "【附件：${attachment.name}】\n" + content.take(limit)
                        }
                    }
                }
            }

            if (parts.any { it.isNotBlank() } || images.isNotEmpty() ||
                audios.isNotEmpty() || videos.isNotEmpty()
            ) {
                result += ApiMessage(
                    role = message.role,
                    content = parts.filter { it.isNotBlank() }.joinToString("\n\n"),
                    images = images,
                    audios = audios,
                    videos = videos
                )
            }
        }

        return result
    }

    /** 为最新一条带图/带视频消息生成文字描述并落库，后续对话不再重复发送原始内容 */
    private suspend fun generateImageDigests(
        conversationId: Long,
        provider: Provider,
        model: String
    ) {
        val message = repository.getMessages(conversationId)
            .lastOrNull { it.role == "user" && it.attachments.isNotBlank() }
            ?: return
        val attachments = Attachment.decode(message.attachments)
        if (attachments.none { (it.isImage || it.isVideo) && it.digest.isBlank() }) return

        var changed = false
        val updated = attachments.map { attachment ->
            if (!(attachment.isImage || attachment.isVideo) || attachment.digest.isNotBlank()) {
                attachment
            } else {
                val (visionProvider, visionModelName) = resolveVisionTarget(provider, model)
                val caption = if (attachment.isVideo) {
                    val frames = AttachmentStore.existingFrames(attachment)
                        .take(VIDEO_DIGEST_FRAMES)
                        .mapNotNull { AttachmentStore.readBase64(it) }
                    if (frames.isEmpty()) {
                        ""
                    } else {
                        describeFrames(visionProvider, visionModelName, attachment, frames)
                    }
                } else {
                    val base64 = AttachmentStore.readBase64(attachment) ?: return@map attachment
                    describeImage(visionProvider, visionModelName, attachment, base64)
                }
                if (caption.isBlank()) {
                    if (!visionWarned) {
                        visionWarned = true
                        _notice.tryEmit(
                            if (settings.visionModel.isBlank()) {
                                "当前模型看不了图片，且没配「图像理解」视觉模型，图片内容未能解析"
                            } else {
                                "图片/视频描述生成失败，请检查「图像理解」模型配置"
                            }
                        )
                    }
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

    /** 视频没有原生输入能力时的兜底：拿关键帧让识图模型写成一段描述 */
    private suspend fun describeFrames(
        provider: Provider,
        model: String,
        attachment: Attachment,
        frames: List<String>
    ): String {
        val duration = AttachmentStore.durationText(attachment.durationMs)
        val prompt = "下面 ${frames.size} 张图片是从同一段视频按时间顺序截取的关键帧" +
            (if (duration.isNotBlank()) "（视频时长 $duration）" else "") +
            "。请用中文客观描述这段视频：发生了什么、场景、主体、画面中的文字（OCR）。" +
            "150 字以内，不要评价，不要逐帧罗列。"
        val params = ChatParams(
            model = model,
            messages = listOf(
                ApiMessage(
                    role = "user",
                    content = prompt,
                    images = frames.map { ApiImage("image/jpeg", it) }
                )
            ),
            systemPrompt = "你是视频内容理解助手。",
            temperature = 0.2f,
            maxTokens = 320
        )
        val builder = StringBuilder()
        return runCatching {
            ChatApi.stream(provider, params).collect { event ->
                if (event is StreamEvent.Delta) builder.append(event.text)
            }
            builder.toString().trim()
        }.getOrDefault("")
    }

    /** 识图模型：优先用当前会话的模型（它自己会看图），看不了才用设置里指定的视觉模型 */
    private fun resolveVisionTarget(provider: Provider, model: String): Pair<Provider, String> {
        if (MediaCapability.supportsNativeImage(provider, model) != false) return provider to model
        val visionModel = settings.visionModel.trim()
        if (visionModel.isBlank()) return provider to model
        val target = settings.visionProviderId
            ?.let { id -> providers.value.firstOrNull { it.id == id } }
            ?: provider
        return target to visionModel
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

    /**
     * 自动总结对话名称：前几轮对话结束后，让模型把内容压成一句短标题。
     * 仅在标题仍是首条消息截断生成的默认值时替换，避免覆盖用户手动改过的名字。
     */
    private suspend fun maybeAutoTitle(
        conversationId: Long,
        provider: Provider,
        model: String
    ) {
        val conversation = repository.getConversation(conversationId) ?: return
        if (conversation.isGroup) return

        val messages = repository.getMessages(conversationId)
            .filter { !it.isError && (it.content.isNotBlank() || it.attachments.isNotBlank()) }
        // 只在对话刚开始时尝试，避免每轮都请求
        val assistantCount = messages.count { it.role == "assistant" }
        if (assistantCount !in 1..2) return

        val firstUser = messages.firstOrNull { it.role == "user" } ?: return
        // 用户手动改过名字就不再自动覆盖
        if (conversation.title != titleFrom(firstUser.content)) return

        val exchange = messages.take(6).joinToString("\n") { message ->
            val who = if (message.role == "user") "用户" else "助手"
            "$who：${message.content.replace('\n', ' ').take(400)}"
        }.take(2_400)
        if (exchange.isBlank()) return

        val params = ChatParams(
            model = model,
            messages = listOf(
                ApiMessage(
                    "user",
                    "为下面的对话起一个简短标题，概括主题即可。\n" +
                        "要求：中文不超过 12 个字（英文不超过 6 个单词），只输出标题本身，" +
                        "不要引号、标点、序号或「标题：」前缀。\n\n$exchange"
                )
            ),
            systemPrompt = "你是对话标题生成器，只输出一行标题正文。",
            temperature = 0.3f,
            maxTokens = 40
        )
        val builder = StringBuilder()
        runCatching {
            ChatApi.stream(provider, params).collect { event ->
                if (event is StreamEvent.Delta) builder.append(event.text)
            }
        }
        val title = builder.toString()
            .lineSequence()
            .firstOrNull()
            .orEmpty()
            .trim()
            .trim('"', '\'', '“', '”', '「', '」', '『', '』', '《', '》', '【', '】')
            .removePrefix("标题：")
            .removePrefix("标题:")
            .trim()
        if (title.isBlank()) return
        val finalTitle = if (title.length > 20) title.take(20) + "…" else title
        if (finalTitle == conversation.title) return
        repository.renameConversation(conversation, finalTitle)
    }

    // ------------------------------------------------------------ 应用更新

    /** 检查更新；非手动时 6 小时内最多自动检查一次 */
    fun checkForUpdates(manual: Boolean) {
        val state = _updateState.value
        if (state.checking || state.downloading) return
        if (!manual && System.currentTimeMillis() - settings.lastUpdateCheck < 6 * 60 * 60 * 1000L) {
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
                    UpdateChecker.download(info.url, target, mirror = info.mirrorUrl) { read, total ->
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

    /** 汇总所有可用工具：联网搜索 + 文件读写；参数用于模式预设临时覆盖开关 */
    private fun toolsConfig(
        webSearch: Boolean? = null,
        fileTools: Boolean? = null
    ): Pair<List<ApiTool>, (suspend (ApiToolCall) -> String)?> {
        val (searchTools, searchExec) = searchConfig(webSearch)
        val (fileToolsList, fileExec) = fileConfig(fileTools)
        val tools = searchTools + fileToolsList
        if (tools.isEmpty()) return emptyList<ApiTool>() to null
        val executor: suspend (ApiToolCall) -> String = { call ->
            when (call.name) {
                "file_write", "file_read", "file_list" ->
                    fileExec?.invoke(call) ?: "文件工具当前不可用"
                else -> searchExec?.invoke(call) ?: "搜索工具当前不可用"
            }
        }
        return tools to executor
    }

    /**
     * 文件工具：模型可以把结果写成文件交付，也可以读回自己写过的文件。
     * 统一落在应用私有 outputs 目录，只能写文本。
     */
    private fun fileConfig(forceOn: Boolean? = null): Pair<List<ApiTool>, (suspend (ApiToolCall) -> String)?> {
        if (!(forceOn ?: settings.fileToolsEnabled)) return emptyList<ApiTool>() to null
        val context = settings.appContext

        val writeTool = ApiTool(
            name = "file_write",
            description = "把文本内容写成文件并保存到本机，用于交付成果。" +
                "当用户要你产出文档、报告、清单、代码、表格(csv)、网页(html)等文件时调用。" +
                "文件名要带扩展名，例如 学习计划.md、分析报告.md、数据.csv、index.html。",
            parameters = JSONObject().apply {
                put("type", "object")
                put("properties", JSONObject().apply {
                    put("name", JSONObject().apply {
                        put("type", "string")
                        put("description", "文件名，含扩展名，不要带路径")
                    })
                    put("content", JSONObject().apply {
                        put("type", "string")
                        put("description", "文件完整内容")
                    })
                })
                put("required", JSONArray().put("name").put("content"))
            }
        )

        val readTool = ApiTool(
            name = "file_read",
            description = "读取之前写入过的文件内容，用于续写、修改或核对。",
            parameters = JSONObject().apply {
                put("type", "object")
                put("properties", JSONObject().apply {
                    put("name", JSONObject().apply {
                        put("type", "string")
                        put("description", "文件名，含扩展名")
                    })
                })
                put("required", JSONArray().put("name"))
            }
        )

        val listTool = ApiTool(
            name = "file_list",
            description = "列出当前已经产出的所有文件。",
            parameters = JSONObject().apply {
                put("type", "object")
                put("properties", JSONObject())
                put("required", JSONArray())
            }
        )

        val executor: suspend (ApiToolCall) -> String = { call ->
            val args = runCatching { JSONObject(call.arguments.ifBlank { "{}" }) }
                .getOrDefault(JSONObject())
            when (call.name) {
                "file_write" -> {
                    val name = args.optString("name").trim()
                    val content = args.optString("content")
                    if (name.isBlank()) {
                        "缺少文件名，请用 name 字段给出带扩展名的文件名"
                    } else if (content.isEmpty()) {
                        "内容为空，未写入。请在 content 里给出完整内容"
                    } else {
                        val file = FileVault.write(context, name, content)
                        _notice.tryEmit("已生成文件 ${file.name}")
                        "已写入 ${file.name}（${file.length()} 字节）。用户可在侧边栏「文件产物」里打开或导出。"
                    }
                }
                "file_read" -> {
                    val name = args.optString("name").trim()
                    val result = FileVault.read(context, name)
                    when {
                        result == null -> "没有找到 $name，可以先用 file_list 看有哪些文件"
                        result.second -> result.first + "\n……（内容过长，已截断）"
                        else -> result.first
                    }
                }
                else -> {
                    val files = FileVault.list(context)
                    if (files.isEmpty()) {
                        "还没有产出文件"
                    } else {
                        files.joinToString("\n") { "${it.name}（${it.length()} 字节）" }
                    }
                }
            }
        }
        return listOf(writeTool, readTool, listTool) to executor
    }

    /**
     * 联网搜索工具：开启且填写了搜索 Key 时，向模型暴露 web_search 工具，
     * 由模型自行决定是否搜索、搜索什么。
     */
    private fun searchConfig(forceOn: Boolean? = null): Pair<List<ApiTool>, (suspend (ApiToolCall) -> String)?> {
        if (!(forceOn ?: settings.webSearchEnabled)) return emptyList<ApiTool>() to null
        val apiKey = settings.searchApiKey.trim()
        if (apiKey.isBlank()) return emptyList<ApiTool>() to null

        val tool = ApiTool(
            name = "web_search",
            description = "联网搜索网页，获取实时信息、新闻和最新数据。当问题涉及近期事件、" +
                "实时数据或你不确定的事实时，先调用它再回答。",
            parameters = JSONObject().apply {
                put("type", "object")
                put("properties", JSONObject().apply {
                    put("query", JSONObject().apply {
                        put("type", "string")
                        put("description", "搜索关键词，尽量简短准确")
                    })
                })
                put("required", JSONArray().put("query"))
            }
        )
        val provider = if (settings.searchProvider == SettingsStore.SEARCH_TAVILY) {
            WebSearch.PROVIDER_TAVILY
        } else {
            WebSearch.PROVIDER_BOCHA
        }
        val executor: suspend (ApiToolCall) -> String = { call ->
            val query = runCatching { JSONObject(call.arguments).optString("query") }
                .getOrNull()
                ?.trim()
                .orEmpty()
                .ifBlank { call.arguments }
            WebSearch.search(provider, apiKey, query)
        }
        return listOf(tool) to executor
    }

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

/** 接口是否因为 service_tier 字段拒收请求 */
private fun looksLikeServiceTierRejection(message: String): Boolean {
    val text = message.lowercase()
    val mentionsField = text.contains("service_tier") || text.contains("service tier")
    val looksRejected = text.contains("400") || text.contains("422") ||
        text.contains("unsupported") || text.contains("unknown") ||
        text.contains("unrecognized") || text.contains("unexpected") ||
        text.contains("invalid") || text.contains("不支持") || text.contains("参数")
    return mentionsField && looksRejected
}

/** 接口是否因为 tools 字段拒收请求 */
private fun looksLikeToolsRejection(message: String): Boolean {
    val text = message.lowercase()
    val mentionsTools = text.contains("tool") || text.contains("function") || text.contains("工具")
    val looksRejected = text.contains("400") || text.contains("422") ||
        text.contains("unsupported") || text.contains("not supported") ||
        text.contains("unknown") || text.contains("unrecognized") ||
        text.contains("invalid") || text.contains("不支持") || text.contains("参数")
    return mentionsTools && looksRejected
}

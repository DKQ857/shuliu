package com.apichat.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.apichat.app.api.ApiMessage
import com.apichat.app.api.ChatApi
import com.apichat.app.api.ChatParams
import com.apichat.app.api.StreamEvent
import com.apichat.app.api.VideoApi
import com.apichat.app.api.VideoEvent
import com.apichat.app.api.VideoRequest
import com.apichat.app.data.ChatRepository
import com.apichat.app.data.Conversation
import com.apichat.app.data.Message
import com.apichat.app.data.Provider
import com.apichat.app.data.SettingsStore
import kotlinx.coroutines.CancellationException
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

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val repository: ChatRepository,
    val settings: SettingsStore
) : ViewModel() {

    val conversations: StateFlow<List<Conversation>> = repository.conversations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val providers: StateFlow<List<Provider>> = repository.providers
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

    private val _isStreaming = MutableStateFlow(false)
    val isStreaming: StateFlow<Boolean> = _isStreaming.asStateFlow()

    private val _streamingText = MutableStateFlow("")
    val streamingText: StateFlow<String> = _streamingText.asStateFlow()

    private val _streamingReasoning = MutableStateFlow("")
    val streamingReasoning: StateFlow<String> = _streamingReasoning.asStateFlow()

    private val _notice = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val notice = _notice.asSharedFlow()

    private var generationJob: Job? = null

    // ------------------------------------------------------------ 会话操作

    fun updateInput(value: String) {
        _input.value = value
    }

    fun newConversation() {
        stopGeneration()
        _currentId.value = null
        _input.value = ""
    }

    fun selectConversation(id: Long) {
        if (_currentId.value == id) return
        stopGeneration()
        _currentId.value = id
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
        if (text.isEmpty() || _isStreaming.value) return
        _input.value = ""
        viewModelScope.launch {
            val conversation = ensureConversation(text)
            repository.addMessage(conversation.id, "user", text)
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
                val history = repository.getMessages(conversationId)
                    .filter { !it.isError && it.content.isNotBlank() }
                    .map { ApiMessage(it.role, it.content) }
                val params = ChatParams(
                    model = model,
                    messages = history,
                    systemPrompt = settings.systemPrompt,
                    temperature = settings.temperature,
                    maxTokens = settings.maxTokens
                )
                ChatApi.stream(provider, params).collect { event ->
                    when (event) {
                        is StreamEvent.Delta -> _streamingText.value += event.text
                        is StreamEvent.Reasoning -> _streamingReasoning.value += event.text
                        is StreamEvent.Failed -> failure = event.message
                        StreamEvent.Completed -> Unit
                    }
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
                    if (content.isNotBlank() || reasoning.isNotBlank()) {
                        repository.addMessage(conversationId, "assistant", content, reasoning)
                    } else if (failure != null && !cancelled) {
                        repository.addMessage(conversationId, "assistant", failure!!, isError = true)
                    }
                    repository.touch(conversationId)
                    _isStreaming.value = false
                    _streamingText.value = ""
                    _streamingReasoning.value = ""
                }
            }

            if (failure != null && !cancelled) {
                _notice.tryEmit(failure!!)
            }
        }
    }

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
            !storedModel.isNullOrBlank() -> storedModel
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
        if (!stored.isNullOrBlank()) return stored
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

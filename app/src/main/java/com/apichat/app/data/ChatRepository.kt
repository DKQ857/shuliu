package com.apichat.app.data

import kotlinx.coroutines.flow.Flow

class ChatRepository(private val dao: ChatDao) {

    val conversations: Flow<List<Conversation>> = dao.observeConversations()
    val providers: Flow<List<Provider>> = dao.observeProviders()
    val memories: Flow<List<Memory>> = dao.observeMemories()

    fun messages(conversationId: Long): Flow<List<Message>> = dao.observeMessages(conversationId)

    suspend fun createConversation(
        title: String = "新对话",
        providerId: Long? = null,
        model: String? = null,
        participants: String = ""
    ): Conversation {
        val conversation = Conversation(
            title = title,
            providerId = providerId,
            model = model,
            participants = participants,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        val id = dao.insertConversation(conversation)
        return conversation.copy(id = id)
    }

    suspend fun getConversation(id: Long): Conversation? = dao.getConversation(id)

    suspend fun renameConversation(conversation: Conversation, title: String) {
        dao.updateConversation(conversation.copy(title = title, updatedAt = System.currentTimeMillis()))
    }

    suspend fun updateConversation(conversation: Conversation) {
        dao.updateConversation(conversation.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun touch(conversationId: Long) {
        dao.getConversation(conversationId)?.let {
            dao.updateConversation(it.copy(updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun deleteConversation(id: Long) {
        dao.deleteMessages(id)
        dao.deleteConversation(id)
    }

    suspend fun addMessage(
        conversationId: Long,
        role: String,
        content: String,
        reasoning: String = "",
        isError: Boolean = false,
        videoUrl: String = "",
        taskId: String = "",
        mediaStatus: String = Message.MEDIA_NONE,
        attachments: String = "",
        model: String = ""
    ): Message {
        val message = Message(
            conversationId = conversationId,
            role = role,
            content = content,
            reasoning = reasoning,
            isError = isError,
            videoUrl = videoUrl,
            taskId = taskId,
            mediaStatus = mediaStatus,
            attachments = attachments,
            model = model,
            createdAt = System.currentTimeMillis()
        )
        val id = dao.insertMessage(message)
        return message.copy(id = id)
    }

    suspend fun updateMessage(message: Message) {
        dao.updateMessage(message)
    }

    suspend fun deleteMessage(messageId: Long) {
        dao.deleteMessage(messageId)
    }

    suspend fun deleteAssistantMessages(conversationId: Long) {
        dao.deleteAssistantMessages(conversationId)
    }

    suspend fun deleteAssistantMessagesAfter(conversationId: Long, afterId: Long) {
        dao.deleteAssistantMessagesAfter(conversationId, afterId)
    }

    suspend fun getMessages(conversationId: Long): List<Message> =
        dao.getMessages(conversationId)

    suspend fun addProvider(provider: Provider): Long = dao.insertProvider(provider)

    suspend fun updateProvider(provider: Provider) = dao.updateProvider(provider)

    suspend fun deleteProvider(provider: Provider) = dao.deleteProvider(provider)

    // ------------------------------------------------------------- 星云记忆

    suspend fun getMemories(): List<Memory> = dao.getMemories()

    suspend fun addMemory(memory: Memory): Long = dao.insertMemory(memory)

    suspend fun updateMemory(memory: Memory) = dao.updateMemory(memory)

    suspend fun deleteMemory(id: Long) = dao.deleteMemory(id)
}

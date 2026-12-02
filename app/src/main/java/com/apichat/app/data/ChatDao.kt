package com.apichat.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {

    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
    fun observeConversations(): Flow<List<Conversation>>

    @Query("SELECT * FROM conversations WHERE id = :id")
    suspend fun getConversation(id: Long): Conversation?

    @Insert
    suspend fun insertConversation(conversation: Conversation): Long

    @Update
    suspend fun updateConversation(conversation: Conversation)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversation(id: Long)

    @Query("DELETE FROM messages WHERE conversationId = :conversationId")
    suspend fun deleteMessages(conversationId: Long)

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC, id ASC")
    fun observeMessages(conversationId: Long): Flow<List<Message>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC, id ASC")
    suspend fun getMessages(conversationId: Long): List<Message>

    @Insert
    suspend fun insertMessage(message: Message): Long

    @Update
    suspend fun updateMessage(message: Message)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun deleteMessage(id: Long)

    @Query("DELETE FROM messages WHERE conversationId = :conversationId AND role = 'assistant'")
    suspend fun deleteAssistantMessages(conversationId: Long)

    @Query("DELETE FROM messages WHERE conversationId = :conversationId AND id > :afterId AND role = 'assistant'")
    suspend fun deleteAssistantMessagesAfter(conversationId: Long, afterId: Long)

    @Query("SELECT * FROM providers ORDER BY createdAt ASC")
    fun observeProviders(): Flow<List<Provider>>

    @Query("SELECT * FROM providers WHERE id = :id")
    suspend fun getProvider(id: Long): Provider?

    @Insert
    suspend fun insertProvider(provider: Provider): Long

    @Update
    suspend fun updateProvider(provider: Provider)

    @Delete
    suspend fun deleteProvider(provider: Provider)

    // ------------------------------------------------------------- 星云记忆

    @Query("SELECT * FROM memories ORDER BY pinned DESC, updatedAt DESC")
    fun observeMemories(): Flow<List<Memory>>

    @Query("SELECT * FROM memories")
    suspend fun getMemories(): List<Memory>

    @Insert
    suspend fun insertMemory(memory: Memory): Long

    @Update
    suspend fun updateMemory(memory: Memory)

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun deleteMemory(id: Long)
}

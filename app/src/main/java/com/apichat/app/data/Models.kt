package com.apichat.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject

/** 会话 */
@Entity(tableName = "conversations")
data class Conversation(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String = "新对话",
    val providerId: Long? = null,
    val model: String? = null,
    /** 滚动摘要：更早对话的模型级压缩结果 */
    val summary: String = "",
    /** 已经并入摘要的最后一条消息 id */
    val summarizedUpTo: Long = 0,
    /** 群聊成员 JSON；成员数 >= 2 时按群聊处理 */
    val participants: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val participantList: List<GroupParticipant>
        get() = GroupParticipant.decode(participants)

    val isGroup: Boolean
        get() = participantList.size >= 2
}

/** 群聊成员：一个供应商下的一个模型 */
data class GroupParticipant(
    val providerId: Long,
    val model: String,
    /** 自定义头像本地文件路径；空则使用官方标志 */
    val avatarPath: String = ""
) {
    companion object {
        fun encode(list: List<GroupParticipant>): String {
            if (list.isEmpty()) return ""
            val array = JSONArray()
            list.forEach { item ->
                array.put(
                    JSONObject()
                        .put("providerId", item.providerId)
                        .put("model", item.model)
                        .apply {
                            if (item.avatarPath.isNotBlank()) {
                                put("avatarPath", item.avatarPath)
                            }
                        }
                )
            }
            return array.toString()
        }

        fun decode(raw: String): List<GroupParticipant> {
            if (raw.isBlank()) return emptyList()
            return runCatching {
                val array = JSONArray(raw)
                (0 until array.length()).mapNotNull { index ->
                    val obj = array.optJSONObject(index) ?: return@mapNotNull null
                    val providerId = obj.optLong("providerId", -1)
                    val model = obj.optString("model").trim()
                    if (providerId <= 0 || model.isEmpty()) {
                        null
                    } else {
                        GroupParticipant(
                            providerId = providerId,
                            model = model,
                            avatarPath = obj.optString("avatarPath", "").orEmpty()
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}

/** 消息 */
@Entity(
    tableName = "messages",
    indices = [Index("conversationId")]
)
data class Message(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    val role: String,
    val content: String,
    val reasoning: String = "",
    val isError: Boolean = false,
    val videoUrl: String = "",
    val taskId: String = "",
    val mediaStatus: String = MEDIA_NONE,
    /** 附件 JSON（见 Attachment.encode） */
    val attachments: String = "",
    /** 生成该条回复的模型名，用于显示供应商图标 */
    val model: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val MEDIA_NONE = ""
        const val MEDIA_QUEUED = "queued"
        const val MEDIA_RUNNING = "running"
        const val MEDIA_DONE = "done"
        const val MEDIA_FAILED = "failed"
    }
}

/** 供应商 */
@Entity(tableName = "providers")
data class Provider(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val protocol: String = PROTOCOL_OPENAI,
    val baseUrl: String,
    val apiKey: String = "",
    val models: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val modelList: List<String>
        get() = models.split(',', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    /** 是否为视频生成协议 */
    val isVideo: Boolean
        get() = protocol == PROTOCOL_VOLC_VIDEO || protocol == PROTOCOL_WANX_VIDEO

    companion object {
        const val PROTOCOL_OPENAI = "openai"
        const val PROTOCOL_ANTHROPIC = "anthropic"
        /** OpenAI Responses API：/responses，支持音频直传与 video_read 视频理解 */
        const val PROTOCOL_RESPONSES = "responses"
        const val PROTOCOL_VOLC_VIDEO = "volc-video"
        const val PROTOCOL_WANX_VIDEO = "wanx-video"
    }
}

/** 长期记忆（星云记忆库） */
@Entity(tableName = "memories")
data class Memory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val content: String,
    val tags: String = "",
    val kind: String = KIND_FACT,
    val importance: Int = 3,
    val sourceWeight: Float = 1f,
    val conversationId: Long? = null,
    val pinned: Boolean = false,
    val recallCount: Int = 0,
    val lastRecalledAt: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val tagList: List<String>
        get() = tags.split(',', '，')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    companion object {
        const val KIND_FACT = "fact"
        const val KIND_PROFILE = "profile"
        const val KIND_PROMISE = "promise"
        const val KIND_TACT = "tact"

        fun kindLabel(kind: String): String = when (kind) {
            KIND_PROFILE -> "画像"
            KIND_PROMISE -> "约定"
            KIND_TACT -> "偏好"
            else -> "事实"
        }
    }
}

/** 预设模板，方便快速接入常见服务商 */
data class ProviderPreset(
    val label: String,
    val name: String,
    val protocol: String,
    val baseUrl: String,
    val models: List<String>
)

object ProviderPresets {
    val all: List<ProviderPreset> = listOf(
        ProviderPreset(
            label = "OpenAI",
            name = "OpenAI",
            protocol = Provider.PROTOCOL_OPENAI,
            baseUrl = "https://api.openai.com/v1",
            models = listOf("gpt-4o", "gpt-4o-mini", "gpt-4.1", "o3-mini")
        ),
        ProviderPreset(
            label = "DeepSeek",
            name = "DeepSeek",
            protocol = Provider.PROTOCOL_OPENAI,
            baseUrl = "https://api.deepseek.com/v1",
            models = listOf("deepseek-chat", "deepseek-reasoner")
        ),
        ProviderPreset(
            label = "Kimi",
            name = "Kimi",
            protocol = Provider.PROTOCOL_OPENAI,
            baseUrl = "https://api.moonshot.cn/v1",
            models = listOf("kimi-latest", "moonshot-v1-8k", "moonshot-v1-32k")
        ),
        ProviderPreset(
            label = "通义千问",
            name = "通义千问",
            protocol = Provider.PROTOCOL_OPENAI,
            baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
            models = listOf("qwen-plus", "qwen-max", "qwen-turbo")
        ),
        ProviderPreset(
            label = "智谱 GLM",
            name = "智谱 GLM",
            protocol = Provider.PROTOCOL_OPENAI,
            baseUrl = "https://open.bigmodel.cn/api/paas/v4",
            models = listOf("glm-4-plus", "glm-4-air", "glm-4-flash")
        ),
        ProviderPreset(
            label = "硅基流动",
            name = "硅基流动",
            protocol = Provider.PROTOCOL_OPENAI,
            baseUrl = "https://api.siliconflow.cn/v1",
            models = listOf("deepseek-ai/DeepSeek-V3", "Qwen/Qwen2.5-72B-Instruct")
        ),
        ProviderPreset(
            label = "OpenRouter",
            name = "OpenRouter",
            protocol = Provider.PROTOCOL_OPENAI,
            baseUrl = "https://openrouter.ai/api/v1",
            models = listOf("openai/gpt-4o", "anthropic/claude-sonnet-4", "google/gemini-2.5-pro")
        ),
        ProviderPreset(
            label = "Anthropic",
            name = "Anthropic",
            protocol = Provider.PROTOCOL_ANTHROPIC,
            baseUrl = "https://api.anthropic.com/v1",
            models = listOf("claude-sonnet-4-5", "claude-opus-4-1", "claude-3-5-haiku-latest")
        ),
        ProviderPreset(
            label = "火山方舟·视频",
            name = "火山方舟",
            protocol = Provider.PROTOCOL_VOLC_VIDEO,
            baseUrl = "https://ark.cn-beijing.volces.com/api/v3",
            models = listOf(
                "doubao-seedance-2-0-260128",
                "doubao-seedance-1-0-pro-250528",
                "doubao-seedance-1-0-lite-t2v-250428"
            )
        ),
        ProviderPreset(
            label = "通义万相·视频",
            name = "通义万相",
            protocol = Provider.PROTOCOL_WANX_VIDEO,
            baseUrl = "https://dashscope.aliyuncs.com/api/v1",
            models = listOf("wan2.6-t2v", "wan2.5-t2v-preview", "wan2.2-t2v-plus")
        ),
        ProviderPreset(
            label = "自定义",
            name = "",
            protocol = Provider.PROTOCOL_OPENAI,
            baseUrl = "",
            models = emptyList()
        )
    )
}

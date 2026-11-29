package com.apichat.app.data

import com.apichat.app.api.ApiMessage
import com.apichat.app.api.ChatApi
import com.apichat.app.api.ChatParams
import com.apichat.app.api.StreamEvent
import org.json.JSONArray
import kotlin.math.sqrt

/**
 * 星云记忆引擎（精简版）：
 * - 中文按二元组、英文按词切分，做字面匹配；
 * - 结合重要度与幂律衰减打分，被反复想起的记忆权重更高；
 * - 供提示词注入的记忆摘要带类型标签，便于模型自然使用。
 */
object MemoryEngine {

    data class Scored(val memory: Memory, val score: Float)

    data class Draft(
        val content: String,
        val tags: String,
        val kind: String,
        val importance: Int
    )

    fun tokens(text: String): Set<String> {
        if (text.isBlank()) return emptySet()
        val lower = text.lowercase()
        val result = mutableSetOf<String>()
        Regex("[a-z0-9_]{2,}").findAll(lower).forEach { result += it.value }
        Regex("[\u4e00-\u9fff]+").findAll(lower).forEach { run ->
            val value = run.value
            if (value.length == 1) {
                result += value
            } else {
                for (i in 0 until value.length - 1) {
                    result += value.substring(i, i + 2)
                }
            }
        }
        return result
    }

    fun score(memory: Memory, queryTokens: Set<String>, now: Long): Float {
        val memoryTokens = tokens(memory.content + " " + memory.tags)
        if (memoryTokens.isEmpty()) return 0f
        val overlap = queryTokens.count { memoryTokens.contains(it) }
        if (overlap == 0) return 0f

        val match = overlap.toFloat() / sqrt(memoryTokens.size.toFloat())
        val lastSeen = if (memory.lastRecalledAt > 0) memory.lastRecalledAt else memory.createdAt
        val ageDays = ((now - lastSeen).coerceAtLeast(0L) / 86_400_000f)
        // 幂律衰减：沉下去但不会消失
        val decay = (1f / sqrt(1f + ageDays)).coerceAtLeast(0.12f)
        val importance = 0.6f + memory.importance.coerceIn(1, 5) * 0.16f
        val pinned = if (memory.pinned) 1.6f else 1f
        return (0.5f + match) * importance * decay * pinned * memory.sourceWeight
    }

    fun recall(memories: List<Memory>, query: String, limit: Int = 5): List<Scored> {
        val queryTokens = tokens(query)
        if (queryTokens.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        return memories
            .map { Scored(it, score(it, queryTokens, now)) }
            .filter { it.score > 0.35f }
            .sortedByDescending { it.score }
            .take(limit)
    }

    fun contextBlock(memories: List<Memory>): String {
        if (memories.isEmpty()) return ""
        return buildString {
            append("【长期记忆 · 星云】以下是你记得的关于用户的信息，按需自然使用，不要生硬复述：\n")
            memories.forEachIndexed { index, memory ->
                append(index + 1).append(". ")
                val label = Memory.kindLabel(memory.kind)
                if (label != "事实") append("（$label）")
                append(memory.content)
                if (memory.tags.isNotBlank()) append(" [").append(memory.tags).append(']')
                append('\n')
            }
        }.trim()
    }

    /** 从一轮对话里提炼 0-2 条值得长期记住的信息 */
    suspend fun extract(
        provider: Provider,
        model: String,
        userText: String,
        assistantText: String
    ): List<Draft> {
        if (userText.isBlank()) return emptyList()
        val prompt = buildString {
            append("从下面这轮对话里提取值得长期记住的信息：用户身份、偏好、约定、重要事实或交流分寸。")
            append("没有值得记的就输出 []。最多 2 条，每条不超过 60 字。\n")
            append("只输出 JSON 数组，不要解释：\n")
            append("[{\"content\":\"...\",\"tags\":[\"标签1\",\"标签2\"],\"kind\":\"fact|profile|promise|tact\",\"importance\":3}]\n\n")
            append("用户：").append(userText.take(1500)).append('\n')
            append("助手：").append(assistantText.take(1500))
        }
        val params = ChatParams(
            model = model,
            messages = listOf(ApiMessage("user", prompt)),
            systemPrompt = "你是记忆整理器，只输出 JSON。",
            temperature = 0.2f,
            maxTokens = 420
        )
        val builder = StringBuilder()
        runCatching {
            ChatApi.stream(provider, params).collect { event ->
                if (event is StreamEvent.Delta) builder.append(event.text)
            }
        }
        return parseDrafts(builder.toString())
    }

    fun parseDrafts(raw: String): List<Draft> {
        val start = raw.indexOf('[')
        val end = raw.lastIndexOf(']')
        if (start < 0 || end <= start) return emptyList()
        return runCatching {
            val array = JSONArray(raw.substring(start, end + 1))
            (0 until array.length()).mapNotNull { index ->
                val json = array.optJSONObject(index) ?: return@mapNotNull null
                val content = json.optString("content").trim()
                if (content.isBlank() || content.length > 200) return@mapNotNull null
                val tagsArray = json.optJSONArray("tags")
                val tags = if (tagsArray == null) {
                    emptyList()
                } else {
                    (0 until tagsArray.length())
                        .mapNotNull { tagsArray.optString(it).trim().takeIf { tag -> tag.isNotBlank() } }
                        .take(4)
                }
                Draft(
                    content = content,
                    tags = tags.joinToString(","),
                    kind = when (json.optString("kind")) {
                        Memory.KIND_PROFILE -> Memory.KIND_PROFILE
                        Memory.KIND_PROMISE -> Memory.KIND_PROMISE
                        Memory.KIND_TACT -> Memory.KIND_TACT
                        else -> Memory.KIND_FACT
                    },
                    importance = json.optInt("importance", 3).coerceIn(1, 5)
                )
            }
        }.getOrDefault(emptyList())
    }

    /** 内容高度重合时视为同一条记忆，返回已有条目 */
    fun findDuplicate(existing: List<Memory>, draft: Draft): Memory? {
        val draftTokens = tokens(draft.content)
        if (draftTokens.isEmpty()) return null
        return existing.firstOrNull { memory ->
            if (memory.content == draft.content) return@firstOrNull true
            val memoryTokens = tokens(memory.content)
            if (memoryTokens.isEmpty()) return@firstOrNull false
            val union = draftTokens.union(memoryTokens).size.toFloat()
            draftTokens.intersect(memoryTokens).size / union >= 0.6f
        }
    }
}

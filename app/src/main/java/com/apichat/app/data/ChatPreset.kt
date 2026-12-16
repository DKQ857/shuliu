package com.apichat.app.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 模式预设：把「提示词 + 工具开关 + 推理档 + 温度」打包成一个可切换的模式，
 * 比如「代码」「翻译」「写作」，一次点选整轮生效，不改全局设置。
 */
data class ChatPreset(
    val id: Long,
    val name: String,
    val emoji: String = "",
    val prompt: String = "",
    /** 推理档：""=跟随全局，low/medium/high/max/auto */
    val effort: String = "",
    /** null=跟随全局 */
    val temperature: Float? = null,
    /** null=跟随全局 */
    val webSearch: Boolean? = null,
    /** null=跟随全局 */
    val fileTools: Boolean? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("emoji", emoji)
        put("prompt", prompt)
        put("effort", effort)
        if (temperature != null) put("temperature", temperature.toDouble())
        if (webSearch != null) put("webSearch", webSearch)
        if (fileTools != null) put("fileTools", fileTools)
    }

    companion object {
        fun fromJson(o: JSONObject): ChatPreset? {
            val name = o.optString("name").trim()
            if (name.isEmpty()) return null
            return ChatPreset(
                id = o.optLong("id", System.nanoTime()),
                name = name,
                emoji = o.optString("emoji"),
                prompt = o.optString("prompt"),
                effort = o.optString("effort"),
                temperature = if (o.has("temperature")) o.optDouble("temperature").toFloat() else null,
                webSearch = if (o.has("webSearch")) o.optBoolean("webSearch") else null,
                fileTools = if (o.has("fileTools")) o.optBoolean("fileTools") else null
            )
        }

        fun encode(list: List<ChatPreset>): String {
            val array = JSONArray()
            list.forEach { array.put(it.toJson()) }
            return array.toString()
        }

        fun decode(raw: String?): List<ChatPreset> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val array = JSONArray(raw)
                (0 until array.length()).mapNotNull { index ->
                    array.optJSONObject(index)?.let { fromJson(it) }
                }
            }.getOrDefault(emptyList())
        }

        /** 首次进入时给几个能直接用的模板 */
        fun builtins(): List<ChatPreset> = listOf(
            ChatPreset(
                id = 1L,
                name = "编程",
                emoji = "💻",
                prompt = "你是资深工程师。回答给可直接运行或直接粘贴的完整代码，说明只讲必要部分；" +
                    "改代码时给出改哪一行、改成什么；报错先判断原因再给修复。",
                effort = "high",
                temperature = 0.3f,
                webSearch = false,
                fileTools = true
            ),
            ChatPreset(
                id = 2L,
                name = "翻译",
                emoji = "🌐",
                prompt = "你是翻译。只输出译文，不解释、不加注释；保留原文段落与格式；" +
                    "遇到专有名词或歧义才用一行括号补充说明。",
                temperature = 0.2f,
                webSearch = false,
                fileTools = false
            ),
            ChatPreset(
                id = 3L,
                name = "写作",
                emoji = "✍️",
                prompt = "你是中文编辑。先给成稿，再给三条可选的修改建议；语言干净，不堆砌形容词，不用客套话。",
                temperature = 0.8f,
                webSearch = false,
                fileTools = true
            ),
            ChatPreset(
                id = 4L,
                name = "快查",
                emoji = "⚡",
                prompt = "直接给结论，最多三句话，不做铺垫。需要时再补一句依据。",
                effort = "low",
                temperature = 0.4f,
                webSearch = true,
                fileTools = false
            )
        )
    }
}

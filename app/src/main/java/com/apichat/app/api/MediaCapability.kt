package com.apichat.app.api

import com.apichat.app.data.Attachment
import com.apichat.app.data.Provider

/**
 * 判断哪些供应商/模型可以接收「原生视频」而不是关键帧。
 *
 * 目前只有少数 OpenAI 兼容接口支持 `video_url` 段落，且模型名各不相同，
 * 所以这里用「host + 模型名关键词」的白名单；命中后仍会在请求失败时自动回退到关键帧。
 * 用户在设置里打开「视频直传」时，会对所有 OpenAI 兼容供应商放行（自建网关/中转可用）。
 */
object MediaCapability {

    /** 直传需要把视频塞进请求体，base64 会再膨胀约 1/3，所以限制原始大小 */
    const val MAX_NATIVE_VIDEO_BYTES = 15_000_000L

    /** Responses 通道先把视频传到 Files 再引用，不用塞进请求体，可以放宽到 40 MB */
    const val MAX_RESPONSES_VIDEO_BYTES = 40_000_000L

    /** 火山方舟（豆包）支持视频理解的模型 */
    private val ARK_VIDEO_MODELS = listOf(
        "doubao-seed-1-6", "doubao-seed-1.6",
        "doubao-seed-1-8", "doubao-seed-1.8",
        "seed-1-6", "seed-1-8",
        "doubao-1-5-vision", "doubao-vision", "doubao-seed-vision"
    )

    /** 阿里云百炼（通义）支持视频输入的模型 */
    private val DASHSCOPE_VIDEO_MODELS = listOf(
        "qwen3-vl", "qwen2.5-vl", "qwen-vl", "qwen-omni", "omni"
    )

    /**
     * 只看模型名的多模态关键词：AI快站、OneAPI 这类中转站的 host 无法预判，
     * 只要模型名本身是原生多模态（能收视频/音频），就直接按直传试一次，
     * 失败会由 startGeneration 自动退回关键帧。
     */
    private val MULTIMODAL_NAME_HINTS = listOf(
        "gpt-4o", "gpt-4.1", "gpt-5", "gpt-6", "chatgpt-4o",
        "gemini", "claude-3", "claude-4", "claude-sonnet", "claude-opus",
        "vl", "omni", "vision", "qwen-omni", "qvq", "grok-4",
        "seed-1-6", "seed-1.6", "seed-1-8", "seed-1.8"
    )

    fun supportsNativeVideo(provider: Provider, model: String, force: Boolean): Boolean {
        if (provider.protocol == Provider.PROTOCOL_ANTHROPIC) return false
        // Responses 通道走 Files 上传 + video_read 工具，原生支持视频（含音轨）
        if (provider.protocol == Provider.PROTOCOL_RESPONSES) return true
        // 用户在设置里显式打开「视频直传」，对任意 OpenAI 兼容接口放行
        if (force) return true
        val host = provider.baseUrl.lowercase()
        val name = model.lowercase()
        if (host.contains("volces.com")) return ARK_VIDEO_MODELS.any { name.contains(it) }
        if (host.contains("dashscope")) return DASHSCOPE_VIDEO_MODELS.any { name.contains(it) }
        // 中转站：模型名本身是多模态就放行（视频原文件带音轨，模型能视听结合）
        return MULTIMODAL_NAME_HINTS.any { name.contains(it) }
    }

    /** 这个视频附件是否适合直传（太大就只能走关键帧） */
    fun canSendNatively(
        attachment: Attachment,
        limit: Long = MAX_NATIVE_VIDEO_BYTES
    ): Boolean = attachment.isVideo && attachment.size in 1..limit

    /** 服务端的报错看起来像「不接受视频」，用于自动回退到关键帧 */
    fun looksLikeVideoRejection(message: String): Boolean {
        val text = message.lowercase()
        if (text.isBlank()) return false
        val mentionsVideo = "video" in text || "视频" in message
        val mentionsReject = "400" in text || "415" in text || "422" in text ||
            "invalid" in text || "unsupported" in text || "不支持" in message ||
            "not supported" in text || "参数" in message
        return mentionsVideo && mentionsReject
    }

    /**
     * 这个模型能不能直接看图。
     * 返回 null 表示模型名没命中任何规则、无法确定：此时按「能看」处理先试一次，
     * 报错后由 looksLikeImageRejection 兜底改用外接视觉模型描述。
     */
    fun supportsNativeImage(provider: Provider, model: String): Boolean? {
        if (provider.protocol == Provider.PROTOCOL_RESPONSES) return true
        val name = model.lowercase().trim()
        if (name.isBlank()) return null
        val host = provider.baseUrl.lowercase()

        // 明确不支持图像输入的纯文本模型
        val NO_VISION = listOf(
            "deepseek-chat", "deepseek-reasoner", "deepseek-v3", "deepseek-v2", "deepseek-r1",
            "kimi-k2", "kimi-k1", "moonshot-v1-8k", "moonshot-v1-32k", "moonshot-v1-128k",
            "gpt-3.5", "text-davinci", "o1-mini", "o1-preview", "o3-mini",
            "glm-4-plus", "glm-4-flash", "glm-4-air", "glm-4-long",
            "qwen-max", "qwen-plus", "qwen-turbo", "qwen2.5-72b", "qwen2.5-32b",
            "ernie-3.5", "ernie-4.0-8k", "yi-large", "yi-medium", "baichuan",
            "doubao-pro", "doubao-lite"
        )
        if (NO_VISION.any { name.contains(it) } && !name.contains("vl") &&
            !name.contains("vision") && !name.contains("omni")
        ) {
            return false
        }

        // 明确支持图像输入的模型
        val VISION = listOf(
            "vl", "vision", "omni", "qvq", "internvl", "llava", "minicpm-v",
            "pixtral", "step-1v", "glm-4v", "glm-4.1v", "glm-4.5v",
            "gpt-4o", "gpt-4.1", "gpt-4-turbo", "gpt-5", "chatgpt-4o",
            "gemini", "claude-3", "claude-4", "claude-sonnet", "claude-opus",
            "grok-4", "grok-2-vision", "kimi-latest", "gpt-4-vision"
        )
        if (VISION.any { name.contains(it) }) return true

        // 火山方舟的 doubao-seed-1.6/1.8 是多模态（图文视频统一入口）
        if (host.contains("volces.com") &&
            (name.contains("seed-1-6") || name.contains("seed-1-8") ||
                name.contains("seed-1.6") || name.contains("seed-1.8"))
        ) {
            return true
        }
        return null
    }

    /** 服务端的报错看起来像「不接受图片输入」，用于自动改用视觉模型描述 */
    fun looksLikeImageRejection(message: String): Boolean {
        val text = message.lowercase()
        if (text.isBlank()) return false
        val mentionsImage = "image" in text || "image_url" in text || "图片" in message ||
            "图像" in message || "vision" in text || "multimodal" in text
        val mentionsReject = "400" in text || "415" in text || "422" in text ||
            "invalid" in text || "unsupported" in text || "不支持" in message ||
            "not supported" in text || "no vision" in text || "参数" in message
        return mentionsImage && mentionsReject
    }
}

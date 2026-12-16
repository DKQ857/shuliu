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

    fun supportsNativeVideo(provider: Provider, model: String, force: Boolean): Boolean {
        if (provider.protocol == Provider.PROTOCOL_ANTHROPIC) return false
        // 用户在设置里显式打开「视频直传」，对任意 OpenAI 兼容接口放行
        if (force) return true
        val host = provider.baseUrl.lowercase()
        val name = model.lowercase()
        if (host.contains("volces.com")) return ARK_VIDEO_MODELS.any { name.contains(it) }
        if (host.contains("dashscope")) return DASHSCOPE_VIDEO_MODELS.any { name.contains(it) }
        return false
    }

    /** 这个视频附件是否适合直传（太大就只能走关键帧） */
    fun canSendNatively(attachment: Attachment): Boolean =
        attachment.isVideo && attachment.size in 1..MAX_NATIVE_VIDEO_BYTES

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
}

package com.apichat.app.api

/**
 * 把供应商返回的原始报错翻译成「能照着做」的一句话。
 * 只是提示层，原始信息仍保留在消息里，方便对照文档排查。
 */
object ErrorText {

    fun friendly(raw: String?): String {
        val text = raw.orEmpty().trim()
        if (text.isBlank()) return "请求失败，请稍后重试"
        val lower = text.lowercase()

        fun has(vararg keys: String) = keys.any { lower.contains(it) }

        return when {
            has("invalid api key", "incorrect api key", "unauthorized", "401", "authentication") ->
                "Key 无效或过期：去「供应商管理」检查这一家的 API Key"

            has("insufficient", "quota", "balance", "余额", "额度不足", "billing") ->
                "额度不足：这个 Key 的余额或配额用完了，充值或换一家"

            has("403", "forbidden", "permission") ->
                "没有权限：这个 Key 可能没开通该模型，或所在分组不允许调用"

            has("404", "not found", "model_not_found") ->
                "地址或模型名不对：确认 Base URL 带 /v1，模型 ID 与供应商给的一致"

            has("429", "rate limit", "too many requests", "限流") ->
                "被限流了：请求太频繁，等十几秒再试，或降低并发"

            has("timeout", "timed out", "超时") ->
                "等太久没响应：网络不稳或模型太慢，重试或切到 Fast 档"

            has("context_length", "context length", "too long", "maximum context") ->
                "上下文太长：清掉几条早期消息，或换上下文更大的模型"

            has("content_policy", "content policy", "moderation", "safety", "内容政策", "违规") ->
                "被内容策略拦住了：换个说法或去掉敏感描述再问"

            has("video_read", "video_url", "音视频", "video not supported") ->
                "这个通道不接受视频：换成支持视频的模型，或让它按关键帧理解"

            has("tool", "function") && has("不支持", "unsupported", "invalid", "400") ->
                "该接口不支持工具调用：已在重试时自动关掉工具"

            has("500", "502", "503", "504", "internal server error", "bad gateway") ->
                "服务端出错：稍后重试，或临时换一个供应商"

            has("ssl", "handshake", "certificate") ->
                "证书校验失败：检查网络代理是否拦截了 HTTPS"

            has("connect", "network", "unable to resolve host", "failed to connect") ->
                "连不上服务器：检查网络或 Base URL 是否可访问"

            else -> text
        }
    }
}

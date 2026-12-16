package com.apichat.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 简单的本地设置存储 */
class SettingsStore(context: Context) {

    /** 供文件类工具落盘使用 */
    val appContext: Context = context.applicationContext

    private val prefs = context.getSharedPreferences("apichat_settings", Context.MODE_PRIVATE)

    var themeMode by mutableStateOf(prefs.getString(KEY_THEME, THEME_SYSTEM) ?: THEME_SYSTEM)
        private set
    var temperature by mutableStateOf(prefs.getFloat(KEY_TEMPERATURE, 0.7f))
        private set
    var maxTokens by mutableStateOf(prefs.getInt(KEY_MAX_TOKENS, 2048))
        private set
    var reasoningEffort by mutableStateOf(prefs.getString(KEY_REASONING_EFFORT, "") ?: "")
        private set
    var systemPrompt by mutableStateOf(prefs.getString(KEY_SYSTEM_PROMPT, "") ?: "")
        private set

    /** 星云记忆总开关 */
    var memoryEnabled by mutableStateOf(prefs.getBoolean(KEY_MEMORY_ENABLED, true))
        private set

    /** 每轮对话后自动提炼记忆 */
    var memoryAutoWrite by mutableStateOf(prefs.getBoolean(KEY_MEMORY_AUTO, true))
        private set

    /** 上次检查更新的时间（毫秒），用于每天最多自动检查一次 */
    var lastUpdateCheck by mutableStateOf(prefs.getLong(KEY_UPDATE_CHECK, 0L))
        private set

    /** 启动时自动检查更新 */
    var autoUpdateCheck by mutableStateOf(prefs.getBoolean(KEY_AUTO_UPDATE, true))
        private set

    var defaultProviderId by mutableStateOf(
        prefs.getLong(KEY_DEFAULT_PROVIDER, -1L).takeIf { it > 0 }
    )
        private set
    var defaultModel by mutableStateOf(prefs.getString(KEY_DEFAULT_MODEL, "") ?: "")
        private set

    /** 可选的图像理解模型：用于给图片生成文字描述，未配置时跟随当前模型 */
    var visionProviderId by mutableStateOf(
        prefs.getLong(KEY_VISION_PROVIDER, -1L).takeIf { it > 0 }
    )
        private set
    var visionModel by mutableStateOf(prefs.getString(KEY_VISION_MODEL, "") ?: "")
        private set

    /** 视频直传：开启后按供应商能力把原始视频发给模型，关闭则一律用关键帧 */
    var videoDirect by mutableStateOf(prefs.getBoolean(KEY_VIDEO_DIRECT, false))
        private set

    /** 直传视频时是否附带几张关键帧兜底；关闭后只发原文件，用来验证中转到底有没有把视频交给模型 */
    var videoFramesFallback by mutableStateOf(prefs.getBoolean(KEY_VIDEO_FRAMES, true))
        private set

    /** 速度档位：Fast 走 service_tier=priority（更快但更贵），Standard 不发送该字段 */
    var fastMode by mutableStateOf(prefs.getBoolean(KEY_FAST_MODE, false))
        private set

    /** 文件读写：允许模型写文件产出交付物、读回自己写过的文件 */
    var fileToolsEnabled by mutableStateOf(prefs.getBoolean(KEY_FILE_TOOLS, true))
        private set

    /** 联网搜索：允许模型自行调用搜索工具 */
    var webSearchEnabled by mutableStateOf(prefs.getBoolean(KEY_WEB_SEARCH, false))
        private set
    var searchProvider by mutableStateOf(prefs.getString(KEY_SEARCH_PROVIDER, SEARCH_BOCHA) ?: SEARCH_BOCHA)
        private set
    var searchApiKey by mutableStateOf(prefs.getString(KEY_SEARCH_API_KEY, "") ?: "")
        private set

    /** 模式预设列表 */
    var presets by mutableStateOf(ChatPreset.decode(prefs.getString(KEY_PRESETS, null)))
        private set

    val isSeeded: Boolean
        get() = prefs.getBoolean(KEY_SEEDED, false)

    fun savePreset(preset: ChatPreset) {
        val current = presets.toMutableList()
        val index = current.indexOfFirst { it.id == preset.id }
        if (index >= 0) current[index] = preset else current.add(preset)
        updatePresets(current)
    }

    fun deletePreset(id: Long) {
        updatePresets(presets.filterNot { it.id == id })
    }

    fun seedPresetsIfEmpty() {
        if (presets.isEmpty()) updatePresets(ChatPreset.builtins())
    }

    private fun updatePresets(list: List<ChatPreset>) {
        presets = list
        prefs.edit().putString(KEY_PRESETS, ChatPreset.encode(list)).apply()
    }

    fun markSeeded() {
        prefs.edit().putBoolean(KEY_SEEDED, true).apply()
    }

    fun updateThemeMode(value: String) {
        themeMode = value
        prefs.edit().putString(KEY_THEME, value).apply()
    }

    fun updateTemperature(value: Float) {
        temperature = value
        prefs.edit().putFloat(KEY_TEMPERATURE, value).apply()
    }

    fun updateMaxTokens(value: Int) {
        maxTokens = value
        prefs.edit().putInt(KEY_MAX_TOKENS, value).apply()
    }

    fun updateReasoningEffort(value: String) {
        reasoningEffort = value
        prefs.edit().putString(KEY_REASONING_EFFORT, value).apply()
    }

    fun updateSystemPrompt(value: String) {
        systemPrompt = value
        prefs.edit().putString(KEY_SYSTEM_PROMPT, value).apply()
    }

    fun updateMemoryEnabled(value: Boolean) {
        memoryEnabled = value
        prefs.edit().putBoolean(KEY_MEMORY_ENABLED, value).apply()
    }

    fun updateMemoryAutoWrite(value: Boolean) {
        memoryAutoWrite = value
        prefs.edit().putBoolean(KEY_MEMORY_AUTO, value).apply()
    }

    fun markUpdateChecked(time: Long = System.currentTimeMillis()) {
        lastUpdateCheck = time
        prefs.edit().putLong(KEY_UPDATE_CHECK, time).apply()
    }

    fun updateAutoUpdateCheck(value: Boolean) {
        autoUpdateCheck = value
        prefs.edit().putBoolean(KEY_AUTO_UPDATE, value).apply()
    }

    fun setDefaultModel(providerId: Long?, model: String) {
        defaultProviderId = providerId
        defaultModel = model
        prefs.edit()
            .putLong(KEY_DEFAULT_PROVIDER, providerId ?: -1L)
            .putString(KEY_DEFAULT_MODEL, model)
            .apply()
    }

    fun updateVisionModel(providerId: Long?, model: String) {
        visionProviderId = providerId
        visionModel = model
        prefs.edit()
            .putLong(KEY_VISION_PROVIDER, providerId ?: -1L)
            .putString(KEY_VISION_MODEL, model)
            .apply()
    }

    fun updateVideoDirect(value: Boolean) {
        videoDirect = value
        prefs.edit().putBoolean(KEY_VIDEO_DIRECT, value).apply()
    }

    fun updateVideoFramesFallback(value: Boolean) {
        videoFramesFallback = value
        prefs.edit().putBoolean(KEY_VIDEO_FRAMES, value).apply()
    }

    fun updateFastMode(value: Boolean) {
        fastMode = value
        prefs.edit().putBoolean(KEY_FAST_MODE, value).apply()
    }

    fun updateFileToolsEnabled(value: Boolean) {
        fileToolsEnabled = value
        prefs.edit().putBoolean(KEY_FILE_TOOLS, value).apply()
    }

    fun updateWebSearchEnabled(value: Boolean) {
        webSearchEnabled = value
        prefs.edit().putBoolean(KEY_WEB_SEARCH, value).apply()
    }

    fun updateSearchProvider(value: String) {
        searchProvider = value
        prefs.edit().putString(KEY_SEARCH_PROVIDER, value).apply()
    }

    fun updateSearchApiKey(value: String) {
        searchApiKey = value
        prefs.edit().putString(KEY_SEARCH_API_KEY, value).apply()
    }

    companion object {
        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"

        const val SEARCH_BOCHA = "bocha"
        const val SEARCH_TAVILY = "tavily"

        private const val KEY_THEME = "theme_mode"
        private const val KEY_TEMPERATURE = "temperature"
        private const val KEY_MAX_TOKENS = "max_tokens"
        private const val KEY_REASONING_EFFORT = "reasoning_effort"
        private const val KEY_SYSTEM_PROMPT = "system_prompt"
        private const val KEY_DEFAULT_PROVIDER = "default_provider"
        private const val KEY_DEFAULT_MODEL = "default_model"
        private const val KEY_VISION_PROVIDER = "vision_provider"
        private const val KEY_VISION_MODEL = "vision_model"
        private const val KEY_VIDEO_DIRECT = "video_direct"
        private const val KEY_VIDEO_FRAMES = "video_frames_fallback"
        private const val KEY_FAST_MODE = "fast_mode"
        private const val KEY_FILE_TOOLS = "file_tools_enabled"
        private const val KEY_WEB_SEARCH = "web_search_enabled"
        private const val KEY_SEARCH_PROVIDER = "search_provider"
        private const val KEY_SEARCH_API_KEY = "search_api_key"
        private const val KEY_SEEDED = "seeded"
        private const val KEY_PRESETS = "chat_presets"
        private const val KEY_MEMORY_ENABLED = "memory_enabled"
        private const val KEY_MEMORY_AUTO = "memory_auto_write"
        private const val KEY_UPDATE_CHECK = "last_update_check"
        private const val KEY_AUTO_UPDATE = "auto_update_check"
    }
}

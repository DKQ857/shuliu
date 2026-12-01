package com.apichat.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 简单的本地设置存储 */
class SettingsStore(context: Context) {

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

    /** 页面背景：纯白 / 青绿粒子 / 自定义图片 */
    var backgroundMode by mutableStateOf(prefs.getString(KEY_BACKGROUND_MODE, BG_WHITE) ?: BG_WHITE)
        private set

    /** 自定义背景图的本地路径 */
    var backgroundImagePath by mutableStateOf(prefs.getString(KEY_BACKGROUND_IMAGE, "") ?: "")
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

    val isSeeded: Boolean
        get() = prefs.getBoolean(KEY_SEEDED, false)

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

    fun updateBackgroundMode(value: String) {
        backgroundMode = value
        prefs.edit().putString(KEY_BACKGROUND_MODE, value).apply()
    }

    fun updateBackgroundImage(path: String) {
        backgroundImagePath = path
        prefs.edit().putString(KEY_BACKGROUND_IMAGE, path).apply()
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

    companion object {
        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"

        const val BG_WHITE = "white"
        const val BG_NEBULA = "nebula"
        const val BG_CUSTOM = "custom"

        private const val KEY_BACKGROUND_MODE = "background_mode"
        private const val KEY_BACKGROUND_IMAGE = "background_image"

        private const val KEY_THEME = "theme_mode"
        private const val KEY_TEMPERATURE = "temperature"
        private const val KEY_MAX_TOKENS = "max_tokens"
        private const val KEY_REASONING_EFFORT = "reasoning_effort"
        private const val KEY_SYSTEM_PROMPT = "system_prompt"
        private const val KEY_DEFAULT_PROVIDER = "default_provider"
        private const val KEY_DEFAULT_MODEL = "default_model"
        private const val KEY_SEEDED = "seeded"
        private const val KEY_MEMORY_ENABLED = "memory_enabled"
        private const val KEY_MEMORY_AUTO = "memory_auto_write"
        private const val KEY_UPDATE_CHECK = "last_update_check"
        private const val KEY_AUTO_UPDATE = "auto_update_check"
    }
}

package com.apichat.app

import android.app.Application
import com.apichat.app.data.AppDatabase
import com.apichat.app.data.ChatDao
import com.apichat.app.data.ChatRepository
import com.apichat.app.data.Provider
import com.apichat.app.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ApiChatApp : Application() {

    lateinit var repository: ChatRepository
        private set
    lateinit var settings: SettingsStore
        private set

    override fun onCreate() {
        super.onCreate()
        com.tom_roush.pdfbox.util.PDFBoxResourceLoader.init(this)
        settings = SettingsStore(this)
        val dao = AppDatabase.get(this).chatDao()
        repository = ChatRepository(dao)
        settings.seedPresetsIfEmpty()
        seedDefaultProviders(dao)
    }

    /** 首次启动时放入两个常用供应商，用户只需填写 API Key */
    private fun seedDefaultProviders(dao: ChatDao) {
        if (settings.isSeeded) return
        settings.markSeeded()
        CoroutineScope(Dispatchers.IO).launch {
            dao.insertProvider(
                Provider(
                    name = "DeepSeek",
                    protocol = Provider.PROTOCOL_OPENAI,
                    baseUrl = "https://api.deepseek.com/v1",
                    apiKey = "",
                    models = "deepseek-chat,deepseek-reasoner"
                )
            )
            dao.insertProvider(
                Provider(
                    name = "Kimi",
                    protocol = Provider.PROTOCOL_OPENAI,
                    baseUrl = "https://api.moonshot.cn/v1",
                    apiKey = "",
                    models = "kimi-latest,moonshot-v1-8k"
                )
            )
        }
    }
}

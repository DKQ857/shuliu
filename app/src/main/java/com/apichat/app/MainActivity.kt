package com.apichat.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apichat.app.ui.AppRoot
import com.apichat.app.ui.ChatViewModel
import com.apichat.app.ui.theme.ApiChatTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as ApiChatApp
        setContent {
            ApiChatTheme(settings = app.settings) {
                val viewModel: ChatViewModel = viewModel(
                    factory = ChatViewModel.Factory(app.repository, app.settings)
                )
                AppRoot(viewModel)
            }
        }
    }
}

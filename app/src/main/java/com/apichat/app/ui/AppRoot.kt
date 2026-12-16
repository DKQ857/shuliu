package com.apichat.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

private enum class AppScreen { Chat, Providers, Settings, Memory, GroupNew, Files }

@Composable
fun AppRoot(viewModel: ChatViewModel) {
    var screen by remember { mutableStateOf(AppScreen.Chat) }
    var memoryFromSettings by remember { mutableStateOf(false) }
    var groupEditId by remember { mutableStateOf<Long?>(null) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val currentId by viewModel.currentId.collectAsStateWithLifecycle()

    BackHandler(enabled = screen != AppScreen.Chat || drawerState.isOpen) {
        if (drawerState.isOpen) {
            scope.launch { drawerState.close() }
        } else {
            viewModel.stopGeneration()
            screen = AppScreen.Chat
        }
    }

    // 启动时自动检查更新（每天最多一次，可在设置中关闭）
    LaunchedEffect(Unit) {
        if (viewModel.settings.autoUpdateCheck) {
            viewModel.checkForUpdates(manual = false)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AppBackground()

        when (screen) {
            AppScreen.Chat -> ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ConversationDrawer(
                        conversations = conversations,
                        currentId = currentId,
                        onNewConversation = {
                            viewModel.newConversation()
                            scope.launch { drawerState.close() }
                        },
                        onSelect = { id ->
                            viewModel.selectConversation(id)
                            scope.launch { drawerState.close() }
                        },
                        onDelete = { viewModel.deleteConversation(it) },
                        onRename = { id, title -> viewModel.renameConversation(id, title) },
                        onOpenProviders = {
                            scope.launch { drawerState.close() }
                            screen = AppScreen.Providers
                        },
                        onOpenSettings = {
                            scope.launch { drawerState.close() }
                            screen = AppScreen.Settings
                        },
                        onOpenMemory = {
                            memoryFromSettings = false
                            scope.launch { drawerState.close() }
                            screen = AppScreen.Memory
                        },
                        onOpenFiles = {
                            scope.launch { drawerState.close() }
                            screen = AppScreen.Files
                        },
                        onNewGroup = {
                            groupEditId = null
                            scope.launch { drawerState.close() }
                            screen = AppScreen.GroupNew
                        }
                    )
                }
            ) {
                ChatScreen(
                    viewModel = viewModel,
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onOpenProviders = { screen = AppScreen.Providers },
                    onEditGroup = {
                        groupEditId = currentId
                        screen = AppScreen.GroupNew
                    }
                )
            }

            AppScreen.Providers -> ProviderScreen(
                viewModel = viewModel,
                onBack = { screen = AppScreen.Chat }
            )

            AppScreen.Settings -> SettingsScreen(
                viewModel = viewModel,
                onBack = { screen = AppScreen.Chat },
                onOpenMemory = {
                    memoryFromSettings = true
                    screen = AppScreen.Memory
                }
            )

            AppScreen.Memory -> MemoryScreen(
                viewModel = viewModel,
                onBack = { screen = if (memoryFromSettings) AppScreen.Settings else AppScreen.Chat }
            )

            AppScreen.Files -> FilesScreen(onBack = { screen = AppScreen.Chat })

            AppScreen.GroupNew -> GroupCreateScreen(
                viewModel = viewModel,
                onBack = {
                    groupEditId = null
                    screen = AppScreen.Chat
                },
                onCreated = {
                    groupEditId = null
                    screen = AppScreen.Chat
                },
                editing = conversations.firstOrNull { it.id == groupEditId }
            )
        }

        UpdateDialog(viewModel)
    }
}

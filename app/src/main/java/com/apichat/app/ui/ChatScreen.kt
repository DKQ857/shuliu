package com.apichat.app.ui

import android.app.Activity
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apichat.app.data.Attachment
import com.apichat.app.data.AttachmentStore
import com.apichat.app.data.Conversation
import com.apichat.app.data.Message
import com.apichat.app.data.Provider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onOpenDrawer: () -> Unit,
    onOpenProviders: () -> Unit = {},
    onEditGroup: () -> Unit = {}
) {
    val currentConversation by viewModel.currentConversation.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val input by viewModel.input.collectAsStateWithLifecycle()
    val isStreaming by viewModel.isStreaming.collectAsStateWithLifecycle()
    val streamingText by viewModel.streamingText.collectAsStateWithLifecycle()
    val streamingReasoning by viewModel.streamingReasoning.collectAsStateWithLifecycle()
    val streamingModel by viewModel.streamingModel.collectAsStateWithLifecycle()
    val streamingStatus by viewModel.streamingStatus.collectAsStateWithLifecycle()
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val attachments by viewModel.pendingAttachments.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showModelSheet by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val activeModel = remember(currentConversation, providers, viewModel.settings.defaultProviderId, viewModel.settings.defaultModel) {
        viewModel.activeModel(currentConversation)
    }
    val isVideoModel = activeModel?.first?.isVideo == true
    val isGroup = currentConversation?.isGroup == true
    val groupCount = currentConversation?.participantList?.size ?: 0
    var justSent by remember(currentConversation?.id) { mutableStateOf(false) }
    val showWelcome = !justSent && !isStreaming &&
        messages.isEmpty() && streamingText.isEmpty() && streamingReasoning.isEmpty()

    val effort = viewModel.settings.reasoningEffort
    val modelLabel = if (isGroup) {
        "群聊 · $groupCount 个 AI"
    } else {
        activeModel?.let {
            it.second + if (effort.isNotBlank()) " · $effort" else ""
        } ?: "选择模型"
    }

    LaunchedEffect(Unit) {
        viewModel.notice.collect { snackbarHostState.showSnackbar(it) }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(maxItems = 9)) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val remaining = 9 - viewModel.pendingAttachments.value.count { it.isImage }
                if (remaining <= 0) {
                    snackbarHostState.showSnackbar("最多添加 9 张图片")
                    return@launch
                }
                val selected = uris.take(remaining)
                var failed = 0
                selected.forEach { uri ->
                    val attachment = withContext(Dispatchers.IO) { AttachmentStore.importImage(context, uri) }
                    if (attachment == null) {
                        failed++
                    } else {
                        viewModel.addPendingAttachment(attachment)
                    }
                }
                when {
                    failed > 0 -> snackbarHostState.showSnackbar("有 $failed 张图片读取失败")
                    uris.size > selected.size -> snackbarHostState.showSnackbar("最多添加 9 张图片，已保留前 ${selected.size} 张")
                }
            }
        }
    }

    var cameraImageUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraImageUri
        if (ok && uri != null) {
            scope.launch {
                val attachment = withContext(Dispatchers.IO) { AttachmentStore.importImage(context, uri) }
                if (attachment == null) {
                    snackbarHostState.showSnackbar("照片读取失败，请重试")
                } else {
                    viewModel.addPendingAttachment(attachment)
                }
            }
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val attachment = withContext(Dispatchers.IO) { AttachmentStore.importFile(context, uri) }
                if (attachment == null) {
                    snackbarHostState.showSnackbar("支持文本、PDF、Word(docx) 文件，大小不超过 20 MB")
                } else {
                    viewModel.addPendingAttachment(attachment)
                }
            }
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val text = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!text.isNullOrBlank()) viewModel.appendInput(text)
        }
    }

    val startVoiceInput: () -> Unit = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "请说出想要输入的内容")
        }
        runCatching { speechLauncher.launch(intent) }.onFailure {
            scope.launch { snackbarHostState.showSnackbar("当前设备没有可用的语音识别服务") }
        }
    }

    val inputBar: @Composable () -> Unit = {
        ChatInputBar(
            input = input,
            isStreaming = isStreaming,
            isVideoModel = isVideoModel,
            attachments = attachments,
            modelLabel = modelLabel,
            modelName = activeModel?.second.orEmpty(),
            onModelClick = {
                when {
                    isGroup -> onEditGroup()
                    providers.isEmpty() -> onOpenProviders()
                    else -> showModelSheet = true
                }
            },
            onInputChange = viewModel::updateInput,
            onSend = {
                justSent = true
                viewModel.send()
            },
            onStop = viewModel::stopGeneration,
            onAttach = { showAttachSheet = true },
            onVoice = startVoiceInput,
            onRemoveAttachment = viewModel::removePendingAttachment
        )
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            ChatTopBar(
                title = currentConversation?.title.orEmpty(),
                isGroup = isGroup,
                onTitleClick = onEditGroup,
                onOpenDrawer = onOpenDrawer,
                onNewConversation = {
                    justSent = false
                    viewModel.newConversation()
                }
            )
        },
        bottomBar = {
            if (!showWelcome) inputBar()
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (showWelcome) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = maxHeight)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        WelcomeContent(
                            active = activeModel,
                            isVideoModel = isVideoModel,
                            subtitle = if (isGroup) {
                                "群聊成员：" +
                                    currentConversation?.participantList
                                        ?.joinToString("、") { it.model }
                                        .orEmpty()
                            } else {
                                null
                            },
                            inputSlot = inputBar
                        )
                    }
                }
            } else {
                MessageList(
                    messages = messages,
                    streamingText = streamingText,
                    streamingReasoning = streamingReasoning,
                    streamingModel = streamingModel,
                    streamingStatus = streamingStatus,
                    isStreaming = isStreaming,
                    suppressStreaming = isVideoModel,
                    isGroup = isGroup,
                    conversationId = currentConversation?.id,
                    onRegenerate = viewModel::regenerate
                )
            }
        }
    }

    if (showModelSheet) {
        ModelPickerSheet(
            providers = providers,
            activeProviderId = activeModel?.first?.id,
            activeModel = activeModel?.second,
            reasoningEffort = viewModel.settings.reasoningEffort,
            onReasoningChange = { viewModel.settings.updateReasoningEffort(it) },
            onSelect = { providerId, model ->
                viewModel.selectModel(providerId, model)
                showModelSheet = false
            },
            onManageProviders = {
                showModelSheet = false
                onOpenProviders()
            },
            onDismiss = { showModelSheet = false }
        )
    }

    if (showAttachSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AttachmentTile(
                        icon = Icons.Outlined.PhotoCamera,
                        label = "拍照",
                        onClick = {
                            showAttachSheet = false
                            val dir = File(context.cacheDir, "camera").apply { mkdirs() }
                            val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                file
                            )
                            cameraImageUri = uri
                            cameraLauncher.launch(uri)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    AttachmentTile(
                        icon = Icons.Outlined.Photo,
                        label = "相册",
                        onClick = {
                            showAttachSheet = false
                            imagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                    AttachmentTile(
                        icon = Icons.Outlined.AttachFile,
                        label = "文件",
                        onClick = {
                            showAttachSheet = false
                            filePicker.launch(arrayOf("*/*"))
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun AttachmentTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(22.dp),
        modifier = modifier.height(112.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(30.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun ChatTopBar(
    title: String,
    isGroup: Boolean,
    onTitleClick: () -> Unit,
    onOpenDrawer: () -> Unit,
    onNewConversation: () -> Unit
) {
    Surface(color = Color.Transparent) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(58.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onOpenDrawer) {
                Icon(
                    imageVector = Icons.Outlined.Menu,
                    contentDescription = "对话列表",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
            ) {
                if (title.isNotBlank()) {
                    if (isGroup) {
                        Surface(
                            onClick = onTitleClick,
                            color = Color.Transparent,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "编辑群聊",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    } else {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            IconButton(onClick = onNewConversation) {
                Icon(
                    imageVector = Icons.Outlined.AddComment,
                    contentDescription = "新建对话",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun WelcomeContent(
    active: Pair<Provider, String>?,
    isVideoModel: Boolean,
    subtitle: String? = null,
    inputSlot: @Composable () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(8.dp))
        LogoIntroAnimation(size = 170.dp)
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (isVideoModel) "描述一下你想生成的视频" else "有什么可以帮你的？",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = subtitle ?: active?.let { "当前模型 ${it.first.name} · ${it.second}" }
                ?: "请先在供应商管理中配置 API",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(28.dp))

        Box(modifier = Modifier.fillMaxWidth()) {
            inputSlot()
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun MessageList(
    messages: List<Message>,
    streamingText: String,
    streamingReasoning: String,
    streamingModel: String,
    streamingStatus: String,
    isStreaming: Boolean,
    suppressStreaming: Boolean,
    isGroup: Boolean,
    conversationId: Long?,
    onRegenerate: () -> Unit
) {
    val listState = rememberLazyListState()
    val showStreaming = !suppressStreaming &&
        (isStreaming || streamingText.isNotEmpty() || streamingReasoning.isNotEmpty())

    val atBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            last == null || (last.index >= info.totalItemsCount - 1 &&
                last.offset + last.size >= info.viewportEndOffset - 48)
        }
    }

    // 切换会话或首次进入时强制滚到底部
    LaunchedEffect(conversationId) {
        listState.animateScrollToItem(Int.MAX_VALUE)
    }
    // 跟随流式输出 / 新消息
    LaunchedEffect(messages.size, streamingText.length, streamingReasoning.length) {
        if (messages.isEmpty() && !showStreaming) return@LaunchedEffect
        if (atBottom) listState.scrollToItem(Int.MAX_VALUE)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            items(messages, key = { it.id }) { message ->
                MessageItem(
                    message = message,
                    isLastAssistant = message.role == "assistant" &&
                        message.id == messages.lastOrNull { it.role == "assistant" }?.id,
                    showModelName = isGroup,
                    onRegenerate = onRegenerate
                )
            }
            if (showStreaming) {
                item(key = "streaming") {
                    StreamingMessage(
                        text = streamingText,
                        reasoning = streamingReasoning,
                        model = streamingModel,
                        status = streamingStatus,
                        showModelName = isGroup
                    )
                }
            }
        }

        // 一键到底部：只有不在底部时才浮出
        androidx.compose.animation.AnimatedVisibility(
            visible = !atBottom && messages.isNotEmpty(),
            enter = androidx.compose.animation.fadeIn(tween(180)) +
                androidx.compose.animation.slideInVertically(tween(180)) { it / 2 },
            exit = androidx.compose.animation.fadeOut(tween(150)) +
                androidx.compose.animation.slideOutVertically(tween(150)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = 14.dp)
        ) {
            val scope = rememberCoroutineScope()
            Surface(
                onClick = {
                    scope.launch { listState.animateScrollToItem(Int.MAX_VALUE) }
                },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp,
                border = null,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowDown,
                        contentDescription = "滚动到底部",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageItem(
    message: Message,
    isLastAssistant: Boolean,
    showModelName: Boolean,
    onRegenerate: () -> Unit
) {
    val context = LocalContext.current

    if (message.role == "user") {
        val attachments = remember(message.attachments) { Attachment.decode(message.attachments) }
        val images = attachments.filter { it.isImage }
        val files = attachments.filterNot { it.isImage }
        var previewImage by remember(message.id) { mutableStateOf<Attachment?>(null) }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Column(
                modifier = Modifier.widthIn(max = 300.dp),
                horizontalAlignment = Alignment.End
            ) {
                images.chunked(2).forEach { row ->
                    Row(
                        modifier = Modifier.padding(bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        row.forEach { attachment ->
                            AttachmentThumbnail(
                                attachment = attachment,
                                size = if (images.size == 1) 200.dp else 132.dp,
                                shape = RoundedCornerShape(14.dp),
                                onClick = { previewImage = attachment }
                            )
                        }
                    }
                }
                if (message.content.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp)
                    ) {
                        Text(
                            text = message.content,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
                files.forEach { attachment ->
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = attachment.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        previewImage?.let { attachment ->
            ImagePreviewDialog(
                attachment = attachment,
                onDismiss = { previewImage = null }
            )
        }
        return
    }

    Row(modifier = Modifier.fillMaxWidth()) {
        ProviderAvatar(model = message.model, size = 30.dp)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            if (showModelName && message.model.isNotBlank()) {
                ModelNameLabel(model = message.model)
                Spacer(Modifier.height(4.dp))
            }
            if (message.reasoning.isNotBlank()) {
                ReasoningBlock(text = message.reasoning, streaming = false)
                Spacer(Modifier.height(8.dp))
            }
            when {
                message.isError -> ErrorBubble(message.content)
                message.mediaStatus == Message.MEDIA_QUEUED ||
                    message.mediaStatus == Message.MEDIA_RUNNING -> {
                    VideoPending(status = message.mediaStatus, text = message.content)
                }
                message.videoUrl.isNotBlank() -> {
                    VideoPlayer(url = message.videoUrl)
                    Row(
                        modifier = Modifier.padding(top = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ActionButton(
                            icon = Icons.Outlined.ContentCopy,
                            label = "复制链接",
                            onClick = { copyToClipboard(context, message.videoUrl) }
                        )
                        ActionButton(
                            icon = Icons.AutoMirrored.Outlined.OpenInNew,
                            label = "浏览器打开",
                            onClick = { openInBrowser(context, message.videoUrl) }
                        )
                        if (isLastAssistant) {
                            ActionButton(
                                icon = Icons.Outlined.Refresh,
                                label = "重新生成",
                                onClick = onRegenerate
                            )
                        }
                    }
                }
                else -> {
                    MarkdownText(text = message.content)
                    MessageActions(
                        content = message.content,
                        showRegenerate = isLastAssistant,
                        onRegenerate = onRegenerate,
                        onCopy = { copyToClipboard(context, message.content) }
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoPending(status: String, text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = if (status == Message.MEDIA_QUEUED) "排队中" else "视频生成中",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = text.ifBlank { "请稍候…" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun VideoPlayer(url: String) {
    val videoView = remember(url) { mutableStateOf<VideoView?>(null) }
    var started by remember(url) { mutableStateOf(false) }

    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black)
        ) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        val controller = MediaController(ctx)
                        controller.setAnchorView(this)
                        setMediaController(controller)
                        setVideoURI(Uri.parse(url))
                        setOnPreparedListener { it.isLooping = false }
                        videoView.value = this
                    }
                },
                modifier = Modifier.fillMaxSize(),
                update = { view ->
                    if (view.tag != url) {
                        view.tag = url
                        view.setVideoURI(Uri.parse(url))
                    }
                }
            )
            if (!started) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable {
                            started = true
                            videoView.value?.start()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.45f)) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "播放",
                            tint = Color.White,
                            modifier = Modifier
                                .padding(12.dp)
                                .size(36.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "由 AI 生成 · 视频链接 24 小时内有效",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    DisposableEffect(url) {
        onDispose { videoView.value?.stopPlayback() }
    }
}

private fun openInBrowser(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

@Composable
private fun ModelNameLabel(model: String) {
    val brand = brandOf(model).label
    Text(
        text = if (brand == model) brand else "$brand · $model",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun StreamingMessage(
    text: String,
    reasoning: String,
    model: String,
    status: String = "",
    showModelName: Boolean = false
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        ProviderAvatar(model = model, size = 30.dp)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            if (showModelName && model.isNotBlank()) {
                ModelNameLabel(model = model)
                Spacer(Modifier.height(4.dp))
            }
            if (status.isNotBlank()) {
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(6.dp))
            }
            if (reasoning.isNotBlank()) {
                ReasoningBlock(text = reasoning, streaming = true)
                if (text.isNotBlank()) Spacer(Modifier.height(8.dp))
            }
            if (text.isBlank()) {
                if (reasoning.isBlank()) {
                    TypingLogoIndicator(size = 46.dp)
                }
            } else {
                MarkdownText(text = text)
            }
        }
    }
}

@Composable
private fun ErrorBubble(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Icon(
                imageVector = Icons.Outlined.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@Composable
private fun MessageActions(
    content: String,
    showRegenerate: Boolean,
    onRegenerate: () -> Unit,
    onCopy: () -> Unit
) {
    Row(
        modifier = Modifier.padding(top = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (content.isNotBlank()) {
            ActionButton(icon = Icons.Outlined.ContentCopy, label = "复制", onClick = onCopy)
        }
        if (showRegenerate) {
            ActionButton(icon = Icons.Outlined.Refresh, label = "重新生成", onClick = onRegenerate)
        }
    }
}

@Composable
private fun ActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ReasoningBlock(text: String, streaming: Boolean) {
    var expanded by remember { mutableStateOf(streaming) }
    LaunchedEffect(streaming) {
        if (streaming) expanded = true
    }
    // 展开后 3 秒自动收起，避免长思考刷屏；需要细看可再点开
    LaunchedEffect(expanded) {
        if (expanded) {
            delay(3000)
            expanded = false
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (streaming) "正在思考…" else "思考过程",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            AnimatedVisibility(visible = expanded) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun ChatInputBar(
    input: String,
    isStreaming: Boolean,
    isVideoModel: Boolean,
    attachments: List<Attachment>,
    modelLabel: String,
    modelName: String,
    onModelClick: () -> Unit,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onAttach: () -> Unit,
    onVoice: () -> Unit,
    onRemoveAttachment: (String) -> Unit
) {
    val hasContent = input.isNotBlank() || attachments.isNotEmpty()
    // 与 AppBackground 保持一致：浅色纯白、深色深底，避免输入区出现色块
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val pageBg = if (dark) Color(0xFF0A0F0E) else Color.White
    val fieldBorder = if (dark) Color(0xFF1E2F2C) else Color(0xFFE6E8EB)

    Surface(color = pageBg) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (attachments.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    attachments.forEach { attachment ->
                        AttachmentPreview(
                            attachment = attachment,
                            onRemove = { onRemoveAttachment(attachment.path) }
                        )
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = pageBg,
                border = androidx.compose.foundation.BorderStroke(1.dp, fieldBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .navigationBarsPadding()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    BasicTextField(
                        value = input,
                        onValueChange = onInputChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        maxLines = 8,
                        decorationBox = { innerTextField ->
                            Box {
                                if (input.isEmpty()) {
                                    Text(
                                        text = when {
                                            isVideoModel -> "描述你想生成的视频…"
                                            attachments.isNotEmpty() -> "补充说明（可不填）…"
                                            else -> "发消息或输入问题…"
                                        },
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                innerTextField()
                            }
                        }
                    )

                    Spacer(Modifier.height(8.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!isVideoModel) {
                            Surface(
                                onClick = onAttach,
                                enabled = !isStreaming,
                                shape = CircleShape,
                                color = Color.Transparent,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = "添加附件",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                        }

                        Surface(
                            onClick = onModelClick,
                            shape = RoundedCornerShape(20.dp),
                            color = Color.Transparent,
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ProviderAvatar(model = modelName, size = 16.dp)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = modelLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(Modifier.width(2.dp))
                                Icon(
                                    imageVector = Icons.Outlined.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        Spacer(Modifier.width(8.dp))

                        when {
                            isStreaming -> FilledIconButton(
                                onClick = onStop,
                                modifier = Modifier.size(40.dp),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Stop,
                                    contentDescription = "停止生成",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            hasContent -> FilledIconButton(
                                onClick = onSend,
                                modifier = Modifier.size(40.dp),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ArrowUpward,
                                    contentDescription = "发送",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            else -> Surface(
                                onClick = onVoice,
                                shape = CircleShape,
                                color = Color.Transparent,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.Mic,
                                        contentDescription = "语音输入",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachmentPreview(attachment: Attachment, onRemove: () -> Unit) {
    Box {
        if (attachment.isImage) {
            AttachmentThumbnail(
                attachment = attachment,
                size = 56.dp,
                shape = RoundedCornerShape(10.dp)
            )
        } else {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(
                    modifier = Modifier
                        .height(56.dp)
                        .widthIn(max = 168.dp)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = attachment.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 5.dp, y = (-5).dp)
                .size(18.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = "移除附件",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(12.dp)
            )
        }
    }
}

@Composable
private fun AttachmentThumbnail(
    attachment: Attachment,
    size: Dp,
    shape: Shape,
    onClick: (() -> Unit)? = null
) {
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, attachment.path) {
        value = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(attachment.path) }.getOrNull()
        }
    }
    val image = bitmap
    val clickModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    if (image != null) {
        androidx.compose.foundation.Image(
            bitmap = image.asImageBitmap(),
            contentDescription = attachment.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .then(clickModifier)
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .then(clickModifier),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Photo,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ImagePreviewDialog(attachment: Attachment, onDismiss: () -> Unit) {
    var scale by remember(attachment.path) { mutableFloatStateOf(1f) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { onDismiss() })
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, _, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 5f)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, attachment.path) {
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(attachment.path, bounds)
                        var sample = 1
                        while (bounds.outWidth / (sample * 2) >= 2048) sample *= 2
                        BitmapFactory.decodeFile(
                            attachment.path,
                            BitmapFactory.Options().apply { inSampleSize = sample }
                        )
                    }.getOrNull()
                }
            }
            bitmap?.let {
                androidx.compose.foundation.Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = attachment.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            clip = false
                        )
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "关闭",
                    tint = Color.White
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelPickerSheet(
    providers: List<Provider>,
    activeProviderId: Long?,
    activeModel: String?,
    reasoningEffort: String,
    onReasoningChange: (String) -> Unit,
    onSelect: (Long, String) -> Unit,
    onManageProviders: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "选择模型",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "点击模型即可切换当前对话使用的模型",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))

            Text(
                text = "推理等级",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("" to "auto", "low" to "low", "high" to "high", "max" to "max")
                    .forEach { (value, label) ->
                        FilterChip(
                            selected = reasoningEffort == value,
                            onClick = { onReasoningChange(value) },
                            label = { Text(label) }
                        )
                    }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "仅对支持 reasoning_effort 的模型生效，auto 不发送该参数。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (providers.isEmpty()) {
                Text(
                    text = "还没有配置任何供应商，请先添加。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                providers.forEach { provider ->
                    Text(
                        text = provider.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)
                    )
                    val models = provider.modelList
                    if (models.isEmpty()) {
                        Text(
                            text = "未设置模型",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp)
                        )
                    }
                    models.forEach { model ->
                        val selected = provider.id == activeProviderId && model == activeModel
                        ModelRow(
                            model = model,
                            selected = selected,
                            onClick = { onSelect(provider.id, model) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            TextButton(
                onClick = onManageProviders,
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Text("管理供应商")
            }
        }
    }
}

@Composable
private fun ModelRow(
    model: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
        } else {
            Color.Transparent
        },
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = model,
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                modifier = Modifier.weight(1f)
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

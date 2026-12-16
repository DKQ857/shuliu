package com.apichat.app.ui

import android.app.Activity
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.ChevronRight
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
import androidx.compose.material.icons.outlined.Videocam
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.apichat.app.data.ChatPreset
import com.apichat.app.data.Conversation
import com.apichat.app.data.Message
import com.apichat.app.data.Provider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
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
    var showVoiceChat by remember { mutableStateOf(false) }
    var showQuoteSheet by remember { mutableStateOf(false) }
    val presets = viewModel.settings.presets
    val activePresetId by viewModel.activePresetId.collectAsStateWithLifecycle()
    val quotedNames by viewModel.quotedNames.collectAsStateWithLifecycle()
    // 长按发送时为「仅本条消息」临时选模型
    var temporaryModelPick by remember { mutableStateOf(false) }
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
                    snackbarHostState.showSnackbar("支持文本、代码、PDF、Word(docx)，单个文件不超过 20 MB；图片与音视频请用上面的入口")
                } else {
                    viewModel.addPendingAttachment(attachment)
                }
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                snackbarHostState.showSnackbar("正在读取视频并抽取关键帧…")
                val attachment = withContext(Dispatchers.IO) { AttachmentStore.importVideo(context, uri) }
                if (attachment == null) {
                    snackbarHostState.showSnackbar("视频读取失败，请确认格式受支持、大小不超过 200 MB")
                } else {
                    viewModel.addPendingAttachment(attachment)
                }
            }
        }
    }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val attachment = withContext(Dispatchers.IO) { AttachmentStore.importAudio(context, uri) }
                if (attachment == null) {
                    snackbarHostState.showSnackbar("音频读取失败，请确认大小不超过 10 MB")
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
            reasoningEffort = effort,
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
            onSendLongPress = {
                when {
                    isGroup -> onEditGroup()
                    providers.isEmpty() -> onOpenProviders()
                    else -> {
                        temporaryModelPick = true
                        showModelSheet = true
                    }
                }
            },
            onStop = viewModel::stopGeneration,
            onAttach = { showAttachSheet = true },
            onVoice = startVoiceInput,
            onVoiceChat = { showVoiceChat = true },
            onRemoveAttachment = viewModel::removePendingAttachment,
            presets = presets,
            activePresetId = activePresetId,
            onPresetSelect = { preset ->
                viewModel.selectPreset(if (activePresetId == preset.id) null else preset.id)
            },
            quotedNames = quotedNames,
            onQuoteClick = { showQuoteSheet = true },
            onClearQuote = { viewModel.clearQuotes() }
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
            fastMode = viewModel.settings.fastMode,
            onReasoningChange = { viewModel.settings.updateReasoningEffort(it) },
            onFastModeToggle = { viewModel.settings.updateFastMode(!viewModel.settings.fastMode) },
            onSelect = { providerId, model ->
                val temporary = temporaryModelPick
                temporaryModelPick = false
                showModelSheet = false
                if (temporary) {
                    viewModel.sendWithOverride(providerId, model)
                } else {
                    viewModel.selectModel(providerId, model)
                }
            },
            onManageProviders = {
                showModelSheet = false
                temporaryModelPick = false
                onOpenProviders()
            },
            onDismiss = {
                showModelSheet = false
                temporaryModelPick = false
            }
        )
    }

    if (showVoiceChat) {
        VoiceChatDialog(viewModel = viewModel, onClose = { showVoiceChat = false })
    }

    if (showQuoteSheet) {
        QuotePickerDialog(
            candidates = remember(showQuoteSheet) { viewModel.quoteCandidates() },
            preselected = quotedNames,
            onDismiss = { showQuoteSheet = false },
            onConfirm = { names ->
                if (names.isEmpty()) viewModel.clearQuotes() else viewModel.applyQuotes(names)
                showQuoteSheet = false
            }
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
                        icon = Icons.Outlined.Videocam,
                        label = "视频",
                        onClick = {
                            showAttachSheet = false
                            videoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AttachmentTile(
                        icon = Icons.Outlined.Audiotrack,
                        label = "音频",
                        onClick = {
                            showAttachSheet = false
                            audioPicker.launch(arrayOf("audio/*"))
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
    // 是否继续跟随最新内容。用户往上滑时立刻停止跟随，回到底部或点「回到底部」再恢复
    var followBottom by remember(conversationId) { mutableStateOf(true) }

    // 只认手指滑动（UserInput），程序化滚动不会误判，避免生成时被反复拽回底部
    val userScrollWatcher = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.UserInput && consumed.y != 0f) {
                    followBottom = atBottom
                }
                return Offset.Zero
            }
        }
    }

    // 切换会话或首次进入时强制滚到底部
    LaunchedEffect(conversationId) {
        followBottom = true
        listState.animateScrollToItem(Int.MAX_VALUE)
    }
    // 新消息（尤其是自己刚发出的）总是回到底部
    LaunchedEffect(messages.size) {
        if (messages.lastOrNull()?.role == "user") followBottom = true
    }
    // 跟随流式输出 / 新消息
    LaunchedEffect(messages.size, streamingText.length, streamingReasoning.length) {
        if (messages.isEmpty() && !showStreaming) return@LaunchedEffect
        if (!followBottom) return@LaunchedEffect
        listState.scrollToItem(Int.MAX_VALUE)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(userScrollWatcher),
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
                    followBottom = true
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
        val videos = attachments.filter { it.isVideo }
        val audios = attachments.filter { it.isAudio }
        val files = attachments.filterNot { it.isImage || it.isVideo || it.isAudio }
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
                videos.forEach { attachment ->
                    Spacer(Modifier.height(4.dp))
                    VideoTile(
                        attachment = attachment,
                        onOpen = { openAttachment(context, attachment) }
                    )
                }
                audios.forEach { attachment ->
                    Spacer(Modifier.height(4.dp))
                    AudioTile(
                        attachment = attachment,
                        onOpen = { openAttachment(context, attachment) }
                    )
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatInputBar(
    input: String,
    isStreaming: Boolean,
    isVideoModel: Boolean,
    attachments: List<Attachment>,
    modelLabel: String,
    modelName: String,
    reasoningEffort: String,
    onModelClick: () -> Unit,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onSendLongPress: () -> Unit,
    onStop: () -> Unit,
    onAttach: () -> Unit,
    onVoice: () -> Unit,
    onVoiceChat: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    presets: List<ChatPreset> = emptyList(),
    activePresetId: Long? = null,
    onPresetSelect: (ChatPreset) -> Unit = {},
    quotedNames: List<String> = emptyList(),
    onQuoteClick: () -> Unit = {},
    onClearQuote: () -> Unit = {}
) {
    val hasContent = input.isNotBlank() || attachments.isNotEmpty()
    // 与 AppBackground 保持一致：浅色纯白、深色深底，避免输入区出现色块
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val pageBg = if (dark) Color(0xFF0A0F0E) else Color.White
    val fieldBorder = if (dark) Color(0xFF1E2F2C) else Color(0xFFE6E8EB)

    Surface(color = pageBg) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (presets.isNotEmpty() || quotedNames.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 14.dp, end = 14.dp, top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (quotedNames.isNotEmpty()) {
                        Surface(
                            onClick = onClearQuote,
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "已引用 ${quotedNames.size} 个文件 ✕",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                    presets.forEach { preset ->
                        val active = preset.id == activePresetId
                        Surface(
                            onClick = { onPresetSelect(preset) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            } else {
                                Color.Transparent
                            }
                        ) {
                            Text(
                                text = listOf(preset.emoji, preset.name)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" "),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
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
                            Surface(
                                onClick = onQuoteClick,
                                enabled = !isStreaming,
                                shape = CircleShape,
                                color = Color.Transparent,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "@",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (quotedNames.isEmpty()) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        }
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
                                Icon(
                                    imageVector = Icons.Filled.Bolt,
                                    contentDescription = "推理强度",
                                    tint = EFFORT_TIERS[effortIndex(reasoningEffort)].tone,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(Modifier.width(5.dp))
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
                            hasContent -> Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .combinedClickable(
                                        onClick = onSend,
                                        onLongClick = onSendLongPress
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ArrowUpward,
                                    contentDescription = "发送（长按选临时模型）",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            else -> Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .combinedClickable(
                                        onClick = onVoice,
                                        onLongClick = onVoiceChat
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Mic,
                                    contentDescription = "语音输入（长按语音对话）",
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

@Composable
private fun AttachmentPreview(attachment: Attachment, onRemove: () -> Unit) {
    Box {
        when {
            attachment.isVideo -> MediaChip(
                icon = Icons.Outlined.Videocam,
                name = attachment.name,
                detail = AttachmentStore.durationText(attachment.durationMs),
                highlight = true
            )
            attachment.isAudio -> MediaChip(
                icon = Icons.Outlined.Audiotrack,
                name = attachment.name,
                detail = AttachmentStore.durationText(attachment.durationMs),
                highlight = true
            )
            attachment.isImage -> AttachmentThumbnail(
                attachment = attachment,
                size = 56.dp,
                shape = RoundedCornerShape(10.dp)
            )
            else -> MediaChip(
                icon = Icons.Outlined.Description,
                name = attachment.name,
                detail = "",
                highlight = false
            )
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
private fun MediaChip(
    icon: ImageVector,
    name: String,
    detail: String,
    highlight: Boolean
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier
                .height(56.dp)
                .widthIn(max = 180.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlight) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Column(modifier = Modifier.widthIn(max = 130.dp)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (detail.isNotBlank()) {
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** 聊天里播放过的视频：用首帧做封面，点一下交给系统播放器 */
@Composable
private fun VideoTile(attachment: Attachment, onOpen: () -> Unit) {
    val coverPath = remember(attachment.path) { attachment.frameList.firstOrNull() }
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, coverPath) {
        value = withContext(Dispatchers.IO) {
            coverPath?.let { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() }
        }
    }
    val duration = AttachmentStore.durationText(attachment.durationMs)
    Column(horizontalAlignment = Alignment.End) {
        Box(
            modifier = Modifier
                .widthIn(max = 240.dp)
                .heightIn(max = 240.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(onClick = onOpen),
            contentAlignment = Alignment.Center
        ) {
            val image = bitmap
            if (image != null) {
                androidx.compose.foundation.Image(
                    bitmap = image.asImageBitmap(),
                    contentDescription = attachment.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .heightIn(max = 240.dp)
                        .then(Modifier)
                )
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "播放视频",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
            if (duration.isNotBlank()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                ) {
                    Text(
                        text = duration,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioTile(attachment: Attachment, onOpen: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = "播放音频",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = attachment.name,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 170.dp)
            )
            val duration = AttachmentStore.durationText(attachment.durationMs)
            if (duration.isNotBlank()) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = duration,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                )
            }
        }
    }
}

/** 用系统播放器/查看器打开附件；应用私有目录需要通过 FileProvider 授权 */
private fun openAttachment(context: android.content.Context, attachment: Attachment) {
    val file = File(attachment.path)
    if (!file.isFile) {
        Toast.makeText(context, "附件文件已不存在", Toast.LENGTH_SHORT).show()
        return
    }
    val mime = attachment.mime.ifBlank { "*/*" }
    val uri = runCatching {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull()
    if (uri == null) {
        Toast.makeText(context, "无法打开该附件", Toast.LENGTH_SHORT).show()
        return
    }
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val opened = runCatching { context.startActivity(intent) }.isSuccess
    if (!opened) Toast.makeText(context, "没有能打开该格式的应用", Toast.LENGTH_SHORT).show()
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

/** 推理强度的 5 个档位，从左到右：low / medium / high / max / auto */
private data class EffortTier(
    val value: String,
    val label: String,
    val tone: Color
)

private val EFFORT_TIERS = listOf(
    EffortTier("low", "low", Color(0xFF2C6BFF)),
    EffortTier("medium", "medium", Color(0xFF6B4BFF)),
    EffortTier("high", "high", Color(0xFFB03BFF)),
    EffortTier("max", "max", Color(0xFFFF4F8B)),
    EffortTier("", "auto", Color(0xFF8A949C))
)

/** 整条滑轨的连续色带，拖动时按位置取色，避免档位跳变 */
private val EFFORT_SPECTRUM = listOf(
    0.00f to Color(0xFF1B6BFF),
    0.34f to Color(0xFF6A2BFF),
    0.68f to Color(0xFFD934F0),
    1.00f to Color(0xFFFF4F8B)
)

private fun spectrumColor(fraction: Float): Color {
    val f = fraction.coerceIn(0f, 1f)
    for (i in 0 until EFFORT_SPECTRUM.lastIndex) {
        val (p0, c0) = EFFORT_SPECTRUM[i]
        val (p1, c1) = EFFORT_SPECTRUM[i + 1]
        if (f <= p1 || i == EFFORT_SPECTRUM.lastIndex - 1) {
            val t = if (p1 - p0 <= 0f) 0f else ((f - p0) / (p1 - p0)).coerceIn(0f, 1f)
            return lerp(c0, c1, t)
        }
    }
    return EFFORT_SPECTRUM.last().second
}

private fun effortIndex(value: String): Int =
    EFFORT_TIERS.indexOfFirst { it.value == value }.takeIf { it >= 0 }
        ?: EFFORT_TIERS.lastIndex

/**
 * 模型 + 推理强度控制卡：顶部闪电与档位、中间当前模型名、底部带光晕的滑条。
 * 点标题或模型名交给外部切换模型，拖滑条改推理强度。
 */
@Composable
private fun ReasoningCard(
    modelName: String,
    reasoningEffort: String,
    fastMode: Boolean,
    onReasoningChange: (String) -> Unit,
    onFastModeToggle: () -> Unit,
    onModelClick: () -> Unit,
    onResetEffort: () -> Unit
) {
    val index = effortIndex(reasoningEffort)
    val steps = (EFFORT_TIERS.size - 1).coerceAtLeast(1).toFloat()
    val target = index / steps
    val pos = remember { Animatable(target) }
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(target) }
    val scope = rememberCoroutineScope()
    val thumbPx = with(LocalDensity.current) { 13.dp.toPx() }

    LaunchedEffect(index) {
        if (!dragging) {
            pos.animateTo(target, spring(dampingRatio = 0.82f, stiffness = 420f))
        }
    }

    val fraction = if (dragging) dragFraction else pos.value
    val accent = spectrumColor(fraction)
    val shownTier = EFFORT_TIERS[if (dragging) nearestTier(fraction, steps) else index]

    val meteor by rememberInfiniteTransition(label = "meteor").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "meteorPhase"
    )

    Surface(
        color = Color(0xFF0E1112),
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onFastModeToggle)
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Bolt,
                        contentDescription = if (fastMode) "速度：Fast" else "速度：Standard",
                        tint = if (fastMode) Color(0xFFFFC53D) else Color(0xFFE6EAF0),
                        modifier = Modifier.size(22.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onModelClick),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = shownTier.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = accent
                    )
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = "切换模型",
                        tint = accent.copy(alpha = 0.9f),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onResetEffort, modifier = Modifier.size(26.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "重置为 auto",
                        tint = Color(0xFFC7D2FE),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onModelClick)
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = modelName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = "切换模型",
                    tint = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier.size(16.dp)
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .height(38.dp)
                    .pointerInput(steps) {
                        detectTapGestures { offset ->
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            val f = dragFractionOf(offset.x, width, thumbPx)
                            val picked = nearestTier(f, steps)
                            scope.launch {
                                pos.snapTo(f)
                                onReasoningChange(EFFORT_TIERS[picked].value)
                                pos.animateTo(picked / steps, spring(dampingRatio = 0.82f, stiffness = 420f))
                            }
                        }
                    }
                    .pointerInput(steps) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                dragging = true
                                dragFraction = dragFractionOf(
                                    offset.x,
                                    size.width.toFloat().coerceAtLeast(1f),
                                    thumbPx
                                )
                            },
                            onDragEnd = {
                                val f = dragFraction
                                dragging = false
                                val picked = nearestTier(f, steps)
                                scope.launch {
                                    pos.snapTo(f)
                                    onReasoningChange(EFFORT_TIERS[picked].value)
                                    pos.animateTo(
                                        picked / steps,
                                        spring(dampingRatio = 0.82f, stiffness = 420f)
                                    )
                                }
                            },
                            onDragCancel = { dragging = false }
                        ) { change, _ ->
                            dragFraction = dragFractionOf(
                                change.position.x,
                                size.width.toFloat().coerceAtLeast(1f),
                                thumbPx
                            )
                        }
                    }
            ) {
                val trackHeight = 22.dp.toPx()
                val middleY = size.height / 2f
                val top = middleY - trackHeight / 2f
                val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                val usable = (size.width - thumbPx * 2).coerceAtLeast(1f)
                val thumbX = thumbPx + fraction * usable

                drawRoundRect(
                    color = Color(0xFF23272A),
                    topLeft = Offset(0f, top),
                    size = Size(size.width, trackHeight),
                    cornerRadius = corner
                )

                // 已填充段的外发光
                val glow = 4.dp.toPx()
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        listOf(Color.Transparent, accent.copy(alpha = 0.34f)),
                        startX = 0f,
                        endX = thumbX
                    ),
                    topLeft = Offset(0f, top - glow),
                    size = Size(thumbX, trackHeight + glow * 2),
                    cornerRadius = CornerRadius((trackHeight + glow * 2) / 2f)
                )

                // 已填充段色带：末端取当前位置的连续色，拖动时颜色平滑过渡
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(EFFORT_SPECTRUM.first().second, accent),
                        startX = 0f,
                        endX = thumbX.coerceAtLeast(1f)
                    ),
                    topLeft = Offset(0f, top),
                    size = Size(thumbX.coerceAtLeast(trackHeight / 2f), trackHeight),
                    cornerRadius = corner
                )

                // 流星：亮头 + 渐隐拖尾，只在已填充段内流动
                val meteors = 6
                repeat(meteors) { i ->
                    val p = (meteor + i / meteors.toFloat()) % 1f
                    val x = thumbPx + p * usable
                    if (x <= thumbX) {
                        val fade = (p * 6f).coerceAtMost(1f) * ((1f - p) * 6f).coerceAtMost(1f)
                        if (fade > 0.02f) {
                            val headR = 1.8.dp.toPx()
                            drawCircle(
                                brush = Brush.radialGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.55f * fade),
                                        accent.copy(alpha = 0f)
                                    ),
                                    center = Offset(x, middleY),
                                    radius = headR * 5f
                                ),
                                radius = headR * 5f,
                                center = Offset(x, middleY)
                            )
                            val tail = 26.dp.toPx()
                            val tailStart = (x - tail).coerceAtLeast(0f)
                            if (x - tailStart > 1f) {
                                drawRoundRect(
                                    brush = Brush.horizontalGradient(
                                        listOf(
                                            Color.Transparent,
                                            accent.copy(alpha = 0.35f * fade)
                                        ),
                                        startX = tailStart,
                                        endX = x
                                    ),
                                    topLeft = Offset(tailStart, middleY - 1.dp.toPx()),
                                    size = Size(x - tailStart, 2.dp.toPx()),
                                    cornerRadius = CornerRadius(1.dp.toPx())
                                )
                            }
                            drawCircle(
                                color = Color.White.copy(alpha = 0.9f * fade),
                                radius = headR,
                                center = Offset(x, middleY)
                            )
                        }
                    }
                }

                // 档位圆点
                val dotRadius = 2.6.dp.toPx()
                EFFORT_TIERS.indices.forEach { position ->
                    val f = position / steps
                    val cx = thumbPx + f * usable
                    drawCircle(
                        color = Color.White.copy(alpha = if (f <= fraction + 0.001f) 0.92f else 0.26f),
                        radius = dotRadius,
                        center = Offset(cx, middleY)
                    )
                }

                // 滑块
                drawCircle(
                    color = accent.copy(alpha = 0.35f),
                    radius = thumbPx + 3.dp.toPx(),
                    center = Offset(thumbX, middleY)
                )
                drawCircle(
                    color = Color.White,
                    radius = thumbPx,
                    center = Offset(thumbX, middleY)
                )
            }
        }
    }
}

/** 把触点 x 映射到 0..1 的档位比例，扣除滑块半径留白 */
private fun dragFractionOf(x: Float, width: Float, thumbPx: Float): Float =
    ((x - thumbPx) / (width - thumbPx * 2).coerceAtLeast(1f)).coerceIn(0f, 1f)

private fun nearestTier(fraction: Float, steps: Float): Int =
    (fraction * steps).roundToInt().coerceIn(0, EFFORT_TIERS.size - 1)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelPickerSheet(
    providers: List<Provider>,
    activeProviderId: Long?,
    activeModel: String?,
    reasoningEffort: String,
    fastMode: Boolean,
    onReasoningChange: (String) -> Unit,
    onFastModeToggle: () -> Unit,
    onSelect: (Long, String) -> Unit,
    onManageProviders: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var expandedProviders by remember(activeProviderId) {
        mutableStateOf(setOfNotNull(activeProviderId))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp)
        ) {
            ReasoningCard(
                modelName = activeModel ?: "未选择模型",
                reasoningEffort = reasoningEffort,
                fastMode = fastMode,
                onReasoningChange = onReasoningChange,
                onFastModeToggle = onFastModeToggle,
                onModelClick = {
                    activeProviderId?.let { expandedProviders = expandedProviders + it }
                },
                onResetEffort = { onReasoningChange("") }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp, start = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "切换模型",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "闪电切 Fast · 滑条调推理强度",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onManageProviders,
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Text(
                        text = "管理",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(Modifier.height(2.dp))

            if (providers.isEmpty()) {
                Text(
                    text = "还没有配置任何供应商，点右上「管理」添加。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp, horizontal = 4.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 356.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(providers, key = { it.id }) { provider ->
                        val expanded = provider.id in expandedProviders
                        ProviderPickRow(
                            provider = provider,
                            expanded = expanded,
                            active = provider.id == activeProviderId,
                            activeModel = activeModel,
                            onToggle = {
                                expandedProviders = if (expanded) {
                                    expandedProviders - provider.id
                                } else {
                                    expandedProviders + provider.id
                                }
                            },
                            onSelect = { model -> onSelect(provider.id, model) }
                        )
                    }
                }
            }
        }
    }
}

/** 供应商行：点一下展开它下面的模型，当前供应商带圆点 */
@Composable
private fun ProviderPickRow(
    provider: Provider,
    expanded: Boolean,
    active: Boolean,
    activeModel: String?,
    onToggle: () -> Unit,
    onSelect: (String) -> Unit
) {
    Column {
        Surface(
            onClick = onToggle,
            color = if (active) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.07f)
            } else {
                Color.Transparent
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = provider.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                val tag = when (provider.protocol) {
                    Provider.PROTOCOL_RESPONSES -> "Responses"
                    Provider.PROTOCOL_ANTHROPIC -> "Claude"
                    else -> ""
                }
                if (tag.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = tag,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                }
                if (provider.modelList.isNotEmpty()) {
                    Text(
                        text = provider.modelList.size.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                }
                if (active) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = if (expanded) "收起" else "展开",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(18.dp)
                        .rotate(if (expanded) 90f else 0f)
                )
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, top = 2.dp, bottom = 6.dp)
            ) {
                if (provider.modelList.isEmpty()) {
                    Text(
                        text = "这个供应商还没有模型，去「管理」里填",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 14.dp, top = 4.dp, bottom = 6.dp)
                    )
                }
                provider.modelList.forEach { model ->
                    ModelRow(
                        model = model,
                        selected = active && model == activeModel,
                        onClick = { onSelect(model) }
                    )
                }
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

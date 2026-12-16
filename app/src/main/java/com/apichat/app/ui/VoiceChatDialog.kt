package com.apichat.app.ui

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.awaitCancellation
import java.util.Locale

/**
 * 语音对话（半双工）：听一句 → 发给模型 → 朗读回复 → 继续听。
 * 不用 Realtime API，走你现有的模型 Key，按普通对话计费。
 */
private enum class VoicePhase { Listening, Thinking, Speaking, Idle }

@Composable
fun VoiceChatDialog(viewModel: ChatViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val isStreaming by viewModel.isStreaming.collectAsStateWithLifecycle()
    val streamingText by viewModel.streamingText.collectAsStateWithLifecycle()

    var phase by remember { mutableStateOf(VoicePhase.Idle) }
    var heard by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("") }
    var hint by remember { mutableStateOf("说一句就会自动接话") }
    var granted by remember { mutableStateOf(false) }
    var lastReply by remember { mutableStateOf("") }
    var wasStreaming by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { ok ->
        granted = ok
        if (!ok) hint = "没有麦克风权限，无法语音对话"
    }
    LaunchedEffect(Unit) { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }

    // TTS 引擎：进页面创建，退出释放
    var ttsReady by remember { mutableStateOf(false) }
    val speaker = remember { TextToSpeech(context) { status -> ttsReady = status == TextToSpeech.SUCCESS } }
    LaunchedEffect(speaker, ttsReady) {
        if (ttsReady) runCatching { speaker.language = Locale.CHINA }
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { speaker.stop() }
            runCatching { speaker.shutdown() }
        }
    }

    fun speak(text: String) {
        val clean = cleanForSpeech(text)
        if (!ttsReady || clean.isBlank()) {
            phase = VoicePhase.Idle
            return
        }
        speaker.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) {
                phase = VoicePhase.Listening
                hint = "继续说吧，我在听"
            }

            override fun onError(utteranceId: String?) {
                phase = VoicePhase.Idle
                hint = "朗读失败，点「再说一句」继续"
            }
        })
        speaker.speak(clean, TextToSpeech.QUEUE_FLUSH, Bundle(), "voice-chat")
    }

    // 打开后开始第一轮聆听
    LaunchedEffect(granted) {
        if (granted) {
            phase = VoicePhase.Listening
            hint = "说完一句，我会自动接话"
        }
    }

    // 生成结束后朗读，并记住最后一段文本
    LaunchedEffect(isStreaming, streamingText) {
        if (isStreaming) {
            if (streamingText.isNotBlank()) lastReply = streamingText
            phase = VoicePhase.Thinking
            wasStreaming = true
        } else if (wasStreaming) {
            wasStreaming = false
            reply = lastReply
            if (lastReply.isBlank()) {
                phase = VoicePhase.Idle
                hint = "这次没拿到回复，点「再说一句」重试"
            } else {
                speak(lastReply)
            }
        }
    }

    // 进入聆听状态就起一个识别器，离开时销毁
    LaunchedEffect(phase, granted) {
        if (!granted || phase != VoicePhase.Listening) return@LaunchedEffect
        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                hint = "我在听，说完会自己停"
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                phase = VoicePhase.Thinking
                hint = "收到，正在发出去"
            }

            override fun onError(error: Int) {
                phase = VoicePhase.Idle
                hint = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "没听清，点「再说一句」再试"
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "语音识别要联网，检查一下网络"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "没有麦克风权限"
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "识别忙，稍等一下"
                    else -> "识别失败（$error），点「再说一句」重试"
                }
            }

            override fun onResults(results: Bundle?) {
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                    .trim()
                if (text.isBlank()) {
                    phase = VoicePhase.Idle
                    hint = "没听清，点「再说一句」再试"
                    return
                }
                heard = text
                phase = VoicePhase.Thinking
                hint = "已发送，等回复"
                viewModel.updateInput(text)
                viewModel.send()
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (text.isNotBlank()) heard = text
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        runCatching { recognizer.startListening(intent) }.onFailure {
            phase = VoicePhase.Idle
            hint = "这台设备没有可用的语音识别服务"
        }

        try {
            awaitCancellation()
        } finally {
            runCatching { recognizer.stopListening() }
            runCatching { recognizer.destroy() }
        }
    }

    Dialog(
        onDismissRequest = {
            viewModel.stopGeneration()
            runCatching { speaker.stop() }
            onClose()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color(0xFF0B0F10),
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .padding(vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "语音对话",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            viewModel.stopGeneration()
                            runCatching { speaker.stop() }
                            onClose()
                        }
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "结束", tint = Color(0xFFB9C6C3))
                    }
                }

                Spacer(Modifier.height(18.dp))

                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .clip(CircleShape)
                        .background(
                            when (phase) {
                                VoicePhase.Listening -> Color(0xFF1F7A5C)
                                VoicePhase.Thinking -> Color(0xFF2C4B7A)
                                VoicePhase.Speaking -> Color(0xFF7A4B1F)
                                VoicePhase.Idle -> Color(0xFF23272A)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (phase == VoicePhase.Speaking) {
                            Icons.Outlined.VolumeUp
                        } else {
                            Icons.Outlined.Mic
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = when (phase) {
                        VoicePhase.Listening -> "正在听…"
                        VoicePhase.Thinking -> "正在想…"
                        VoicePhase.Speaking -> "正在说…"
                        VoicePhase.Idle -> "已暂停"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                Text(
                    text = hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF9FB0AD),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp, start = 8.dp, end = 8.dp)
                )

                if (heard.isNotBlank()) {
                    Text(
                        text = "你说：$heard",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFCFDBD8),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp)
                    )
                }

                if (reply.isNotBlank()) {
                    Text(
                        text = "回复：${reply.replace("\n", " ").take(120)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF8E9C99),
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    )
                }

                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    TextButton(
                        onClick = {
                            runCatching { speaker.stop() }
                            viewModel.stopGeneration()
                            phase = VoicePhase.Listening
                            hint = "以你说的为准，继续说"
                        }
                    ) {
                        Text("打断 / 再说一句", color = Color(0xFF7DD3C0))
                    }
                    Spacer(Modifier.size(8.dp))
                    TextButton(
                        onClick = {
                            viewModel.stopGeneration()
                            runCatching { speaker.stop() }
                            phase = VoicePhase.Idle
                            hint = "已停止，点「再说一句」继续"
                        }
                    ) {
                        Text("停止", color = Color(0xFFB9C6C3))
                    }
                }
            }
        }
    }
}

/** 去掉 Markdown / 公式标记，让 TTS 读起来像人话 */
private fun cleanForSpeech(text: String): String {
    var out = text
    out = out.replace(Regex("```[\\s\\S]*?```"), "（代码略）")
    out = out.replace(Regex("!\\[[^\\]]*\\]\\([^)]*\\)"), "")
    out = out.replace(Regex("\\[([^\\]]*)\\]\\([^)]*\\)"), "$1")
    out = out.replace(Regex("(?m)^\\s{0,3}#{1,6}\\s*"), "")
    out = out.replace(Regex("(?m)^\\s*[-*+]\\s+"), "")
    out = out.replace(Regex("(?m)^\\s*>\\s?"), "")
    out = out.replace(Regex("[`*_~#>|]"), "")
    out = out.replace(Regex("\\\\[a-zA-Z]+"), "")
    out = out.replace(Regex("\\s{2,}"), " ")
    return out.trim().take(700)
}

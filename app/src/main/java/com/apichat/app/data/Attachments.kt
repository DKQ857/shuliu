package com.apichat.app.data

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.math.max

/** 一条消息里的附件 */
data class Attachment(
    val kind: String,
    val name: String,
    val mime: String,
    val path: String,
    val size: Long,
    /** 图片/视频首次读取后生成的内容描述，后续对话用文字代替原图 */
    val digest: String = "",
    /** 视频关键帧（图片文件路径，用换行分隔） */
    val frames: String = "",
    /** 音视频时长（毫秒） */
    val durationMs: Long = 0L
) {
    val isImage: Boolean get() = kind == KIND_IMAGE
    val isVideo: Boolean get() = kind == KIND_VIDEO
    val isAudio: Boolean get() = kind == KIND_AUDIO

    val frameList: List<String>
        get() = frames.split('\n').map { it.trim() }.filter { it.isNotEmpty() }

    fun toJson(): JSONObject = JSONObject().apply {
        put("kind", kind)
        put("name", name)
        put("mime", mime)
        put("path", path)
        put("size", size)
        put("digest", digest)
        put("frames", frames)
        put("durationMs", durationMs)
    }

    companion object {
        const val KIND_IMAGE = "image"
        const val KIND_TEXT = "text"
        const val KIND_VIDEO = "video"
        const val KIND_AUDIO = "audio"

        fun encode(list: List<Attachment>): String {
            if (list.isEmpty()) return ""
            return JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()
        }

        fun decode(raw: String): List<Attachment> {
            if (raw.isBlank()) return emptyList()
            return runCatching {
                val array = JSONArray(raw)
                (0 until array.length()).mapNotNull { index ->
                    val json = array.optJSONObject(index) ?: return@mapNotNull null
                    Attachment(
                        kind = json.optString("kind", KIND_TEXT),
                        name = json.optString("name", "附件"),
                        mime = json.optString("mime", ""),
                        path = json.optString("path", ""),
                        size = json.optLong("size", 0L),
                        digest = json.optString("digest", ""),
                        frames = json.optString("frames", ""),
                        durationMs = json.optLong("durationMs", 0L)
                    )
                }
            }.getOrDefault(emptyList())
        }
    }
}

/**
 * 附件落盘与读取：图片会压缩到最长边 1024 后保存，文本类文件限制大小。
 */
object AttachmentStore {

    private const val MAX_IMAGE_EDGE = 1024
    private const val MAX_AVATAR_EDGE = 256
    private const val MAX_FILE_BYTES = 20_000_000L
    private const val MAX_VIDEO_BYTES = 200_000_000L
    private const val MAX_AUDIO_BYTES = 10_000_000L
    private const val MAX_TEXT_CHARS = 60_000
    private const val MAX_FRAME_EDGE = 960
    private const val VIDEO_FRAME_COUNT = 6

    private val DOCUMENT_EXTENSIONS = setOf("pdf", "docx")

    private val TEXT_EXTENSIONS = setOf(
        "txt", "md", "markdown", "csv", "json", "xml", "yaml", "yml", "log",
        "kt", "java", "py", "js", "ts", "tsx", "jsx", "html", "css", "sql",
        "c", "cpp", "h", "hpp", "go", "rs", "toml", "ini", "conf", "sh", "bat", "gradle"
    )

    fun importImage(context: Context, uri: Uri): Attachment? = runCatching {
        // 相册返回的 URI 有些只允许单次/受限读取，先落到缓存文件再解码
        val temp = File(context.cacheDir, "pick_${UUID.randomUUID()}")
        context.contentResolver.openInputStream(uri)?.use { input ->
            temp.outputStream().use { output -> input.copyTo(output) }
        } ?: return@runCatching null

        try {
            val bitmap = decodeSampled(temp)
            if (bitmap == null) {
                android.util.Log.w("AttachmentStore", "decode failed, size=${temp.length()}, uri=$uri")
                return@runCatching null
            }
            val scaled = scaleDown(bitmap)
            val file = File(dir(context), "img_${UUID.randomUUID()}.jpg")
            file.outputStream().use { output ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, output)
            }
            if (scaled !== bitmap) scaled.recycle()
            bitmap.recycle()
            Attachment(
                kind = Attachment.KIND_IMAGE,
                name = displayName(context, uri) ?: file.name,
                mime = "image/jpeg",
                path = file.absolutePath,
                size = file.length()
            )
        } finally {
            temp.delete()
        }
    }.onFailure {
        android.util.Log.w("AttachmentStore", "importImage failed: $uri", it)
    }.getOrNull()

    fun importFile(context: Context, uri: Uri): Attachment? = runCatching {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri).orEmpty()
        val name = displayName(context, uri) ?: "file"
        val extension = name.substringAfterLast('.', "").lowercase()
        val isText = mime.startsWith("text/") || extension in TEXT_EXTENSIONS
        val isDocument = extension in DOCUMENT_EXTENSIONS
        if (!isText && !isDocument) return null

        val file = File(dir(context), "file_${UUID.randomUUID()}.${extension.ifBlank { "txt" }}")
        resolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        if (file.length() > MAX_FILE_BYTES) {
            file.delete()
            return null
        }
        Attachment(
            kind = Attachment.KIND_TEXT,
            name = name,
            mime = mime.ifBlank { "text/plain" },
            path = file.absolutePath,
            size = file.length()
        )
    }.getOrNull()

    /** 导入视频：落盘后抽取关键帧，聊天时用关键帧代替原视频（少数模型支持直传视频） */
    fun importVideo(context: Context, uri: Uri): Attachment? = runCatching {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri).orEmpty().let { if (it.startsWith("video/")) it else "video/mp4" }
        val name = displayName(context, uri) ?: "video.mp4"
        val extension = name.substringAfterLast('.', "").lowercase().ifBlank { "mp4" }
        val token = UUID.randomUUID().toString().take(8)
        val file = File(dir(context), "video_${token}.$extension")
        resolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        if (file.length() > MAX_VIDEO_BYTES) {
            file.delete()
            return null
        }
        val meta = readMediaMeta(file.absolutePath)
        val frames = extractVideoFrames(file, token)
        if (frames.isEmpty()) {
            file.delete()
            return null
        }
        Attachment(
            kind = Attachment.KIND_VIDEO,
            name = name,
            mime = mime,
            path = file.absolutePath,
            size = file.length(),
            frames = frames.joinToString("\n"),
            durationMs = meta.durationMs
        )
    }.onFailure {
        android.util.Log.w("AttachmentStore", "importVideo failed: $uri", it)
    }.getOrNull()

    /** 导入音频：整体落盘，聊天时以 input_audio 形式发给支持音频的模型 */
    fun importAudio(context: Context, uri: Uri): Attachment? = runCatching {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri).orEmpty().let { if (it.startsWith("audio/")) it else "audio/mpeg" }
        val name = displayName(context, uri) ?: "audio.mp3"
        val extension = name.substringAfterLast('.', "").lowercase().ifBlank { "mp3" }
        val file = File(dir(context), "audio_${UUID.randomUUID().toString().take(8)}.$extension")
        resolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        if (file.length() > MAX_AUDIO_BYTES) {
            file.delete()
            return null
        }
        Attachment(
            kind = Attachment.KIND_AUDIO,
            name = name,
            mime = mime,
            path = file.absolutePath,
            size = file.length(),
            durationMs = readMediaMeta(file.absolutePath).durationMs
        )
    }.onFailure {
        android.util.Log.w("AttachmentStore", "importAudio failed: $uri", it)
    }.getOrNull()

    /** 附件里仍然存在的关键帧文件 */
    fun existingFrames(attachment: Attachment): List<String> =
        attachment.frameList.filter { File(it).isFile }

    /** 读取任意本地文件为 base64 */
    fun readBase64(path: String): String? = runCatching {
        Base64.encodeToString(File(path).readBytes(), Base64.NO_WRAP)
    }.getOrNull()

    /** 「时长 12 秒」这类简短描述，供提示词和界面复用 */
    fun durationText(durationMs: Long): String {
        if (durationMs <= 0) return ""
        val totalSeconds = durationMs / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return if (minutes > 0) "${minutes} 分 ${seconds} 秒" else "${seconds} 秒"
    }

    private class MediaMeta(val durationMs: Long)

    private fun readMediaMeta(path: String): MediaMeta {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(path)
            val duration = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?: 0L
            MediaMeta(duration)
        } catch (_: Exception) {
            MediaMeta(0L)
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** 按时间均匀抽帧；返回保存下来的图片路径 */
    private fun extractVideoFrames(file: File, token: String): List<String> {
        val retriever = MediaMetadataRetriever()
        val saved = mutableListOf<String>()
        try {
            retriever.setDataSource(file.absolutePath)
            val durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?: 0L
            for (index in 0 until VIDEO_FRAME_COUNT) {
                val timeMs = if (durationMs > 0) {
                    durationMs * (index * 2 + 1) / (VIDEO_FRAME_COUNT * 2)
                } else {
                    -1L
                }
                val frame = runCatching {
                    val timeUs = if (timeMs > 0) timeMs * 1000 else -1L
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }.getOrNull() ?: continue
                val scaled = scaleToEdge(frame, MAX_FRAME_EDGE)
                val path = File(file.parentFile, "frame_${token}_$index.jpg")
                runCatching {
                    path.outputStream().use { output ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 82, output)
                    }
                }
                if (scaled !== frame) scaled.recycle()
                frame.recycle()
                if (path.length() > 0) saved += path.absolutePath else path.delete()
            }
        } catch (_: Exception) {
            // 部分编码格式抽帧会失败，交给上层提示
        } finally {
            runCatching { retriever.release() }
        }
        return saved
    }

    /** 读取附件文本：PDF / docx 先提取文字，超出长度时截断 */
    fun readText(attachment: Attachment): String {
        if (attachment.isVideo || attachment.isAudio) return ""
        val file = File(attachment.path)
        val extension = attachment.name.substringAfterLast('.', "").lowercase()
        val raw = runCatching {
            when (extension) {
                "pdf" -> extractPdf(file)
                "docx" -> extractDocx(file)
                else -> file.readText()
            }
        }.getOrDefault("")
        if (raw.isBlank() && extension in DOCUMENT_EXTENSIONS) {
            return "（${attachment.name} 未能提取到文字，可能是扫描件或加密文档）"
        }
        return if (raw.length > MAX_TEXT_CHARS) {
            raw.take(MAX_TEXT_CHARS) + "\n…（内容过长，已截断）"
        } else {
            raw
        }
    }

    private fun extractPdf(file: File): String =
        PDDocument.load(file).use { document -> PDFTextStripper().getText(document) }

    private fun extractDocx(file: File): String {
        java.util.zip.ZipFile(file).use { zip ->
            val entry = zip.getEntry("word/document.xml") ?: return ""
            val xml = zip.getInputStream(entry).bufferedReader().readText()
            return xml
                .replace(Regex("<w:tab[^>]*/>"), "\t")
                .replace(Regex("<w:br[^>]*/>"), "\n")
                .replace(Regex("</w:p>"), "\n")
                .replace(Regex("<[^>]+>"), "")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&apos;", "'")
                .replace("&amp;", "&")
        }
    }

    fun readBase64(attachment: Attachment): String? = runCatching {
        Base64.encodeToString(File(attachment.path).readBytes(), Base64.NO_WRAP)
    }.getOrNull()

    fun deleteAttachments(list: List<Attachment>) {
        list.forEach { attachment ->
            runCatching { File(attachment.path).delete() }
            attachment.frameList.forEach { runCatching { File(it).delete() } }
        }
    }

    /** 导入群聊成员头像，压缩到 256x256 以内并返回文件路径（失败返回 null） */
    fun importAvatar(context: Context, uri: Uri): String? = runCatching {
        val temp = File(context.cacheDir, "avatar_pick_${UUID.randomUUID()}")
        context.contentResolver.openInputStream(uri)?.use { input ->
            temp.outputStream().use { output -> input.copyTo(output) }
        } ?: return@runCatching null
        try {
            val bitmap = BitmapFactory.decodeFile(temp.absolutePath) ?: return@runCatching null
            val scaled = scaleToEdge(bitmap, MAX_AVATAR_EDGE)
            val file = File(avatarDir(context), "avatar_${UUID.randomUUID()}.jpg")
            file.outputStream().use { output ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 88, output)
            }
            if (scaled !== bitmap) scaled.recycle()
            bitmap.recycle()
            file.absolutePath
        } finally {
            temp.delete()
        }
    }.getOrNull()

    fun deleteAvatar(path: String) {
        runCatching { File(path).delete() }
    }

    private fun dir(context: Context): File =
        File(context.filesDir, "attachments").apply { mkdirs() }

    private fun avatarDir(context: Context): File =
        File(context.filesDir, "avatars").apply { mkdirs() }

    private fun displayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull()

    private fun decodeSampled(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_IMAGE_EDGE) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(file.absolutePath, options)
    }

    private fun scaleDown(bitmap: Bitmap): Bitmap = scaleToEdge(bitmap, MAX_IMAGE_EDGE)

    private fun scaleToEdge(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val edge = max(bitmap.width, bitmap.height)
        if (edge <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / edge
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true
        )
    }
}

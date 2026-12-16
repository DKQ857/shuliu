package com.apichat.app.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

/**
 * 模型产出的文件仓库：固定放在应用私有目录 outputs/ 下，
 * 只允许写文本类文件，路径做扁平化处理，避免越权写到别处。
 */
object FileVault {

    const val MAX_CONTENT_CHARS = 200_000
    private const val MAX_READ_CHARS = 20_000

    private fun dir(context: Context): File =
        File(context.filesDir, "outputs").apply { mkdirs() }

    fun safeName(raw: String): String {
        var name = raw.trim().replace('\\', '/')
        name = name.substringAfterLast('/')
        name = name.replace(Regex("[\\u0000-\\u001f]"), "").trim()
        name = name.replace("..", ".")
        if (name.isBlank()) name = "output.txt"
        if (name.length > 80) {
            val ext = name.substringAfterLast('.', "")
            val base = name.substringBeforeLast('.', name).take(60)
            name = if (ext.isNotEmpty()) "$base.$ext" else base
        }
        return name
    }

    fun write(context: Context, rawName: String, content: String): File {
        val name = safeName(rawName)
        val file = File(dir(context), name)
        val text = if (content.length > MAX_CONTENT_CHARS) content.take(MAX_CONTENT_CHARS) else content
        file.writeText(text, Charsets.UTF_8)
        return file
    }

    fun read(context: Context, rawName: String): Pair<String, Boolean>? {
        val file = File(dir(context), safeName(rawName))
        if (!file.isFile) return null
        val text = file.readText(Charsets.UTF_8)
        return if (text.length > MAX_READ_CHARS) {
            text.take(MAX_READ_CHARS) to true
        } else {
            text to false
        }
    }

    fun list(context: Context): List<File> =
        dir(context).listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() }
            .orEmpty()

    fun delete(context: Context, name: String): Boolean =
        File(dir(context), safeName(name)).delete()

    fun uriFor(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    /** 导出到系统的「下载」目录，返回目标位置描述；失败返回 null */
    fun exportToDownloads(context: Context, file: File): String? {
        if (file.length() <= 0) return null
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, file.name)
                    put(MediaStore.Downloads.MIME_TYPE, mimeOf(file.name))
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return null
                resolver.openOutputStream(uri)?.use { out ->
                    file.inputStream().use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "下载/${file.name}"
            } else {
                val target = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    file.name
                )
                file.copyTo(target, overwrite = true)
                target.absolutePath
            }
        }.getOrNull()
    }

    fun mimeOf(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "txt" -> "text/plain"
        "md" -> "text/markdown"
        "csv" -> "text/csv"
        "json" -> "application/json"
        "html", "htm" -> "text/html"
        "xml" -> "text/xml"
        "pdf" -> "application/pdf"
        "py" -> "text/x-python"
        "kt", "java", "c", "cpp", "h", "js", "ts", "css", "sh", "sql", "yml", "yaml" -> "text/plain"
        else -> "application/octet-stream"
    }
}

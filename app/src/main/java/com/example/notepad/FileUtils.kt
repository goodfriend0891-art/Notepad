package com.example.notepad

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/** Text handed to the app, either from a file Uri or from shared text. */
data class Incoming(
    val uri: Uri? = null,
    val text: String? = null,
    val title: String? = null,
    val id: Long = System.nanoTime() // makes every incoming intent a distinct event
)

/** Content to pre-fill the editor with when a file is opened. */
data class FileDraft(
    val title: String,
    val content: String,
    val sourceUri: Uri? = null,
    val fileName: String? = null // original name incl. extension, e.g. "script.py"
)

/** Result of trying to open a file. */
sealed interface LoadResult {
    data class Success(val draft: FileDraft) : LoadResult
    data object Unsupported : LoadResult // binary / not a text file
    data object TooLarge : LoadResult
    data object Failed : LoadResult
}

private const val MAX_BYTES = 5L * 1024 * 1024

/** Extensions always opened as text, whatever MIME type the file manager reports. */
private val TEXT_EXTENSIONS = setOf(
    "txt", "md", "markdown", "rst", "log", "csv", "tsv", "json", "xml", "yaml", "yml", "toml",
    "ini", "cfg", "conf", "properties", "env", "html", "htm", "css", "scss", "js", "mjs", "ts",
    "jsx", "tsx", "py", "java", "kt", "kts", "gradle", "c", "h", "cpp", "hpp", "cs", "go", "rs",
    "rb", "php", "swift", "sh", "bash", "bat", "ps1", "sql", "tex", "srt", "gitignore"
)

fun displayName(context: Context, uri: Uri): String {
    try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c ->
                if (c.moveToFirst()) {
                    val name = c.getString(0)
                    if (!name.isNullOrBlank()) return name
                }
            }
    } catch (_: Exception) { }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "Untitled"
}

/** True if the bytes look like UTF-8 text (no NUL bytes, valid encoding). */
private fun looksLikeText(bytes: ByteArray): Boolean {
    val n = minOf(bytes.size, 8000)
    for (i in 0 until n) if (bytes[i] == 0.toByte()) return false
    return try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
        true
    } catch (_: CharacterCodingException) {
        false
    }
}

/** Blocking; call from Dispatchers.IO. */
fun loadDraft(context: Context, uri: Uri): LoadResult {
    return try {
        val name = displayName(context, uri)
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0L
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > MAX_BYTES) return LoadResult.TooLarge
                out.write(buf, 0, n)
            }
            out.toByteArray()
        } ?: return LoadResult.Failed

        val ext = name.substringAfterLast('.', "").lowercase()
        val supported = ext in TEXT_EXTENSIONS || looksLikeText(bytes)
        if (!supported) return LoadResult.Unsupported

        LoadResult.Success(
            FileDraft(
                title = name.substringBeforeLast('.'),
                content = String(bytes, Charsets.UTF_8),
                sourceUri = uri,
                fileName = name
            )
        )
    } catch (_: Exception) {
        LoadResult.Failed
    }
}

/** Blocking; call from Dispatchers.IO. Returns true on success. */
fun writeText(context: Context, uri: Uri, text: String): Boolean = try {
    context.contentResolver.openOutputStream(uri, "wt")?.use {
        it.write(text.toByteArray(Charsets.UTF_8))
    } != null
} catch (_: Exception) {
    false
}

fun suggestedFileName(title: String): String {
    val clean = title.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "note" }
    return "$clean.txt"
}

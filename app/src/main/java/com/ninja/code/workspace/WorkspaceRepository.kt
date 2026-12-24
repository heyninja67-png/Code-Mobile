package com.ninja.code.workspace

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.charset.StandardCharsets

/** File access is scoped to a folder the user explicitly selected through Android's SAF picker. */
class WorkspaceRepository(private val context: Context) {
    private val blockedNames = setOf(".git", "node_modules", ".gradle", "build", "dist", "__pycache__", ".idea")
    private val binaryExtensions = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "ico", "heic", "tif", "tiff", "zip", "tar", "gz", "bz2", "xz", "7z", "rar", "apk", "aab", "ipa", "jar", "class", "dex", "so", "dll", "exe", "bin", "wasm", "pdf", "docx", "xlsx", "pptx", "mp3", "mp4", "mov", "webm", "wav", "flac", "db", "sqlite", "ttf", "otf", "woff", "woff2")
    private val maxReadBytes = 192 * 1024
    private val maxWriteBytes = 192 * 1024

    fun displayName(uri: Uri): String = root(uri).name?.takeIf { it.isNotBlank() } ?: "Workspace"

    fun listFiles(uri: Uri, relativePath: String): String {
        val directory = resolve(uri, relativePath, mustBeDirectory = true)
        val output = mutableListOf<String>()
        fun visit(parent: DocumentFile, prefix: String, depth: Int) {
            if (depth > 4 || output.size >= 160) return
            parent.listFiles().sortedBy { it.name.orEmpty().lowercase() }.forEach { child ->
                val name = child.name ?: return@forEach
                if (isBlocked(name)) return@forEach
                val isDirectory = child.isDirectory
                output += prefix + name + if (isDirectory) "/" else ""
                if (isDirectory) visit(child, "$prefix$name/", depth + 1)
                if (output.size >= 160) return
            }
        }
        val prefix = relativePath.trim().trim('/').let { if (it.isEmpty()) "" else "$it/" }
        visit(directory, prefix, 0)
        return if (output.isEmpty()) "No files found in this folder." else output.joinToString("\n")
    }

    fun fileExists(uri: Uri, relativePath: String): Boolean =
        runCatching { resolve(uri, relativePath, mustBeDirectory = false).isFile }.getOrDefault(false)

    fun readFile(uri: Uri, relativePath: String): String {
        val file = resolve(uri, relativePath, mustBeDirectory = false)
        if (!file.isFile) throw IOException("The requested path is not a file.")
        validateTextPath(relativePath)
        val bytes = context.contentResolver.openInputStream(file.uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > maxReadBytes) throw IOException("File is larger than the 192 KB mobile reading limit.")
                out.write(buffer, 0, count)
            }
            out.toByteArray()
        } ?: throw IOException("Could not open the file.")
        return String(bytes, StandardCharsets.UTF_8)
    }

    fun searchFiles(uri: Uri, query: String, relativePath: String): String {
        val needle = query.trim()
        require(needle.isNotEmpty()) { "Search query cannot be empty." }
        val directory = resolve(uri, relativePath, mustBeDirectory = true)
        val results = mutableListOf<String>()
        var visited = 0
        fun visit(parent: DocumentFile, prefix: String, depth: Int) {
            if (depth > 5 || visited >= 80 || results.size >= 30) return
            parent.listFiles().forEach { child ->
                val name = child.name ?: return@forEach
                if (isBlocked(name)) return@forEach
                val path = prefix + name
                if (child.isDirectory) {
                    visit(child, "$path/", depth + 1)
                } else if (child.isFile) {
                    visited++
                    runCatching { readFile(uri, path) }.getOrNull()?.lineSequence()?.forEachIndexed { index, line ->
                        if (line.contains(needle, ignoreCase = true)) {
                            results += "$path:${index + 1}: ${line.take(240)}"
                            if (results.size >= 30) return@forEachIndexed
                        }
                    }
                }
                if (results.size >= 30 || visited >= 80) return
            }
        }
        visit(directory, if (relativePath.isBlank()) "" else relativePath.trimEnd('/') + "/", 0)
        return if (results.isEmpty()) "No matches found in the first $visited readable files." else results.joinToString("\n")
    }

    fun writeFile(uri: Uri, relativePath: String, content: String): String {
        val normalized = normalizePath(relativePath)
        validateTextPath(normalized)
        val bytes = content.toByteArray(StandardCharsets.UTF_8)
        if (bytes.size > maxWriteBytes) throw IOException("The new file exceeds the 192 KB writing limit.")
        val segments = normalized.split('/')
        var parent = root(uri)
        for (segment in segments.dropLast(1)) {
            var next = parent.findFile(segment)
            if (next == null) next = parent.createDirectory(segment)
            parent = next ?: throw IOException("Could not create folder '$segment'.")
            if (!parent.isDirectory) throw IOException("'$segment' is not a folder.")
        }
        val fileName = segments.last()
        var target = parent.findFile(fileName)
        if (target != null && target.isDirectory) throw IOException("A folder already exists at this file path.")
        if (target == null) target = parent.createFile(mimeFor(fileName), fileName)
        val file = target ?: throw IOException("Could not create the file.")
        context.contentResolver.openOutputStream(file.uri, "wt")?.use { output ->
            output.write(bytes)
            output.flush()
        } ?: throw IOException("Could not write to the selected file.")
        return "Saved $normalized (${bytes.size} bytes)."
    }

    private fun resolve(uri: Uri, path: String, mustBeDirectory: Boolean): DocumentFile {
        val normalized = if (path.isBlank()) "" else normalizePath(path)
        var current = root(uri)
        if (normalized.isNotEmpty()) {
            normalized.split('/').forEachIndexed { index, segment ->
                val next = current.findFile(segment) ?: throw IOException("Path not found: $normalized")
                if (index < normalized.split('/').lastIndex && !next.isDirectory) {
                    throw IOException("A parent path component is not a folder.")
                }
                current = next
            }
        }
        if (mustBeDirectory && !current.isDirectory) throw IOException("The requested path is not a folder.")
        return current
    }

    private fun root(uri: Uri): DocumentFile =
        DocumentFile.fromTreeUri(context, uri) ?: throw IOException("Workspace permission is no longer available. Select the folder again.")

    private fun normalizePath(path: String): String {
        val normalized = path.trim().replace('\\', '/')
        if (normalized.startsWith('/') || normalized.contains(':')) throw IOException("Use a relative path inside the workspace.")
        val parts = normalized.split('/').filter { it.isNotBlank() }
        if (parts.isEmpty() || parts.any { it == "." || it == ".." || isBlocked(it) }) {
            throw IOException("This path is not allowed inside the workspace.")
        }
        if (parts.size > 12 || parts.any { it.length > 120 }) throw IOException("Path is too long.")
        return parts.joinToString("/")
    }

    private fun isBlocked(name: String): Boolean {
        val lower = name.lowercase()
        if (lower in blockedNames) return true
        if (lower == ".env" || lower.startsWith(".env.") || lower in setOf("id_rsa", "id_ed25519", "credentials.json", "secrets.json")) return true
        if (lower.endsWith(".pem") || lower.endsWith(".key") || lower.endsWith(".p12") || lower.endsWith(".pfx") || lower.endsWith(".jks") || lower.endsWith(".keystore")) return true
        return false
    }

    private fun validateTextPath(path: String) {
        val extension = path.substringAfterLast('.', "").lowercase()
        if (extension in binaryExtensions) throw IOException("Binary files are not supported by the workspace text tools.")
    }

    private fun mimeFor(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase()) {
        "kt", "java", "js", "ts", "tsx", "jsx", "py", "md", "txt", "xml", "json", "yaml", "yml", "gradle", "kts", "sh", "html", "css", "toml", "properties", "c", "h", "cpp", "rs", "go" -> "text/plain"
        else -> "application/octet-stream"
    }
}

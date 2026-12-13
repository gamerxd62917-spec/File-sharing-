package com.example.p2p

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import java.util.Locale
import java.util.UUID

/**
 * Helper for zero-permission SAF file & folder metadata inspection, filename sanitization,
 * and human-readable telemetry formatting.
 */
object FileMetadataHelper {

    fun inspectSingleUri(context: Context, uri: Uri, relativePrefix: String = ""): SelectedFileItem? {
        val resolver = context.contentResolver
        var displayName = "file_${System.currentTimeMillis()}"
        var sizeBytes = 0L

        try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            displayName = cursor.getString(nameIdx)
                        }
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            sizeBytes = cursor.getLong(sizeIdx)
                        }
                    }
                }
        } catch (_: Exception) {
            // Fall back to stream length or defaults
        }

        val safeName = sanitizeFilename(displayName)
        val mimeType = resolver.getType(uri) ?: inferMimeType(safeName)
        val relPath = if (relativePrefix.isBlank()) safeName else "$relativePrefix/$safeName"

        return SelectedFileItem(
            id = UUID.randomUUID().toString(),
            uri = uri,
            name = safeName,
            relativePath = relPath,
            sizeBytes = sizeBytes.coerceAtLeast(0L),
            mimeType = mimeType,
            category = categorize(safeName, mimeType)
        )
    }

    fun inspectFolderTree(context: Context, treeUri: Uri, maxFiles: Int = 250): List<SelectedFileItem> {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return emptyList()
        val results = mutableListOf<SelectedFileItem>()
        val rootName = sanitizeFilename(root.name ?: "SharedFolder")

        fun walk(dir: DocumentFile, prefix: String) {
            if (results.size >= maxFiles) return
            for (child in dir.listFiles()) {
                if (results.size >= maxFiles) break
                val childName = sanitizeFilename(child.name ?: "item")
                if (child.isDirectory) {
                    walk(child, "$prefix/$childName")
                } else if (child.isFile) {
                    val mime = child.type ?: inferMimeType(childName)
                    results += SelectedFileItem(
                        id = UUID.randomUUID().toString(),
                        uri = child.uri,
                        name = childName,
                        relativePath = "$prefix/$childName",
                        sizeBytes = child.length().coerceAtLeast(0L),
                        mimeType = mime,
                        category = categorize(childName, mime)
                    )
                }
            }
        }

        walk(root, rootName)
        return results
    }

    /**
     * Prevents directory traversal (../), absolute paths, or null/control bytes
     * from untrusted remote sender metadata before saving received files.
     */
    fun sanitizeFilename(raw: String): String {
        val leaf = raw.substringAfterLast('/').substringAfterLast('\\')
        val cleaned = leaf
            .replace("..", "_")
            .filter { it >= ' ' && it != '\u007F' && it !in listOf('/', '\\', ':', '*', '?', '"', '<', '>', '|') }
            .trim()
            .trim('.')
        return cleaned.ifBlank { "shared_file_${System.currentTimeMillis()}" }.take(140)
    }

    fun categorize(name: String, mimeType: String): FileCategory {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        val mime = mimeType.lowercase(Locale.US)
        return when {
            mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "svg", "bmp", "heic") -> FileCategory.IMAGE
            mime.startsWith("video/") || ext in setOf("mp4", "mkv", "mov", "webm", "avi", "m4v") -> FileCategory.VIDEO
            mime.startsWith("audio/") || ext in setOf("mp3", "wav", "flac", "aac", "ogg", "m4a") -> FileCategory.AUDIO
            ext in setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz") -> FileCategory.ARCHIVE
            ext in setOf("html", "css", "js", "ts", "jsx", "tsx", "json", "py", "kt", "java", "c", "cpp", "rs", "go", "xml", "yaml", "yml", "sh", "apk") -> FileCategory.CODE
            mime.startsWith("text/") || ext in setOf("pdf", "doc", "docx", "txt", "xlsx", "xls", "pptx", "ppt", "csv", "md", "rtf") -> FileCategory.DOCUMENT
            else -> FileCategory.OTHER
        }
    }

    fun inferMimeType(name: String): String {
        return when (name.substringAfterLast('.', "").lowercase(Locale.US)) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "svg" -> "image/svg+xml"
            "mp4" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "mov" -> "video/quicktime"
            "webm" -> "video/webm"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "flac" -> "audio/flac"
            "aac" -> "audio/aac"
            "pdf" -> "application/pdf"
            "txt", "md" -> "text/plain"
            "json" -> "application/json"
            "zip" -> "application/zip"
            "apk" -> "application/vnd.android.package-archive"
            else -> "application/octet-stream"
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 KB/s"
        return "${formatBytes(bytesPerSec)}/s"
    }

    fun formatEta(seconds: Long): String {
        if (seconds <= 0L) return "< 1s"
        val hrs = seconds / 3600
        val mins = (seconds % 3600) / 60
        val secs = seconds % 60
        return when {
            hrs > 0 -> "${hrs}h ${mins}m"
            mins > 0 -> "${mins}m ${secs}s"
            else -> "${secs}s"
        }
    }

    fun tryTakePersistableReadPermission(resolver: ContentResolver, uri: Uri) {
        try {
            resolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Non-persistable URI (e.g. Photo Picker); usable during active session
        }
    }
}

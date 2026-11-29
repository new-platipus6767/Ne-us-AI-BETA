package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream
import kotlin.math.max

data class ProcessedAttachment(
    val id: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val textContent: String? = null,
    val bitmap: Bitmap? = null,
    val inlineBytes: ByteArray? = null
) {
    val isImage: Boolean get() = bitmap != null || mimeType.startsWith("image/")
    val isTextLike: Boolean get() = textContent != null
}

object AttachmentProcessor {
    private const val MAX_INLINE_BYTES = 18 * 1024 * 1024L // Stay safely under 20MB Gemini inline limit
    private const val MAX_TEXT_CHARS = 120_000
    private const val MAX_IMAGE_DIM = 1280
    private const val MAX_ZIP_ENTRIES = 120
    private const val MAX_ZIP_TEXT_EXCERPT_CHARS = 50_000

    suspend fun processUris(context: Context, uris: List<Uri>): List<ProcessedAttachment> =
        withContext(Dispatchers.IO) {
            uris.mapIndexedNotNull { index, uri ->
                runCatching { processSingleUri(context, uri, index) }.getOrNull()
            }
        }

    suspend fun processLocalFile(file: File, mimeType: String): ProcessedAttachment? =
        withContext(Dispatchers.IO) {
            if (!file.exists()) return@withContext null
            val bytes = runCatching { file.readBytes() }.getOrNull() ?: return@withContext null
            val lower = file.name.lowercase()
            if (isArchiveExtension(lower)) {
                val summary = inspectZipArchiveBytes(file.name, bytes)
                return@withContext ProcessedAttachment(
                    id = "local_${System.currentTimeMillis()}",
                    displayName = file.name,
                    mimeType = mimeType,
                    sizeBytes = file.length(),
                    textContent = summary
                )
            }
            ProcessedAttachment(
                id = "local_${System.currentTimeMillis()}",
                displayName = file.name,
                mimeType = mimeType,
                sizeBytes = file.length(),
                textContent = bytes.toString(Charsets.UTF_8).take(MAX_TEXT_CHARS)
            )
        }

    private fun processSingleUri(context: Context, uri: Uri, index: Int): ProcessedAttachment? {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri) ?: "application/octet-stream"
        var displayName = "archivo_${index + 1}"
        var sizeBytes = 0L

        resolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (cursor.moveToFirst()) {
                if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
            }
        }

        val lowerName = displayName.lowercase()
        val isArchive = isArchiveExtension(lowerName) || mimeType in setOf(
            "application/zip",
            "application/x-zip-compressed",
            "application/vnd.android.package-archive"
        )

        val isTextMime = mimeType.startsWith("text/") ||
            mimeType in setOf(
                "application/json",
                "application/xml",
                "application/javascript",
                "application/x-javascript",
                "application/typescript",
                "application/csv"
            ) ||
            isTextExtension(lowerName)

        if (mimeType.startsWith("image/")) {
            val bitmap = decodeScaledBitmap(context, uri)
            return ProcessedAttachment(
                id = "${System.currentTimeMillis()}_$index",
                displayName = displayName,
                mimeType = mimeType,
                sizeBytes = sizeBytes,
                bitmap = bitmap
            )
        }

        val rawBytes = resolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArrayOutputStream()
            val chunk = ByteArray(8192)
            var total = 0L
            while (true) {
                val read = input.read(chunk)
                if (read <= 0) break
                total += read
                if (total > MAX_INLINE_BYTES) break
                buffer.write(chunk, 0, read)
            }
            buffer.toByteArray()
        } ?: return null

        val actualSize = if (sizeBytes > 0L) sizeBytes else rawBytes.size.toLong()

        if (isArchive) {
            val extractedReport = inspectZipArchiveBytes(displayName, rawBytes)
            return ProcessedAttachment(
                id = "${System.currentTimeMillis()}_$index",
                displayName = displayName,
                mimeType = when {
                    lowerName.endsWith(".apk") -> "application/vnd.android.package-archive"
                    lowerName.endsWith(".aab") -> "application/octet-stream"
                    lowerName.endsWith(".zip") -> "application/zip"
                    else -> mimeType
                },
                sizeBytes = actualSize,
                textContent = extractedReport
            )
        }

        if (isTextMime) {
            val text = rawBytes.toString(Charsets.UTF_8).take(MAX_TEXT_CHARS)
            return ProcessedAttachment(
                id = "${System.currentTimeMillis()}_$index",
                displayName = displayName,
                mimeType = mimeType,
                sizeBytes = actualSize,
                textContent = text
            )
        }

        return ProcessedAttachment(
            id = "${System.currentTimeMillis()}_$index",
            displayName = displayName,
            mimeType = mimeType,
            sizeBytes = actualSize,
            inlineBytes = rawBytes
        )
    }

    private fun isArchiveExtension(lowerName: String): Boolean =
        lowerName.endsWith(".zip") || lowerName.endsWith(".apk") || lowerName.endsWith(".aab")

    private fun isTextExtension(lowerName: String): Boolean =
        lowerName.endsWith(".kt") ||
            lowerName.endsWith(".kts") ||
            lowerName.endsWith(".java") ||
            lowerName.endsWith(".py") ||
            lowerName.endsWith(".js") ||
            lowerName.endsWith(".jsx") ||
            lowerName.endsWith(".ts") ||
            lowerName.endsWith(".tsx") ||
            lowerName.endsWith(".html") ||
            lowerName.endsWith(".css") ||
            lowerName.endsWith(".csv") ||
            lowerName.endsWith(".tsv") ||
            lowerName.endsWith(".json") ||
            lowerName.endsWith(".md") ||
            lowerName.endsWith(".yaml") ||
            lowerName.endsWith(".yml") ||
            lowerName.endsWith(".toml") ||
            lowerName.endsWith(".env") ||
            lowerName.endsWith(".sh") ||
            lowerName.endsWith(".go") ||
            lowerName.endsWith(".rs") ||
            lowerName.endsWith(".swift") ||
            lowerName.endsWith(".dart") ||
            lowerName.endsWith(".php") ||
            lowerName.endsWith(".sql") ||
            lowerName.endsWith(".xml") ||
            lowerName.endsWith(".gradle") ||
            lowerName.endsWith(".properties") ||
            lowerName.endsWith(".txt") ||
            lowerName.endsWith(".mf")

    private fun inspectZipArchiveBytes(fileName: String, bytes: ByteArray): String {
        val kind = when {
            fileName.endsWith(".apk", ignoreCase = true) -> "APK"
            fileName.endsWith(".aab", ignoreCase = true) -> "AAB"
            else -> "ZIP"
        }
        val entriesList = mutableListOf<String>()
        val extractedSnippets = StringBuilder()
        var totalExtractedChars = 0

        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                var count = 0
                while (entry != null && count < MAX_ZIP_ENTRIES) {
                    if (!entry.isDirectory) {
                        count++
                        val entryName = entry.name
                        val entryLower = entryName.lowercase()
                        val entryData = readLimitedEntry(zis, 128 * 1024)
                        val sizeLabel = if (entry.size >= 0) "${entry.size} B" else "${entryData.size} B"
                        entriesList.add("• $entryName ($sizeLabel)")

                        val isReadable = isTextExtension(entryLower) &&
                            !isLikelyBinaryXml(entryData) &&
                            totalExtractedChars < MAX_ZIP_TEXT_EXCERPT_CHARS

                        if (isReadable && entryData.isNotEmpty()) {
                            val snippet = entryData.toString(Charsets.UTF_8).take(8_000)
                            if (snippet.isNotBlank()) {
                                extractedSnippets.appendLine("--- $entryName ---")
                                extractedSnippets.appendLine(snippet)
                                totalExtractedChars += snippet.length
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }

        return buildString {
            appendLine("Paquete $kind: $fileName (${bytes.size} bytes)")
            appendLine("Entradas detectadas (${entriesList.size}):")
            entriesList.forEach { appendLine(it) }
            if (extractedSnippets.isNotEmpty()) {
                appendLine("\nContenido legible extraído:")
                append(extractedSnippets.toString())
            }
        }.take(MAX_TEXT_CHARS)
    }

    private fun readLimitedEntry(zis: ZipInputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var total = 0
        while (total < maxBytes) {
            val read = zis.read(buf, 0, minOf(buf.size, maxBytes - total))
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    private fun isLikelyBinaryXml(data: ByteArray): Boolean {
        if (data.size < 4) return false
        // Compiled Android AXML magic header 0x00080003 (little-endian: 03 00 08 00)
        return data[0] == 0x03.toByte() && data[1] == 0x00.toByte() &&
            data[2] == 0x08.toByte() && data[3] == 0x00.toByte()
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, boundsOpts)
        }
        val maxDim = max(boundsOpts.outWidth, boundsOpts.outHeight)
        var sampleSize = 1
        while (maxDim / sampleSize > MAX_IMAGE_DIM) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        }
    }
}

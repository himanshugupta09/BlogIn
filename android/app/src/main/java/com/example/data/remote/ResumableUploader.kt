package com.example.data.remote

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.AttachmentItemDto
import com.example.data.model.UploadInitRequestDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import kotlin.math.min

data class LocalMediaSelection(
    val uri: Uri,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long
) {
    val attachmentType: String
        get() = when {
            mimeType.startsWith("image/") -> "image"
            mimeType.startsWith("video/") -> "video"
            mimeType.startsWith("audio/") -> "audio"
            else -> "document"
        }
}

class ResumableUploader(
    private val context: Context,
    private val api: BlogInApiService
) {
    companion object {
        private const val CHUNKED_THRESHOLD_BYTES = 2L * 1024L * 1024L // 2 MB -> resumable chunked upload
        private const val DEFAULT_CHUNK_SIZE = 512 * 1024 // 512 KB chunks
        private const val MAX_CHUNK_RETRIES = 3
    }

    fun inspectUri(uri: Uri): LocalMediaSelection {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri) ?: "application/octet-stream"
        var name = "attachment_${System.currentTimeMillis()}"
        var size = 0L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }

        if (size <= 0L) {
            size = runCatching {
                resolver.openAssetFileDescriptor(uri, "r")?.use { it.length.coerceAtLeast(0L) } ?: 0L
            }.getOrDefault(0L)
        }

        return LocalMediaSelection(
            uri = uri,
            fileName = name,
            mimeType = mimeType,
            sizeBytes = size
        )
    }

    /**
     * Uploads a list of media selections cleanly:
     * - Small files (< 2 MB) are uploaded in one batch via POST /media/upload-batch?folder=...
     * - Large files (>= 2 MB) use the resumable chunk protocol (/media/uploads/init -> PATCH -> complete)
     *   with HTTP 409 X-Uploaded-Bytes auto-resume.
     */
    suspend fun uploadAttachments(
        selections: List<LocalMediaSelection>,
        folder: String = "posts",
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<List<AttachmentItemDto>> = withContext(Dispatchers.IO) {
        if (selections.isEmpty()) return@withContext Result.success(emptyList())

        runCatching {
            val uploaded = mutableListOf<AttachmentItemDto>()
            val smallFiles = selections.filter { it.sizeBytes in 1 until CHUNKED_THRESHOLD_BYTES }
            val largeFiles = selections.filter { it.sizeBytes >= CHUNKED_THRESHOLD_BYTES || it.sizeBytes <= 0L }

            val totalUnits = (if (smallFiles.isNotEmpty()) 1 else 0) + largeFiles.size
            var completedUnits = 0

            if (smallFiles.isNotEmpty()) {
                onProgress(0.1f, "Uploading ${smallFiles.size} file(s)…")
                val parts = smallFiles.mapNotNull { item ->
                    val bytes = readAllBytes(item.uri) ?: return@mapNotNull null
                    val body = bytes.toRequestBody(item.mimeType.toMediaTypeOrNull())
                    MultipartBody.Part.createFormData("files", item.fileName, body)
                }
                if (parts.isNotEmpty()) {
                    val batchRes = api.uploadBatch(folder = folder, files = parts)
                    uploaded += batchRes.attachments
                }
                completedUnits++
                onProgress(completedUnits.toFloat() / totalUnits.coerceAtLeast(1), "Uploaded batch")
            }

            for ((index, large) in largeFiles.withIndex()) {
                val baseProgress = completedUnits.toFloat() / totalUnits.coerceAtLeast(1)
                val unitSpan = 1f / totalUnits.coerceAtLeast(1)
                val item = uploadSingleResumable(
                    selection = large,
                    folder = folder,
                    onFileProgress = { frac ->
                        onProgress(
                            (baseProgress + frac * unitSpan).coerceIn(0f, 1f),
                            "Uploading ${large.fileName} (${(frac * 100).toInt()}%) · ${index + 1}/${largeFiles.size}"
                        )
                    }
                )
                uploaded += item
                completedUnits++
            }

            onProgress(1f, "Uploads complete")
            uploaded
        }
    }

    suspend fun uploadSingleResumable(
        selection: LocalMediaSelection,
        folder: String = "posts",
        onFileProgress: (Float) -> Unit = {}
    ): AttachmentItemDto = withContext(Dispatchers.IO) {
        val bytes = readAllBytes(selection.uri)
            ?: throw IOException("Could not read selected file: ${selection.fileName}")
        val totalSize = bytes.size.toLong()
        if (totalSize == 0L) {
            throw IOException("Selected file is empty: ${selection.fileName}")
        }

        val initRes = api.initResumableUpload(
            UploadInitRequestDto(
                filename = selection.fileName,
                mimeType = selection.mimeType,
                totalSize = totalSize,
                folder = folder
            )
        )
        val sessionId = initRes.sessionId
        val chunkSize = (initRes.chunkSize ?: DEFAULT_CHUNK_SIZE).coerceIn(64 * 1024, 2 * 1024 * 1024)
        var offset = initRes.uploadedBytes ?: 0L

        try {
            while (offset < totalSize) {
                val end = min(offset + chunkSize, totalSize)
                val slice = bytes.copyOfRange(offset.toInt(), end.toInt())
                val chunkBody = slice.toRequestBody("application/octet-stream".toMediaTypeOrNull())

                var attempt = 0
                var advanced = false
                while (!advanced && attempt < MAX_CHUNK_RETRIES) {
                    attempt++
                    val response = try {
                        api.uploadChunk(sessionId = sessionId, offset = offset, chunk = chunkBody)
                    } catch (ioe: IOException) {
                        if (attempt >= MAX_CHUNK_RETRIES) throw ioe
                        // Ask server for exact resume offset before retrying
                        val status = runCatching { api.getResumableUploadStatus(sessionId) }.getOrNull()
                        if (status != null) {
                            offset = status.uploadedBytes.coerceIn(0L, totalSize)
                            advanced = true
                            continue
                        }
                        throw ioe
                    }

                    when {
                        response.isSuccessful -> {
                            offset = response.body()?.uploadedBytes ?: end
                            advanced = true
                        }
                        response.code() == 409 -> {
                            // Server reports offset mismatch -> jump to X-Uploaded-Bytes header or query GET status
                            val headerOffset = response.headers()["X-Uploaded-Bytes"]?.toLongOrNull()
                            offset = headerOffset ?: api.getResumableUploadStatus(sessionId).uploadedBytes
                            offset = offset.coerceIn(0L, totalSize)
                            advanced = true
                        }
                        attempt >= MAX_CHUNK_RETRIES -> {
                            throw IOException("Chunk upload failed with HTTP ${response.code()} at offset $offset")
                        }
                    }
                }
                onFileProgress((offset.toFloat() / totalSize.toFloat()).coerceIn(0f, 1f))
            }

            val completed = api.completeResumableUpload(sessionId)
            completed.attachment ?: AttachmentItemDto(
                url = completed.url ?: throw IOException("Upload completed without returning a file URL"),
                type = completed.type ?: selection.attachmentType,
                name = completed.name ?: selection.fileName,
                mimeType = completed.mimeType ?: selection.mimeType,
                size = completed.size ?: totalSize.toInt()
            )
        } catch (ce: CancellationException) {
            runCatching { api.cancelResumableUpload(sessionId) }
            throw ce
        }
    }

    fun buildMultipartParts(selections: List<LocalMediaSelection>, fieldName: String = "files"): List<MultipartBody.Part> {
        return selections.mapNotNull { item ->
            val bytes = readAllBytes(item.uri) ?: return@mapNotNull null
            val body = bytes.toRequestBody(item.mimeType.toMediaTypeOrNull())
            MultipartBody.Part.createFormData(fieldName, item.fileName, body)
        }
    }

    private fun readAllBytes(uri: Uri): ByteArray? =
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
}

package com.example.data.remote

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.example.data.model.AttachmentItemDto
import com.example.data.model.MediaConfirmRequestDto
import com.example.data.model.MediaSignRequestDto
import com.example.data.model.MediaSignResponseDto
import com.example.data.model.UploadInitRequestDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONObject
import retrofit2.HttpException
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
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
        private const val CLOUDINARY_CHUNK_BYTES = 5L * 1024L * 1024L // 5 MB chunks for Cloudinary
        private const val LEGACY_CHUNKED_THRESHOLD_BYTES = 2L * 1024L * 1024L // 2 MB -> resumable fallback
        private const val DEFAULT_LEGACY_CHUNK_SIZE = 512 * 1024
        private const val MAX_CHUNK_RETRIES = 3
        private const val STREAM_BUFFER_SIZE = 64 * 1024
    }

    /**
     * Separate clean OkHttpClient for direct-to-storage uploads (Cloudinary / R2 / B2 / S3).
     * Intentionally has NO DynamicBlogInInterceptor and NO Authorization JWT header.
     */
    private val directUploadClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    fun inspectUri(uri: Uri): LocalMediaSelection {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri)?.trim()?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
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

        if (!name.contains('.')) {
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
            if (!ext.isNullOrBlank()) {
                name = "$name.$ext"
            } else if (mimeType.startsWith("image/")) {
                name = "$name.jpg"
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
     * Primary upload pipeline:
     * 1. Attempts Direct-to-Storage Signed Upload (`POST /media/sign` -> direct Cloudinary POST / R2 PUT -> `POST /media/confirm`).
     * 2. Falls back to legacy `/media/upload-batch` & `/media/uploads/{id}` ONLY when `POST /media/sign` returns HTTP 503.
     */
    suspend fun uploadAttachments(
        selections: List<LocalMediaSelection>,
        folder: String = "posts",
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<List<AttachmentItemDto>> = withContext(Dispatchers.IO) {
        if (selections.isEmpty()) return@withContext Result.success(emptyList())

        runCatching {
            val uploaded = mutableListOf<AttachmentItemDto>()
            val total = selections.size
            for ((index, selection) in selections.withIndex()) {
                val base = index.toFloat() / total.toFloat()
                val span = 1f / total.toFloat()
                val item = try {
                    uploadSingleDirectSigned(
                        selection = selection,
                        folder = folder,
                        onFileProgress = { frac, label ->
                            onProgress(
                                (base + frac * span).coerceIn(0f, 1f),
                                "$label (${index + 1}/$total)"
                            )
                        }
                    )
                } catch (httpErr: HttpException) {
                    if (httpErr.code() == 503) {
                        // Direct-to-storage signing disabled on server -> fall back to legacy pipeline
                        uploadSingleLegacyFallback(
                            selection = selection,
                            folder = folder,
                            onFileProgress = { frac ->
                                onProgress(
                                    (base + frac * span).coerceIn(0f, 1f),
                                    "Uploading ${selection.fileName} (${(frac * 100).toInt()}%) · ${index + 1}/$total"
                                )
                            }
                        )
                    } else {
                        throw httpErr
                    }
                }
                uploaded += item
            }
            onProgress(1f, "Uploads complete")
            uploaded
        }
    }

    /**
     * Uploads a single file using `POST /media/sign` -> direct storage -> `POST /media/confirm`.
     * Throws `HttpException(503)` when signed direct uploads are disabled on the server.
     */
    suspend fun uploadSingleDirectSigned(
        selection: LocalMediaSelection,
        folder: String = "posts",
        onFileProgress: (Float, String) -> Unit = { _, _ -> }
    ): AttachmentItemDto = withContext(Dispatchers.IO) {
        val totalSize = resolveExactSize(selection)
        if (totalSize <= 0L) {
            throw IOException("Selected file is empty or unreadable: ${selection.fileName}")
        }

        onFileProgress(0.05f, "Signing ${selection.fileName}…")
        val signRes = api.signMediaUpload(
            MediaSignRequestDto(
                filename = selection.fileName,
                mimeType = selection.mimeType,
                totalSize = totalSize,
                folder = folder
            )
        )

        val isPutPresigned = signRes.method.equals("PUT", ignoreCase = true) ||
            signRes.provider.equals("r2", ignoreCase = true) ||
            signRes.provider.equals("b2", ignoreCase = true) ||
            signRes.provider.equals("s3", ignoreCase = true)

        val uploadedMeta = if (isPutPresigned) {
            uploadDirectPutStreaming(
                selection = selection,
                totalSize = totalSize,
                signRes = signRes,
                onProgress = { frac ->
                    onFileProgress(0.1f + frac * 0.8f, "Uploading ${selection.fileName} (${(frac * 100).toInt()}%)")
                }
            )
        } else {
            uploadDirectCloudinary(
                selection = selection,
                totalSize = totalSize,
                signRes = signRes,
                onProgress = { frac ->
                    onFileProgress(0.1f + frac * 0.8f, "Uploading ${selection.fileName} (${(frac * 100).toInt()}%)")
                }
            )
        }

        onFileProgress(0.94f, "Confirming ${selection.fileName}…")
        val confirmed = api.confirmMediaUpload(
            MediaConfirmRequestDto(
                url = uploadedMeta.url,
                filename = selection.fileName,
                mimeType = selection.mimeType,
                folder = folder,
                size = uploadedMeta.sizeBytes.toInt(),
                sessionId = signRes.sessionId,
                storage = signRes.provider
            )
        )

        confirmed.attachment ?: AttachmentItemDto(
            url = confirmed.url ?: uploadedMeta.url,
            type = confirmed.type ?: selection.attachmentType,
            name = confirmed.name ?: selection.fileName,
            mimeType = confirmed.mimeType ?: selection.mimeType,
            size = confirmed.size ?: uploadedMeta.sizeBytes.toInt()
        )
    }

    private data class DirectUploadOutcome(
        val url: String,
        val publicId: String?,
        val sizeBytes: Long
    )

    private fun uploadDirectPutStreaming(
        selection: LocalMediaSelection,
        totalSize: Long,
        signRes: MediaSignResponseDto,
        onProgress: (Float) -> Unit
    ): DirectUploadOutcome {
        val contentType = (signRes.headers?.entries?.firstOrNull {
            it.key.equals("Content-Type", ignoreCase = true)
        }?.value ?: selection.mimeType).toMediaTypeOrNull()

        val streamingBody = object : RequestBody() {
            override fun contentType(): MediaType? = contentType
            override fun contentLength(): Long = totalSize
            override fun writeTo(sink: BufferedSink) {
                val input = context.contentResolver.openInputStream(selection.uri)
                    ?: throw IOException("Unable to open file stream: ${selection.fileName}")
                input.use { stream ->
                    val buffer = ByteArray(STREAM_BUFFER_SIZE)
                    var uploaded = 0L
                    while (true) {
                        val read = stream.read(buffer)
                        if (read == -1) break
                        sink.write(buffer, 0, read)
                        uploaded += read
                        onProgress((uploaded.toFloat() / totalSize.toFloat()).coerceIn(0f, 1f))
                    }
                    sink.flush()
                }
            }
        }

        val reqBuilder = Request.Builder()
            .url(signRes.uploadUrl)
            .put(streamingBody)

        signRes.headers.orEmpty().forEach { (k, v) ->
            if (!k.equals("Authorization", ignoreCase = true) && !k.equals("Content-Length", ignoreCase = true)) {
                reqBuilder.header(k, v)
            }
        }

        directUploadClient.newCall(reqBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                val errBody = runCatching { response.body?.string() }.getOrNull().orEmpty()
                throw IOException("Direct storage PUT failed (HTTP ${response.code}): ${errBody.take(180)}")
            }
        }

        val finalUrl = signRes.publicUrl
            ?: signRes.assetUrl
            ?: signRes.fileUrl
            ?: signRes.uploadUrl.substringBefore("?")

        return DirectUploadOutcome(
            url = finalUrl,
            publicId = signRes.publicId,
            sizeBytes = totalSize
        )
    }

    private fun uploadDirectCloudinary(
        selection: LocalMediaSelection,
        totalSize: Long,
        signRes: MediaSignResponseDto,
        onProgress: (Float) -> Unit
    ): DirectUploadOutcome {
        val chunkLimit = ((signRes.recommendedChunkBytes ?: signRes.chunkSize)?.toLong() ?: CLOUDINARY_CHUNK_BYTES)
            .coerceAtLeast(1024L * 1024L)

        // Single POST for files <= 5MB
        if (totalSize <= chunkLimit) {
            val bytes = readAllBytes(selection.uri)
                ?: throw IOException("Unable to read selected file: ${selection.fileName}")
            val multipart = MultipartBody.Builder().setType(MultipartBody.FORM)
            signRes.fields.orEmpty().forEach { (k, v) -> multipart.addFormDataPart(k, v) }
            multipart.addFormDataPart(
                "file",
                selection.fileName,
                bytes.toRequestBody(selection.mimeType.toMediaTypeOrNull())
            )

            val reqBuilder = Request.Builder()
                .url(signRes.uploadUrl)
                .post(multipart.build())
            signRes.headers.orEmpty().forEach { (k, v) -> reqBuilder.header(k, v) }

            onProgress(0.35f)
            directUploadClient.newCall(reqBuilder.build()).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IOException("Cloudinary upload failed (HTTP ${response.code}): ${raw.take(180)}")
                }
                onProgress(1f)
                return parseCloudinaryOutcome(raw, signRes, bytes.size.toLong())
            }
        }

        // Chunked 5MB Cloudinary upload using X-Unique-Upload-Id + Content-Range
        val uniqueUploadId = signRes.uploadId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val input = context.contentResolver.openInputStream(selection.uri)
            ?: throw IOException("Unable to open file stream: ${selection.fileName}")

        var lastOutcome: DirectUploadOutcome? = null
        input.use { stream ->
            var offset = 0L
            while (offset < totalSize) {
                val expectedLen = min(chunkLimit, totalSize - offset).toInt()
                val chunkBytes = readExactChunk(stream, expectedLen)
                if (chunkBytes.isEmpty()) break
                val startByte = offset
                val endByte = offset + chunkBytes.size - 1

                val multipart = MultipartBody.Builder().setType(MultipartBody.FORM)
                signRes.fields.orEmpty().forEach { (k, v) -> multipart.addFormDataPart(k, v) }
                multipart.addFormDataPart(
                    "file",
                    selection.fileName,
                    chunkBytes.toRequestBody(selection.mimeType.toMediaTypeOrNull())
                )

                val reqBuilder = Request.Builder()
                    .url(signRes.uploadUrl)
                    .header("X-Unique-Upload-Id", uniqueUploadId)
                    .header("Content-Range", "bytes $startByte-$endByte/$totalSize")
                    .post(multipart.build())
                signRes.headers.orEmpty().forEach { (k, v) -> reqBuilder.header(k, v) }

                directUploadClient.newCall(reqBuilder.build()).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw IOException("Cloudinary chunk failed (HTTP ${response.code}): ${raw.take(180)}")
                    }
                    offset += chunkBytes.size
                    onProgress((offset.toFloat() / totalSize.toFloat()).coerceIn(0f, 1f))
                    if (offset >= totalSize || raw.contains("secure_url") || raw.contains("\"url\"")) {
                        lastOutcome = runCatching { parseCloudinaryOutcome(raw, signRes, totalSize) }.getOrNull()
                    }
                }
            }
        }

        return lastOutcome ?: DirectUploadOutcome(
            url = signRes.publicUrl ?: signRes.assetUrl ?: signRes.fileUrl
                ?: throw IOException("Cloudinary upload completed without returning a media URL"),
            publicId = signRes.publicId,
            sizeBytes = totalSize
        )
    }

    private fun parseCloudinaryOutcome(
        rawJson: String,
        signRes: MediaSignResponseDto,
        fallbackSize: Long
    ): DirectUploadOutcome {
        val json = runCatching { JSONObject(rawJson) }.getOrNull()
        val url = json?.optString("secure_url")?.takeIf { it.isNotBlank() }
            ?: json?.optString("url")?.takeIf { it.isNotBlank() }
            ?: signRes.publicUrl
            ?: signRes.assetUrl
            ?: signRes.fileUrl
            ?: throw IOException("Direct upload response missing media URL")
        val publicId = json?.optString("public_id")?.takeIf { it.isNotBlank() } ?: signRes.publicId
        val bytes = json?.optLong("bytes", fallbackSize)?.takeIf { it > 0L } ?: fallbackSize
        return DirectUploadOutcome(url = url, publicId = publicId, sizeBytes = bytes)
    }

    private fun readExactChunk(stream: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(min(maxBytes, 256 * 1024))
        val buffer = ByteArray(STREAM_BUFFER_SIZE)
        var remaining = maxBytes
        while (remaining > 0) {
            val read = stream.read(buffer, 0, min(buffer.size, remaining))
            if (read == -1) break
            out.write(buffer, 0, read)
            remaining -= read
        }
        return out.toByteArray()
    }

    // ==================== Legacy Fallback Pipeline (HTTP 503 only) ====================

    private suspend fun uploadSingleLegacyFallback(
        selection: LocalMediaSelection,
        folder: String,
        onFileProgress: (Float) -> Unit
    ): AttachmentItemDto {
        val size = resolveExactSize(selection)
        if (size in 1 until LEGACY_CHUNKED_THRESHOLD_BYTES) {
            onFileProgress(0.25f)
            val bytes = readAllBytes(selection.uri)
                ?: throw IOException("Could not read selected file: ${selection.fileName}")
            val part = MultipartBody.Part.createFormData(
                "files",
                selection.fileName,
                bytes.toRequestBody(selection.mimeType.toMediaTypeOrNull())
            )
            val batch = api.uploadBatch(folder = folder, files = listOf(part))
            onFileProgress(1f)
            return batch.attachments.firstOrNull()
                ?: throw IOException("Batch upload succeeded without returning attachment metadata")
        }
        return uploadSingleResumableLegacy(selection, folder, onFileProgress)
    }

    private suspend fun uploadSingleResumableLegacy(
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
        val chunkSize = (initRes.chunkSize ?: DEFAULT_LEGACY_CHUNK_SIZE).coerceIn(64 * 1024, 2 * 1024 * 1024)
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

    private fun resolveExactSize(selection: LocalMediaSelection): Long {
        if (selection.sizeBytes > 0L) return selection.sizeBytes
        val afdLen = runCatching {
            context.contentResolver.openAssetFileDescriptor(selection.uri, "r")?.use { it.length }
        }.getOrNull() ?: -1L
        if (afdLen > 0L) return afdLen
        return readAllBytes(selection.uri)?.size?.toLong() ?: 0L
    }

    private fun readAllBytes(uri: Uri): ByteArray? =
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
}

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
        private const val CHUNKED_THRESHOLD_BYTES = 2L * 1024L * 1024L
        private const val DEFAULT_BACKEND_CHUNK_SIZE = 512 * 1024
        private const val DEFAULT_CLOUD_CHUNK_SIZE = 5 * 1024 * 1024
        private const val MAX_CHUNK_RETRIES = 3
    }

    // Dedicated OkHttpClient without FastAPI DynamicBlogInInterceptor or JWT headers
    // so direct uploads go straight to Cloudinary / Cloudflare R2 / Backblaze B2.
    private val directHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .build()
    }

    fun inspectUri(uri: Uri): LocalMediaSelection {
        val resolver = context.contentResolver
        val detectedMime = resolver.getType(uri)?.trim()?.takeIf { it.isNotBlank() }
        val mimeType = detectedMime ?: "application/octet-stream"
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
     * Primary flow: Direct-to-Storage Signed Uploads (zero media bytes proxied through Render):
     * 1) POST /media/sign on FastAPI (~1 KB JSON)
     * 2) Upload directly to Cloudinary (single or 5MB chunked) or S3/R2/B2 presigned PUT URL
     * 3) POST /media/confirm on FastAPI to record the URL in Neon PostgreSQL.
     *
     * Only falls back to backend multipart/chunked upload when POST /media/sign returns HTTP 503
     * (meaning direct cloud storage is unconfigured on a local dev server).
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
            for ((index, item) in selections.withIndex()) {
                val base = index.toFloat() / total.toFloat()
                val span = 1f / total.toFloat()
                val attachment = try {
                    uploadSingleDirect(item, folder) { frac ->
                        onProgress(
                            (base + frac * span).coerceIn(0f, 0.99f),
                            "Uploading ${item.fileName} (${(frac * 100).toInt()}%) · ${index + 1}/$total"
                        )
                    }
                } catch (he: HttpException) {
                    if (he.code() == 503 && uploaded.isEmpty()) {
                        return@runCatching uploadViaBackendFallback(selections, folder, onProgress)
                    }
                    throw he
                }
                uploaded += attachment
            }
            onProgress(1f, "Uploads complete")
            uploaded
        }
    }

    suspend fun uploadSingleDirectOrNullOnUnconfigured(
        selection: LocalMediaSelection,
        folder: String = "avatars",
        onFileProgress: (Float) -> Unit = {}
    ): AttachmentItemDto? = try {
        uploadSingleDirect(selection, folder, onFileProgress)
    } catch (he: HttpException) {
        if (he.code() == 503) null else throw he
    }

    suspend fun uploadSingleDirect(
        selection: LocalMediaSelection,
        folder: String = "posts",
        onFileProgress: (Float) -> Unit = {}
    ): AttachmentItemDto = withContext(Dispatchers.IO) {
        val knownSize = if (selection.sizeBytes > 0L) selection.sizeBytes else {
            val measured = readAllBytes(selection.uri)?.size?.toLong()
                ?: throw IOException("Could not read selected file: ${selection.fileName}")
            if (measured <= 0L) throw IOException("Selected file is empty: ${selection.fileName}")
            measured
        }

        onFileProgress(0.05f)
        val sign = api.signDirectUpload(
            MediaSignRequestDto(
                filename = selection.fileName,
                mimeType = selection.mimeType,
                folder = folder,
                totalSize = knownSize
            )
        )

        val uploadedUrl = if (sign.method.equals("PUT", ignoreCase = true) || sign.provider == "s3_presigned") {
            uploadPresignedPutDirect(selection, sign, knownSize, onFileProgress)
        } else {
            uploadCloudinaryDirect(selection, sign, knownSize, onFileProgress)
        }

        onFileProgress(0.95f)
        val confirmed = api.confirmDirectUpload(
            MediaConfirmRequestDto(
                url = uploadedUrl,
                filename = selection.fileName,
                mimeType = selection.mimeType,
                folder = folder,
                size = knownSize.toInt(),
                sessionId = sign.sessionId,
                storage = sign.provider
            )
        )
        onFileProgress(1f)
        confirmed.attachment ?: AttachmentItemDto(
            url = confirmed.url ?: uploadedUrl,
            type = sign.attachmentType ?: selection.attachmentType,
            name = selection.fileName,
            mimeType = selection.mimeType,
            size = knownSize.toInt()
        )
    }

    private fun uploadPresignedPutDirect(
        selection: LocalMediaSelection,
        sign: MediaSignResponseDto,
        totalSize: Long,
        onFileProgress: (Float) -> Unit
    ): String {
        val body = object : RequestBody() {
            override fun contentType() = selection.mimeType.toMediaTypeOrNull()
            override fun contentLength(): Long = if (totalSize > 0L) totalSize else -1L
            override fun writeTo(sink: BufferedSink) {
                context.contentResolver.openInputStream(selection.uri)?.use { input ->
                    val buffer = ByteArray(64 * 1024)
                    var written = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n <= 0) break
                        sink.write(buffer, 0, n)
                        written += n
                        if (totalSize > 0L) {
                            onFileProgress((0.1f + 0.8f * (written.toFloat() / totalSize.toFloat())).coerceIn(0.1f, 0.9f))
                        }
                    }
                } ?: throw IOException("Could not open file stream: ${selection.fileName}")
            }
        }

        val reqBuilder = Request.Builder().url(sign.uploadUrl).put(body)
        for ((k, v) in sign.headers) {
            reqBuilder.header(k, v)
        }
        directHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val respBody = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException("Direct R2/S3 upload failed (HTTP ${resp.code}): ${respBody.take(180)}")
            }
        }
        return sign.publicUrl?.takeIf { it.isNotBlank() } ?: sign.uploadUrl.substringBefore("?")
    }

    private fun uploadCloudinaryDirect(
        selection: LocalMediaSelection,
        sign: MediaSignResponseDto,
        totalSize: Long,
        onFileProgress: (Float) -> Unit
    ): String {
        val chunkLimit = (sign.recommendedChunkBytes ?: DEFAULT_CLOUD_CHUNK_SIZE)
            .coerceIn(1024 * 1024, 20 * 1024 * 1024)

        if (totalSize <= chunkLimit) {
            val bytes = readAllBytes(selection.uri)
                ?: throw IOException("Could not read selected file: ${selection.fileName}")
            val form = MultipartBody.Builder().setType(MultipartBody.FORM)
            for ((k, v) in sign.fields) {
                form.addFormDataPart(k, v)
            }
            val fileBody = bytes.toRequestBody(selection.mimeType.toMediaTypeOrNull())
            form.addFormDataPart("file", selection.fileName, fileBody)
            onFileProgress(0.4f)
            val req = Request.Builder().url(sign.uploadUrl).post(form.build()).build()
            directHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IOException(extractCloudinaryError(resp.code, raw))
                }
                return parseCloudinarySecureUrl(raw)
            }
        }

        // Chunked resumable direct upload to Cloudinary (5MB slices streamed from Uri)
        val uploadId = UUID.randomUUID().toString().replace("-", "")
        var finalSecureUrl = ""
        context.contentResolver.openInputStream(selection.uri)?.use { input ->
            val buffer = ByteArray(chunkLimit)
            var offset = 0L
            while (offset < totalSize) {
                var readTotal = 0
                while (readTotal < chunkLimit && offset + readTotal < totalSize) {
                    val remaining = (totalSize - offset - readTotal).toInt()
                    val n = input.read(buffer, readTotal, min(chunkLimit - readTotal, remaining))
                    if (n <= 0) break
                    readTotal += n
                }
                if (readTotal <= 0) break

                val slice = if (readTotal == buffer.size) buffer else buffer.copyOf(readTotal)
                val endByte = offset + readTotal - 1

                var attempt = 0
                var chunkDone = false
                while (!chunkDone && attempt < MAX_CHUNK_RETRIES) {
                    attempt++
                    val form = MultipartBody.Builder().setType(MultipartBody.FORM)
                    for ((k, v) in sign.fields) {
                        form.addFormDataPart(k, v)
                    }
                    form.addFormDataPart(
                        "file",
                        selection.fileName,
                        slice.toRequestBody(selection.mimeType.toMediaTypeOrNull())
                    )
                    val req = Request.Builder()
                        .url(sign.uploadUrl)
                        .header("X-Unique-Upload-Id", uploadId)
                        .header("Content-Range", "bytes $offset-$endByte/$totalSize")
                        .post(form.build())
                        .build()

                    try {
                        directHttpClient.newCall(req).execute().use { resp ->
                            val raw = resp.body?.string().orEmpty()
                            if (resp.isSuccessful) {
                                finalSecureUrl = runCatching { parseCloudinarySecureUrl(raw) }
                                    .getOrDefault(finalSecureUrl)
                                chunkDone = true
                            } else if (resp.code >= 500 && attempt < MAX_CHUNK_RETRIES) {
                                // Retry transient 5xx from CDN
                            } else {
                                throw IOException(extractCloudinaryError(resp.code, raw))
                            }
                        }
                    } catch (ioe: IOException) {
                        if (attempt >= MAX_CHUNK_RETRIES) throw ioe
                    }
                }
                offset += readTotal
                onFileProgress((0.1f + 0.8f * (offset.toFloat() / totalSize.toFloat())).coerceIn(0.1f, 0.9f))
            }
        } ?: throw IOException("Could not open file stream: ${selection.fileName}")

        if (finalSecureUrl.isBlank()) {
            throw IOException("Cloudinary chunked upload finished without returning a file URL")
        }
        return finalSecureUrl
    }

    private fun parseCloudinarySecureUrl(rawBody: String): String {
        val json = JSONObject(rawBody)
        val url = json.optString("secure_url").ifBlank { json.optString("url") }
        if (url.isBlank()) {
            throw IOException("Cloudinary response missing secure_url")
        }
        return url
    }

    private fun extractCloudinaryError(code: Int, rawBody: String): String {
        val msg = runCatching {
            JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("")
        return if (msg.isNotBlank()) {
            "Direct cloud upload failed (HTTP $code): $msg"
        } else {
            "Direct cloud upload failed (HTTP $code)"
        }
    }

    private suspend fun uploadViaBackendFallback(
        selections: List<LocalMediaSelection>,
        folder: String,
        onProgress: (Float, String) -> Unit
    ): List<AttachmentItemDto> {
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
        return uploaded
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
        val chunkSize = (initRes.chunkSize ?: DEFAULT_BACKEND_CHUNK_SIZE).coerceIn(64 * 1024, 2 * 1024 * 1024)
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

    private fun readAllBytes(uri: Uri): ByteArray? =
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
}

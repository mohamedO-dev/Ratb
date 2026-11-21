package com.sabbeh.data.asr.download

import com.sabbeh.domain.asr.AsrDownloadError
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * HTTP model download with `Range`/`If-Range` resume.
 *
 * A partial file and its validator survive cancellation or a dropped connection.
 * The next attempt asks the server for only the missing bytes and sends
 * `If-Range` so a changed remote archive restarts from zero. The server may also
 * ignore the range (200), in which case the partial file is discarded and the
 * full body is written. No Android API is used, so this runs in JVM tests
 * against a local HTTP server.
 */
class ModelDownloader(
    private val connectionFactory: (URL) -> HttpURLConnection = { url ->
        url.openConnection() as HttpURLConnection
    },
    private val freeSpaceProvider: (File) -> Long = { it.usableSpace },
    private val bufferSize: Int = DEFAULT_BUFFER_SIZE
) {
    /** Range headers let the caller verify a resumed response starts where expected. */
    data class ResumeState(val existingBytes: Long, val validator: String?, val url: String)

    sealed interface Result {
        data class Success(val bytesWritten: Long, val resumed: Boolean) : Result

        data class Failure(val error: AsrDownloadError, val detail: String? = null) : Result
    }

    suspend fun download(
        url: String,
        target: File,
        metadataFile: File,
        expectedBytes: Long,
        onProgress: suspend (downloaded: Long, total: Long, resumed: Boolean) -> Unit
    ): Result = withContext(Dispatchers.IO) {
        try {
            fetch(url, target, metadataFile, expectedBytes, onProgress)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (io: IOException) {
            Result.Failure(AsrDownloadError.IO, io.message)
        }
    }

    @Suppress(
        "LongMethod",
        "CyclomaticComplexMethod",
        "NestedBlockDepth",
        "ReturnCount",
        "LoopWithTooManyJumpStatements"
    ) // A linear implementation of the HTTP Range/If-Range protocol.
    private suspend fun fetch(
        url: String,
        target: File,
        metadataFile: File,
        expectedBytes: Long,
        onProgress: suspend (downloaded: Long, total: Long, resumed: Boolean) -> Unit
    ): Result {
        target.parentFile?.mkdirs()

        var existing = target.length()
        var metadata = DownloadMetadata.readFrom(metadataFile)
        val canResume = existing > 0 &&
            metadata != null &&
            metadata.url == url &&
            metadata.validator != null

        if (existing > 0 && !canResume) {
            target.delete()
            existing = 0
        }
        if (metadata?.url != url) {
            metadata = null
        }

        if (freeSpaceProvider(target.parentFile ?: target) <
            (expectedBytes - existing).coerceAtLeast(0) + FREE_SPACE_MARGIN_BYTES
        ) {
            return Result.Failure(AsrDownloadError.INSUFFICIENT_SPACE)
        }

        val connection = connectionFactory(URL(url))
        try {
            connection.connectTimeout = CONNECT_TIMEOUT_MILLIS
            connection.readTimeout = READ_TIMEOUT_MILLIS
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept-Encoding", "identity")
            if (existing > 0 && canResume) {
                connection.setRequestProperty("Range", "bytes=$existing-")
                connection.setRequestProperty("If-Range", metadata!!.validator)
            }

            val responseCode = connection.responseCode
            if (responseCode == HTTP_REQUESTED_RANGE_NOT_SATISFIABLE && existing > 0) {
                // The partial may actually be complete; otherwise restart.
                if (expectedBytes > 0 && existing == expectedBytes) {
                    return Result.Success(existing, resumed = true)
                }
                target.delete()
                metadataFile.delete()
                return Result.Failure(AsrDownloadError.HTTP, "HTTP 416")
            }
            if (responseCode != HttpURLConnection.HTTP_OK && responseCode != HTTP_PARTIAL_CONTENT) {
                return Result.Failure(AsrDownloadError.HTTP, "HTTP $responseCode")
            }

            val resumed = responseCode == HTTP_PARTIAL_CONTENT && existing > 0
            if (responseCode == HttpURLConnection.HTTP_OK) {
                existing = 0
                target.delete()
            }

            val contentLength = connection.contentLengthLong
            val total = if (contentLength > 0) existing + contentLength else expectedBytes
            if (resumed && !rangeStartsAt(connection.getHeaderField("Content-Range"), existing)) {
                // A mismatched Content-Range is treated as a non-resumable response.
                target.delete()
                metadataFile.delete()
                return Result.Failure(AsrDownloadError.HTTP, "Unexpected Content-Range")
            }

            val validator = connection.getHeaderField("ETag")
                ?.takeUnless { it.startsWith("W/") }
                ?: connection.getHeaderField("Last-Modified")
            DownloadMetadata(url = url, validator = validator, totalBytes = total)
                .writeTo(metadataFile)

            connection.inputStream.use { input ->
                FileOutputStream(target, resumed).use { output ->
                    val buffer = ByteArray(bufferSize)
                    var downloaded = existing
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        output.write(buffer, 0, read)
                        downloaded += read
                        onProgress(downloaded, total, resumed)
                    }
                    output.flush()
                    if (expectedBytes > 0 && downloaded != expectedBytes) {
                        return Result.Failure(
                            AsrDownloadError.IO,
                            "Expected $expectedBytes bytes but received $downloaded"
                        )
                    }
                    return Result.Success(downloaded, resumed)
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun rangeStartsAt(contentRange: String?, expectedStart: Long): Boolean {
        val match = contentRange?.let(CONTENT_RANGE::find) ?: return contentRange == null
        return match.groupValues[1].toLongOrNull() == expectedStart
    }

    companion object {
        const val DEFAULT_BUFFER_SIZE = 64 * 1024
        const val CONNECT_TIMEOUT_MILLIS = 20_000
        const val READ_TIMEOUT_MILLIS = 30_000
        const val FREE_SPACE_MARGIN_BYTES = 32L * 1024 * 1024
        private const val HTTP_PARTIAL_CONTENT = 206
        private const val HTTP_REQUESTED_RANGE_NOT_SATISFIABLE = 416
        private val CONTENT_RANGE = Regex("""bytes\s+(\d+)-\d+/\d+|\*""", RegexOption.IGNORE_CASE)
    }
}

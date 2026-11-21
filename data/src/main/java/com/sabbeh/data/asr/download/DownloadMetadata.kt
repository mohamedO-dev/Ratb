package com.sabbeh.data.asr.download

import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Resume state for an interrupted transfer. Written as soon as the response
 * headers arrive, so cancelling during the body still leaves enough information
 * for a later `Range` request.
 */
@Serializable
data class DownloadMetadata(
    val url: String,
    val validator: String? = null,
    val totalBytes: Long = -1L
) {
    fun writeTo(file: File) {
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.writeText(JSON.encodeToString(this))
        if (!temp.renameTo(file)) {
            file.delete()
            check(temp.renameTo(file)) { "Unable to write download metadata" }
        }
    }

    companion object {
        private val JSON = Json { ignoreUnknownKeys = true }

        fun readFrom(file: File): DownloadMetadata? {
            if (!file.isFile) return null
            return runCatching {
                JSON.decodeFromString<DownloadMetadata>(file.readText())
            }.getOrNull()
        }
    }
}

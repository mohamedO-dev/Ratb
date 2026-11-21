package com.sabbeh.domain.asr

import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * On-device ASR models are user-downloaded, never bundled. The repository owns
 * the single active download so it survives settings/recitation navigation.
 */
interface AsrModelRepository {
    val models: Flow<List<AsrModelStatus>>

    val downloadState: StateFlow<AsrDownloadState>

    /**
     * Starts or resumes a download. [requireUnmetered] gates the transfer on a
     * Wi-Fi/unmetered connection (the default in Settings).
     */
    suspend fun download(modelId: String, requireUnmetered: Boolean)

    fun cancelDownload()

    suspend fun delete(modelId: String)

    /**
     * Absolute path of a verified installed model, or null. Vosk models return
     * their extracted directory; whisper.cpp models return the GGML file.
     */
    suspend fun modelPath(modelId: String): String?
}

data class AsrModelStatus(
    val model: AsrModelInfo,
    val installed: Boolean,
    val installedBytes: Long? = null,
    val verifiedAt: Instant? = null,
    /** Bytes already on disk from an interrupted download, if any. */
    val partialBytes: Long? = null
) {
    val isPartiallyDownloaded: Boolean
        get() = !installed && (partialBytes ?: 0) > 0
}

sealed interface AsrDownloadState {
    data object Idle : AsrDownloadState

    data class Preparing(val modelId: String) : AsrDownloadState

    data class Downloading(
        val modelId: String,
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val resumed: Boolean
    ) : AsrDownloadState {
        val progress: Float
            get() = if (totalBytes <= 0) {
                0f
            } else {
                (bytesDownloaded.toFloat() / totalBytes).coerceIn(0f, 1f)
            }
    }

    data class Verifying(val modelId: String) : AsrDownloadState

    data class Installed(val modelId: String) : AsrDownloadState

    data class Failed(
        val modelId: String,
        val error: AsrDownloadError,
        val detail: String? = null
    ) : AsrDownloadState

    data class Cancelled(val modelId: String) : AsrDownloadState
}

enum class AsrDownloadError {
    NO_NETWORK,
    WIFI_REQUIRED,
    INSUFFICIENT_SPACE,
    HTTP,
    CHECKSUM_MISMATCH,
    MODEL_CORRUPT,
    IO,
    UNKNOWN
}

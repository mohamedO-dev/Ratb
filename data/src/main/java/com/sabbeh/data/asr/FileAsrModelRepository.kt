package com.sabbeh.data.asr

import com.sabbeh.data.asr.download.ModelDownloader
import com.sabbeh.data.asr.install.ModelInstaller
import com.sabbeh.data.asr.network.NetworkStateProvider
import com.sabbeh.data.asr.store.ModelStore
import com.sabbeh.data.di.ApplicationScope
import com.sabbeh.domain.asr.AsrDownloadError
import com.sabbeh.domain.asr.AsrDownloadState
import com.sabbeh.domain.asr.AsrModelInfo
import com.sabbeh.domain.asr.AsrModelRepository
import com.sabbeh.domain.asr.AsrModelStatus
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Owns the single active model download and the on-disk catalog status.
 *
 * The transfer runs in an application-scoped coroutine, so leaving Settings does
 * not cancel it. Process death is handled by the resume metadata: the next user
 * action continues from the bytes already on disk. Network is used only here.
 */
class FileAsrModelRepository
@Inject
constructor(
    private val store: ModelStore,
    private val downloader: ModelDownloader,
    private val installer: ModelInstaller,
    private val networkState: NetworkStateProvider,
    @param:ApplicationScope private val scope: CoroutineScope,
    private val catalog: List<AsrModelInfo>
) : AsrModelRepository {
    private val modelsState = MutableStateFlow(initialStatuses())
    private val mutex = Mutex()
    private var downloadJob: Job? = null
    private var currentModelId: String? = null

    private val downloadStateFlow = MutableStateFlow<AsrDownloadState>(AsrDownloadState.Idle)

    override val models: Flow<List<AsrModelStatus>> = modelsState.asStateFlow()

    override val downloadState: StateFlow<AsrDownloadState> = downloadStateFlow.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) { refresh() }
    }

    override suspend fun download(modelId: String, requireUnmetered: Boolean) {
        val model = catalog.firstOrNull { it.id == modelId } ?: return
        mutex.withLock {
            if (downloadJob?.isActive == true) return
            currentModelId = modelId
            downloadStateFlow.value = AsrDownloadState.Preparing(modelId)
            downloadJob = scope.launch { runDownload(model, requireUnmetered) }
        }
    }

    override fun cancelDownload() {
        val modelId = currentModelId ?: return
        if (downloadJob?.isActive != true) return
        downloadJob?.cancel()
        downloadStateFlow.value = AsrDownloadState.Cancelled(modelId)
    }

    override suspend fun delete(modelId: String) {
        mutex.withLock {
            if (currentModelId == modelId) {
                downloadJob?.cancel()
                downloadJob = null
            }
            withContext(Dispatchers.IO) { store.delete(modelId) }
            refresh()
            if (downloadStateFlow.value.modelIdOrNull() == modelId) {
                downloadStateFlow.value = AsrDownloadState.Idle
            }
        }
    }

    override suspend fun modelPath(modelId: String): String? = withContext(Dispatchers.IO) {
        val model = catalog.firstOrNull { it.id == modelId } ?: return@withContext null
        store.installedPath(modelId, model.sha256, model.format)?.absolutePath
    }

    @Suppress("LongMethod", "ReturnCount", "TooGenericExceptionCaught")
    private suspend fun runDownload(model: AsrModelInfo, requireUnmetered: Boolean) {
        try {
            val network = networkState.snapshot()
            if (!network.connected) {
                fail(model.id, AsrDownloadError.NO_NETWORK)
                return
            }
            if (requireUnmetered && !network.unmetered) {
                fail(model.id, AsrDownloadError.WIFI_REQUIRED)
                return
            }

            val existing = store.downloadFile(model.id)
                .takeIf { it.isFile }
                ?.length()
                ?: 0L
            downloadStateFlow.value = AsrDownloadState.Downloading(
                modelId = model.id,
                bytesDownloaded = existing,
                totalBytes = model.downloadBytes,
                resumed = existing > 0
            )

            val result = downloader.download(
                url = model.url,
                target = store.downloadFile(model.id),
                metadataFile = store.downloadMetadataFile(model.id),
                expectedBytes = model.downloadBytes
            ) { downloaded, total, resumed ->
                downloadStateFlow.value = AsrDownloadState.Downloading(
                    modelId = model.id,
                    bytesDownloaded = downloaded,
                    totalBytes = if (total > 0) total else model.downloadBytes,
                    resumed = resumed
                )
            }

            when (result) {
                is ModelDownloader.Result.Failure -> {
                    refresh()
                    fail(model.id, result.error, result.detail)
                    return
                }
                is ModelDownloader.Result.Success -> Unit
            }

            downloadStateFlow.value = AsrDownloadState.Verifying(model.id)
            when (val install = installer.install(store.downloadFile(model.id), model)) {
                is ModelInstaller.Result.Installed -> {
                    refresh()
                    downloadStateFlow.value = AsrDownloadState.Installed(model.id)
                }
                is ModelInstaller.Result.Failure -> {
                    refresh()
                    fail(model.id, install.error, install.detail)
                }
            }
        } catch (cancelled: CancellationException) {
            refresh()
            downloadStateFlow.value = AsrDownloadState.Cancelled(model.id)
            throw cancelled
        } catch (error: Exception) {
            refresh()
            fail(model.id, AsrDownloadError.UNKNOWN, error.message)
        } finally {
            withContext(kotlinx.coroutines.NonCancellable) { mutex.withLock { downloadJob = null } }
        }
    }

    private fun fail(modelId: String, error: AsrDownloadError, detail: String? = null) {
        downloadStateFlow.value = AsrDownloadState.Failed(modelId, error, detail)
    }

    private fun refresh() {
        modelsState.value = initialStatuses()
    }

    private fun initialStatuses(): List<AsrModelStatus> = catalog.map(store::status)

    private fun AsrDownloadState.modelIdOrNull(): String? = when (this) {
        is AsrDownloadState.Failed -> modelId
        is AsrDownloadState.Downloading -> modelId
        is AsrDownloadState.Preparing -> modelId
        is AsrDownloadState.Verifying -> modelId
        is AsrDownloadState.Installed -> modelId
        is AsrDownloadState.Cancelled -> modelId
        AsrDownloadState.Idle -> null
    }
}

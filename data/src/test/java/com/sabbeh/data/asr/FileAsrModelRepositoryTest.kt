package com.sabbeh.data.asr

import com.sabbeh.core.model.AsrEngine
import com.sabbeh.data.asr.download.ModelDownloader
import com.sabbeh.data.asr.install.ModelInstaller
import com.sabbeh.data.asr.network.NetworkSnapshot
import com.sabbeh.data.asr.network.NetworkStateProvider
import com.sabbeh.data.asr.store.ModelStore
import com.sabbeh.domain.asr.AsrDownloadError
import com.sabbeh.domain.asr.AsrDownloadState
import com.sabbeh.domain.asr.AsrModelFormat
import com.sabbeh.domain.asr.AsrModelInfo
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileAsrModelRepositoryTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var server: HttpServer
    private lateinit var store: ModelStore
    private lateinit var zipBytes: ByteArray
    private lateinit var whisperBytes: ByteArray
    private lateinit var model: AsrModelInfo
    private val requests = AtomicInteger()

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/model.zip") { exchange ->
            requests.incrementAndGet()
            exchange.sendResponseHeaders(200, zipBytes.size.toLong())
            exchange.responseBody.use { it.write(zipBytes) }
        }
        server.createContext("/model.bin") { exchange ->
            requests.incrementAndGet()
            exchange.sendResponseHeaders(200, whisperBytes.size.toLong())
            exchange.responseBody.use { it.write(whisperBytes) }
        }
        server.start()

        zipBytes = buildZip("vosk-model-test/conf/model.conf" to "config")
        whisperBytes = ByteArray(256) { index -> (index % 251).toByte() }
        val zipFile = File(temp.root, "fixture.zip").apply { writeBytes(zipBytes) }
        model = AsrModelInfo(
            id = "test-model",
            engine = AsrEngine.VOSK,
            displayName = "Test model",
            url = "http://127.0.0.1:${server.address.port}/model.zip",
            sha256 = ModelInstaller.sha256Of(zipFile),
            downloadBytes = zipBytes.size.toLong(),
            installedBytes = 100
        )
        store = ModelStore(File(temp.root, "models"))
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    @Test
    fun `Wi-Fi-only downloads are rejected on a metered connection`() = runBlocking {
        val repository = repository(unmetered = false, connected = true)

        repository.download(model.id, requireUnmetered = true)

        val state = withTimeout(5_000) {
            repository.downloadState.first { it !is AsrDownloadState.Preparing }
        }
        assertEquals(
            AsrDownloadError.WIFI_REQUIRED,
            (state as AsrDownloadState.Failed).error
        )
        assertEquals(0, requests.get())
    }

    @Test
    fun `offline downloads fail without a request`() = runBlocking {
        val repository = repository(unmetered = false, connected = false)

        repository.download(model.id, requireUnmetered = false)

        val state = withTimeout(5_000) {
            repository.downloadState.first { it is AsrDownloadState.Failed }
        }
        assertEquals(AsrDownloadError.NO_NETWORK, (state as AsrDownloadState.Failed).error)
        assertEquals(0, requests.get())
    }

    @Test
    fun `a metered connection is allowed when the Wi-Fi-only setting is off`() = runBlocking {
        val repository = repository(unmetered = false, connected = true)

        repository.download(model.id, requireUnmetered = false)

        val state = withTimeout(10_000) {
            repository.downloadState.first { it is AsrDownloadState.Installed }
        }
        assertEquals(model.id, (state as AsrDownloadState.Installed).modelId)
        assertNotNull(repository.modelPath(model.id))
        val status = repository.models.first().single()
        assertTrue(status.installed)
        assertEquals(1, requests.get())
    }

    @Test
    fun `a checksum mismatch is surfaced and nothing is installed`() = runBlocking {
        val repository = repository(
            unmetered = true,
            connected = true,
            expectedModel = model.copy(sha256 = "f".repeat(64))
        )

        repository.download(model.id, requireUnmetered = true)

        val state = withTimeout(10_000) {
            repository.downloadState.first { it is AsrDownloadState.Failed }
        }
        assertEquals(
            AsrDownloadError.CHECKSUM_MISMATCH,
            (state as AsrDownloadState.Failed).error
        )
        assertNull(repository.modelPath(model.id))
        assertFalse(repository.models.first().single().installed)
    }

    @Test
    fun `a whisper GGML model installs as a single file`() = runBlocking {
        val binFile = File(temp.root, "fixture.bin").apply { writeBytes(whisperBytes) }
        val whisperModel = AsrModelInfo(
            id = "test-whisper",
            engine = AsrEngine.WHISPER,
            displayName = "Test whisper",
            url = "http://127.0.0.1:${server.address.port}/model.bin",
            sha256 = ModelInstaller.sha256Of(binFile),
            downloadBytes = whisperBytes.size.toLong(),
            installedBytes = 100,
            format = AsrModelFormat.WHISPER_GGML
        )
        val repository = repository(
            unmetered = true,
            connected = true,
            expectedModel = whisperModel
        )

        repository.download(whisperModel.id, requireUnmetered = true)

        val state = withTimeout(10_000) {
            repository.downloadState.first { it is AsrDownloadState.Installed }
        }
        assertEquals(whisperModel.id, (state as AsrDownloadState.Installed).modelId)
        val installedPath = repository.modelPath(whisperModel.id)
        assertNotNull(installedPath)
        assertEquals(
            store.installedModelFile(whisperModel.id).absolutePath,
            installedPath
        )
        assertTrue(File(checkNotNull(installedPath)).isFile)
        assertTrue(repository.models.first().single().installed)
        assertEquals(1, requests.get())
    }

    @Test
    fun `delete removes an installed model`() = runBlocking {
        val repository = repository(unmetered = true, connected = true)
        repository.download(model.id, requireUnmetered = true)
        withTimeout(10_000) { repository.downloadState.first { it is AsrDownloadState.Installed } }

        repository.delete(model.id)

        assertNull(repository.modelPath(model.id))
        assertFalse(repository.models.first().single().installed)
        assertFalse(store.modelDir(model.id).exists())
    }

    private fun repository(
        unmetered: Boolean,
        connected: Boolean,
        expectedModel: AsrModelInfo = model
    ): FileAsrModelRepository {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        return FileAsrModelRepository(
            store = store,
            downloader = ModelDownloader(),
            installer = ModelInstaller(store),
            networkState = NetworkStateProvider { NetworkSnapshot(connected, unmetered) },
            scope = scope,
            catalog = listOf(expectedModel)
        )
    }

    private fun buildZip(vararg entries: Pair<String, String>): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }
}

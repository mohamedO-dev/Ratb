package com.sabbeh.data.asr.download

import com.sabbeh.domain.asr.AsrDownloadError
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ModelDownloaderTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var server: HttpServer
    private lateinit var target: File
    private lateinit var metadataFile: File

    private val payload = ByteArray(240_000) { index -> (index % 251).toByte() }
    private val served = AtomicLong()
    private var supportsRange = true
    private var statusCode = 200
    private var etag = "\"model-v1\""

    @Volatile private var lastRange: String? = null

    @Volatile private var lastIfRange: String? = null

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/model.zip", ::handle)
        server.start()
        target = File(temp.root, "download.zip")
        metadataFile = File(temp.root, "download.json")
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    @Test
    fun `fresh download writes the archive and metadata`() = runBlocking {
        val progress = mutableListOf<Long>()

        val result = downloader().download(
            url = modelUrl(),
            target = target,
            metadataFile = metadataFile,
            expectedBytes = payload.size.toLong()
        ) { downloaded, _, _ -> progress += downloaded }

        assertTrue(result is ModelDownloader.Result.Success)
        assertFalse((result as ModelDownloader.Result.Success).resumed)
        assertArrayEquals(payload, target.readBytes())
        assertEquals(payload.size.toLong(), progress.last())
        assertNull(lastRange)
        assertEquals(etag, DownloadMetadata.readFrom(metadataFile)?.validator)
    }

    @Test
    fun `resume sends Range and If-Range and appends only the missing bytes`() = runBlocking {
        val alreadyDownloaded = 100_000
        target.writeBytes(payload.copyOfRange(0, alreadyDownloaded))
        DownloadMetadata(url = modelUrl(), validator = etag, totalBytes = payload.size.toLong())
            .writeTo(metadataFile)

        val result = downloader().download(
            url = modelUrl(),
            target = target,
            metadataFile = metadataFile,
            expectedBytes = payload.size.toLong()
        ) { _, _, _ -> }

        assertTrue(result is ModelDownloader.Result.Success)
        assertTrue((result as ModelDownloader.Result.Success).resumed)
        assertArrayEquals(payload, target.readBytes())
        assertEquals("bytes=$alreadyDownloaded-", lastRange)
        assertEquals(etag, lastIfRange)
    }

    @Test
    fun `server ignoring Range restarts the whole file`() = runBlocking {
        supportsRange = false
        target.writeBytes(payload.copyOfRange(0, 50_000))
        DownloadMetadata(url = modelUrl(), validator = etag, totalBytes = payload.size.toLong())
            .writeTo(metadataFile)

        val result = downloader().download(
            modelUrl(),
            target,
            metadataFile,
            payload.size.toLong()
        ) { _, _, _ -> }

        assertTrue(result is ModelDownloader.Result.Success)
        assertFalse((result as ModelDownloader.Result.Success).resumed)
        assertArrayEquals(payload, target.readBytes())
        assertEquals(payload.size.toLong(), served.get())
    }

    @Test
    fun `changed remote archive restarts when the validator no longer matches`() = runBlocking {
        target.writeBytes(payload.copyOfRange(0, 50_000))
        DownloadMetadata(
            url = modelUrl(),
            validator = "\"stale\"",
            totalBytes = payload.size.toLong()
        )
            .writeTo(metadataFile)

        val result = downloader().download(
            modelUrl(),
            target,
            metadataFile,
            payload.size.toLong()
        ) { _, _, _ -> }

        assertTrue(result is ModelDownloader.Result.Success)
        assertFalse((result as ModelDownloader.Result.Success).resumed)
        assertArrayEquals(payload, target.readBytes())
        assertEquals("bytes=50000-", lastRange)
        assertEquals("\"stale\"", lastIfRange)
    }

    @Test
    fun `an interrupted download keeps the partial file and validator`() = runBlocking {
        val exception = assertThrows(CancellationException::class.java) {
            runBlocking {
                downloader().download(
                    modelUrl(),
                    target,
                    metadataFile,
                    payload.size.toLong()
                ) { _, _, _ -> throw CancellationException("test cancel") }
            }
        }
        assertEquals("test cancel", exception.message)
        assertTrue(target.length() > 0)
        assertTrue(target.length() < payload.size)
        assertEquals(etag, DownloadMetadata.readFrom(metadataFile)?.validator)
    }

    @Test
    fun `HTTP errors are reported without touching the target`() = runBlocking {
        statusCode = 503

        val result = downloader().download(
            modelUrl(),
            target,
            metadataFile,
            payload.size.toLong()
        ) { _, _, _ -> }

        assertEquals(AsrDownloadError.HTTP, (result as ModelDownloader.Result.Failure).error)
        assertFalse(target.exists())
    }

    @Test
    fun `insufficient space fails before any request`() = runBlocking {
        val result = downloader(freeSpace = { 0L }).download(
            modelUrl(),
            target,
            metadataFile,
            payload.size.toLong()
        ) { _, _, _ -> }

        assertEquals(
            AsrDownloadError.INSUFFICIENT_SPACE,
            (result as ModelDownloader.Result.Failure).error
        )
        assertNull(lastRange)
    }

    @Test
    fun `a short body is rejected`() = runBlocking {
        val result = downloader().download(
            modelUrl(),
            target,
            metadataFile,
            payload.size.toLong() + 10
        ) { _, _, _ -> }

        assertEquals(AsrDownloadError.IO, (result as ModelDownloader.Result.Failure).error)
    }

    @Test
    fun `a completed partial response resolves to success instead of re-downloading`() =
        runBlocking {
            target.writeBytes(payload)
            DownloadMetadata(url = modelUrl(), validator = etag, totalBytes = payload.size.toLong())
                .writeTo(metadataFile)

            val result = downloader().download(
                modelUrl(),
                target,
                metadataFile,
                payload.size.toLong()
            ) { _, _, _ -> }

            assertTrue(result is ModelDownloader.Result.Success)
            assertTrue((result as ModelDownloader.Result.Success).resumed)
            assertEquals(payload.size.toLong(), target.length())
        }

    private fun downloader(freeSpace: (File) -> Long = { Long.MAX_VALUE }) = ModelDownloader(
        connectionFactory = { url ->
            url.openConnection() as java.net.HttpURLConnection
        },
        freeSpaceProvider = freeSpace
    )

    private fun modelUrl(): String = "http://127.0.0.1:${server.address.port}/model.zip"

    private fun handle(exchange: HttpExchange) {
        lastRange = exchange.requestHeaders.getFirst("Range")
        lastIfRange = exchange.requestHeaders.getFirst("If-Range")
        if (lastIfRange != null && lastIfRange != etag) {
            supportsRange = false
        }
        try {
            if (statusCode != 200) {
                exchange.sendResponseHeaders(statusCode, -1)
                return
            }
            val rangeStart = if (supportsRange) {
                parseRangeStart(lastRange)
            } else {
                null
            }
            if (rangeStart != null && rangeStart >= payload.size) {
                exchange.sendResponseHeaders(416, -1)
                return
            }
            if (rangeStart != null) {
                val remaining = payload.size - rangeStart
                exchange.responseHeaders.add("ETag", etag)
                exchange.responseHeaders.add(
                    "Content-Range",
                    "bytes $rangeStart-${payload.lastIndex}/${payload.size}"
                )
                exchange.sendResponseHeaders(206, remaining.toLong())
                exchange.responseBody.write(payload, rangeStart, remaining)
                served.addAndGet(remaining.toLong())
            } else {
                exchange.responseHeaders.add("ETag", etag)
                exchange.sendResponseHeaders(200, payload.size.toLong())
                exchange.responseBody.write(payload)
                served.addAndGet(payload.size.toLong())
            }
        } finally {
            exchange.close()
        }
    }

    private fun parseRangeStart(header: String?): Int? {
        if (header == null || !header.startsWith("bytes=")) return null
        return header.removePrefix("bytes=")
            .substringBefore('-')
            .toIntOrNull()
            ?.takeIf { it > 0 }
    }
}

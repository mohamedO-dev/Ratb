package com.sabbeh.data.asr.install

import com.sabbeh.data.asr.store.ModelStore
import com.sabbeh.domain.asr.AsrDownloadError
import com.sabbeh.domain.asr.AsrModelFormat
import com.sabbeh.domain.asr.AsrModelInfo
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ModelInstallerTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var store: ModelStore
    private val clockMillis = 1_700_000_000_000L

    @org.junit.Before
    fun setUp() {
        store = ModelStore(File(temp.root, "models"))
    }

    @Test
    fun `a verified archive is extracted, renamed into place, and recorded`() {
        val zip = modelZip("vosk-model-test/conf/model.conf" to "config")
        val model = modelFor(zip)

        val result = installer().install(zip, model)

        assertTrue(result is ModelInstaller.Result.Installed)
        assertTrue(File(store.extractedDir(model.id), "conf/model.conf").isFile)
        assertNotNull(store.readManifest(model.id))
        assertFalse(store.downloadFile(model.id).exists())
        assertNull(store.extractionTempDir(model.id).takeIf { it.exists() })

        val status = store.status(model)
        assertTrue(status.installed)
        assertEquals(java.time.Instant.ofEpochMilli(clockMillis), status.verifiedAt)
    }

    @Test
    fun `a checksum mismatch removes the archive and installs nothing`() {
        val zip = modelZip("vosk-model-test/conf/model.conf" to "config")
        val model = modelFor(zip).copy(sha256 = "0".repeat(64))

        val result = installer().install(zip, model)

        assertEquals(
            AsrDownloadError.CHECKSUM_MISMATCH,
            (result as ModelInstaller.Result.Failure).error
        )
        assertFalse(zip.exists())
        assertFalse(store.extractedDir(model.id).exists())
        assertNull(store.readManifest(model.id))
    }

    @Test
    fun `a corrupt archive fails without leaving an install record`() {
        val zip = File(temp.root, "broken.zip").apply { writeBytes(byteArrayOf(9, 9, 9)) }
        val model = modelFor(zip)

        val result = installer().install(zip, model)

        assertEquals(
            AsrDownloadError.MODEL_CORRUPT,
            (result as ModelInstaller.Result.Failure).error
        )
        assertFalse(store.extractedDir(model.id).exists())
        assertNull(store.readManifest(model.id))
    }

    @Test
    fun `insufficient space fails before extraction and keeps the archive`() {
        val zip = modelZip("vosk-model-test/conf/model.conf" to "config")
        val model = modelFor(zip)

        val result = installer(freeSpace = { 0L }).install(zip, model)

        assertEquals(
            AsrDownloadError.INSUFFICIENT_SPACE,
            (result as ModelInstaller.Result.Failure).error
        )
        assertTrue(zip.exists())
        assertFalse(store.extractedDir(model.id).exists())
    }

    @Test
    fun `reinstalling replaces the previous model`() {
        val first = modelZip("vosk-model-test/conf/model.conf" to "first")
        val firstModel = modelFor(first)
        assertTrue(installer().install(first, firstModel) is ModelInstaller.Result.Installed)
        val oldBytes = File(store.extractedDir(firstModel.id), "conf/model.conf").readBytes()

        val second = modelZip("vosk-model-test/conf/model.conf" to "second")
        val secondModel = modelFor(second).copy(id = firstModel.id)
        assertTrue(installer().install(second, secondModel) is ModelInstaller.Result.Installed)

        val newBytes = File(store.extractedDir(firstModel.id), "conf/model.conf").readBytes()
        assertFalse(oldBytes.contentEquals(newBytes))
        assertArrayEquals("second".toByteArray(), newBytes)
    }

    @Test
    fun `a verified GGML file is moved into place and recorded`() {
        val bin = File(temp.root, "model.bin").apply {
            writeBytes(ByteArray(128) { index -> index.toByte() })
        }
        val model = whisperModelFor(bin)

        val result = installer().install(bin, model)

        assertTrue(result is ModelInstaller.Result.Installed)
        assertEquals(
            128L,
            (result as ModelInstaller.Result.Installed).installedBytes
        )
        assertTrue(store.installedModelFile(model.id).isFile)
        assertFalse(bin.exists())
        assertFalse(store.downloadFile(model.id).exists())
        assertNull(store.extractionTempDir(model.id).takeIf { it.exists() })

        val status = store.status(model)
        assertTrue(status.installed)
        assertEquals(128L, status.installedBytes)
        assertEquals(java.time.Instant.ofEpochMilli(clockMillis), status.verifiedAt)
        assertEquals(
            store.installedModelFile(model.id).absolutePath,
            store.installedPath(model.id, model.sha256, AsrModelFormat.WHISPER_GGML)?.absolutePath
        )
    }

    @Test
    fun `reinstalling a GGML file replaces the previous model`() {
        val first = File(temp.root, "first.bin").apply { writeBytes(ByteArray(32) { 1 }) }
        val firstModel = whisperModelFor(first)
        assertTrue(installer().install(first, firstModel) is ModelInstaller.Result.Installed)

        val second = File(temp.root, "second.bin").apply { writeBytes(ByteArray(64) { 2 }) }
        val secondModel = whisperModelFor(second).copy(id = firstModel.id)
        assertTrue(installer().install(second, secondModel) is ModelInstaller.Result.Installed)

        val installed = store.installedModelFile(firstModel.id)
        assertEquals(64L, installed.length())
        assertArrayEquals(ByteArray(64) { 2 }, installed.readBytes())
    }

    @Test
    fun `a GGML checksum mismatch removes the download and installs nothing`() {
        val bin = File(temp.root, "model.bin").apply { writeBytes(ByteArray(64) { 3 }) }
        val model = whisperModelFor(bin).copy(sha256 = "0".repeat(64))

        val result = installer().install(bin, model)

        assertEquals(
            AsrDownloadError.CHECKSUM_MISMATCH,
            (result as ModelInstaller.Result.Failure).error
        )
        assertFalse(bin.exists())
        assertFalse(store.installedModelFile(model.id).exists())
        assertNull(store.readManifest(model.id))
    }

    private fun installer(freeSpace: (File) -> Long = { Long.MAX_VALUE }) =
        ModelInstaller(store, freeSpaceProvider = freeSpace, clock = { clockMillis })

    private fun modelFor(zip: File): AsrModelInfo = AsrModelInfo(
        id = "vosk-model-test",
        engine = com.sabbeh.core.model.AsrEngine.VOSK,
        displayName = "Test model",
        url = "https://example.invalid/test.zip",
        sha256 = ModelInstaller.sha256Of(zip),
        downloadBytes = zip.length(),
        installedBytes = 1_000
    )

    private fun whisperModelFor(bin: File): AsrModelInfo = AsrModelInfo(
        id = "whisper-model-test",
        engine = com.sabbeh.core.model.AsrEngine.WHISPER,
        displayName = "Test whisper model",
        url = "https://example.invalid/model.bin",
        sha256 = ModelInstaller.sha256Of(bin),
        downloadBytes = bin.length(),
        installedBytes = 1_000,
        format = AsrModelFormat.WHISPER_GGML
    )

    private fun modelZip(vararg entries: Pair<String, String>): File {
        val zip = File(temp.root, "download.zip")
        ZipOutputStream(zip.outputStream()).use { output ->
            entries.forEach { (name, content) ->
                output.putNextEntry(ZipEntry(name))
                output.write(content.toByteArray())
                output.closeEntry()
            }
        }
        return zip
    }
}

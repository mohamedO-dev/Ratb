package com.sabbeh.data.asr.install

import com.sabbeh.core.model.AsrEngine
import com.sabbeh.data.asr.store.ModelStore
import com.sabbeh.domain.asr.AsrDownloadError
import com.sabbeh.domain.asr.AsrModelFile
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

    private companion object {
        const val BUNDLE_ID = "nawah-model-test"
    }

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
    fun `a verified Nawah bundle is moved into place and its downloads removed`() {
        val files = mapOf(
            "encoder.int8.onnx" to ByteArray(64) { 1 },
            "decoder.onnx" to ByteArray(32) { 2 },
            "config.json" to "{}".toByteArray()
        )
        val model = bundleModel(files)

        val result = installer().installBundle(model)

        assertTrue(result is ModelInstaller.Result.Installed)
        assertEquals(98L, (result as ModelInstaller.Result.Installed).installedBytes)
        files.keys.forEach { name ->
            assertTrue(File(store.extractedDir(model.id), name).isFile)
            assertFalse(store.bundleDownloadFile(model.id, name).exists())
        }
        assertNotNull(store.readManifest(model.id))
        assertFalse(File(store.modelDir(model.id), ModelStore.BUNDLE_DOWNLOAD_DIR).exists())

        val status = store.status(model)
        assertTrue(status.installed)
        assertEquals(98L, status.installedBytes)
        assertNull(status.partialBytes)
    }

    @Test
    fun `a Nawah bundle with one bad file keeps the verified files and installs nothing`() {
        val files = mapOf(
            "encoder.int8.onnx" to ByteArray(64) { 1 },
            "decoder.onnx" to ByteArray(32) { 2 }
        )
        val model = bundleModel(files)
        // Same length, different content, so only the per-file checksum rejects it.
        store.bundleDownloadFile(model.id, "decoder.onnx").writeBytes(ByteArray(32) { 9 })

        val result = installer().installBundle(model)

        assertEquals(
            AsrDownloadError.CHECKSUM_MISMATCH,
            (result as ModelInstaller.Result.Failure).error
        )
        assertEquals("decoder.onnx", result.detail)
        assertFalse(store.bundleDownloadFile(model.id, "decoder.onnx").exists())
        assertTrue(store.bundleDownloadFile(model.id, "encoder.int8.onnx").isFile)
        assertFalse(store.extractedDir(model.id).exists())
        assertNull(store.readManifest(model.id))
    }

    @Test
    fun `a Nawah bundle without space fails before staging and keeps its downloads`() {
        val model = bundleModel(mapOf("encoder.int8.onnx" to ByteArray(16) { 1 }))

        val result = installer(freeSpace = { 0L }).installBundle(model)

        assertEquals(
            AsrDownloadError.INSUFFICIENT_SPACE,
            (result as ModelInstaller.Result.Failure).error
        )
        assertTrue(store.bundleDownloadFile(model.id, "encoder.int8.onnx").isFile)
        assertFalse(store.extractedDir(model.id).exists())
    }

    private fun installer(freeSpace: (File) -> Long = { Long.MAX_VALUE }) =
        ModelInstaller(store, freeSpaceProvider = freeSpace, clock = { clockMillis })

    /** Stages [files] as finished bundle downloads and pins their real checksums. */
    private fun bundleModel(files: Map<String, ByteArray>): AsrModelInfo {
        val modelFiles = files.map { (name, bytes) ->
            val staged = store.bundleDownloadFile(BUNDLE_ID, name).apply {
                parentFile?.mkdirs()
                writeBytes(bytes)
            }
            AsrModelFile(
                name = name,
                url = "https://example.invalid/$name",
                sha256 = ModelInstaller.sha256Of(staged),
                bytes = bytes.size.toLong()
            )
        }
        return AsrModelInfo(
            id = BUNDLE_ID,
            engine = AsrEngine.NAWAH,
            displayName = "Test Nawah bundle",
            url = "https://example.invalid/bundle",
            sha256 = "e".repeat(64),
            downloadBytes = modelFiles.sumOf { it.bytes },
            installedBytes = modelFiles.sumOf { it.bytes },
            format = AsrModelFormat.NAWAH_ONNX_BUNDLE,
            files = modelFiles
        )
    }

    private fun modelFor(zip: File): AsrModelInfo = AsrModelInfo(
        id = "vosk-model-test",
        engine = com.sabbeh.core.model.AsrEngine.VOSK,
        displayName = "Test model",
        url = "https://example.invalid/test.zip",
        sha256 = ModelInstaller.sha256Of(zip),
        downloadBytes = zip.length(),
        installedBytes = 1_000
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

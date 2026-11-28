package com.sabbeh.data.asr.store

import com.sabbeh.core.model.AsrEngine
import com.sabbeh.domain.asr.AsrModelFile
import com.sabbeh.domain.asr.AsrModelFormat
import com.sabbeh.domain.asr.AsrModelInfo
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ModelStoreTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var store: ModelStore
    private val model = AsrModelInfo(
        id = "test-model",
        engine = AsrEngine.VOSK,
        displayName = "Test",
        url = "https://example.invalid/model.zip",
        sha256 = "a".repeat(64),
        downloadBytes = 100,
        installedBytes = 200
    )

    private val nawahModel = AsrModelInfo(
        id = "test-nawah",
        engine = AsrEngine.NAWAH,
        displayName = "Test nawah",
        url = "https://example.invalid/nawah-bundle",
        sha256 = "d".repeat(64),
        downloadBytes = 100L,
        installedBytes = 100L,
        format = AsrModelFormat.NAWAH_ONNX_BUNDLE,
        files = listOf(
            AsrModelFile(name = "encoder.int8.onnx", url = "", sha256 = "", bytes = 61_802_504L),
            AsrModelFile(name = "decoder.onnx", url = "", sha256 = "", bytes = 8_381_676L),
            AsrModelFile(name = "joiner.onnx", url = "", sha256 = "", bytes = 1_585_012L),
            AsrModelFile(name = "config.json", url = "", sha256 = "", bytes = 9_689L),
            AsrModelFile(name = "tokenizer_bpe1024.json", url = "", sha256 = "", bytes = 51_514L)
        )
    )

    @org.junit.Before
    fun setUp() {
        store = ModelStore(File(temp.root, "models"))
    }

    @Test
    fun `a model without a manifest is not installed`() {
        val status = store.status(model)

        assertFalse(status.installed)
        assertNull(status.installedBytes)
        assertFalse(status.isPartiallyDownloaded)
    }

    @Test
    fun `a matching manifest and model directory report installed`() {
        store.extractedDir(model.id).mkdirs()
        File(store.extractedDir(model.id), "conf/model.conf").apply {
            parentFile?.mkdirs()
            writeText("model")
        }
        store.writeManifest(model.id, manifest(sha256 = model.sha256))

        val status = store.status(model)

        assertTrue(status.installed)
        assertEquals(5L, status.installedBytes)
        assertEquals(1_700_000_000_000L, status.verifiedAt!!.toEpochMilli())
        assertEquals(
            store.extractedDir(model.id).absolutePath,
            store.installedDirectory(model.id, model.sha256)?.absolutePath
        )
    }

    @Test
    fun `a manifest for a different checksum is not trusted`() {
        store.extractedDir(model.id).mkdirs()
        store.writeManifest(model.id, manifest(sha256 = "b".repeat(64)))

        assertFalse(store.status(model).installed)
        assertNull(store.installedDirectory(model.id, model.sha256))
    }

    @Test
    fun `a corrupt manifest is ignored`() {
        store.extractedDir(model.id).mkdirs()
        store.manifestFile(model.id).parentFile?.mkdirs()
        store.manifestFile(model.id).writeText("{not-json")

        assertFalse(store.status(model).installed)
        assertNull(store.readManifest(model.id))
    }

    @Test
    fun `a partial download is reported but not installed`() {
        store.downloadFile(model.id).parentFile?.mkdirs()
        store.downloadFile(model.id).writeBytes(ByteArray(40))

        val status = store.status(model)

        assertFalse(status.installed)
        assertTrue(status.isPartiallyDownloaded)
        assertEquals(40L, status.partialBytes)
    }

    @Test
    fun `delete removes the whole model directory`() {
        store.downloadFile(model.id).parentFile?.mkdirs()
        store.downloadFile(model.id).writeBytes(ByteArray(40))

        store.delete(model.id)

        assertFalse(store.modelDir(model.id).exists())
    }

    @Test
    fun `a partial Nawah bundle download reports the bytes on disk`() {
        store.bundleDownloadFile(nawahModel.id, "encoder.int8.onnx").parentFile?.mkdirs()
        store.bundleDownloadFile(nawahModel.id, "encoder.int8.onnx").writeBytes(ByteArray(10))
        store.bundleDownloadFile(nawahModel.id, "decoder.onnx").writeBytes(ByteArray(5))

        val status = store.status(nawahModel)

        assertFalse(status.installed)
        assertTrue(status.isPartiallyDownloaded)
        assertEquals(15L, status.partialBytes)
    }

    @Test
    fun `a matching manifest and Nawah bundle report installed`() {
        store.extractedDir(nawahModel.id).mkdirs()
        File(store.extractedDir(nawahModel.id), "encoder.int8.onnx")
            .writeBytes(ByteArray(100))
        store.writeManifest(nawahModel.id, manifestFor(nawahModel, nawahModel.sha256))

        val status = store.status(nawahModel)

        assertTrue(status.installed)
        assertEquals(100L, status.installedBytes)
        assertEquals(
            store.extractedDir(nawahModel.id).absolutePath,
            store.installedPath(
                nawahModel.id,
                nawahModel.sha256,
                AsrModelFormat.NAWAH_ONNX_BUNDLE
            )?.absolutePath
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `bundle download names cannot escape the model directory`() {
        store.bundleDownloadFile(nawahModel.id, "../escape.onnx")
    }

    private fun manifest(sha256: String) = manifestFor(model, sha256)

    private fun manifestFor(info: AsrModelInfo, sha256: String) = ModelManifest(
        modelId = info.id,
        sha256 = sha256,
        downloadBytes = info.downloadBytes,
        installedBytes = info.installedBytes,
        installedAtEpochMillis = 1_700_000_000_000L
    )
}

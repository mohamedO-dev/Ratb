package com.sabbeh.data.asr.store

import com.sabbeh.core.model.AsrEngine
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

    private fun manifest(sha256: String) = ModelManifest(
        modelId = model.id,
        sha256 = sha256,
        downloadBytes = model.downloadBytes,
        installedBytes = model.installedBytes,
        installedAtEpochMillis = 1_700_000_000_000L
    )
}

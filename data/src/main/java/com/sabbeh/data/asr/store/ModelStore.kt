package com.sabbeh.data.asr.store

import com.sabbeh.domain.asr.AsrModelFormat
import com.sabbeh.domain.asr.AsrModelInfo
import com.sabbeh.domain.asr.AsrModelStatus
import java.io.File
import java.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * App-private layout for downloaded ASR models:
 *
 * ```
 * <root>/<modelId>/download.zip     pinned archive, removed after install
 * <root>/<modelId>/download.json    resume metadata, removed after install
 * <root>/<modelId>/downloads/<f>    pinned files for a multi-file bundle
 * <root>/<modelId>/model/           extracted Vosk archive or Nawah ONNX bundle
 * <root>/<modelId>/manifest.json    install record and checksum
 * <root>/<modelId>/extract/         transient extraction directory
 * ```
 *
 * A model counts as installed only when the manifest is readable and the model
 * directory exists. Nothing here touches Android APIs, so it is unit-testable.
 */
@Suppress("TooManyFunctions") // One cohesive filesystem layout API.
class ModelStore(private val rootDir: File, private val json: Json = DefaultJson) {
    fun modelDir(modelId: String): File = File(rootDir, modelId)

    fun downloadFile(modelId: String): File = File(modelDir(modelId), DOWNLOAD_FILE)

    fun downloadMetadataFile(modelId: String): File =
        File(modelDir(modelId), DOWNLOAD_METADATA_FILE)

    fun bundleDownloadFile(modelId: String, name: String): File {
        require(File(name).name == name) { "Bundle file name must not contain a path" }
        return File(File(modelDir(modelId), BUNDLE_DOWNLOAD_DIR), name)
    }

    fun bundleDownloadMetadataFile(modelId: String, name: String): File =
        File(bundleDownloadFile(modelId, name).parentFile, "$name.json")

    fun manifestFile(modelId: String): File = File(modelDir(modelId), MANIFEST_FILE)

    fun extractedDir(modelId: String): File = File(modelDir(modelId), EXTRACTED_DIR)

    fun extractionTempDir(modelId: String): File = File(modelDir(modelId), TEMP_EXTRACT_DIR)

    fun readManifest(modelId: String): ModelManifest? {
        val file = manifestFile(modelId)
        if (!file.isFile) return null
        return runCatching { json.decodeFromString<ModelManifest>(file.readText()) }.getOrNull()
    }

    fun writeManifest(modelId: String, manifest: ModelManifest) {
        val target = manifestFile(modelId)
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, "$MANIFEST_FILE.tmp")
        temp.writeText(json.encodeToString(manifest))
        if (!temp.renameTo(target)) {
            target.delete()
            check(temp.renameTo(target)) { "Unable to write model manifest" }
        }
    }

    fun status(model: AsrModelInfo): AsrModelStatus {
        val manifest = readManifest(model.id)
        val installedPath = installedPathFor(model, manifest)
        val partial = if (model.files.isEmpty()) {
            downloadFile(model.id).takeIf { it.isFile && it.length() > 0 }?.length()
        } else {
            model.files.sumOf { file ->
                bundleDownloadFile(model.id, file.name).takeIf(File::isFile)?.length() ?: 0L
            }.takeIf { it > 0 }
        }

        return AsrModelStatus(
            model = model,
            installed = installedPath != null,
            installedBytes = installedPath?.let(::sizeOf),
            verifiedAt = if (installedPath != null) {
                Instant.ofEpochMilli(checkNotNull(manifest).installedAtEpochMillis)
            } else {
                null
            },
            partialBytes = partial
        )
    }

    fun delete(modelId: String) {
        modelDir(modelId).deleteRecursively()
    }

    /** Vosk model directory, kept for callers that need the extracted tree. */
    fun installedDirectory(modelId: String, expectedSha256: String): File? {
        val manifest = readManifest(modelId) ?: return null
        val dir = extractedDir(modelId)
        return dir.takeIf {
            manifest.modelId == modelId && manifest.sha256 == expectedSha256 && dir.isDirectory
        }
    }

    /** Absolute path to the installed artifact: a directory for Vosk and Nawah. */
    fun installedPath(modelId: String, expectedSha256: String, format: AsrModelFormat): File? =
        installedPathFor(modelId, expectedSha256, format, readManifest(modelId))

    private fun installedPathFor(model: AsrModelInfo, manifest: ModelManifest?): File? =
        installedPathFor(model.id, model.sha256, model.format, manifest)

    private fun installedPathFor(
        modelId: String,
        expectedSha256: String,
        format: AsrModelFormat,
        manifest: ModelManifest?
    ): File? {
        if (manifest == null ||
            manifest.modelId != modelId ||
            manifest.sha256 != expectedSha256
        ) {
            return null
        }
        return when (format) {
            AsrModelFormat.VOSK_ZIP,
            AsrModelFormat.NAWAH_ONNX_BUNDLE ->
                extractedDir(modelId).takeIf(File::isDirectory)
        }
    }

    companion object {
        const val DOWNLOAD_FILE = "download.zip"
        const val DOWNLOAD_METADATA_FILE = "download.json"
        const val MANIFEST_FILE = "manifest.json"
        const val EXTRACTED_DIR = "model"
        const val BUNDLE_DOWNLOAD_DIR = "downloads"
        private const val TEMP_EXTRACT_DIR = "extract"

        private val DefaultJson = Json {
            ignoreUnknownKeys = true
            prettyPrint = true
        }

        fun directorySize(dir: File): Long =
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

        private fun sizeOf(file: File): Long =
            if (file.isDirectory) directorySize(file) else file.length()
    }
}

@Serializable
data class ModelManifest(
    val modelId: String,
    val sha256: String,
    val downloadBytes: Long,
    val installedBytes: Long,
    val installedAtEpochMillis: Long
)

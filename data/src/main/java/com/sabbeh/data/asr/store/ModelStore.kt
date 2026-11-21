package com.sabbeh.data.asr.store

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
 * <root>/<modelId>/model/           extracted Vosk model (passed to Model)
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
        val extracted = extractedDir(model.id)
        val installed = manifest != null &&
            manifest.modelId == model.id &&
            manifest.sha256 == model.sha256 &&
            extracted.isDirectory

        val partial = downloadFile(model.id)
            .takeIf { it.isFile && it.length() > 0 }
            ?.length()

        return AsrModelStatus(
            model = model,
            installed = installed,
            installedBytes = if (installed) directorySize(extracted) else null,
            verifiedAt = if (installed) {
                Instant.ofEpochMilli(
                    manifest.installedAtEpochMillis
                )
            } else {
                null
            },
            partialBytes = partial
        )
    }

    fun delete(modelId: String) {
        modelDir(modelId).deleteRecursively()
    }

    fun installedDirectory(modelId: String, expectedSha256: String): File? {
        val manifest = readManifest(modelId) ?: return null
        val dir = extractedDir(modelId)
        return dir.takeIf {
            manifest.modelId == modelId && manifest.sha256 == expectedSha256 && dir.isDirectory
        }
    }

    companion object {
        const val DOWNLOAD_FILE = "download.zip"
        const val DOWNLOAD_METADATA_FILE = "download.json"
        const val MANIFEST_FILE = "manifest.json"
        const val EXTRACTED_DIR = "model"
        private const val TEMP_EXTRACT_DIR = "extract"

        private val DefaultJson = Json {
            ignoreUnknownKeys = true
            prettyPrint = true
        }

        fun directorySize(dir: File): Long =
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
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

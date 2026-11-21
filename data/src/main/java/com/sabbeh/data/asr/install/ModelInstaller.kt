package com.sabbeh.data.asr.install

import com.sabbeh.data.asr.store.ModelManifest
import com.sabbeh.data.asr.store.ModelStore
import com.sabbeh.domain.asr.AsrDownloadError
import com.sabbeh.domain.asr.AsrModelFormat
import com.sabbeh.domain.asr.AsrModelInfo
import java.io.File
import java.security.MessageDigest

/**
 * Verifies a downloaded model and installs it atomically.
 *
 * Vosk archives are checked before extraction, unpacked into a temporary
 * sibling, and renamed into `<modelId>/model`. Whisper GGML files are checked
 * and renamed into `<modelId>/model.bin`. The manifest is written last, so an
 * interrupted install is never reported as installed.
 */
class ModelInstaller(
    private val store: ModelStore,
    private val freeSpaceProvider: (File) -> Long = { it.usableSpace },
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val checksum: (File) -> String = ::sha256Of
) {
    sealed interface Result {
        data class Installed(val installedBytes: Long) : Result

        data class Failure(val error: AsrDownloadError, val detail: String? = null) : Result
    }

    @Suppress("ReturnCount")
    fun install(download: File, model: AsrModelInfo): Result {
        val actualChecksum = checksum(download)
        if (!actualChecksum.equals(model.sha256, ignoreCase = true)) {
            download.delete()
            store.downloadMetadataFile(model.id).delete()
            return Result.Failure(AsrDownloadError.CHECKSUM_MISMATCH)
        }

        val modelRoot = store.modelDir(model.id)
        val requiredSpace = model.installedBytes + INSTALL_SPACE_MARGIN_BYTES
        if (freeSpaceProvider(modelRoot) < requiredSpace) {
            return Result.Failure(AsrDownloadError.INSUFFICIENT_SPACE)
        }

        return when (model.format) {
            AsrModelFormat.VOSK_ZIP -> installArchive(download, model)
            AsrModelFormat.WHISPER_GGML -> installSingleFile(download, model)
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun installArchive(download: File, model: AsrModelInfo): Result {
        val tempDir = store.extractionTempDir(model.id)
        val targetDir = store.extractedDir(model.id)
        return try {
            ZipExtractor.extract(download, tempDir)
            if (targetDir.exists() && !targetDir.deleteRecursively()) {
                return Result.Failure(AsrDownloadError.IO, "Unable to replace the installed model")
            }
            check(tempDir.renameTo(targetDir)) { "Unable to move the extracted model into place" }

            val installedBytes = ModelStore.directorySize(targetDir)
            recordInstall(model, installedBytes)
            download.delete()
            store.downloadMetadataFile(model.id).delete()
            Result.Installed(installedBytes)
        } catch (error: Exception) {
            tempDir.deleteRecursively()
            removeBrokenInstall(targetDir, model)
            Result.Failure(AsrDownloadError.MODEL_CORRUPT, error.message)
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun installSingleFile(download: File, model: AsrModelInfo): Result {
        val target = store.installedModelFile(model.id)
        return try {
            target.parentFile?.mkdirs()
            if (target.exists() && !target.delete()) {
                return Result.Failure(AsrDownloadError.IO, "Unable to replace the installed model")
            }
            if (!download.renameTo(target)) {
                download.copyTo(target, overwrite = true)
                check(download.delete()) { "Unable to remove the downloaded model" }
            }

            val installedBytes = target.length()
            recordInstall(model, installedBytes)
            store.downloadMetadataFile(model.id).delete()
            Result.Installed(installedBytes)
        } catch (error: Exception) {
            removeBrokenInstall(target, model, force = true)
            Result.Failure(AsrDownloadError.MODEL_CORRUPT, error.message)
        }
    }

    private fun recordInstall(model: AsrModelInfo, installedBytes: Long) {
        store.writeManifest(
            model.id,
            ModelManifest(
                modelId = model.id,
                sha256 = model.sha256,
                downloadBytes = model.downloadBytes,
                installedBytes = installedBytes,
                installedAtEpochMillis = clock()
            )
        )
    }

    private fun removeBrokenInstall(target: File, model: AsrModelInfo, force: Boolean = false) {
        if (force) {
            target.deleteRecursively()
            store.manifestFile(model.id).delete()
        } else if (!target.exists()) {
            // The old install was replaced but the new one never landed.
            store.manifestFile(model.id).delete()
        }
    }

    companion object {
        const val INSTALL_SPACE_MARGIN_BYTES = 64L * 1024 * 1024
        private const val CHECKSUM_BUFFER_BYTES = 64 * 1024

        fun sha256Of(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(CHECKSUM_BUFFER_BYTES)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
        }
    }
}

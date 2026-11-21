package com.sabbeh.data.asr.install

import com.sabbeh.data.asr.store.ModelManifest
import com.sabbeh.data.asr.store.ModelStore
import com.sabbeh.domain.asr.AsrDownloadError
import com.sabbeh.domain.asr.AsrModelInfo
import java.io.File
import java.security.MessageDigest

/**
 * Verifies a downloaded archive and installs it atomically.
 *
 * The SHA-256 is checked before extraction; the archive is unpacked into a
 * temporary sibling and only then renamed into `<modelId>/model`. The manifest
 * is written last, so an interrupted install is never reported as installed.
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

    @Suppress("ReturnCount", "TooGenericExceptionCaught")
    fun install(zipFile: File, model: AsrModelInfo): Result {
        val actualChecksum = checksum(zipFile)
        if (!actualChecksum.equals(model.sha256, ignoreCase = true)) {
            zipFile.delete()
            store.downloadMetadataFile(model.id).delete()
            return Result.Failure(AsrDownloadError.CHECKSUM_MISMATCH)
        }

        val modelRoot = store.modelDir(model.id)
        val requiredSpace = model.installedBytes + INSTALL_SPACE_MARGIN_BYTES
        if (freeSpaceProvider(modelRoot) < requiredSpace) {
            return Result.Failure(AsrDownloadError.INSUFFICIENT_SPACE)
        }

        val tempDir = store.extractionTempDir(model.id)
        val targetDir = store.extractedDir(model.id)
        return try {
            ZipExtractor.extract(zipFile, tempDir)
            if (targetDir.exists() && !targetDir.deleteRecursively()) {
                return Result.Failure(AsrDownloadError.IO, "Unable to replace the installed model")
            }
            check(tempDir.renameTo(targetDir)) { "Unable to move the extracted model into place" }

            val installedBytes = ModelStore.directorySize(targetDir)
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
            zipFile.delete()
            store.downloadMetadataFile(model.id).delete()
            Result.Installed(installedBytes)
        } catch (error: Exception) {
            tempDir.deleteRecursively()
            if (store.manifestFile(model.id).exists() && !targetDir.isDirectory) {
                store.manifestFile(model.id).delete()
            }
            Result.Failure(AsrDownloadError.MODEL_CORRUPT, error.message)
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

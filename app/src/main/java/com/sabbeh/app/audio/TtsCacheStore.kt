package com.sabbeh.app.audio

import java.io.File

/**
 * Small LRU-by-last-modified cache for synthesized WAV files.
 *
 * The cache lives in app-private cache storage, so the system may remove it at
 * any time. A missing entry is simply synthesized again.
 */
class TtsCacheStore(private val directory: File, private val maxBytes: Long = DEFAULT_MAX_BYTES) {
    fun fileFor(fileName: String): File {
        directory.mkdirs()
        return File(directory, fileName)
    }

    fun prune() {
        val files = directory.listFiles()?.filter(File::isFile).orEmpty()
        var totalBytes = files.sumOf(File::length)
        if (totalBytes <= maxBytes) return

        files.sortedBy(File::lastModified).forEach { file ->
            if (totalBytes <= maxBytes) return@forEach
            val size = file.length()
            if (file.delete()) totalBytes -= size
        }
    }

    companion object {
        const val DEFAULT_MAX_BYTES = 200L * 1024L * 1024L
    }
}

package com.sabbeh.data.asr.install

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * Extracts a Vosk model archive into [destination].
 *
 * Vosk archives contain one top-level directory (`vosk-model-…/`); when every
 * entry shares it, that component is stripped so [destination] is the path
 * accepted by `org.vosk.Model`. Entry names are rejected when they are absolute,
 * escape the destination, or exceed the entry/size limits, which also keeps a
 * malicious archive from writing outside app-private storage.
 */
object ZipExtractor {
    const val MAX_ENTRIES = 10_000
    const val MAX_UNCOMPRESSED_BYTES = 3L * 1024 * 1024 * 1024

    fun extract(zipFile: File, destination: File) {
        destination.deleteRecursively()
        check(destination.mkdirs() || destination.isDirectory) {
            "Unable to create extraction directory"
        }
        ZipFile(zipFile).use { zip ->
            val entries = zip.entries().asSequence().toList()
            require(entries.size <= MAX_ENTRIES) { "Archive has too many entries" }
            val declaredBytes = entries.sumOf { it.size.coerceAtLeast(0L) }
            require(declaredBytes <= MAX_UNCOMPRESSED_BYTES) { "Archive is too large" }

            val topLevel = commonTopLevelDirectory(entries)
            var written = 0L
            for (entry in entries) {
                val name = entry.name.replace('\\', '/')
                val relative = topLevel?.let { name.removePrefix(it) } ?: name
                if (relative.isNotBlank()) {
                    written += extractEntry(zip, entry, destination, relative)
                    require(written <= MAX_UNCOMPRESSED_BYTES) {
                        "Archive expands beyond the size limit"
                    }
                }
            }
        }
    }

    private fun extractEntry(
        zip: ZipFile,
        entry: ZipEntry,
        destination: File,
        relative: String
    ): Long {
        require(!relative.startsWith("/")) { "Absolute archive entry" }
        require(relative.split('/').none { it == ".." }) { "Archive entry escapes the destination" }

        val target = File(destination, relative)
        checkIsInside(destination, target)
        if (entry.isDirectory || relative.endsWith("/")) {
            check(target.mkdirs() || target.isDirectory) {
                "Unable to create directory in archive"
            }
            return 0
        }

        target.parentFile?.let {
            check(it.mkdirs() || it.isDirectory) { "Unable to create archive directories" }
        }
        return zip.getInputStream(entry).use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
    }

    private fun commonTopLevelDirectory(entries: List<ZipEntry>): String? {
        val names = entries.map { it.name.replace('\\', '/') }.filter { it.isNotBlank() }
        val first = names.firstOrNull()?.substringBefore('/')?.takeIf { it.isNotBlank() }
            ?: return null
        val allNested = names.all { name ->
            name.contains('/') && name.substringBefore('/') == first
        }
        return "$first/".takeIf { allNested }
    }

    private fun checkIsInside(parent: File, child: File) {
        val parentPath = parent.canonicalFile
        val childPath = child.canonicalFile
        require(
            childPath == parentPath || childPath.path.startsWith(parentPath.path + File.separator)
        ) {
            "Archive entry escapes the destination"
        }
    }
}

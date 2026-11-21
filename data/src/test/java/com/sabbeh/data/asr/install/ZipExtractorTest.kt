package com.sabbeh.data.asr.install

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ZipExtractorTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `a single top-level archive directory is stripped`() {
        val zip = zipOf(
            "vosk-model-test/conf/model.conf" to "config",
            "vosk-model-test/am/final.mdl" to "model"
        )
        val destination = File(temp.root, "model")

        ZipExtractor.extract(zip, destination)

        assertTrue(File(destination, "conf/model.conf").isFile)
        assertTrue(File(destination, "am/final.mdl").isFile)
        assertFalse(File(destination, "vosk-model-test").exists())
    }

    @Test
    fun `archives without a shared top-level directory keep their paths`() {
        val zip = zipOf(
            "conf/model.conf" to "config",
            "am/final.mdl" to "model"
        )
        val destination = File(temp.root, "model")

        ZipExtractor.extract(zip, destination)

        assertTrue(File(destination, "conf/model.conf").isFile)
    }

    @Test
    fun `entries escaping the destination are rejected`() {
        val zip = zipOf(
            "vosk-model-test/conf/model.conf" to "config",
            "vosk-model-test/../../escape.txt" to "escape"
        )
        val destination = File(temp.root, "model")

        assertThrows(IllegalArgumentException::class.java) {
            ZipExtractor.extract(zip, destination)
        }
        assertFalse(File(temp.root, "escape.txt").exists())
    }

    @Test
    fun `absolute entry names are rejected`() {
        val zip = zipOf("/tmp/escape.txt" to "escape")

        assertThrows(IllegalArgumentException::class.java) {
            ZipExtractor.extract(zip, File(temp.root, "model"))
        }
    }

    @Test
    fun `a corrupt archive is rejected`() {
        val corrupt = File(temp.root, "corrupt.zip").apply { writeBytes(byteArrayOf(1, 2, 3)) }

        assertThrows(Exception::class.java) {
            ZipExtractor.extract(corrupt, File(temp.root, "model"))
        }
    }

    private fun zipOf(vararg entries: Pair<String, String>): File {
        val zip = File(temp.root, "model-${entries.size}.zip")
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

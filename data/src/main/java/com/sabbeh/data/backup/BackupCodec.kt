package com.sabbeh.data.backup

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** JSON codec for versioned backups. Unknown fields are ignored for forward compatibility. */
object BackupCodec {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(file: BackupFile): String = json.encodeToString(BackupFile.serializer(), file)

    @Throws(BackupFormatException::class)
    fun decode(text: String): BackupFile {
        val file = parse(text)
        checkVersion(file)
        return file
    }

    private fun parse(text: String): BackupFile = try {
        json.decodeFromString(BackupFile.serializer(), text)
    } catch (error: SerializationException) {
        throw BackupFormatException("Invalid backup JSON", error)
    } catch (error: IllegalArgumentException) {
        throw BackupFormatException("Invalid backup JSON", error)
    }

    private fun checkVersion(file: BackupFile) {
        if (file.formatVersion != BackupFile.CURRENT_VERSION) {
            throw BackupFormatException("Unsupported backup version ${file.formatVersion}")
        }
    }
}

class BackupFormatException(message: String, cause: Throwable? = null) :
    IllegalArgumentException(message, cause)

@file:Suppress("LongMethod", "LongParameterList", "ReturnCount", "TooManyFunctions")

package com.sabbeh.data.importer

import com.sabbeh.domain.importer.ImportError
import com.sabbeh.domain.importer.ImportFormat
import com.sabbeh.domain.importer.ImportIssue
import com.sabbeh.domain.importer.ImportPreview
import com.sabbeh.domain.importer.ImportResult
import com.sabbeh.domain.importer.ImportWarning
import com.sabbeh.domain.importer.ImportedZekr
import javax.inject.Inject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

class ContentParser @Inject constructor() {
    fun parse(fileName: String, content: String, fallbackTitle: String): ImportResult {
        val clean = content.removePrefix("\uFEFF")
        if (clean.isBlank()) {
            return failure(ImportError.EMPTY_FILE)
        }
        if (clean.length > MAX_CHARACTERS) {
            return failure(ImportError.FILE_TOO_LARGE)
        }

        return try {
            when (detectFormat(fileName, clean)) {
                ImportFormat.JSON -> parseJson(fileName, clean, fallbackTitle)
                ImportFormat.TXT -> parseTxt(fileName, clean, fallbackTitle)
                ImportFormat.CSV -> parseCsv(fileName, clean, fallbackTitle)
                null -> failure(ImportError.UNSUPPORTED_FORMAT)
            }
        } catch (throwable: IllegalArgumentException) {
            failure(ImportError.INVALID_JSON, throwable.message)
        }
    }

    private fun parseJson(fileName: String, content: String, fallbackTitle: String): ImportResult {
        val root = Json.parseToJsonElement(content).jsonObject
        val errors = mutableListOf<ImportIssue>()
        val warnings = mutableSetOf<ImportWarning>()

        val book = root["book"]?.jsonObject
        val title = book?.string("title")?.trim().orEmpty()
            .ifBlank { root.string("title")?.trim().orEmpty() }
        if (title.isBlank()) {
            errors += ImportIssue(ImportError.MISSING_BOOK_TITLE)
        }

        val author = book?.string("author")
        val description = book?.string("description")
        val sourceNote = buildSourceNote(book)
        val sourceKey = book?.string("key")
        val contentVersion = book?.integer("contentVersion") ?: 0

        val azkar = mutableListOf<ImportedZekr>()
        val zekrKeys = mutableSetOf<String>()
        val chapters = root["chapters"] as? JsonArray
        if (chapters != null) {
            chapters.forEachIndexed { chapterIndex, element ->
                val chapter = element.jsonObject
                val chapterTitle = chapter.string("title")?.trim().orEmpty()
                if (chapterTitle.isBlank()) {
                    warnings += ImportWarning.CHAPTER_WITHOUT_TITLE
                }
                val chapterAzkar = chapter["azkar"] as? JsonArray
                if (chapterAzkar == null) {
                    errors += ImportIssue(
                        ImportError.INVALID_JSON,
                        "chapters[$chapterIndex].azkar"
                    )
                    return@forEachIndexed
                }
                chapterAzkar.forEachIndexed { zekrIndex, zekrElement ->
                    val path = "chapters[$chapterIndex].azkar[$zekrIndex]"
                    val imported = parseZekr(
                        zekrElement,
                        path,
                        defaultCategory = chapterTitle.ifBlank { null },
                        errors = errors,
                        warnings = warnings,
                        zekrKeys = zekrKeys
                    )
                    if (imported != null) azkar += imported
                }
            }
        } else {
            val rootAzkar = root["azkar"] as? JsonArray
            if (rootAzkar == null) {
                errors += ImportIssue(ImportError.INVALID_JSON, "azkar")
            } else {
                rootAzkar.forEachIndexed { index, element ->
                    parseZekr(
                        element,
                        "azkar[$index]",
                        defaultCategory = null,
                        errors = errors,
                        warnings = warnings,
                        zekrKeys = zekrKeys
                    )?.let(azkar::add)
                }
            }
        }

        if (azkar.isEmpty() && errors.isEmpty()) {
            errors += ImportIssue(ImportError.NO_AZKAR)
        }
        if (azkar.any { it.sourceRef.isNullOrBlank() }) {
            warnings += ImportWarning.MISSING_SOURCE_REFERENCE
        }
        if (errors.isNotEmpty()) return ImportResult.Failure(errors)

        return ImportResult.Success(
            ImportPreview(
                fileName = fileName,
                format = ImportFormat.JSON,
                bookTitle = title.ifBlank { fallbackTitle },
                author = author,
                description = description,
                sourceNote = sourceNote,
                sourceKey = sourceKey,
                contentVersion = contentVersion.coerceAtLeast(0),
                azkar = azkar,
                warnings = warnings.toList()
            )
        )
    }

    private fun parseZekr(
        element: JsonElement,
        path: String,
        defaultCategory: String?,
        errors: MutableList<ImportIssue>,
        warnings: MutableSet<ImportWarning>,
        zekrKeys: MutableSet<String>
    ): ImportedZekr? {
        val zekr = element as? JsonObject
        if (zekr == null) {
            errors += ImportIssue(ImportError.INVALID_JSON, path)
            return null
        }
        val text = zekr.string("arabicText") ?: zekr.string("text")
        if (text.isNullOrBlank()) {
            errors += ImportIssue(ImportError.EMPTY_ARABIC_TEXT, path)
            return null
        }
        if (!ARABIC_SCRIPT.containsMatchIn(text)) {
            errors += ImportIssue(ImportError.EMPTY_ARABIC_TEXT, "$path (no Arabic script)")
            return null
        }

        val repeatCount = zekr.repeatCount(path, errors) ?: return null
        val sourceRef = zekr.string("sourceRef") ?: zekr.string("reference")
        if (sourceRef.isNullOrBlank()) warnings += ImportWarning.MISSING_SOURCE_REFERENCE
        val sourceKey = zekr.string("sourceKey") ?: zekr.string("key")
        if (!sourceKey.isNullOrBlank() && !zekrKeys.add(sourceKey)) {
            errors += ImportIssue(ImportError.DUPLICATE_KEY, "$path ($sourceKey)")
            return null
        }

        return ImportedZekr(
            arabicText = text.trim(),
            translation = zekr.string("translation"),
            explanation = zekr.string("explanation"),
            sourceRef = sourceRef,
            repeatCount = repeatCount,
            category = zekr.string("category") ?: defaultCategory,
            sourceKey = sourceKey
        )
    }

    private fun parseTxt(fileName: String, content: String, fallbackTitle: String): ImportResult {
        val errors = mutableListOf<ImportIssue>()
        val normalized = content.replace("\r\n", "\n").replace('\r', '\n')
        val lines = normalized.split('\n')
        val firstNonBlank = lines.indexOfFirst { it.isNotBlank() }
        var title = baseName(fileName).ifBlank { fallbackTitle }
        val bodyLines = lines.toMutableList()
        if (firstNonBlank >= 0 && lines[firstNonBlank].trimStart().startsWith("# ")) {
            title = lines[firstNonBlank].trimStart().removePrefix("# ").trim()
            bodyLines.removeAt(firstNonBlank)
        }

        val blocks = bodyLines.joinToString("\n")
            .split(Regex("\\n\\s*\\n"))
            .map(String::trim)
            .filter(String::isNotBlank)
        val azkar = blocks.mapIndexedNotNull { index, block ->
            if (!ARABIC_SCRIPT.containsMatchIn(block)) {
                errors += ImportIssue(ImportError.EMPTY_ARABIC_TEXT, "block ${index + 1}")
                null
            } else {
                ImportedZekr(arabicText = block, sourceRef = fileName)
            }
        }
        if (azkar.isEmpty() && errors.isEmpty()) errors += ImportError.NO_AZKAR.toIssue()

        if (errors.isNotEmpty()) return ImportResult.Failure(errors)
        return ImportResult.Success(
            ImportPreview(
                fileName = fileName,
                format = ImportFormat.TXT,
                bookTitle = title,
                description = null,
                sourceNote = fileName,
                azkar = azkar
            )
        )
    }

    private fun parseCsv(fileName: String, content: String, fallbackTitle: String): ImportResult {
        val errors = mutableListOf<ImportIssue>()
        val rows = try {
            parseCsvRows(content.replace("\r\n", "\n").replace('\r', '\n'))
        } catch (throwable: IllegalArgumentException) {
            return failure(ImportError.INVALID_CSV, throwable.message)
        }
        if (rows.isEmpty()) return failure(ImportError.INVALID_CSV, "empty CSV")
        val header = rows.first().map { it.trim().lowercase() }
        val textIndex = header.indexOf("arabic_text")
        if (textIndex < 0) {
            return failure(ImportError.INVALID_CSV, "missing arabic_text column")
        }
        val translationIndex = header.indexOf("translation")
        val sourceIndex = header.indexOf("source_ref")
        val repeatIndex = header.indexOf("repeat_count")
        val categoryIndex = header.indexOf("category")
        val azkar = mutableListOf<ImportedZekr>()
        rows.drop(1).forEachIndexed { index, row ->
            if (row.all { it.isBlank() }) return@forEachIndexed
            val text = row.getOrNull(textIndex)?.trim().orEmpty()
            if (text.isBlank()) {
                errors += ImportIssue(ImportError.EMPTY_ARABIC_TEXT, "row ${index + 2}")
                return@forEachIndexed
            }
            if (!ARABIC_SCRIPT.containsMatchIn(text)) {
                errors += ImportIssue(
                    ImportError.EMPTY_ARABIC_TEXT,
                    "row ${index + 2} (no Arabic script)"
                )
                return@forEachIndexed
            }
            val repeatText = row.getOrNull(repeatIndex)?.trim().orEmpty()
            val repeat = if (repeatText.isEmpty()) 1 else repeatText.toIntOrNull()
            if (repeat == null || repeat !in 1..MAX_REPEAT) {
                errors += ImportIssue(ImportError.INVALID_REPEAT_COUNT, "row ${index + 2}")
                return@forEachIndexed
            }
            azkar += ImportedZekr(
                arabicText = text,
                translation = row.getOrNull(translationIndex)?.trim()?.takeIf(String::isNotEmpty),
                sourceRef = row.getOrNull(sourceIndex)?.trim()?.takeIf(String::isNotEmpty),
                repeatCount = repeat,
                category = row.getOrNull(categoryIndex)?.trim()?.takeIf(String::isNotEmpty)
            )
        }
        if (azkar.isEmpty() && errors.isEmpty()) errors += ImportError.NO_AZKAR.toIssue()
        if (errors.isNotEmpty()) return ImportResult.Failure(errors)
        return ImportResult.Success(
            ImportPreview(
                fileName = fileName,
                format = ImportFormat.CSV,
                bookTitle = baseName(fileName).ifBlank { fallbackTitle },
                sourceNote = fileName,
                azkar = azkar,
                warnings = if (azkar.any { it.sourceRef.isNullOrBlank() }) {
                    listOf(ImportWarning.MISSING_SOURCE_REFERENCE)
                } else {
                    emptyList()
                }
            )
        )
    }

    private fun detectFormat(fileName: String, content: String): ImportFormat? =
        when (fileName.substringAfterLast('.', "").lowercase()) {
            "json" -> ImportFormat.JSON
            "txt", "text" -> ImportFormat.TXT
            "csv" -> ImportFormat.CSV
            else -> if (content.trimStart().startsWith("{")) ImportFormat.JSON else null
        }

    private fun parseCsvRows(content: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var index = 0
        while (index < content.length) {
            val character = content[index]
            when {
                character == '"' && inQuotes && content.getOrNull(index + 1) == '"' -> {
                    field.append('"')
                    index++
                }
                character == '"' -> inQuotes = !inQuotes
                character == ',' && !inQuotes -> {
                    row += field.toString()
                    field.clear()
                }
                character == '\n' && !inQuotes -> {
                    row += field.toString()
                    rows += row
                    row = mutableListOf()
                    field.clear()
                }
                else -> field.append(character)
            }
            index++
        }
        require(!inQuotes) { "unclosed quoted field" }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row += field.toString()
            rows += row
        }
        return rows
    }

    private fun buildSourceNote(book: JsonObject?): String? {
        if (book == null) return null
        val parts = listOfNotNull(
            book.string("sourceName"),
            book.string("sourceUrl"),
            book.string("license")?.let { "License: $it" },
            book.string("reviewStatus")?.let { "Review: $it" }
        )
        return parts.joinToString(" | ").ifBlank { null }
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty)

    private fun JsonObject.integer(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.repeatCount(path: String, errors: MutableList<ImportIssue>): Int? {
        val element = this["repeatCount"] ?: this["count"]
        if (element == null) return 1
        val value = when (element) {
            is JsonPrimitive -> element.contentOrNull?.toIntOrNull()
            else -> null
        }
        if (value == null || value !in 1..MAX_REPEAT) {
            errors += ImportIssue(ImportError.INVALID_REPEAT_COUNT, path)
            return null
        }
        return value
    }

    private fun baseName(fileName: String): String =
        fileName.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.')

    private fun failure(error: ImportError, detail: String? = null) =
        ImportResult.Failure(listOf(ImportIssue(error, detail)))

    private fun ImportError.toIssue() = ImportIssue(this)

    private companion object {
        const val MAX_CHARACTERS = 2_000_000
        const val MAX_REPEAT = 1000
        val ARABIC_SCRIPT = Regex("[\\u0600-\\u06FF]")
    }
}

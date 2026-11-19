package com.sabbeh.domain.importer

enum class ImportFormat {
    JSON,
    TXT,
    CSV
}

enum class ImportError {
    EMPTY_FILE,
    FILE_TOO_LARGE,
    UNSUPPORTED_FORMAT,
    INVALID_JSON,
    INVALID_CSV,
    MISSING_BOOK_TITLE,
    NO_AZKAR,
    EMPTY_ARABIC_TEXT,
    INVALID_REPEAT_COUNT,
    DUPLICATE_KEY,
    IO_ERROR
}

enum class ImportWarning {
    MISSING_SOURCE_REFERENCE,
    CHAPTER_WITHOUT_TITLE,
    NESTED_STRUCTURE_FLATTENED
}

data class ImportIssue(val error: ImportError, val detail: String? = null)

data class ImportedZekr(
    val arabicText: String,
    val translation: String? = null,
    val explanation: String? = null,
    val sourceRef: String? = null,
    val repeatCount: Int = 1,
    val category: String? = null,
    val sourceKey: String? = null
)

data class ImportPreview(
    val fileName: String,
    val format: ImportFormat,
    val bookTitle: String,
    val author: String? = null,
    val description: String? = null,
    val sourceNote: String? = null,
    val sourceKey: String? = null,
    val contentVersion: Int = 0,
    val azkar: List<ImportedZekr>,
    val warnings: List<ImportWarning> = emptyList()
)

sealed interface ImportResult {
    data class Success(val preview: ImportPreview) : ImportResult

    data class Failure(val issues: List<ImportIssue>) : ImportResult
}

interface ImportRepository {
    fun preview(fileName: String, content: String, fallbackTitle: String): ImportResult

    suspend fun import(preview: ImportPreview): String
}

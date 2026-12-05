package com.ratb.data.importer

import com.ratb.domain.importer.ImportPreview
import com.ratb.domain.importer.ImportRepository
import com.ratb.domain.importer.ImportResult
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ImportRepositoryImpl
@Inject
constructor(
    private val parser: ContentParser,
    private val writer: ContentWriter
) : ImportRepository {
    override fun preview(fileName: String, content: String, fallbackTitle: String): ImportResult =
        parser.parse(fileName, content, fallbackTitle)

    override suspend fun import(preview: ImportPreview): String {
        require(preview.azkar.isNotEmpty()) { "Cannot import an empty book." }
        return writer.insert(preview = preview, isBundled = false, bundledKey = null)
    }
}

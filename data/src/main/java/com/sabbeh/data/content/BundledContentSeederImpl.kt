package com.sabbeh.data.content

import android.content.Context
import com.sabbeh.data.importer.ContentParser
import com.sabbeh.data.importer.ContentWriter
import com.sabbeh.data.local.dao.BookDao
import com.sabbeh.domain.content.BundledContentSeeder
import com.sabbeh.domain.importer.ImportResult
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BundledContentSeederImpl
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val bookDao: BookDao,
    private val parser: ContentParser,
    private val writer: ContentWriter
) : BundledContentSeeder {
    @Suppress("ReturnCount")
    override suspend fun seedIfNeeded() {
        // Early builds shipped a three-zekr sample under a different key; drop it
        // so the category list does not show those azkar twice.
        bookDao.getByBundledKey(LEGACY_SAMPLE_KEY)?.let { bookDao.deleteById(it.id) }

        val content = runCatching {
            context.assets.open(SAMPLE_ASSET).bufferedReader().use { it.readText() }
        }.getOrNull() ?: return

        val result = parser.parse(
            fileName = SAMPLE_ASSET,
            content = content,
            fallbackTitle = SAMPLE_FALLBACK_TITLE
        )
        val preview = (result as? ImportResult.Success)?.preview ?: return
        val existing = bookDao.getByBundledKey(BUNDLED_KEY)
        when {
            existing == null ->
                writer.insert(preview = preview, isBundled = true, bundledKey = BUNDLED_KEY)
            existing.contentVersion < preview.contentVersion ->
                writer.update(bookId = existing.id, preview = preview)
        }
    }

    private companion object {
        const val SAMPLE_ASSET = "content/hisn_al_muslim.json"
        const val BUNDLED_KEY = "hisn_al_muslim"
        const val LEGACY_SAMPLE_KEY = "hisn_al_muslim_sample"
        const val SAMPLE_FALLBACK_TITLE = "حصن المسلم"
    }
}

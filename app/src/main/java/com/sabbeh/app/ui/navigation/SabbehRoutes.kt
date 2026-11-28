package com.sabbeh.app.ui.navigation

import android.net.Uri

object SabbehRoutes {
    const val BOOK = "book/{bookId}"
    const val BOOK_EDITOR = "book_editor?bookId={bookId}"
    const val ZEKR_EDITOR = "zekr_editor/{bookId}?zekrId={zekrId}"
    const val IMPORT = "import"
    const val AZKAR_GROUP = "azkar_group/{group}"
    const val AZKAR_CATEGORY = "azkar_category/{category}"
    const val READER = "reader/{bookId}/{zekrId}"
    const val RECITE = "recite/{bookId}/{zekrId}"
    const val ASR_TEST = "asr_test"

    fun book(bookId: String): String = "book/${Uri.encode(bookId)}"

    fun azkarCategory(categoryKey: String): String = "azkar_category/${Uri.encode(categoryKey)}"

    fun azkarGroup(group: String): String = "azkar_group/${Uri.encode(group)}"

    fun reader(bookId: String, zekrId: String): String =
        "reader/${Uri.encode(bookId)}/${Uri.encode(zekrId)}"

    fun recite(bookId: String, zekrId: String): String =
        "recite/${Uri.encode(bookId)}/${Uri.encode(zekrId)}"

    fun bookEditor(bookId: String? = null): String =
        if (bookId == null) "book_editor" else "book_editor?bookId=${Uri.encode(bookId)}"

    fun zekrEditor(bookId: String, zekrId: String? = null): String = if (zekrId == null) {
        "zekr_editor/${Uri.encode(bookId)}"
    } else {
        "zekr_editor/${Uri.encode(bookId)}?zekrId=${Uri.encode(zekrId)}"
    }
}

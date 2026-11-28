package com.sabbeh.app.ui.azkar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabbeh.core.arabic.ArabicNormalizer
import com.sabbeh.core.model.Zekr
import com.sabbeh.domain.repository.BookRepository
import com.sabbeh.domain.repository.ZekrRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * One category of azkar. [title] is the user's category text as written, or
 * `null` for azkar that have no category; [key] is a stable, normalized route
 * key (never blank, `"__uncategorized__"` for null titles).
 */
data class AzkarSection(
    val title: String?,
    val zekrs: List<Zekr>,
    val key: String = UNCATEGORIZED_KEY
) {
    companion object {
        const val UNCATEGORIZED_KEY = "__uncategorized__"
    }
}

data class AzkarUiState(
    val isLoading: Boolean = true,
    val sections: List<AzkarSection> = emptyList(),
    val bookTitles: Map<String, String> = emptyMap(),
    val totalCount: Int = 0
)

/**
 * Groups all azkar by their `category` field.
 *
 * Common times of day get a fixed order (morning, evening, sleep, waking,
 * prayer, ablution, food, travel, illness); every other category follows
 * alphabetically, and uncategorized azkar come last. Matching ignores tashkeel
 * and hamza variants, so "أذكار الصباح" and "اذكار الصباح" land in the same
 * bucket.
 */
object AzkarSections {
    private val KNOWN_ORDER = listOf(
        "صباح",
        "مساء",
        "نوم",
        "استيقاظ",
        "صلاة",
        "وضوء",
        "طعام",
        "سفر",
        "مرض"
    )

    fun group(zekrs: List<Zekr>): List<AzkarSection> {
        val buckets = LinkedHashMap<String?, MutableList<Zekr>>()
        val titles = HashMap<String?, String?>()
        zekrs.forEach { zekr ->
            val written = zekr.category?.trim()?.takeIf(String::isNotEmpty)
            val key = written
                ?.let(ArabicNormalizer::normalizeForSearch)
                ?.ifBlank { null }
            titles.putIfAbsent(key, written)
            buckets.getOrPut(key) { mutableListOf() } += zekr
        }
        return buckets.entries
            .map { (key, items) ->
                AzkarSection(
                    title = titles[key],
                    zekrs = items.sortedBy(Zekr::orderIndex),
                    key = key ?: AzkarSection.UNCATEGORIZED_KEY
                )
            }
            .sortedWith(compareBy({ rank(it.title) }, { it.title.orEmpty() }))
    }

    private fun rank(title: String?): Int {
        if (title == null) return Int.MAX_VALUE
        val normalized = ArabicNormalizer.normalizeForSearch(title)
        return KNOWN_ORDER.indexOfFirst { keyword -> normalized.contains(keyword) }
            .takeIf { index -> index >= 0 }
            ?: KNOWN_ORDER.size
    }
}

@HiltViewModel
class AzkarViewModel
@Inject
constructor(
    zekrRepository: ZekrRepository,
    bookRepository: BookRepository
) : ViewModel() {
    val uiState: StateFlow<AzkarUiState> = combine(
        zekrRepository.observeAllZekrs(),
        bookRepository.observeBookSummaries()
    ) { zekrs, books ->
        AzkarUiState(
            isLoading = false,
            sections = AzkarSections.group(zekrs),
            bookTitles = books.associate { summary -> summary.book.id to summary.book.title },
            totalCount = zekrs.size
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AzkarUiState()
    )
}
